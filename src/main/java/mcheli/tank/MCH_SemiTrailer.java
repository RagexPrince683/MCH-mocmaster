package mcheli.tank;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_BoundingBox;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.aircraft.MCH_SeatRackInfo;
import mcheli.tech.MCH_TechTierManager;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

public final class MCH_SemiTrailer {
   // Slot 12 belongs to the inherited seed supply watcher.
   static final int HITCH_WATCHER_ID = 9;
   private static final float MAX_ARTICULATION = 55.0F;
   private static final double PARKED_SPEED = 0.035D;
   // Coarse body boxes can extend slightly above the top of the fifth-wheel plate.
   private static final double HITCH_CONTACT_TOLERANCE = 0.05D;

   static final class Definition {
      String group = "";
      Vec3 hitch;
      boolean trailer;
      double axleZ;
      double wheelRadius;
      double loadWidth;
      double loadLength;
      double loadHeight;
      String loadClass = "";

      boolean read(String name, String data) {
         switch(name.toLowerCase(Locale.ROOT)) {
            case "fifthwheel":
            case "trailerkingpin": {
               String[] fields = data.split("\\s*,\\s*", -1);
               if(fields.length != 4 || !fields[0].matches("[a-zA-Z0-9_-]+")) {
                  throw new IllegalArgumentException(name + " requires a coupling group and X, Y, Z");
               }
               group = fields[0].toLowerCase(Locale.ROOT);
               hitch = Vec3.createVectorHelper(number(fields[1]), number(fields[2]), number(fields[3]));
               trailer = name.equalsIgnoreCase("TrailerKingpin");
               return true;
            }
            case "traileraxle": {
               String[] fields = data.split("\\s*,\\s*", -1);
               if(fields.length != 2) throw new IllegalArgumentException(name + " requires axle Z and tire radius");
               axleZ = number(fields[0]);
               wheelRadius = number(fields[1]);
               return true;
            }
            case "trailercargo": {
               String[] fields = data.split("\\s*,\\s*", -1);
               if(fields.length != 4) throw new IllegalArgumentException(name + " requires width, length, height and cargo class");
               loadWidth = number(fields[0]);
               loadLength = number(fields[1]);
               loadHeight = number(fields[2]);
               loadClass = fields[3].toLowerCase(Locale.ROOT);
               return true;
            }
            default:
               return false;
         }
      }

      private static double number(String value) {
         double result = Double.parseDouble(value);
         if(!Double.isFinite(result) || Math.abs(result) > 64) {
            throw new IllegalArgumentException("Trailer coordinates and dimensions must be finite and within 64 blocks");
         }
         return result;
      }

      void validate(MCH_TankInfo info) {
         if(!trailer) return;
         if(hitch.zCoord - axleZ < 1 || wheelRadius <= 0 || loadWidth <= 0 || loadLength <= 0 || loadHeight <= 0
               || !(loadClass.equals("civilian") || loadClass.equals("tank"))
               || info.canRide || info.entityRackList.size() != 1 || info.seatList.size() != 1
               || info.maximumExternalPayloadCapacity <= 0 || info.extraBoundingBox.isEmpty()) {
            throw new IllegalArgumentException(info.name + " needs a passive trailer definition, body bounds and one configured cargo rack");
         }
      }
   }

   private final MCH_EntityTank vehicle;
   private UUID hitchId;
   private MCH_EntityTank peer;
   private UUID cargoId;
   private MCH_EntityTank cargoReference;
   private float parkedYaw;
   private boolean parkedYawKnown;

   MCH_SemiTrailer(MCH_EntityTank vehicle) {
      this.vehicle = vehicle;
   }

   private Definition definition() {
      return vehicle.getTankInfo().semiTrailer;
   }

   public boolean isTrailer() {
      return definition().trailer;
   }

   public boolean isCoupled() {
      return vehicle.worldObj.isRemote
            ? vehicle.getDataWatcher().getWatchableObjectInt(HITCH_WATCHER_ID) != 0 : hitchId != null;
   }

   void read(NBTTagCompound tag) {
      hitchId = readId(tag, "MCH_FifthWheel");
      cargoId = readId(tag, "MCH_TrailerCargoId");
      publishHitch();
   }

   void write(NBTTagCompound tag) {
      if(hitchId != null) tag.setString("MCH_FifthWheel", hitchId.toString());
      if(cargoId != null) tag.setString("MCH_TrailerCargoId", cargoId.toString());
   }

   private static UUID readId(NBTTagCompound tag, String key) {
      try {
         return UUID.fromString(tag.getString(key));
      } catch(IllegalArgumentException e) {
         return null;
      }
   }

   private void publishHitch() {
      // -1 reserves the link while the counterpart is outside the loaded chunks.
      int id = peer != null ? peer.getEntityId() : hitchId != null ? -1 : 0;
      vehicle.getDataWatcher().updateObject(HITCH_WATCHER_ID, id);
   }

