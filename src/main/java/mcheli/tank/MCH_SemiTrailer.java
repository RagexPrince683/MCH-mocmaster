package mcheli.tank;

import java.util.Locale;
import java.util.UUID;
import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_BoundingBox;
import mcheli.aircraft.EnumBoundingBoxType;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.aircraft.MCH_SeatRackInfo;
import mcheli.tech.MCH_TechTierManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

public final class MCH_SemiTrailer {
   // Slot 12 belongs to the inherited seed supply watcher.
   static final int HITCH_WATCHER_ID = 9;
   private static final float MAX_ARTICULATION = 55.0F;
   private static final double PARKED_SPEED = 0.035D;
   private static final double WHEEL_REACH = 1.05D;
   private static final double CLEARANCE = 0.02D;
   private static final float MAX_PITCH = 22.0F;
   private static final float MAX_ROLL = 18.0F;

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
         if(hitch != null && !trailer) info.stepHeight = Math.max(1.0F, info.stepHeight);
         if(!trailer) return;
         if(hitch.zCoord - axleZ < 1 || wheelRadius <= 0 || loadWidth <= 0 || loadLength <= 0 || loadHeight <= 0
               || !(loadClass.equals("civilian") || loadClass.equals("tank"))
               || info.canRide || info.entityRackList.size() != 1 || info.seatList.size() != 1
               || info.maximumExternalPayloadCapacity <= 0 || info.extraBoundingBox.isEmpty()) {
            throw new IllegalArgumentException(info.name + " needs a passive trailer definition, body bounds and one configured cargo rack");
         }
      }

      boolean loadsFromFront(MCH_SeatRackInfo slot) {
         return slot.getEntryPos().zCoord > hitch.zCoord;
      }
   }

   private final MCH_EntityTank vehicle;
   private UUID hitchId;
   private MCH_EntityTank peer;
   private UUID cargoId;
   private MCH_EntityTank cargoReference;
   private Pose lastTractorPose;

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
      if(other == null || peer.isDead || peer.isDestroyed() || !definition().group.equals(other.definition().group)
            || isTrailer() == other.isTrailer() || !vehicle.getPersistentID().equals(other.hitchId)) {
         clearHitch();
         return null;
      }
      publishHitch();
      return other;
   }

   private void clearHitch() {
      peer = null;
      hitchId = null;
      lastTractorPose = null;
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
         if(!current.mayUse(player) || other != null && !other.mayUse(player)) {
            say(player, "Park both vehicles and unlock access before uncoupling.");
         } else {
            current.detach();
            say(player, "Trailer uncoupled.");
         }
         return true;
      }
      if(current != null && current.isCoupled() || previous != null && previous.isCoupled()) {
         say(player, "Uncouple the fifth wheel before adding a tow chain.");
         return true;
      }
      if(previous == null || !previous.isTrailer()) {
         // Only the trailer is selected into the existing Chain item.
         return current != null && current.isTrailer() && selected != null;
      }
      if(current == previous) return true;
      if(current == null || current.isTrailer() || !current.definition().group.equals(previous.definition().group)) {
         say(player, "This tractor and trailer use different couplings.");
         return true;
      }
      if(!previous.mayUse(player) || !current.mayUse(player) || previous.isCoupled() || current.isCoupled()
            || previous.cargoWaiting() || current.vehicle.getRackParent() != null
            || hasChain(current.vehicle) || hasChain(previous.vehicle)) {
         say(player, "Park and unlock both vehicles, remove other tow links and wait for any secured cargo to load.");
         return true;
      }
      Vec3 hitch = current.worldHitch();
      Vec3 kingpin = previous.worldHitch();
      if(hitch.squareDistanceTo(kingpin) > 2.25D || Math.abs(hitch.yCoord - kingpin.yCoord) > 0.65D
            || Math.abs(MathHelper.wrapAngleTo180_float(current.vehicle.getRotYaw() - previous.vehicle.getRotYaw())) > 25) {
         say(player, "Align the fifth wheel under the trailer kingpin before coupling.");
         return true;
      }
      if(!previous.follow(current, true)) {
         say(player, "Clear the space around the trailer before coupling.");
         return true;
      }
      current.hitchId = previous.vehicle.getPersistentID();
      previous.hitchId = current.vehicle.getPersistentID();
      current.peer = previous.vehicle;
      previous.peer = current.vehicle;
      current.lastTractorPose = new Pose(current.vehicle);
      current.publishHitch();
      previous.publishHitch();
      previous.vehicle.setTrailerParts(true, false);
      say(player, "Trailer coupled.");
      return true;
   }

   private static boolean hasChain(MCH_EntityTank tank) {
      return tank.getTowChainEntity() != null || tank.getTowedChainEntity() != null;
   }

   public static boolean selectWithChain(EntityPlayer player, Entity entity) {
      MCH_SemiTrailer trailer = of(entity);
      if(trailer == null || !trailer.isTrailer()) return true;
      if(trailer.mayUse(player)) {
         say(player, "Trailer selected. Use the Chain on a compatible tractor.");
         return true;
      }
      say(player, "Park and unlock the trailer before coupling.");
      return false;
   }

   public static MCH_SemiTrailer of(Entity entity) {
      return entity instanceof MCH_EntityTank ? ((MCH_EntityTank)entity).getSemiTrailer() : null;
   }

   private boolean mayUse(EntityPlayer player) {
      return useProblem(player) == null;
   }

   private String useProblem(EntityPlayer player) {
      Entity driver = vehicle.getControlOperator();
      if(vehicle.isDead || vehicle.isDestroyed()) return "is destroyed";
      if(!isParked(vehicle)) return "is moving";
      if(driver != null && driver != player) return "is being operated by another player or crew member";
      if(!vehicle.checkTeam(player)) return "belongs to another team";
      if(vehicle.isVehicleAccessLocked()) return "is locked";
      if(!MCH_TechTierManager.isUnlocked(vehicle.getAcInfo(), player, vehicle.worldObj)) return "is tech-tier locked";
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

   void beforeTractorMove() {
      if(hitchId == null || peer == null) return;
      MCH_SemiTrailer trailer = peer.getSemiTrailer();
      if(trailer != null) trailer.ignoreCombinationCollisions(vehicle, trailer.mountedCargo());
   }

   boolean afterTractorMove(double x, double y, double z, float yaw, float pitch, float roll) {
      if(hitchId == null) return true;
      if(vehicle.isDestroyed()) {
         detach();
         return true;
      }
      MCH_SemiTrailer trailer = linked();
      Pose previous = lastTractorPose != null ? lastTractorPose : new Pose(Vec3.createVectorHelper(x, y, z), yaw, pitch, roll);
      boolean moving = Math.hypot(vehicle.posX - x, vehicle.posZ - z) > 0.001D
            || Math.abs(MathHelper.wrapAngleTo180_float(vehicle.getRotYaw() - previous.yaw)) > 0.1F;
      if(trailer != null && trailer.prepareToTravel(moving) && trailer.follow(this, false)) {
         lastTractorPose = new Pose(vehicle);
         return true;
      }
      vehicle.restoreTractorPose(x, y, z, previous.yaw, previous.pitch, previous.roll);
      return false;
   }

   private boolean prepareToTravel(boolean moving) {
      if(cargoWaiting()) return false;
      if(vehicle.partHatch == null || vehicle.partHatch.isOFF()) return true;
      // Leave a parked ramp available for unloading until the driver requests motion.
      if(moving) vehicle.setTrailerParts(true, false);
      return false;
   }

   private static final class Pose {
      final Vec3 origin;
      final float yaw, pitch, roll;

      Pose(MCH_EntityTank tank) {
         this(Vec3.createVectorHelper(tank.posX, tank.posY, tank.posZ), tank.getRotYaw(), tank.getRotPitch(), tank.getRotRoll());
      }

      Pose(Vec3 origin, float yaw, float pitch, float roll) {
         this.origin = origin;
         this.yaw = yaw;
         this.pitch = pitch;
         this.roll = roll;
      }

      Vec3 at(Vec3 local) {
         Vec3 offset = MCH_Lib.RotVec3(local, -yaw, -pitch, -roll);
         return origin.addVector(offset.xCoord, offset.yCoord, offset.zCoord);
      }
   }

   private Pose atPin(Vec3 pin, float yaw, float pitch, float roll) {
      Vec3 offset = MCH_Lib.RotVec3(definition().hitch, -yaw, -pitch, -roll);
      return new Pose(pin.addVector(-offset.xCoord, -offset.yCoord, -offset.zCoord), yaw, pitch, roll);
   }

   private boolean follow(MCH_SemiTrailer tractor, boolean coupling) {
      Vec3 hitch = tractor.worldHitch();
      Definition d = definition();
      Pose old = new Pose(vehicle);
      Vec3 axle = old.at(Vec3.createVectorHelper(0, -vehicle.yOffset, d.axleZ));
      double dx = hitch.xCoord - axle.xCoord;
      double dz = hitch.zCoord - axle.zCoord;
      double drawbar = d.hitch.zCoord - d.axleZ;
      double distance = Math.hypot(dx, dz);
      if(distance < 0.5D * drawbar || distance > drawbar + 2.5D) return false;
      float tractorYaw = tractor.vehicle.getRotYaw();
      float axleYaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      float joint = MathHelper.wrapAngleTo180_float(axleYaw - tractorYaw);
      float yaw = tractorYaw + MathHelper.clamp_float(joint, -MAX_ARTICULATION, MAX_ARTICULATION);
      MCH_EntityTank cargo = mountedCargo();
      MCH_EntitySeat rack = cargo == null ? null : rack();
      MCH_SeatRackInfo slot = rack == null ? null : (MCH_SeatRackInfo)vehicle.getSeatInfo(1);
      Pose next = resolveTerrain(old, hitch, yaw, drawbar, tractor.vehicle, cargo, slot);
      if(next == null) return false;

      ignoreCombinationCollisions(tractor.vehicle, cargo);
      vehicle.setRotYaw(next.yaw);
      vehicle.setRotPitch(next.pitch);
      vehicle.setRotRoll(next.roll);
      vehicle.setPosition(next.origin.xCoord, next.origin.yCoord, next.origin.zCoord);
      vehicle.setVelocity(0, 0, 0);
      vehicle.worldObj.updateEntityWithOptionalForce(vehicle, false);
      vehicle.updateSeatsPosition(vehicle.posX, vehicle.posY, vehicle.posZ, coupling);
      if(rack != null) {
         vehicle.worldObj.updateEntityWithOptionalForce(rack, false);
         vehicle.worldObj.updateEntityWithOptionalForce(cargo, false);
      }
      return true;
   }

   private void ignoreCombinationCollisions(MCH_EntityTank tractor, MCH_EntityTank cargo) {
      vehicle.noCollisionEntities.put(tractor, 2);
      tractor.noCollisionEntities.put(vehicle, 2);
      if(cargo != null) {
         tractor.noCollisionEntities.put(cargo, 2);
         cargo.noCollisionEntities.put(tractor, 2);
      }
   }

   private Pose resolveTerrain(Pose old, Vec3 hitch, float yaw, double drawbar,
         MCH_EntityTank tractor, MCH_EntityTank cargo, MCH_SeatRackInfo slot) {
      Pose projected = atPin(hitch, yaw, old.pitch, old.roll);
      Definition d = definition();
      int count = vehicle.getTankInfo().wheels.size() * 2;
      Vec3[] treads = new Vec3[count];
      double[] floors = new double[count];
      double[] approaches = new double[count];
      MCH_CarTerrainPitch.Contacts contacts = new MCH_CarTerrainPitch.Contacts();
      int i = 0;
      for(Object entry : vehicle.getTankInfo().wheels) {
         Vec3 wheel = ((MCH_BaseVehicleInfo.Wheel)entry).pos;
         for(int side = -1; side <= 1; side += 2) {
            Vec3 tread = Vec3.createVectorHelper(wheel.xCoord * side, wheel.yCoord, wheel.zCoord);
            Vec3 point = projected.at(tread);
            Vec3 before = old.at(tread);
            double floor = surface(vehicle, point.xCoord, before.yCoord, point.zCoord,
                  WHEEL_REACH, WHEEL_REACH, d.wheelRadius * 0.45D, d.wheelRadius * 1.5D);
            if(Double.isFinite(floor)) contacts.add(tread.xCoord, tread.zCoord, floor);
            floors[i] = floor;
            double dx = point.xCoord - before.xCoord, dz = point.zCoord - before.zCoord;
            double movement = Math.hypot(dx, dz);
            if(movement > 0.001D) {
               // Sample the leading edge where a tire can meet a riser before its center does.
               double lead = d.wheelRadius * 0.65D / movement;
               double ahead = surface(vehicle, point.xCoord + dx * lead, before.yCoord, point.zCoord + dz * lead,
                     WHEEL_REACH, WHEEL_REACH, d.wheelRadius * 0.45D, d.wheelRadius * 1.5D);
               if(Double.isFinite(ahead) && (!Double.isFinite(floor) || ahead > floor)) floor = ahead;
            }
            treads[i] = tread;
            approaches[i++] = floor;
         }
      }

      float stepPitch = (float)Math.toDegrees(Math.atan2(1.0D, drawbar));
      float roll = contacts.count == 0 ? old.roll : contacts.orientation(old.pitch, old.roll)[1];
      roll = MathHelper.clamp_float(roll, -MAX_ROLL, MAX_ROLL);
      // Keep the pin fixed. Try the fitted cross-slope first, then flatter poses for isolated bumps.
      for(float candidateRoll : new float[]{roll, roll * 0.5F, 0.0F}) {
         float pitch = supportPitch(hitch, yaw, candidateRoll, old.pitch, treads, approaches);
         if(contacts.count == 0) pitch = MathHelper.clamp_float(old.pitch - 1.0F, -MAX_PITCH, MAX_PITCH);
         // A hump can reach the frame between the axles before it reaches a tire.
         // Try bounded lifts around the pin, keeping at least one tread within reach.
         int lifts = contacts.count == 0 ? 0 : 4;
         for(int lift = 0; lift <= lifts; ++lift) {
            float candidatePitch = Math.min(MAX_PITCH, pitch + stepPitch * lift / 4);
            Pose next = atPin(hitch, yaw, candidatePitch, candidateRoll);
            if((contacts.count == 0 || hasReachableTread(next, treads, floors))
                  && clearCombination(next, tractor, cargo, slot)
                  && clearTravel(old, next, tractor, cargo, slot)) return next;
            if(candidatePitch == MAX_PITCH) break;
         }
         if(candidateRoll == 0) break;
      }
      // Missing contact under a gap, or noisy samples during a diagonal transition, can
      // leave the old attitude as the only reachable clear pose at the new pin.
      if(Math.abs(old.pitch) > MAX_PITCH || Math.abs(old.roll) > MAX_ROLL) return null;
      Pose retained = atPin(hitch, yaw, old.pitch, old.roll);
      return (contacts.count == 0 || hasReachableTread(retained, treads, floors))
            && clearCombination(retained, tractor, cargo, slot)
            && clearTravel(old, retained, tractor, cargo, slot) ? retained : null;
   }

   private float supportPitch(Vec3 hitch, float yaw, float roll, float previous, Vec3[] treads, double[] floors) {
      Pose level = atPin(hitch, yaw, 0, roll);
      float pitch = -MAX_PITCH;
      boolean supported = false;
      for(int i = 0; i < treads.length; ++i) {
         double arm = definition().hitch.zCoord - treads[i].zCoord;
         if(!Double.isFinite(floors[i]) || arm <= 0) continue;
         double rise = floors[i] - level.at(treads[i]).yCoord;
         pitch = Math.max(pitch, (float)Math.toDegrees(Math.atan2(rise, arm)));
         supported = true;
      }
      return MathHelper.clamp_float(supported ? pitch : previous, -MAX_PITCH, MAX_PITCH);
   }

   private static boolean hasReachableTread(Pose pose, Vec3[] treads, double[] floors) {
      for(int i = 0; i < treads.length; ++i) {
         if(Double.isFinite(floors[i]) && Math.abs(pose.at(treads[i]).yCoord - floors[i]) <= WHEEL_REACH) return true;
      }
      return false;
   }

   private boolean clearTravel(Pose from, Pose to, MCH_EntityTank tractor, MCH_EntityTank cargo, MCH_SeatRackInfo slot) {
      if(clearTravelSegment(from, to, tractor, cargo, slot)) return true;
      // At a ledge the frame may need to pivot around the fixed pin before it advances.
      float raisedPitch = Math.max(from.pitch, to.pitch);
      Pose raisedStart = atPin(from.at(definition().hitch), from.yaw, raisedPitch, to.roll);
      Pose raisedEnd = atPin(to.at(definition().hitch), to.yaw, raisedPitch, to.roll);
      return clearBodies(raisedStart, tractor, cargo, slot) && clearBodies(raisedEnd, tractor, cargo, slot)
            && clearTravelSegment(from, raisedStart, tractor, cargo, slot)
            && clearTravelSegment(raisedStart, raisedEnd, tractor, cargo, slot)
            && clearTravelSegment(raisedEnd, to, tractor, cargo, slot);
   }

   private boolean clearTravelSegment(Pose from, Pose to, MCH_EntityTank tractor, MCH_EntityTank cargo, MCH_SeatRackInfo slot) {
      Vec3 localPin = definition().hitch;
      Vec3 start = from.at(localPin), end = to.at(localPin);
      double dx = end.xCoord - start.xCoord, dy = end.yCoord - start.yCoord, dz = end.zCoord - start.zCoord;
      float yaw = MathHelper.wrapAngleTo180_float(to.yaw - from.yaw);
      float pitch = to.pitch - from.pitch, roll = to.roll - from.roll;
      double span = localPin.zCoord - definition().axleZ + 4.0D;
      double travel = start.distanceTo(end) + span * Math.toRadians(Math.abs(yaw) + Math.abs(pitch) + Math.abs(roll));
      int steps = (int)Math.ceil(travel / 0.3D);
      for(int i = 1; i < steps; ++i) {
         float t = (float)i / steps;
         Pose sample = atPin(start.addVector(dx * t, dy * t, dz * t),
               from.yaw + yaw * t, from.pitch + pitch * t, from.roll + roll * t);
         // Treads may climb the edge of a ledge while the pin is moving. Sweep the
         // rigid frame and cargo here, and check tire clearance at the accepted pose.
         if(!clearBodies(sample, tractor, cargo, slot)) return false;
      }
      return true;
   }

   private boolean clearCombination(Pose pose, MCH_EntityTank tractor, MCH_EntityTank cargo, MCH_SeatRackInfo slot) {
      double radius = definition().wheelRadius;
      for(Object entry : vehicle.getTankInfo().wheels) {
         Vec3 wheel = ((MCH_BaseVehicleInfo.Wheel)entry).pos;
         for(int side = -1; side <= 1; side += 2) {
            Vec3 tread = pose.at(Vec3.createVectorHelper(wheel.xCoord * side, wheel.yCoord, wheel.zCoord));
            AxisAlignedBB tire = column(tread.xCoord, tread.zCoord, tread.yCoord + radius * 0.30D,
                  tread.yCoord + radius * 1.75D, radius * 0.45D);
            if(!loaded(vehicle, tire) || !vehicle.worldObj.func_147461_a(tire).isEmpty()) return false;
         }
      }
      return clearBodies(pose, tractor, cargo, slot);
   }

   private boolean clearBodies(Pose pose, MCH_EntityTank tractor, MCH_EntityTank cargo, MCH_SeatRackInfo slot) {
      return clearAt(vehicle, pose, tractor, cargo)
            && (cargo == null || clearAt(cargo, cargoPose(cargo, pose.at(slot.pos), pose.yaw, pose.pitch, pose.roll, slot), vehicle, tractor));
   }

   private enum Clearance { CLEAR, OBSTRUCTED, UNLOADED }

   private static boolean clearAt(MCH_EntityTank entity, Pose pose, Entity first, Entity second) {
      return clearanceAt(entity, pose, first, second) == Clearance.CLEAR;
   }

   private static Clearance clearanceAt(MCH_EntityTank entity, Pose pose, Entity first, Entity second) {
      MCH_TankInfo info = entity.getTankInfo();
      boolean hasHullBoxes = false;
      for(Object value : info.extraBoundingBox) {
         MCH_BoundingBox box = (MCH_BoundingBox)value;
         if(box.boundingBoxType == EnumBoundingBoxType.TRACK) continue;
         hasHullBoxes = true;
         Clearance result = clearanceBox(entity, box.copy(), pose, first, second);
         if(result != Clearance.CLEAR) return result;
      }
      if(!hasHullBoxes) {
         MCH_BoundingBox body = new MCH_BoundingBox(0, entity.height * 0.5 - entity.yOffset, 0,
               entity.width, entity.height, 1.0F);
         return clearanceBox(entity, body, pose, first, second);
      }
      return Clearance.CLEAR;
   }

   private static Clearance clearanceBox(MCH_EntityTank entity, MCH_BoundingBox box, Pose pose, Entity first, Entity second) {
      box.updatePosition(pose.origin.xCoord, pose.origin.yCoord, pose.origin.zCoord, pose.yaw, pose.pitch, pose.roll);
      AxisAlignedBB region = box.boundingBox;
      if(!loaded(entity, region)) return Clearance.UNLOADED;
      for(Object hit : entity.worldObj.func_147461_a(region)) {
         if(box.intersectsWith((AxisAlignedBB)hit)) return Clearance.OBSTRUCTED;
      }
      for(Object hit : entity.worldObj.getEntitiesWithinAABBExcludingEntity(entity, region.expand(8, 1, 8))) {
         Entity obstacle = (Entity)hit;
         if(obstacle.isDead || belongsTo(obstacle, first) || belongsTo(obstacle, second)) continue;
         if(obstacle instanceof MCH_EntityBaseVehicle) {
            MCH_EntityBaseVehicle other = (MCH_EntityBaseVehicle)obstacle;
            MCH_BoundingBox primary = other.getPrimaryBoundingBox();
            if(primary == null ? box.intersectsWith(obstacle.boundingBox) : box.intersectsOrientedBox(primary)) return Clearance.OBSTRUCTED;
            for(MCH_BoundingBox component : other.getCalculatedExtraBoundingBoxes()) {
               if(box.intersectsOrientedBox(component)) return Clearance.OBSTRUCTED;
            }
         } else if(obstacle instanceof EntityLivingBase && box.intersectsWith(obstacle.boundingBox)) {
            return Clearance.OBSTRUCTED;
         }
      }
      return Clearance.CLEAR;
   }

   private static boolean belongsTo(Entity obstacle, Entity vehicle) {
      if(vehicle == null) return false;
      return obstacle == vehicle || obstacle.ridingEntity == vehicle
            || obstacle.ridingEntity instanceof MCH_EntitySeat && ((MCH_EntitySeat)obstacle.ridingEntity).getParent() == vehicle;
   }

   private static boolean loaded(Entity entity, AxisAlignedBB box) {
      return entity.worldObj.checkChunksExist(MathHelper.floor_double(box.minX), MathHelper.floor_double(box.minY),
            MathHelper.floor_double(box.minZ), MathHelper.floor_double(box.maxX),
            MathHelper.floor_double(box.maxY), MathHelper.floor_double(box.maxZ));
   }

   private static AxisAlignedBB column(double x, double z, double bottom, double top, double halfWidth) {
      return AxisAlignedBB.getBoundingBox(x - halfWidth, bottom, z - halfWidth, x + halfWidth, top, z + halfWidth);
   }

   @SuppressWarnings("unchecked")
   private static double surface(Entity entity, double x, double y, double z, double below, double above,
         double halfWidth, double headroom) {
      AxisAlignedBB scan = column(x, z, y - below - CLEARANCE, y + above + headroom, halfWidth);
      if(!loaded(entity, scan)) return Double.NaN;
      return MCH_CarTerrainPitch.highestSurface(entity.worldObj.func_147461_a(scan), scan,
            y + (above - below) * 0.5D, (above + below) * 0.5D, headroom);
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
      vehicle.worldObj.updateEntityWithOptionalForce(cargo, false);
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
      if(!isTrailer() || player.getHeldItem() != null || vehicle.isTrailerCargo()) return false;
      if(vehicle.worldObj.isRemote) return true;
      MCH_SemiTrailer tractor = linked();
      String problem = useProblem(player);
      if(problem != null) {
         say(player, "The trailer " + problem + ".");
         return true;
      }
      if(hitchId != null && tractor == null) {
         say(player, "Wait for the coupled tractor to load.");
         return true;
      }
      if(tractor != null && (problem = tractor.useProblem(player)) != null) {
         say(player, "The tractor " + problem + ".");
         return true;
      }
      if(!(vehicle.getSeatInfo(1) instanceof MCH_SeatRackInfo)) {
         say(player, "The trailer has no configured cargo rack.");
         return true;
      }
      MCH_SeatRackInfo slot = (MCH_SeatRackInfo)vehicle.getSeatInfo(1);
      boolean front = definition().loadsFromFront(slot);
      if(front && isCoupled()) {
         say(player, "Uncouple the front-loading lowboy to handle cargo.");
         return true;
      }
      MCH_EntityTank cargo = mountedCargo();
      if(player.isSneaking()) {
         if(cargo == null) {
            cargoId = null;
            cargoReference = null;
            vehicle.setTrailerParts(isCoupled(), true);
         } else {
            problem = accessProblem(cargo, player);
            if(problem != null) say(player, cargo.getTankInfo().displayName + " " + problem + ".");
            else unload(player, cargo, slot);
         }
         return true;
      }

      MCH_EntitySeat seat = rack();
      if(seat == null || seat.isDead) {
         say(player, "Wait for the trailer's cargo rack to load.");
         return true;
      }
      if(seat.riddenByEntity != null || cargoWaiting()) {
         say(player, seat.riddenByEntity != null ? "The cargo rack is occupied. Sneak-right-click to unload."
               : "The cargo rack is waiting for its saved vehicle.");
         return true;
      }
      Vec3 entry = vehicle.getTransformedPosition(slot.getGroundEntryPos());
      double range = slot.range;
      AxisAlignedBB search = column(entry.xCoord, entry.zCoord, entry.yCoord - 3.0D, entry.yCoord + 3.0D, range + 1.0D);
      Vec3 deck = vehicle.getTransformedPosition(slot.pos);
      Vec3 forward = MCH_Lib.RotVec3(0, 0, front ? 1 : -1, -vehicle.getRotYaw(), 0, 0);
      MCH_EntityTank nearest = null;
      double best = Double.POSITIVE_INFINITY;
      double closestRejected = Double.POSITIVE_INFINITY;
      String rejection = null;
      for(Object match : vehicle.worldObj.getEntitiesWithinAABBExcludingEntity(vehicle, search)) {
         if(!(match instanceof MCH_EntityTank)) continue;
         MCH_EntityTank candidate = (MCH_EntityTank)match;
         if(candidate == peer || candidate.getTankInfo() == null || candidate.isDead) continue;
         AxisAlignedBB bounds = cargoBounds(candidate);
         Vec3 center = candidate.getTransformedPosition(centerX(bounds), bounds.minY, centerZ(bounds));
         double dx = center.xCoord - entry.xCoord, dz = center.zCoord - entry.zCoord;
         double distance = dx * dx + dz * dz;
         if(distance > range * range || distance >= best
               || (center.xCoord - deck.xCoord) * forward.xCoord + (center.zCoord - deck.zCoord) * forward.zCoord
                     < definition().loadLength * 0.5D) continue;
         problem = Math.abs(center.yCoord - entry.yCoord) > 2.5D ? "is too far above or below the ramp"
               : cargoProblem(candidate, bounds, player, slot, deck);
         if(problem == null) {
            nearest = candidate;
            best = distance;
         } else if(distance < closestRejected) {
            closestRejected = distance;
            rejection = candidate.getTankInfo().displayName + " " + problem + ".";
         }
      }
      if(nearest == null) {
         vehicle.setTrailerParts(isCoupled(), true);
         say(player, rejection != null ? rejection : "No cargo in range. Park and dismount near the " + (front ? "front" : "rear") + " loading ramp.");
      } else {
         secure(nearest, seat);
         vehicle.setTrailerParts(isCoupled(), false);
         say(player, "Vehicle secured to the trailer.");
      }
      return true;
   }

   private static String accessProblem(MCH_EntityTank cargo, EntityPlayer player) {
      if(cargo.isVehicleAccessLocked()) return "is locked";
      if(!cargo.checkTeam(player)) return "belongs to another team";
      return null;
   }

   private String cargoProblem(MCH_EntityTank cargo, AxisAlignedBB size, EntityPlayer player, MCH_SeatRackInfo slot, Vec3 deck) {
      MCH_TankInfo info = cargo.getTankInfo();
      if(cargo.isDestroyed()) return "is destroyed";
      String access = accessProblem(cargo, player);
      if(access != null) return access;
      if(!MCH_TechTierManager.isUnlocked(info, player, vehicle.worldObj)) return "is tech-tier locked";
      if(cargo.ridingEntity != null || cargo.isTrailerCargo()) return "is already mounted or secured";
      if(cargo.getSemiTrailer() != null) return "is a tractor or trailer";
      if(hasChain(cargo)) return "has a tow chain attached";
      if(cargo.getControlOperator() != null || cargo.riddenByEntity != null) return "is occupied";
      for(MCH_EntitySeat seat : cargo.getSeats()) {
         if(seat != null && seat.riddenByEntity != null) return "has an occupied passenger seat or rack";
      }
      if(!isParked(cargo)) return "is still moving";
      Definition d = definition();
      if(d.loadClass.equals("civilian") && !"C".equalsIgnoreCase(info.category)
            || d.loadClass.equals("tank") && info.weightType != 2) return "is outside this trailer's cargo class";
      double capacity = vehicle.getTankInfo().maximumExternalPayloadCapacity;
      if(info.weight > capacity) return String.format(Locale.ROOT, "weighs %.0f lb (limit %.0f lb)", info.weight, capacity);
      String limit = dimensionProblem("wide", size.maxX - size.minX, d.loadWidth);
      if(limit == null) limit = dimensionProblem("long", size.maxZ - size.minZ, d.loadLength);
      if(limit == null) limit = dimensionProblem("tall", size.maxY - size.minY, d.loadHeight);
      if(limit != null) return limit;
      Pose load = cargoPose(cargo, deck, vehicle.getRotYaw(), vehicle.getRotPitch(), vehicle.getRotRoll(), slot);
      Clearance clearance = clearanceAt(cargo, load, vehicle, peer);
      if(clearance == Clearance.UNLOADED) return "would extend into an unloaded chunk";
      return clearance == Clearance.OBSTRUCTED ? "would hit an obstruction on the deck" : null;
   }

   private static String dimensionProblem(String dimension, double actual, double limit) {
      return actual > limit + 1.0E-5D
            ? String.format(Locale.ROOT, "is %.3f blocks %s (limit %.3f)", actual, dimension, limit) : null;
   }

   private static Pose cargoPose(MCH_EntityTank cargo, Vec3 deck, float yaw, float pitch, float roll, MCH_SeatRackInfo slot) {
      if(slot.fixYaw != 0 || slot.fixPitch != 0) {
         // Compose the rack's fixed rotation in the deck frame before extracting vehicle angles.
         Vec3 forward = MCH_Lib.RotVec3(MCH_Lib.RotVec3(0, 0, 1, -slot.fixYaw, -slot.fixPitch), -yaw, -pitch, -roll);
         Vec3 right = MCH_Lib.RotVec3(MCH_Lib.RotVec3(1, 0, 0, -slot.fixYaw, -slot.fixPitch), -yaw, -pitch, -roll);
         Vec3 up = MCH_Lib.RotVec3(MCH_Lib.RotVec3(0, 1, 0, -slot.fixYaw, -slot.fixPitch), -yaw, -pitch, -roll);
         yaw = (float)Math.toDegrees(Math.atan2(-forward.xCoord, forward.zCoord));
         pitch = (float)Math.toDegrees(Math.atan2(-forward.yCoord, Math.hypot(forward.xCoord, forward.zCoord)));
         roll = (float)Math.toDegrees(Math.atan2(right.yCoord, up.yCoord));
      }
      return centeredCargo(cargoBounds(cargo), deck, yaw, pitch, roll);
   }

   public static void positionCargo(MCH_EntityTank cargo, MCH_EntityBaseVehicle trailer, MCH_SeatRackInfo slot, Vec3 deckCenter) {
      if(cargo.getTankInfo() == null) return;
      Pose load = cargoPose(cargo, deckCenter, trailer.getRotYaw(), trailer.getRotPitch(), trailer.getRotRoll(), slot);
      cargo.setTrailerCargoPose(load.origin, load.yaw, load.pitch, load.roll);
   }

   private static Pose centeredCargo(AxisAlignedBB bounds, Vec3 center, float yaw, float pitch, float roll) {
      Vec3 offset = MCH_Lib.RotVec3(-centerX(bounds), -bounds.minY, -centerZ(bounds), -yaw, -pitch, -roll);
      return new Pose(center.addVector(offset.xCoord, offset.yCoord, offset.zCoord), yaw, pitch, roll);
   }

   private static double centerX(AxisAlignedBB bounds) {
      return (bounds.minX + bounds.maxX) * 0.5D;
   }

   private static double centerZ(AxisAlignedBB bounds) {
      return (bounds.minZ + bounds.maxZ) * 0.5D;
   }

   private static AxisAlignedBB cargoBounds(MCH_EntityTank cargo) {
      MCH_TankInfo info = cargo.getTankInfo();
      double left = Double.POSITIVE_INFINITY, right = Double.NEGATIVE_INFINITY;
      double front = Double.NEGATIVE_INFINITY, back = Double.POSITIVE_INFINITY;
      double ground = Double.POSITIVE_INFINITY;
      double top = Double.NEGATIVE_INFINITY;
      double bottom = Double.POSITIVE_INFINITY;
      for(Object value : info.extraBoundingBox) {
         MCH_BoundingBox box = (MCH_BoundingBox)value;
         if(box.boundingBoxType == EnumBoundingBoxType.TRACK) continue;
         left = Math.min(left, box.offsetX - box.width * 0.5);
         right = Math.max(right, box.offsetX + box.width * 0.5);
         front = Math.max(front, box.offsetZ + box.depth * 0.5);
         back = Math.min(back, box.offsetZ - box.depth * 0.5);
         top = Math.max(top, box.offsetY + box.height * 0.5);
         bottom = Math.min(bottom, box.offsetY - box.height * 0.5);
      }
      if(left == Double.POSITIVE_INFINITY) {
         front = right = cargo.width * 0.5D;
         back = left = -right;
         top = cargo.height - cargo.yOffset;
      }
      // Crawler shoes can overhang the deck. Use the supported wheel span and the
      // configured track path, whose lateral render placement comes from the model.
      for(Object value : info.wheels) {
         Vec3 wheel = ((MCH_BaseVehicleInfo.Wheel)value).pos;
         double width = Math.abs(wheel.xCoord) + info.suspensionTireWidth * 0.5D;
         left = Math.min(left, -width);
         right = Math.max(right, width);
         front = Math.max(front, wheel.zCoord + info.suspensionTireRadius);
         back = Math.min(back, wheel.zCoord - info.suspensionTireRadius);
         ground = Math.min(ground, wheel.yCoord);
      }
      for(Object value : info.partCrawlerTrack) {
         MCH_BaseVehicleInfo.CrawlerTrack track = (MCH_BaseVehicleInfo.CrawlerTrack)value;
         if(track == null) continue;
         for(int i = 0; i < track.cx.length; ++i) {
            ground = Math.min(ground, track.cx[i]);
            top = Math.max(top, track.cx[i]);
            front = Math.max(front, track.cy[i]);
            back = Math.min(back, track.cy[i]);
         }
      }
      if(!Double.isFinite(ground) || ground >= 0) ground = -cargo.yOffset;
      return AxisAlignedBB.getBoundingBox(left, Math.min(ground, bottom), back, right, top, front);
   }

   private void unload(EntityPlayer player, MCH_EntityTank cargo, MCH_SeatRackInfo slot) {
      Vec3 entry = vehicle.getTransformedPosition(slot.getGroundEntryPos());
      float yaw = vehicle.getRotYaw() + slot.fixYaw;
      Pose exit = findUnloadPose(cargo, entry, yaw, definition().loadsFromFront(slot), slot.range);
      if(exit == null) {
         say(player, "No clear, supported unloading spot near the ramp. Clear obstacles or move to firmer ground.");
         return;
      }
      rack().finishDismount(cargo);
      cargo.mountEntity(null);
      cargo.endTrailerCargo();
      cargo.setRotRoll(0);
      cargo.setPositionAndRotation(exit.origin.xCoord, exit.origin.yCoord, exit.origin.zCoord, yaw, 0);
      cargo.setVelocity(0, 0, 0);
      cargo.worldObj.updateEntityWithOptionalForce(cargo, false);
      cargoId = null;
      cargoReference = null;
      vehicle.setTrailerParts(isCoupled(), true);
      say(player, "Vehicle unloaded.");
   }

   private Pose findUnloadPose(MCH_EntityTank cargo, Vec3 entry, float yaw, boolean front, double range) {
      AxisAlignedBB bounds = cargoBounds(cargo);
      float trailerYaw = vehicle.getRotYaw();
      int search = Math.min(4, (int)Math.floor(range));
      for(int distance = 0; distance <= search; ++distance) {
         for(int forward = 0; forward <= distance; ++forward) {
            int lateral = distance - forward;
            for(int side = -lateral; side <= lateral; side += Math.max(1, 2 * lateral)) {
               Vec3 shift = MCH_Lib.RotVec3(side, 0, front ? forward : -forward, -trailerYaw, 0, 0);
               Vec3 center = entry.addVector(shift.xCoord, 0, shift.zCoord);
               double floor = unloadSurface(cargo, bounds, center, yaw);
               if(!Double.isFinite(floor)) continue;
               double lift = Math.max(0, cargo.yOffset + bounds.minY);
               Pose exit = centeredCargo(bounds, Vec3.createVectorHelper(center.xCoord, floor + lift + CLEARANCE, center.zCoord), yaw, 0, 0);
               if(clearAt(cargo, exit, null, null)) return exit;
            }
         }
      }
      return null;
   }

   private static double unloadSurface(MCH_EntityTank cargo, AxisAlignedBB bounds, Vec3 center, float yaw) {
      double halfTrack = (bounds.maxX - bounds.minX) * 0.35D;
      double halfBase = (bounds.maxZ - bounds.minZ) * 0.32D;
      double highest = Double.NEGATIVE_INFINITY, lowest = Double.POSITIVE_INFINITY;
      int supported = 0;
      for(int x = -1; x <= 1; x += 2) {
         for(int z = -1; z <= 1; z += 2) {
            Vec3 shift = MCH_Lib.RotVec3(halfTrack * x, 0, halfBase * z, -yaw, 0, 0);
            double floor = surface(cargo, center.xCoord + shift.xCoord, center.yCoord, center.zCoord + shift.zCoord,
                  2.5D, 1.5D, 0.14D, 0.35D);
            if(!Double.isFinite(floor)) continue;
            highest = Math.max(highest, floor);
            lowest = Math.min(lowest, floor);
            ++supported;
         }
      }
      return supported >= 3 && highest - lowest <= WHEEL_REACH ? highest : Double.NaN;
   }
}