   private MCH_SemiTrailer linked() {
      if(hitchId == null) return null;
      if(peer != null && (peer.isDead || peer.isDestroyed())) {
         detach();
         return null;
      }
      if(peer == null || vehicle.worldObj.getEntityByID(peer.getEntityId()) != peer) {
         peer = null;
         if(vehicle.ticksExisted % 20 == 1) {
            for(Object entry : vehicle.worldObj.loadedEntityList) {
               if(entry instanceof MCH_EntityTank && hitchId.equals(((Entity)entry).getPersistentID())) {
                  peer = (MCH_EntityTank)entry;
                  break;
               }
            }
         }
      }
      if(peer == null) {
         publishHitch();
         return null;
      }
      MCH_SemiTrailer other = peer.getSemiTrailer();
      if(other == null || peer.isDead || peer.isDestroyed()
            || !(isTrailer() ? compatible(other, this) : compatible(this, other))
            || !vehicle.getPersistentID().equals(other.hitchId)) {
         clearHitch();
         return null;
      }
      publishHitch();
      return other;
   }

   private void clearHitch() {
      peer = null;
      hitchId = null;
      parkedYawKnown = false;
      publishHitch();
   }

   private void detach() {
      if(peer != null) {
         MCH_SemiTrailer other = peer.getSemiTrailer();
         if(other != null && vehicle.getPersistentID().equals(other.hitchId)) other.clearHitch();
      }
      clearHitch();
   }

   public static boolean handleChain(EntityPlayer player, Entity target, Entity selected) {
      if(target instanceof MCH_EntityBaseVehicle && ((MCH_EntityBaseVehicle)target).isTrailerCargo()
            || selected instanceof MCH_EntityBaseVehicle && ((MCH_EntityBaseVehicle)selected).isTrailerCargo()) {
         say(player, "Unload the secured vehicle before attaching a chain.");
         return true;
      }
      MCH_SemiTrailer current = of(target);
      MCH_SemiTrailer previous = of(selected);
      if(current == null && (previous == null || !previous.isTrailer())) return false;
      if(current != null && current.isCoupled() && (selected == null || player.isSneaking())) {
         MCH_SemiTrailer other = current.linked();
         IChatComponent failure = current.detachFailure(player, other);
         if(failure != null) {
            player.addChatMessage(failure);
         } else {
            current.detach();
            player.addChatMessage(message("detached"));
         }
         return true;
      }
      if(current != null && current.isCoupled() || previous != null && previous.isCoupled()) {
         MCH_SemiTrailer coupled = current != null && current.isCoupled() ? current : previous;
         player.addChatMessage(message(coupled.isTrailer() ? "trailer_coupled" : "tractor_coupled"));
         return true;
      }
      if(previous == null || !previous.isTrailer()) {
         // Only the trailer is selected into the existing Chain item.
         return current != null && current.isTrailer() && selected != null;
      }
      if(current == previous) return true;
      IChatComponent failure = couplingFailure(player, current, previous);
      if(failure == null) failure = previous.follow(current, true, true);
      if(failure != null) {
         player.addChatMessage(failure);
         return true;
      }
      current.hitchId = previous.vehicle.getPersistentID();
      previous.hitchId = current.vehicle.getPersistentID();
      current.peer = previous.vehicle;
      previous.peer = current.vehicle;
      current.publishHitch();
      previous.publishHitch();
      previous.vehicle.setTrailerParts(true, false);
      player.addChatMessage(message("attached", previous.name(), current.name()));
      return true;
   }

   static boolean compatible(MCH_SemiTrailer tractor, MCH_SemiTrailer trailer) {
      return tractor != null && trailer != null
            && MCH_TrailerCompatibility.compatible(tractor.info(), trailer.info());
   }

   static IChatComponent couplingFailure(EntityPlayer player, MCH_SemiTrailer tractor, MCH_SemiTrailer trailer) {
      if(!compatible(tractor, trailer)) return message("incompatible");
      if(trailer.isCoupled()) return message("trailer_coupled");
      if(tractor.isCoupled()) return message("tractor_coupled");
      IChatComponent failure = trailer.accessFailure(player);
      if(failure == null) failure = tractor.accessFailure(player);
      if(failure != null) return failure;
      if(tractor.vehicle.getRackParent() != null || hasChain(tractor.vehicle) || hasChain(trailer.vehicle)) {
         return message("other_link");
      }
      if(!trailer.vehicle.worldObj.isRemote && trailer.cargoWaiting()) return message("cargo_waiting");
      Vec3 hitch = tractor.worldHitch();
      Vec3 kingpin = trailer.worldHitch();
      if(!finite(hitch) || !finite(kingpin)) return message("invalid_hitch");
      if(Math.abs(MathHelper.wrapAngleTo180_float(tractor.vehicle.getRotYaw() - trailer.vehicle.getRotYaw())) > 25) {
         return message("orientation");
      }
      if(hitch.squareDistanceTo(kingpin) > 2.25D) return message("distance");
      if(Math.abs(hitch.yCoord - kingpin.yCoord) > 0.65D) return message("height");
      return null;
   }

   private static boolean finite(Vec3 point) {
      return Double.isFinite(point.xCoord) && Double.isFinite(point.yCoord) && Double.isFinite(point.zCoord);
   }

   IChatComponent detachFailure(EntityPlayer player, MCH_SemiTrailer other) {
      IChatComponent failure = accessFailure(player);
      return failure == null && other != null ? other.accessFailure(player) : failure;
   }

   MCH_TankInfo info() {
      return vehicle.getTankInfo();
   }

   IChatComponent name() {
      return MCH_TrailerCompatibility.chatName(info());
   }

   MCH_SemiTrailer clientPartner() {
      int id = vehicle.getDataWatcher().getWatchableObjectInt(HITCH_WATCHER_ID);
      return id > 0 ? of(vehicle.worldObj.getEntityByID(id)) : null;
   }

   static IChatComponent message(String key, Object... args) {
      return new ChatComponentTranslation("mcheli.trailer." + key, args);
   }

   private static boolean hasChain(MCH_EntityTank tank) {
      return tank.getTowChainEntity() != null || tank.getTowedChainEntity() != null;
   }

   public static boolean selectWithChain(EntityPlayer player, Entity entity) {
      MCH_SemiTrailer trailer = of(entity);
      if(trailer == null || !trailer.isTrailer()) return true;
      IChatComponent failure = trailer.accessFailure(player);
      if(failure != null) {
         player.addChatMessage(failure);
         return false;
      }
      player.addChatMessage(message("selected", trailer.name()));
      return true;
   }

   public static MCH_SemiTrailer of(Entity entity) {
      return entity instanceof MCH_EntityTank ? ((MCH_EntityTank)entity).getSemiTrailer() : null;
   }

   private boolean mayUse(EntityPlayer player) {
      Entity driver = vehicle.getControlOperator();
      return !vehicle.isDead && !vehicle.isDestroyed() && isParked(vehicle)
            && (driver == null || driver == player)
            && vehicle.checkTeam(player) && !vehicle.isVehicleAccessLocked()
            && MCH_TechTierManager.isUnlocked(vehicle.getAcInfo(), player, vehicle.worldObj);
   }

   IChatComponent accessFailure(EntityPlayer player) {
      if(vehicle.isDead || vehicle.isDestroyed()) return message("damaged", name());
      if(!isParked(vehicle)) return message("park", name());
      Entity driver = vehicle.getControlOperator();
      if(driver != null && driver != player) return message("occupied", name());
      if(!vehicle.checkTeam(player) || vehicle.isVehicleAccessLocked()) return message("access", name());
      if(!MCH_TechTierManager.isUnlocked(info(), player, vehicle.worldObj)) return message("tech", name());
      return null;
   }

   private static boolean isParked(Entity entity) {
      return Math.hypot(entity.motionX, entity.motionZ) <= PARKED_SPEED && Math.abs(entity.motionY) <= 0.12D;
   }

   private static void say(EntityPlayer player, String text) {
      player.addChatMessage(new ChatComponentText(text));
   }

   private Vec3 worldHitch() {
      return vehicle.getTransformedPosition(definition().hitch);
   }

   void tickTrailer() {
      MCH_SemiTrailer tractor = linked();
      if(vehicle.isDestroyed()) {
         remove();
         return;
      }
      vehicle.setTrailerParts(hitchId != null, false, false);
      if(hitchId == null) {
         vehicle.moveEntity(0, -0.22D, 0);
         vehicle.motionY = 0;
      } else if(tractor == null) {
         vehicle.motionX = vehicle.motionY = vehicle.motionZ = 0;
      }
   }

   void afterTractorMove(double x, double y, double z) {
      if(hitchId == null) return;
      if(vehicle.isDestroyed()) {
         detach();
         return;
      }
      MCH_SemiTrailer trailer = linked();
      boolean moving = Math.hypot(vehicle.posX - x, vehicle.posZ - z) > 0.001D
            || Math.abs(MathHelper.wrapAngleTo180_float(vehicle.getRotYaw() - vehicle.prevRotationYaw)) > 0.1F;
      if(trailer != null && trailer.prepareToTravel(moving) && trailer.follow(this, false, true) == null) {
         parkedYaw = vehicle.getRotYaw();
         parkedYawKnown = true;
         return;
      }
      // Keep the hitch at the last viable position when a chunk or obstruction stops the trailer.
      vehicle.setPosition(x, y, z);
      vehicle.setRotYaw(parkedYawKnown ? parkedYaw : vehicle.prevRotationYaw);
      vehicle.setRotPitch(vehicle.prevRotationPitch);
      vehicle.motionX = vehicle.motionY = vehicle.motionZ = 0;
   }

   private boolean prepareToTravel(boolean moving) {
      if(cargoWaiting()) return false;
      if(vehicle.partHatch == null || vehicle.partHatch.isOFF()) return true;
      // Leave a parked ramp available for unloading until the driver requests motion.
      if(moving) vehicle.setTrailerParts(true, false);
      return false;
   }

   IChatComponent previewCoupling(MCH_SemiTrailer tractor) {
      return follow(tractor, true, false);
   }

   private IChatComponent follow(MCH_SemiTrailer tractor, boolean coupling, boolean apply) {
      Vec3 hitch = tractor.worldHitch();
      Definition d = definition();
      double tread = vehicle.cargoGroundOffset();
      Vec3 axle = vehicle.getTransformedPosition(0, -tread, d.axleZ);
      double dx = hitch.xCoord - axle.xCoord;
      double dz = hitch.zCoord - axle.zCoord;
      double drawbar = d.hitch.zCoord - d.axleZ;
      double distance = Math.hypot(dx, dz);
      if(!finite(hitch) || !finite(axle) || drawbar < 1 || d.wheelRadius <= 0) return message("invalid_hitch");
      if(distance < 0.5D * drawbar || distance > Math.hypot(drawbar, d.hitch.xCoord) + 2.5D) {
         return message("axle_distance");
      }
      float tractorYaw = tractor.vehicle.getRotYaw();
      float axleYaw = (float)Math.toDegrees(Math.atan2(-dx, dz) + Math.atan2(d.hitch.xCoord, drawbar));
      float joint = MathHelper.wrapAngleTo180_float(axleYaw - tractorYaw);
      float yaw = tractorYaw + MathHelper.clamp_float(joint, -MAX_ARTICULATION, MAX_ARTICULATION);
      float pitch = vehicle.getRotPitch();
      double rise = d.hitch.yCoord + tread;
      double road = axleSurface(hitch, axle.yCoord, yaw, pitch, rise, drawbar);
      if(Double.isFinite(road)) {
         // The axle tread's world Y relative to the pin is drawbar * sin(pitch) - rise * cos(pitch).
         double height = MathHelper.clamp_double((road - hitch.yCoord) / Math.hypot(drawbar, rise), -1, 1);
         pitch = MathHelper.clamp_float((float)Math.toDegrees(Math.asin(height) + Math.atan2(rise, drawbar)), -16, 16);
      }
      Vec3 rotatedPin = MCH_Lib.RotVec3(d.hitch, -yaw, -pitch, 0);
      Vec3 origin = hitch.addVector(-rotatedPin.xCoord, -rotatedPin.yCoord, -rotatedPin.zCoord);
      MCH_EntityTank cargo = mountedCargo();
      IChatComponent blocked = obstructionAt(vehicle, origin, yaw, pitch, tractor.vehicle, cargo, coupling);
      if(blocked != null) return blocked;
      if(!clearsTractorBody(origin, yaw, pitch, tractor)) return message("tractor_body", tractor.name());
      MCH_EntitySeat rack = cargo == null ? null : rack();
      if(rack != null) {
         MCH_SeatRackInfo slot = (MCH_SeatRackInfo)vehicle.getSeatInfo(1);
         Vec3 offset = MCH_Lib.RotVec3(slot.pos, -yaw, -pitch, 0);
         float loadYaw = yaw + slot.fixYaw;
         float loadPitch = pitch + slot.fixPitch;
         Vec3 load = cargoOrigin(cargo, origin.addVector(offset.xCoord, offset.yCoord, offset.zCoord), loadYaw, loadPitch);
         blocked = obstructionAt(cargo, load, loadYaw, loadPitch, vehicle, tractor.vehicle, coupling);
         if(blocked != null) return blocked;
      }

      if(!apply) return null;
      vehicle.noCollisionEntities.put(tractor.vehicle, 2);
      tractor.vehicle.noCollisionEntities.put(vehicle, 2);
      if(cargo != null) {
         tractor.vehicle.noCollisionEntities.put(cargo, 2);
         cargo.noCollisionEntities.put(tractor.vehicle, 2);
      }
      vehicle.setRotYaw(yaw);
      vehicle.setRotPitch(pitch);
      vehicle.setRotRoll(0);
      vehicle.setPosition(origin.xCoord, origin.yCoord, origin.zCoord);
      vehicle.setVelocity(0, 0, 0);
      vehicle.worldObj.updateEntityWithOptionalForce(vehicle, false);
      vehicle.updateSeatsPosition(vehicle.posX, vehicle.posY, vehicle.posZ, coupling);
      if(rack != null) {
         vehicle.worldObj.updateEntityWithOptionalForce(rack, false);
         vehicle.worldObj.updateEntityWithOptionalForce(cargo, false);
      }
      return null;
   }

   private double axleSurface(Vec3 hitch, double referenceY, float yaw, float pitch, double rise, double drawbar) {
      Definition d = definition();
      double halfTrack = 0;
      double closest = Double.POSITIVE_INFINITY;
      for(Object value : info().wheels) {
         Vec3 wheel = ((MCH_BaseVehicleInfo.Wheel)value).pos;
         double distance = Math.abs(wheel.zCoord - d.axleZ);
         if(distance < closest) {
            closest = distance;
            halfTrack = Math.abs(wheel.xCoord);
         }
      }
      double road = Double.NEGATIVE_INFINITY;
      // Take support under the tires. A block between the tires must not pitch the trailer up.
      for(int side = -1; side <= 1; side += 2) {
         Vec3 projection = MCH_Lib.RotVec3(side * halfTrack - d.hitch.xCoord, -rise, -drawbar, -yaw, -pitch, 0);
         road = Math.max(road, surface(vehicle, hitch.xCoord + projection.xCoord, referenceY,
               hitch.zCoord + projection.zCoord, 1.5D, d.wheelRadius * 0.65D));
         if(halfTrack == 0) break;
      }
      return road;
   }

   private boolean clearsTractorBody(Vec3 origin, float yaw, float pitch, MCH_SemiTrailer tractor) {
      // The lower tractor chassis and trailer deck can overlap at the rear of a coupled assembly.
      // Check the tractor's upper structure (such as its cab) separately from that interface.
      MCH_BoundingBox[] components = tractor.vehicle.getCalculatedExtraBoundingBoxes();
      if(components.length == 0) return true;
      MCH_EntityTank tank = tractor.vehicle;
      double plane = tractor.definition().hitch.yCoord + HITCH_CONTACT_TOLERANCE;
      List<MCH_BoundingBox> upperBody = new ArrayList<>();
      for(MCH_BoundingBox box : components) {
         double top = box.offsetY + box.height * 0.5;
         if(top <= plane) continue;
         double bottom = box.offsetY - box.height * 0.5;
         if(bottom >= plane) {
            upperBody.add(box);
         } else {
            MCH_BoundingBox upper = new MCH_BoundingBox(box.offsetX, (plane + top) * 0.5, box.offsetZ,
                  box.width, (float)(top - plane), box.depth, 1);
            upper.updatePosition(tank.posX, tank.posY, tank.posZ, tank.getRotYaw(), tank.getRotPitch(), tank.getRotRoll());
            upperBody.add(upper);
         }
      }
      for(Object value : info().extraBoundingBox) {
         MCH_BoundingBox trailerBox = ((MCH_BoundingBox)value).copy();
         trailerBox.updatePosition(origin.xCoord, origin.yCoord, origin.zCoord, yaw, pitch, 0);
         for(MCH_BoundingBox tractorBox : upperBody) {
            if(trailerBox.intersectsWith(tractorBox)) return false;
         }
      }
      return true;
   }

   private static boolean clearAt(MCH_EntityTank entity, Vec3 position, float yaw, float pitch, Entity first, Entity second) {
      return obstructionAt(entity, position, yaw, pitch, first, second, false) == null;
   }

   private static IChatComponent obstructionAt(MCH_EntityTank entity, Vec3 position, float yaw, float pitch,
         Entity first, Entity second, boolean details) {
      MCH_TankInfo info = entity.getTankInfo();
      if(info.extraBoundingBox.isEmpty()) {
         MCH_BoundingBox body = new MCH_BoundingBox(0, entity.height * 0.5 - entity.yOffset, 0,
               entity.width, entity.height, 1.0F);
         return obstruction(entity, body, position, yaw, pitch, first, second, details);
      }
      for(Object value : info.extraBoundingBox) {
         IChatComponent blocked = obstruction(entity, ((MCH_BoundingBox)value).copy(), position, yaw, pitch, first, second, details);
         if(blocked != null) return blocked;
      }
      return null;
   }

   private static IChatComponent obstruction(MCH_EntityTank entity, MCH_BoundingBox box, Vec3 position, float yaw,
         float pitch, Entity first, Entity second, boolean details) {
      box.updatePosition(position.xCoord, position.yCoord, position.zCoord, yaw, pitch, 0);
      AxisAlignedBB region = box.boundingBox;
      if(!loaded(entity, region)) return message("unloaded");
      for(Object hit : entity.worldObj.func_147461_a(region)) {
         AxisAlignedBB shape = (AxisAlignedBB)hit;
         if(box.intersectsWith(shape)) return details ? blockObstruction(entity, region, shape) : message("block");
      }
      for(Object hit : entity.worldObj.getEntitiesWithinAABBExcludingEntity(entity, region.expand(8, 1, 8))) {
         Entity obstacle = (Entity)hit;
         // The mating tractor and secured cargo can overlap the trailer at their attachment points.
         if(obstacle == first || obstacle == second || obstacle.isDead) continue;
         Entity mount = obstacle.ridingEntity;
         if(mount instanceof MCH_EntitySeat) mount = ((MCH_EntitySeat)mount).getParent();
         if(mount != null && (mount == entity || mount == first || mount == second)) continue;
         if(obstacle instanceof MCH_EntityBaseVehicle) {
            MCH_EntityBaseVehicle other = (MCH_EntityBaseVehicle)obstacle;
            MCH_BoundingBox primary = other.getPrimaryBoundingBox();
            if(primary != null ? box.intersectsWith(primary) : box.intersectsWith(other.boundingBox)) {
               return entityObstruction(obstacle, details);
            }
            for(MCH_BoundingBox component : other.getCalculatedExtraBoundingBoxes()) {
               if(box.intersectsWith(component)) return entityObstruction(obstacle, details);
            }
         } else if((obstacle instanceof EntityLivingBase || obstacle.getBoundingBox() != null)
               && !(obstacle instanceof MCH_EntitySeat) && !(obstacle instanceof MCH_EntityWheel)
               && box.intersectsWith(obstacle.boundingBox)) {
            return entityObstruction(obstacle, details);
         }
      }
      return null;
   }

   private static IChatComponent entityObstruction(Entity obstacle, boolean details) {
      if(!details) return message("entity");
      if(obstacle instanceof MCH_EntityTank && ((MCH_EntityTank)obstacle).getTankInfo() != null) {
         return message("entity_detail", MCH_TrailerCompatibility.chatName(((MCH_EntityTank)obstacle).getTankInfo()));
      }
      return message("entity_detail", obstacle.getCommandSenderName());
   }

   private static IChatComponent blockObstruction(Entity entity, AxisAlignedBB region, AxisAlignedBB shape) {
      // Find which block supplied the colliding shape. Fences and walls can extend above their block.
      List<AxisAlignedBB> shapes = new ArrayList<>();
      for(int x = MathHelper.floor_double(shape.minX); x <= MathHelper.floor_double(shape.maxX); x++) {
         for(int z = MathHelper.floor_double(shape.minZ); z <= MathHelper.floor_double(shape.maxZ); z++) {
            for(int y = Math.max(0, MathHelper.floor_double(shape.minY) - 1);
                  y <= Math.min(255, MathHelper.floor_double(shape.maxY)); y++) {
               Block block = entity.worldObj.getBlock(x, y, z);
               shapes.clear();
               block.addCollisionBoxesToList(entity.worldObj, x, y, z, region, shapes, null);
               for(AxisAlignedBB candidate : shapes) {
                  if(candidate.minX == shape.minX && candidate.minY == shape.minY && candidate.minZ == shape.minZ
                        && candidate.maxX == shape.maxX && candidate.maxY == shape.maxY && candidate.maxZ == shape.maxZ) {
                     return message("block_detail", new ChatComponentTranslation(block.getUnlocalizedName() + ".name"), x, y, z);
                  }
               }
            }
         }
      }
      return message("block");
   }

   private static boolean loaded(Entity entity, AxisAlignedBB box) {
      return entity.worldObj.checkChunksExist(MathHelper.floor_double(box.minX), MathHelper.floor_double(box.minY),
            MathHelper.floor_double(box.minZ), MathHelper.floor_double(box.maxX),
            MathHelper.floor_double(box.maxY), MathHelper.floor_double(box.maxZ));
   }

   private static double surface(Entity entity, double x, double y, double z, double below, double above) {
      AxisAlignedBB scan = AxisAlignedBB.getBoundingBox(x - 0.3D, y - below, z - 0.3D,
            x + 0.3D, y + above, z + 0.3D);
      double floor = Double.NEGATIVE_INFINITY;
      if(loaded(entity, scan)) {
         for(Object hit : entity.worldObj.func_147461_a(scan)) {
            double top = ((AxisAlignedBB)hit).maxY;
            if(top <= scan.maxY) floor = Math.max(floor, top);
         }
      }
      return floor;
   }

   private MCH_EntitySeat rack() {
      return vehicle.getSeat(0);
   }

   private MCH_EntityTank mountedCargo() {
      MCH_EntitySeat seat = rack();
      if(seat != null && !seat.isDead && seat.riddenByEntity instanceof MCH_EntityTank
            && seat.riddenByEntity.ridingEntity == seat
            && vehicle.worldObj.getEntityByID(seat.riddenByEntity.getEntityId()) == seat.riddenByEntity) {
         return (MCH_EntityTank)seat.riddenByEntity;
      }
      return null;
   }

   private boolean cargoWaiting() {
      if(cargoId == null) return false;
      if(cargoReference != null && cargoReference.isDead) {
         cargoId = null;
         cargoReference = null;
         return false;
      }
      return mountedCargo() == null;
   }

   public boolean restoreCargo(MCH_EntityTank cargo, MCH_EntitySeat seat) {
      if(!isTrailer() || !cargo.getPersistentID().equals(cargoId) || vehicle.isDestroyed()) return false;
      if(seat == null || seat.isDead || seat.riddenByEntity != null && seat.riddenByEntity != cargo) return false;
      secure(cargo, seat);
      return true;
   }

   public boolean expectsCargo(MCH_EntityBaseVehicle cargo) {
      return isTrailer() && !vehicle.isDestroyed() && cargo.getPersistentID().equals(cargoId);
   }

   private void secure(MCH_EntityTank cargo, MCH_EntitySeat seat) {
      cargoId = cargo.getPersistentID();
      cargoReference = cargo;
      cargo.beginTrailerCargo(vehicle, seat);
      cargo.clearPlacementMotionLock();
      cargo.setVelocity(0, 0, 0);
      cargo.mountEntity(seat);
      vehicle.updateSeatsPosition(vehicle.posX, vehicle.posY, vehicle.posZ, false);
   }

   void remove() {
      detach();
      MCH_EntityTank cargo = mountedCargo();
      if(cargo != null) {
         rack().finishDismount(cargo);
         Vec3 position = Vec3.createVectorHelper(cargo.posX, cargo.posY, cargo.posZ);
         cargo.mountEntity(null);
         cargo.endTrailerCargo();
         cargo.setPosition(position.xCoord, position.yCoord, position.zCoord);
      }
      cargoId = null;
      cargoReference = null;
   }

   public boolean interactCargo(EntityPlayer player) {
      if(!isTrailer() || player.getHeldItem() != null) return false;
      if(vehicle.worldObj.isRemote) return true;
      MCH_SemiTrailer tractor = linked();
      if(!mayUse(player) || hitchId != null && (tractor == null || !tractor.mayUse(player))) {
         say(player, "Park the trailer and tractor before handling cargo.");
         return true;
      }
      if(!(vehicle.getSeatInfo(1) instanceof MCH_SeatRackInfo)) return true;
      MCH_SeatRackInfo slot = (MCH_SeatRackInfo)vehicle.getSeatInfo(1);
      if(slot.getEntryPos().zCoord > definition().hitch.zCoord && isCoupled()) {
         say(player, "Uncouple the front-loading lowboy to handle cargo.");
         return true;
      }
      MCH_EntityTank cargo = mountedCargo();
      if(player.isSneaking()) {
         if(cargo == null) {
            cargoId = null;
            cargoReference = null;
            vehicle.setTrailerParts(isCoupled(), true);
         } else if(cargo.checkTeam(player) && !cargo.isVehicleAccessLocked()) {
            unload(player, cargo, slot);
         }
         return true;
      }

      MCH_EntitySeat seat = rack();
      if(seat == null || seat.isDead || seat.riddenByEntity != null || cargoWaiting()) {
         say(player, "The cargo rack is occupied or waiting for its saved vehicle.");
         return true;
      }
      Vec3 entry = vehicle.getTransformedPosition(slot.getEntryPos());
      double range = slot.range;
      AxisAlignedBB search = AxisAlignedBB.getBoundingBox(entry.xCoord, entry.yCoord, entry.zCoord,
            entry.xCoord, entry.yCoord, entry.zCoord).expand(range, range, range);
      MCH_EntityTank nearest = null;
      double best = Double.POSITIVE_INFINITY;
      for(Object match : vehicle.worldObj.getEntitiesWithinAABBExcludingEntity(vehicle, search)) {
         if(!(match instanceof MCH_EntityTank)) continue;
         MCH_EntityTank candidate = (MCH_EntityTank)match;
         double distance = candidate.getDistanceSq(entry.xCoord, entry.yCoord, entry.zCoord);
         if(distance <= range * range && distance < best && accepts(candidate, player, slot)) {
            best = distance;
            nearest = candidate;
         }
      }
      if(nearest == null) {
         vehicle.setTrailerParts(isCoupled(), true);
         say(player, "Park an empty vehicle that fits and meets the weight limit at the loading end.");
      } else {
         secure(nearest, seat);
         vehicle.setTrailerParts(isCoupled(), false);
         say(player, "Vehicle secured to the trailer.");
      }
      return true;
   }

   private boolean accepts(MCH_EntityTank cargo, EntityPlayer player, MCH_SeatRackInfo slot) {
      MCH_TankInfo info = cargo.getTankInfo();
      if(info == null || cargo == vehicle || cargo.isDead || cargo.isDestroyed() || cargo.ridingEntity != null
            || cargo.isTrailerCargo() || cargo.getControlOperator() != null
            || cargo.riddenByEntity != null || cargo.isVehicleAccessLocked() || !cargo.checkTeam(player)
            || !MCH_TechTierManager.isUnlocked(info, player, vehicle.worldObj)
            || !isParked(cargo) || hasChain(cargo) || cargo.getSemiTrailer() != null
            || info.weight > vehicle.getTankInfo().maximumExternalPayloadCapacity) return false;
      for(MCH_EntitySeat seat : cargo.getSeats()) {
         if(seat != null && seat.riddenByEntity != null) return false;
      }
      Definition d = definition();
      if(d.loadClass.equals("civilian") && !"C".equalsIgnoreCase(info.category)
            || d.loadClass.equals("tank") && info.weightType != 2) return false;
      AxisAlignedBB size = cargoBounds(cargo);
      if(size.maxX - size.minX > d.loadWidth || size.maxZ - size.minZ > d.loadLength
            || size.maxY - size.minY > d.loadHeight) return false;
      float yaw = vehicle.getRotYaw() + slot.fixYaw;
      float pitch = vehicle.getRotPitch() + slot.fixPitch;
      Vec3 load = cargoOrigin(cargo, vehicle.getTransformedPosition(slot.pos), yaw, pitch);
      return clearAt(cargo, load, yaw, pitch, vehicle, null);
   }

   public static Vec3 cargoOrigin(MCH_EntityTank cargo, Vec3 deckCenter, float yaw, float pitch) {
      if(cargo.getTankInfo() == null) return deckCenter;
      AxisAlignedBB dimensions = cargoBounds(cargo);
      Vec3 offset = MCH_Lib.RotVec3(0, -dimensions.minY, -(dimensions.minZ + dimensions.maxZ) * 0.5,
            -yaw, -pitch, 0);
      return deckCenter.addVector(offset.xCoord, offset.yCoord, offset.zCoord);
   }

   private static AxisAlignedBB cargoBounds(MCH_EntityTank cargo) {
      MCH_TankInfo info = cargo.getTankInfo();
      double halfWidth = cargo.width * 0.5;
      double front = halfWidth, back = -halfWidth;
      double ground = -cargo.cargoGroundOffset();
      double top = ground + cargo.height;
      for(Object value : info.extraBoundingBox) {
         MCH_BoundingBox box = (MCH_BoundingBox)value;
         halfWidth = Math.max(halfWidth, Math.abs(box.offsetX) + box.width * 0.5);
         front = Math.max(front, box.offsetZ + box.depth * 0.5);
         back = Math.min(back, box.offsetZ - box.depth * 0.5);
         top = Math.max(top, box.offsetY + box.height * 0.5);
      }
      for(Object value : info.wheels) {
         Vec3 wheel = ((MCH_BaseVehicleInfo.Wheel)value).pos;
         halfWidth = Math.max(halfWidth, Math.abs(wheel.xCoord));
         front = Math.max(front, wheel.zCoord);
         back = Math.min(back, wheel.zCoord);
      }
      return AxisAlignedBB.getBoundingBox(-halfWidth, ground, back, halfWidth, top, front);
   }

   private void unload(EntityPlayer player, MCH_EntityTank cargo, MCH_SeatRackInfo slot) {
      Vec3 entry = vehicle.getTransformedPosition(slot.getEntryPos());
      double floor = surface(vehicle, entry.xCoord, entry.yCoord, entry.zCoord, 4, 0.3D);
      float yaw = vehicle.getRotYaw() + slot.fixYaw;
      if(!Double.isFinite(floor)) {
         say(player, "Clear a solid unloading area at the ramp.");
         return;
      }
      Vec3 exit = cargoOrigin(cargo, Vec3.createVectorHelper(entry.xCoord, floor + 0.03D, entry.zCoord), yaw, 0);
      if(!clearAt(cargo, exit, yaw, 0, null, null)) {
         say(player, "Clear a solid unloading area at the ramp.");
         return;
      }
      rack().finishDismount(cargo);
      cargo.mountEntity(null);
      cargo.endTrailerCargo();
      cargo.setPositionAndRotation(exit.xCoord, exit.yCoord, exit.zCoord, yaw, 0);
      cargo.setVelocity(0, 0, 0);
      cargo.worldObj.updateEntityWithOptionalForce(cargo, false);
      cargoId = null;
      cargoReference = null;
      vehicle.setTrailerParts(isCoupled(), true);
      say(player, "Vehicle unloaded.");
   }
}
