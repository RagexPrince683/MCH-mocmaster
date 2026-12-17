package mcheli.compat;

import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_BoundingBox;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.aircraft.MCH_ItemBaseVehicle;
import mcheli.aircraft.MCH_SeatRackInfo;
import mcheli.aircraft.MCH_SeatInfo;
import mcheli.MCH_Lib;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import mcheli.tank.MCH_EntityTank;
import mcheli.tank.MCH_GroundSteering;
import mcheli.tank.MCH_TankInfo;
import mcheli.tank.MCH_TankInfoManager;
import mcheli.vehicle.MCH_EntityTurret;
import mcheli.vehicle.MCH_TurretInfoManager;
import mcheli.weapon.MCH_EntityBaseBullet;
import mcheli.weapon.MCH_SightTrace;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_AmmoSupply;
import mcheli.weapon.MCH_WeaponInfoManager;
import mcheli.weapon.MCH_WeaponSet;
import mcheli.weapon.MCH_WeaponBase;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

/** Server-thread integration points for ground vehicles and their native seats. */
public final class MCH_GroundVehicleApi {
   private static final String INDEPENDENT_RIDER = "MCHIndependentGroundRider";
   private static final String EXTERNAL_OPERATOR = "MCHExternalGroundOperator";
   private static final Map<MCH_BaseVehicleInfo, Stations> STATIONS = new WeakHashMap<>();
   private static final CopyOnWriteArrayList<Predicate<Entity>> OPERATOR_PRESENTATION = new CopyOnWriteArrayList<>();
   public static final int NO_AIM = Integer.MIN_VALUE;
   private static final CopyOnWriteArrayList<ToIntFunction<Entity>> AIM_READERS = new CopyOnWriteArrayList<>();
   private static final CopyOnWriteArrayList<ObjIntConsumer<Entity>> AIM_WRITERS = new CopyOnWriteArrayList<>();
   private static final CopyOnWriteArrayList<ToIntFunction<Entity>> AIM_ERRORS = new CopyOnWriteArrayList<>();
   private static final CopyOnWriteArrayList<Consumer<Entity>> CONTROLLERS = new CopyOnWriteArrayList<>();
   private static final CopyOnWriteArrayList<BiConsumer<Entity, Entity>> ATTACK_LISTENERS = new CopyOnWriteArrayList<>();
   private static final CopyOnWriteArrayList<BiPredicate<Entity, Entity>> INCIDENTAL_COLLISION = new CopyOnWriteArrayList<>();
   public static final DamageSource INCIDENTAL_GROUND_COLLISION = new DamageSource("mcheli.incidentalGroundCollision");

   private MCH_GroundVehicleApi() {}

   private static MCH_BaseVehicleInfo definition(String id) {
      MCH_BaseVehicleInfo info = MCH_TankInfoManager.get(id);
      if (info == null) info = MCH_TurretInfoManager.get(id);
      return usable(info) && info.getItem() instanceof MCH_ItemBaseVehicle ? info : null;
   }

   private static boolean usable(MCH_BaseVehicleInfo info) {
      return info != null && info.canRide && !info.isUAV && !info.isNewUAV && info.getNumSeat() > 0;
   }

   /** Returns the registered category, or an empty string for missing or excluded content. */
   public static String category(String id) {
      MCH_BaseVehicleInfo info = definition(id);
      return info == null ? "" : stations(info).category;
   }

   public static int crewCapability(String id) {
      return crewCapability(definition(id));
   }

   public static int crewCapability(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      return vehicle == null ? 0 : crewCapability(vehicle.getAcInfo());
   }

   private static int crewCapability(MCH_BaseVehicleInfo info) {
      if (info == null) return 0;
      Map<String, Double> mounts = new java.util.HashMap<>();
      for (Object entry : info.weaponSetList) {
         MCH_BaseVehicleInfo.WeaponSet set = (MCH_BaseVehicleInfo.WeaponSet)entry;
         MCH_WeaponInfo weapon = MCH_WeaponInfoManager.get(set.type);
         if (!combatWeapon(weapon)) continue;
         double impact = Math.max(0, weapon.power) + 18 * Math.max(0, weapon.explosion);
         double fireRate = 20.0 / Math.max(3, Math.abs(weapon.delay));
         double value = Math.sqrt(impact * (1 + Math.min(7, fireRate))) * 4 + Math.max(0, weapon.piercing) * 4;
         mounts.merge(weapon.group.isEmpty() ? set.type : weapon.group, value, Math::max);
      }
      double overall = 0, primary = 0;
      for (double value : mounts.values()) {
         primary = Math.max(primary, value);
         overall += value;
      }
      return (int)Math.min(5000, Math.round(info.maxHp * .24 + info.armorMinDamage * 2 + primary + (overall - primary) * .45));
   }

   /** The native reload materials for weapons carried by a registered ground vehicle. */
   public static ItemStack[] groundAmmunition(String id) {
      MCH_BaseVehicleInfo info = definition(id);
      if (info == null) return new ItemStack[0];
      List<ItemStack> supplies = new java.util.ArrayList<>();
      for (Object entry : info.weaponSetList) {
         MCH_WeaponInfo weapon = MCH_WeaponInfoManager.get(((MCH_BaseVehicleInfo.WeaponSet)entry).type);
         if (!combatWeapon(weapon)) continue;
         for (ItemStack required : MCH_AmmoSupply.getRequiredItems(weapon)) {
            int count = required.stackSize;
            for (ItemStack stocked : supplies) {
               if (MCH_AmmoSupply.matches(stocked, required)) count -= stocked.stackSize;
            }
            while (count > 0) {
               ItemStack stack = required.copy();
               stack.stackSize = Math.min(count, stack.getMaxStackSize());
               supplies.add(stack);
               count -= stack.stackSize;
            }
         }
      }
      return supplies.toArray(new ItemStack[supplies.size()]);
   }

   public static Item item(String id) {
      MCH_BaseVehicleInfo info = definition(id);
      return info == null ? null : info.getItem();
   }

   /** The supplied bounds enclose the site horizontally. The block at y is the parking surface. */
   public static Entity place(World world, String id, int x, int y, int z, float yaw, AxisAlignedBB site) {
      return place(world, id, x, y, z, yaw, site, null);
   }

   /** Places indirect-fire equipment in a reserved, level, open-air emplacement. */
   public static Entity placeIndirect(World world, String id, int x, int y, int z, float yaw, AxisAlignedBB site,
                                      java.util.function.Consumer<String> rejection) {
      return place(world, id, x, y, z, yaw, site, rejection);
   }

   private static Entity place(World world, String id, int x, int y, int z, float yaw, AxisAlignedBB site,
                               java.util.function.Consumer<String> rejection) {
      MCH_BaseVehicleInfo info = definition(id);
      if (world.isRemote || info == null) return rejectPlacement(rejection, "vehicle definition unavailable");
      if (rejection != null && (!"artillery".equals(stations(info).crew) || !MCH_GroundCrewWeapons.supportsIndirect(info))) {
         return rejectPlacement(rejection, "no compatible indirect weapon with an operating seat");
      }
      MCH_ItemBaseVehicle item = (MCH_ItemBaseVehicle)info.getItem();
      ItemStack stack = new ItemStack(item);
      MCH_EntityBaseVehicle vehicle = item.createAircraft(world, x + .5, y + 1, z + .5, stack);
      if (vehicle == null) return rejectPlacement(rejection, "native creation rejected");
      vehicle.initRotationYaw(yaw);
      vehicle.changeType(id);
      if (vehicle.isDead) return rejectPlacement(rejection, "native initialization rejected");
      vehicle.onAcInfoReloaded();
      AxisAlignedBB body = vehicle.boundingBox;
      AxisAlignedBB space = AxisAlignedBB.getBoundingBox(body.minX, body.minY, body.minZ, body.maxX, body.maxY, body.maxZ);
      for (Object entry : info.extraBoundingBox) {
         MCH_BoundingBox definition = (MCH_BoundingBox)entry;
         MCH_BoundingBox part = definition.copy();
         part.updatePosition(vehicle.posX, vehicle.posY, vehicle.posZ, yaw, 0, 0);
         space = space.func_111270_a(part.boundingBox);
      }
      for (int seat = 0; seat < info.getNumSeat(); seat++) {
         AxisAlignedBB occupant = riderSpace(vehicle, seat, vehicle.posX, vehicle.posY, vehicle.posZ, yaw, 0, true);
         if (occupant != null) space = space.func_111270_a(occupant);
      }
      if (space.minX < site.minX || space.minZ < site.minZ || space.maxX > site.maxX || space.maxZ > site.maxZ
            || space.maxY >= world.getActualHeight()) return rejectPlacement(rejection, "rotated footprint exceeds the bay");
      if (!world.checkChunksExist(MathHelper.floor_double(space.minX), y, MathHelper.floor_double(space.minZ),
            MathHelper.ceiling_double_int(space.maxX) - 1, y + 1, MathHelper.ceiling_double_int(space.maxZ) - 1)) {
         return rejectPlacement(rejection, "footprint chunks are unavailable");
      }
      for (int bx = MathHelper.floor_double(space.minX); bx < MathHelper.ceiling_double_int(space.maxX); bx++) {
         for (int bz = MathHelper.floor_double(space.minZ); bz < MathHelper.ceiling_double_int(space.maxZ); bz++) {
            if (!World.doesBlockHaveSolidTopSurface(world, bx, y, bz)
                  || hazardous(world.getBlock(bx, y, bz)) || hazardous(world.getBlock(bx, y + 1, bz))) {
               return rejectPlacement(rejection, "unsupported, uneven, or burning foundation");
            }
         }
      }
      space.minY = y + 1.0001;
      if (world.isAnyLiquid(space) || !world.checkNoEntityCollision(space)
            || !world.getCollidingBoundingBoxes(vehicle, space).isEmpty()) {
         return rejectPlacement(rejection, "occupied native footprint");
      }
      if (rejection != null) {
         // Check the reserved space above the mount and crew, including collidable transparent roofs.
         AxisAlignedBB overhead = AxisAlignedBB.getBoundingBox(site.minX, space.minY, site.minZ,
               site.maxX, world.getActualHeight(), site.maxZ);
         if (!world.checkChunksExist(MathHelper.floor_double(site.minX), y, MathHelper.floor_double(site.minZ),
               MathHelper.ceiling_double_int(site.maxX) - 1, y + 1, MathHelper.ceiling_double_int(site.maxZ) - 1)) {
            return rejectPlacement(rejection, "bay chunks are unavailable");
         }
         if (!world.getCollidingBoundingBoxes(vehicle, overhead).isEmpty()) return rejectPlacement(rejection, "bay is obstructed overhead");
      }
      vehicle.getAcDataFromItem(stack);
      stockGroundDeployment(vehicle);
      vehicle.markFreshlyPlaced();
      return world.spawnEntityInWorld(vehicle) ? vehicle : rejectPlacement(rejection, "native world spawn rejected");
   }

   private static Entity rejectPlacement(java.util.function.Consumer<String> report, String reason) {
      if (report != null) report.accept(reason);
      return null;
   }

   /** Gives a deployed ground vehicle its starting fuel and stocks empty native combat weapons. */
   public static void stockGroundDeployment(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null || vehicle.worldObj.isRemote) return;
      int fuel = vehicle.getMaxFuel() / 4;
      if (vehicle.getFuel() < fuel) vehicle.setFuel(fuel);
      for (int idIndex = 0; idIndex < vehicle.getWeaponNum(); idIndex++) {
         MCH_WeaponSet weapon = vehicle.getWeapon(idIndex);
         if (weapon != null && weapon.getFirstWeapon() != null && combatWeapon(weapon.getInfo())
               && weapon.getAmmoNum() <= 0 && weapon.getRestAllAmmoNum() <= 0) {
            weapon.supplyRestAllAmmo();
            weapon.reloadMag();
         }
      }
   }

   private static MCH_EntityBaseVehicle ground(Entity entity) {
      if (!(entity instanceof MCH_EntityTank) && !(entity instanceof MCH_EntityTurret)) return null;
      MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle)entity;
      return !vehicle.isDead && usable(vehicle.getAcInfo()) && !vehicle.isDestroyed() ? vehicle : null;
   }

   public static String crewType(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      return vehicle == null ? "" : stations(vehicle.getAcInfo()).crew;
   }

   /** Counts the driver and weapon stations from a registered definition before placement. */
   public static int stationCount(String id) {
      MCH_BaseVehicleInfo info = definition(id);
      return info == null ? 0 : stations(info).seats.length;
   }

   public static boolean isGroundVehicle(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      return vehicle != null && !stations(vehicle.getAcInfo()).category.isEmpty();
   }

   /** Returns native seat indices for available driver and weapon positions. */
   public static int[] vacantStations(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null) return new int[0];
      return Arrays.stream(stations(vehicle.getAcInfo()).seats).filter(seat -> vacant(vehicle, seat)).toArray();
   }

   public static int[] vacantPassengerSeats(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null) return new int[0];
      Stations stations = stations(vehicle.getAcInfo());
      if (!"apc".equals(stations.crew) && !"ifv".equals(stations.crew) && !"transport".equals(stations.crew)) return new int[0];
      return java.util.stream.IntStream.range(1, vehicle.getAcInfo().getNumSeat())
            .filter(seat -> passengerSeat(vehicle, seat) && vacant(vehicle, seat)).toArray();
   }

   private static boolean passengerSeat(MCH_EntityBaseVehicle vehicle, int seat) {
      return seat > 0 && seat < vehicle.getAcInfo().getNumSeat()
            && !(vehicle.getSeatInfo(seat) instanceof MCH_SeatRackInfo)
            && Arrays.binarySearch(stations(vehicle.getAcInfo()).seats, seat) < 0;
   }

   /** Use independent persistence when the rider saves its seat assignment in place of vanilla's Riding tag. */
   public static boolean mount(Entity entity, EntityLivingBase unit, int seat, boolean independentPersistence, boolean passenger) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null || unit.worldObj != vehicle.worldObj || vehicle.worldObj.isRemote || !unit.isEntityAlive()
            || unit.ridingEntity != null || (passenger ? !passengerSeat(vehicle, seat)
            : Arrays.binarySearch(stations(vehicle.getAcInfo()).seats, seat) < 0)
            || !vacant(vehicle, seat)) return false;
      unit.mountEntity(seat == 0 ? vehicle : vehicle.getSeat(seat - 1));
      if (vehicle.getEntityBySeatId(seat) != unit) return false;
      unit.getEntityData().setBoolean(INDEPENDENT_RIDER, independentPersistence);
      unit.getEntityData().setBoolean(EXTERNAL_OPERATOR, !passenger);
      return true;
   }

   public static boolean hasIndependentRider(Entity mount) {
      Entity rider = mount.riddenByEntity;
      return rider != null && rider.ridingEntity == mount && independentRider(rider);
   }

   public static boolean independentRider(Entity rider) {
      return rider != null && !(rider instanceof EntityPlayer) && rider.getEntityData().getBoolean(INDEPENDENT_RIDER);
   }

   public static void clearRiderPersistence(Entity rider) {
      rider.getEntityData().removeTag(INDEPENDENT_RIDER);
      rider.getEntityData().removeTag(EXTERNAL_OPERATOR);
   }

   /** Registers a client-side check backed by the caller's synchronized entity state. */
   public static void registerOperatorPresentation(Predicate<Entity> check) {
      OPERATOR_PRESENTATION.addIfAbsent(check);
   }

   /** Read/write the simulated aim through the operator's synchronized entity data. */
   public static void registerOperatorAim(ToIntFunction<Entity> reader, ObjIntConsumer<Entity> writer) {
      AIM_READERS.addIfAbsent(reader);
      AIM_WRITERS.addIfAbsent(writer);
   }

   /** Optional AI aim input, signed yaw and pitch in sixteenths of a degree. Zero uses native aim. */
   public static void registerOperatorAimError(ToIntFunction<Entity> reader) {
      AIM_ERRORS.addIfAbsent(reader);
   }

   /** Lets an external crew mod restrict nuclear weapons and opt its own operators into reserve replenishment. */
   public static void registerOperatorSupply(Predicate<Entity> blockNuclear, ToIntFunction<Entity> reserveDelay) {
      MCH_GroundCrewWeapons.registerSupply(blockNuclear, reserveDelay);
   }

   static int operatorAimError(Entity operator) {
      for (ToIntFunction<Entity> reader : AIM_ERRORS) {
         int error = reader.applyAsInt(operator);
         if (error != 0) return error;
      }
      return 0;
   }

   public static int operatorAim(Entity rider) {
      if (!externalOperator(rider)) return NO_AIM;
      for (ToIntFunction<Entity> reader : AIM_READERS) {
         int aim = reader.applyAsInt(rider);
         if (aim != NO_AIM) return aim;
      }
      return NO_AIM;
   }

   static void setOperatorAim(Entity rider, float yaw, float pitch) {
      int packed = Math.round(MathHelper.wrapAngleTo180_float(yaw) * 16) << 16
            | Math.round(MathHelper.wrapAngleTo180_float(pitch) * 16) & 65535;
      if (AIM_WRITERS.isEmpty()) {
         rider.rotationYaw = yaw;
         rider.rotationPitch = pitch;
      } else {
         for (ObjIntConsumer<Entity> writer : AIM_WRITERS) writer.accept(rider, packed);
      }
   }

   public static float groundTraverseSpeed(MCH_EntityBaseVehicle vehicle, MCH_WeaponSet set) {
      return MCH_GroundCrewWeapons.traverseSpeed(vehicle, set);
   }

   public static float aimYaw(int packed) { return (short)(packed >> 16) / 16F; }
   public static float aimPitch(int packed) { return (short)packed / 16F; }

   /** Runs the external crew decision before native vehicle control and weapon updates. */
   public static void registerCrewController(Consumer<Entity> controller) {
      CONTROLLERS.addIfAbsent(controller);
   }

   /** Notifies server-side crew controllers of a native attack against a ground vehicle. */
   public static void registerGroundAttackListener(BiConsumer<Entity, Entity> listener) {
      ATTACK_LISTENERS.addIfAbsent(listener);
   }

   /** This decision changes attribution for a physical impact. Damage and knockback still apply. */
   public static void registerIncidentalGroundCollision(BiPredicate<Entity, Entity> check) {
      INCIDENTAL_COLLISION.addIfAbsent(check);
   }

   public static boolean isIncidentalGroundCollision(Entity vehicle, Entity struck) {
      if (vehicle.worldObj.isRemote || !externalOperator(vehicle.riddenByEntity)) return false;
      for (BiPredicate<Entity, Entity> check : INCIDENTAL_COLLISION) {
         if (check.test(vehicle, struck)) return true;
      }
      return false;
   }

   public static void reportGroundAttack(MCH_EntityBaseVehicle vehicle, DamageSource damage) {
      if (ATTACK_LISTENERS.isEmpty() || vehicle.worldObj.isRemote || ground(vehicle) == null) return;
      Entity attacker = damage.getEntity();
      if (attacker instanceof MCH_EntityBaseBullet) attacker = ((MCH_EntityBaseBullet)attacker).shootingEntity;
      if (attacker instanceof MCH_EntityBaseVehicle) attacker = ((MCH_EntityBaseVehicle)attacker).getRiddenByEntity();
      if (attacker == null || attacker == vehicle || vehicle.isMountedEntity(attacker)) return;
      for (BiConsumer<Entity, Entity> listener : ATTACK_LISTENERS) listener.accept(vehicle, attacker);
   }

   public static float groundHealthFraction(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      return vehicle == null ? Float.NaN : (float)vehicle.getHP() / Math.max(1, vehicle.getMaxHP());
   }

   public static void updateCrewController(MCH_EntityBaseVehicle vehicle) {
      if (vehicle.worldObj.isRemote || CONTROLLERS.isEmpty() || ground(vehicle) == null) return;
      for (int seat = 0; seat < vehicle.getAcInfo().getNumSeat(); seat++) {
         Entity rider = vehicle.getEntityBySeatId(seat);
         if (externalOperator(rider) || independentRider(rider) && rider.isEntityAlive()
               && rider.ridingEntity != null && rider.ridingEntity.riddenByEntity == rider) {
            for (Consumer<Entity> controller : CONTROLLERS) controller.accept(vehicle);
            return;
         }
      }
   }

   public static boolean externalOperator(Entity rider) {
      if (!(rider instanceof EntityLivingBase) || rider instanceof EntityPlayer || !rider.isEntityAlive()
            || rider.ridingEntity == null || rider.ridingEntity.riddenByEntity != rider || vehicleOf(rider.ridingEntity) == null) return false;
      if (!rider.worldObj.isRemote) return rider.getEntityData().getBoolean(EXTERNAL_OPERATOR);
      for (Predicate<Entity> check : OPERATOR_PRESENTATION) if (check.test(rider)) return true;
      return false;
   }

   public static boolean isDestroyed(Entity entity) {
      return entity instanceof MCH_EntityBaseVehicle && ((MCH_EntityBaseVehicle)entity).isDestroyed();
   }

   public static Entity vehicleOf(Entity mount) {
      return mount instanceof MCH_EntitySeat ? ((MCH_EntitySeat)mount).getParent()
            : mount instanceof MCH_EntityTank || mount instanceof MCH_EntityTurret ? mount : null;
   }

   public static Entity[] occupants(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null) return new Entity[0];
      Entity[] occupants = new Entity[vehicle.getAcInfo().getNumSeat()];
      for (int seat = 0; seat < occupants.length; seat++) occupants[seat] = vehicle.getEntityBySeatId(seat);
      return occupants;
   }

   public static java.util.UUID owner(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      return vehicle == null ? null : vehicle.getVehicleOwnerUUID();
   }

   public static boolean setOwner(Entity entity, java.util.UUID owner) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null || vehicle.worldObj.isRemote) return false;
      vehicle.setVehicleOwnerUUID(owner);
      vehicle.setVehicleAccessLocked(false);
      return true;
   }

   public static String vehicleCategory(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      return vehicle == null ? "" : stations(vehicle.getAcInfo()).category;
   }

   static float groundArmorFactor(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null) return Float.NaN;
      MCH_BaseVehicleInfo info = vehicle.getAcInfo();
      Stations stations = stations(info);
      switch (stations.category) {
         case "armored_car": case "apc": case "ifv": case "light_tank":
         case "main_battle_tank": case "legacy_tank": case "tank_destroyer":
            return stations.hullDamageFactor;
         default:
            return info.armorMinDamage >= 12 || info.armorDamageFactor < .9F ? stations.hullDamageFactor : Float.NaN;
      }
   }

   public static String movementStatus(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (!(vehicle instanceof MCH_EntityTank) || !stations(vehicle.getAcInfo()).mobile) return "static";
      if (!externalOperator(vehicle.riddenByEntity)) return "no NPC driver";
      return ((MCH_EntityTank)vehicle).groundOperatorMovementStatus();
   }

   /** Uses native throttle, brake and steering controls for the assigned NPC in the driver's seat. */
   public static void drive(Entity entity, double x, double z) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (!(vehicle instanceof MCH_EntityTank) || !stations(vehicle.getAcInfo()).mobile || vehicle.worldObj.isRemote
            || !hasIndependentRider(vehicle)) return;
      MCH_EntityTank tank = (MCH_EntityTank)vehicle;
      steer(tank, x, z, tank.getDistanceSq(x, tank.posY, z) <= 16, false);
   }

   public static void steer(Entity entity, double x, double z, boolean stop, boolean reverse) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (!(vehicle instanceof MCH_EntityTank) || vehicle.worldObj.isRemote) return;
      MCH_EntityTank tank = (MCH_EntityTank)vehicle;
      if (!externalOperator(tank.riddenByEntity)) return;
      stop |= !"ready".equals(movementStatus(tank));
      double dx = x - tank.posX;
      double dz = z - tank.posZ;
      boolean moving = !stop && dx * dx + dz * dz > .04;
      boolean car = tank.hasCarDrivetrain();
      boolean rollingTurn = !tank.getTankInfo().canSteerFromRest();
      float error = MathHelper.wrapAngleTo180_float((float)Math.toDegrees(Math.atan2(-dx, dz)) - tank.getRotYaw());
      boolean back = moving && (car || tank.getAcInfo().enableBack) && (reverse || rollingTurn && Math.abs(error) > 120);
      // Follow the waypoint with the end of the chassis that is actually leading.
      if (back) error = MathHelper.wrapAngleTo180_float(error + 180);
      double yaw = Math.toRadians(tank.getRotYaw());
      double longitudinalSpeed = -Math.sin(yaw) * tank.motionX + Math.cos(yaw) * tank.motionZ;
      if (moving && (back ? longitudinalSpeed > .12 : longitudinalSpeed < -.12)) {
         tank.setGroundOperatorInput(false, false, false, false, true);
         return;
      }
      boolean forward = moving && !back && (Math.abs(error) < 38 || rollingTurn);
      boolean backwards = back && Math.abs(error) < 75;
      tank.setGroundOperatorInput(forward, backwards, moving && (back ? error > 5 : error < -5),
            moving && (back ? error < -5 : error > 5), !moving);
   }

   /** Rolling turn radius, steering from rest, reverse capability, and conservative route speed. */
   public static double[] groundMobility(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (!(vehicle instanceof MCH_EntityTank) || !stations(vehicle.getAcInfo()).mobile) return new double[0];
      MCH_EntityTank tank = (MCH_EntityTank)vehicle;
      MCH_TankInfo info = tank.getTankInfo();
      boolean car = tank.hasCarDrivetrain();
      double yawRate = Math.max(.1, .6 * info.mobilityYawOnGround);
      double radius = Math.max(2, Math.toDegrees(info.getSteeringType().differential() ? .22 : 1) / yawRate);
      if(info.getSteeringType() == MCH_GroundSteering.Type.ARTICULATED) {
         radius = Math.max(radius * .22, info.getArticulatedTurnRadius());
      }
      return new double[]{info.canRotOnGround ? radius : Double.POSITIVE_INFINITY, info.canSteerFromRest() ? 1 : 0,
            car || info.enableBack ? 1 : 0, Math.max(.10, Math.min(.42, info.speed * .76))};
   }

   public static MCH_GroundSteering.Type groundSteeringType(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      return vehicle instanceof MCH_EntityTank ? ((MCH_EntityTank)vehicle).getTankInfo().getSteeringType() : null;
   }

   public static boolean canNeutralSteer(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      return vehicle instanceof MCH_EntityTank && ((MCH_EntityTank)vehicle).getTankInfo().canNeutralSteer();
   }

   /** A rest turn on a skid or clutch-brake chassis advances about its inner track. */
   public static double groundPivotRadius(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (!(vehicle instanceof MCH_EntityTank)) return 0;
      MCH_TankInfo info = ((MCH_EntityTank)vehicle).getTankInfo();
      return info.canSteerFromRest() && info.getSteeringType().differential() && !info.canNeutralSteer()
            ? info.getSteeringGauge() * .5 : 0;
   }

   /** Applies one tick of deliberate driver input. Direction 0 turns in place, 2 brakes. */
   public static void driveGroundPose(Entity entity, float heading, int direction, double speed) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (!(vehicle instanceof MCH_EntityTank) || vehicle.worldObj.isRemote || !Float.isFinite(heading)) return;
      MCH_EntityTank tank = (MCH_EntityTank)vehicle;
      if (!externalOperator(tank.riddenByEntity)) return;
      if (direction == 2 || !"ready".equals(movementStatus(tank))) {
         tank.setGroundOperatorInput(false, false, false, false, true);
         return;
      }
      float error = MathHelper.wrapAngleTo180_float(heading - tank.getRotYaw());
      double yaw = Math.toRadians(tank.getRotYaw());
      double longitudinal = -Math.sin(yaw) * tank.motionX + Math.cos(yaw) * tank.motionZ;
      double actualSpeed = Math.hypot(tank.motionX, tank.motionZ);
      boolean back = direction == -1;
      if (direction != 0 && direction * longitudinal < -.04) {
         tank.setGroundOperatorInput(false, false, false, false, true);
         return;
      }
      boolean pivot = tank.getTankInfo().canSteerFromRest();
      if (direction == 0 && !pivot) {
         tank.setGroundOperatorInput(false, false, false, false, true);
         return;
      }
      if (direction == 0 || pivot && Math.abs(error) > 22) {
         if (actualSpeed > .045) {
            tank.setGroundOperatorInput(false, false, false, false, true);
            return;
         }
         tank.setGroundOperatorInput(false, false, error < -2, error > 2, false);
         return;
      }
      // A rolling reverse turn needs reverse input to preserve the native steering sign.
      boolean throttle = actualSpeed < speed || back && Math.abs(error) > 4;
      if (!tank.hasCarDrivetrain() && !back && !throttle) tank.setCurrentThrottle(0);
      boolean turnLeft = back ? error > 2 : error < -2;
      boolean turnRight = back ? error < -2 : error > 2;
      tank.setGroundOperatorInput(throttle && !back, throttle && back, turnLeft, turnRight, false);
   }

   public static double clearanceRadius(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null) return 1;
      Stations stations = stations(vehicle.getAcInfo());
      return Math.max(vehicle.width * .5, stations.clearance);
   }

   /** Conservative native service-brake acceleration in blocks per tick squared. */
   public static double groundServiceBrake(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      return vehicle instanceof MCH_EntityTank ? ((MCH_EntityTank)vehicle).getTankInfo().carServiceBrake : .025;
   }

   /** Current impact volumes, including articulated and mounted native hitboxes. */
   public static AxisAlignedBB[] groundImpactVolumes(Entity entity) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (!(vehicle instanceof MCH_EntityTank)) return new AxisAlignedBB[0];
      MCH_BoundingBox[] hitboxes = vehicle.getCalculatedExtraBoundingBoxes();
      AxisAlignedBB[] volumes = new AxisAlignedBB[hitboxes.length + 1];
      volumes[0] = vehicle.getBoundingBox().copy();
      for (int i = 0; i < hitboxes.length; i++) volumes[i + 1] = hitboxes[i].boundingBox.copy();
      return volumes;
   }

   /** Returns the supported elevation of a sampled ground pose in loaded chunks. */
   public static double sampleGround(Entity entity, double x, double baseline, double z, float yaw) {
      return sampleGround(entity, x, baseline, z, yaw, true);
   }

   /** Terrain can be cached for one search. Moving traffic is checked again by the driver. */
   public static double sampleGroundTerrain(Entity entity, double x, double baseline, double z, float yaw) {
      return sampleGround(entity, x, baseline, z, yaw, false);
   }

   private static double sampleGround(Entity entity, double x, double baseline, double z, float yaw, boolean traffic) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (!(vehicle instanceof MCH_EntityTank) || vehicle.worldObj.isRemote) return Double.NaN;
      World world = vehicle.worldObj;
      Stations profile = stations(vehicle.getAcInfo());
      double step = Math.max(.05, Math.min(3.0, vehicle.stepHeight));
      double drop = Math.max(1.25, step);
      double radius = clearanceRadius(vehicle) + 1.01;
      if (!world.checkChunksExist(MathHelper.floor_double(x - radius), 0, MathHelper.floor_double(z - radius),
            MathHelper.floor_double(x + radius), 0, MathHelper.floor_double(z + radius))) return Double.NaN;
      double floor = groundSurface(world, x, z, baseline + step, baseline - drop);
      if (!Double.isFinite(floor)) return Double.NaN;

      // Use the configured wheelbase (also present on tracked vehicles) to estimate the landing pose.
      double angle = Math.toRadians(yaw);
      double sin = Math.sin(angle), cos = Math.cos(angle);
      double front = axleFloor(world, x, z, floor, sin, cos, profile.frontAxle, profile.wheelHalfWidth, step, drop);
      double rear = axleFloor(world, x, z, floor, sin, cos, profile.rearAxle, profile.wheelHalfWidth, step, drop);
      if (!Double.isFinite(front) || !Double.isFinite(rear)) return Double.NaN;
      double grade = (front - rear) / (profile.frontAxle - profile.rearAxle);
      float pitch = (float)-Math.toDegrees(Math.atan(grade));
      if (Math.abs(pitch) > 38) return Double.NaN;

      double supportedCenter = rear - profile.rearAxle * grade;
      double bodyFloor = Math.max(floor, Math.min(floor + step, supportedCenter));
      double anchorY = bodyFloor + vehicle.posY - vehicle.boundingBox.minY;
      AxisAlignedBB body = vehicle.boundingBox.getOffsetBoundingBox(x - vehicle.posX, bodyFloor - vehicle.boundingBox.minY + .04,
            z - vehicle.posZ);
      AxisAlignedBB bounds = body.copy();
      for (MCH_BoundingBox hull : profile.routeBoxes) {
         hull.updatePosition(x, anchorY, z, yaw, pitch, 0);
         AxisAlignedBB part = hull.boundingBox;
         bounds.minX = Math.min(bounds.minX, part.minX);
         bounds.maxX = Math.max(bounds.maxX, part.maxX);
         bounds.minZ = Math.min(bounds.minZ, part.minZ);
         bounds.maxZ = Math.max(bounds.maxZ, part.maxZ);
         bounds.maxY = Math.max(bounds.maxY, part.maxY);
      }
      AxisAlignedBB[] riders = new AxisAlignedBB[vehicle.getAcInfo().getNumSeat()];
      for (int seat = 0; seat < riders.length; seat++) {
         AxisAlignedBB occupant = riderSpace(vehicle, seat, x, anchorY, z, yaw, pitch, false);
         if (occupant != null) {
            riders[seat] = occupant;
            bounds = bounds.func_111270_a(occupant);
         }
      }
      if (!world.checkChunksExist(MathHelper.floor_double(bounds.minX) - 1, 0, MathHelper.floor_double(bounds.minZ) - 1,
            MathHelper.floor_double(bounds.maxX) + 1, 0, MathHelper.floor_double(bounds.maxZ) + 1)) return Double.NaN;
      if (world.isAnyLiquid(bounds)) return Double.NaN;
      for (int bx = MathHelper.floor_double(bounds.minX); bx < MathHelper.ceiling_double_int(bounds.maxX); bx++) {
         for (int bz = MathHelper.floor_double(bounds.minZ); bz < MathHelper.ceiling_double_int(bounds.maxZ); bz++) {
            for (int by = MathHelper.floor_double(bodyFloor - .04); by <= MathHelper.floor_double(bodyFloor + step); by++) {
               if (hazardous(world.getBlock(bx, by, bz))) return Double.NaN;
            }
         }
      }
      // Request collision geometry once for the whole footprint instead of querying the world per hull hitbox.
      for (Object collision : world.func_147461_a(bounds)) {
         AxisAlignedBB obstacle = (AxisAlignedBB)collision;
         double along = (obstacle.minX + obstacle.maxX - 2 * x) * -.5 * sin
               + (obstacle.minZ + obstacle.maxZ - 2 * z) * .5 * cos;
         // At a voxel step the axle can be over the lower tread while the nose
         // already overlaps the upper tread. Compare that tread with the native
         // step allowance. A wall still has a collision shape above that limit.
         double groundLevel = Math.max(floor + step, bodyFloor + along * grade);
         for (AxisAlignedBB rider : riders) {
            if (rider != null && obstacle.intersectsWith(rider)) return Double.NaN;
         }
         if (obstacle.maxY <= groundLevel + .1 && (obstacle.minY <= floor + .08
               || World.doesBlockHaveSolidTopSurface(world, MathHelper.floor_double((obstacle.minX + obstacle.maxX) * .5),
                     MathHelper.floor_double(obstacle.minY - .01), MathHelper.floor_double((obstacle.minZ + obstacle.maxZ) * .5)))) continue;
         if (obstacle.intersectsWith(body)) return Double.NaN;
         for (MCH_BoundingBox hull : profile.routeBoxes) {
            if (hull.intersectsWith(obstacle)) return Double.NaN;
         }
      }
      if (traffic) for (Object nearby : world.getEntitiesWithinAABB(MCH_EntityBaseVehicle.class, bounds.expand(.2, .1, .2))) {
         MCH_EntityBaseVehicle other = (MCH_EntityBaseVehicle)nearby;
         if (other != vehicle && !other.isDead && other.boundingBox.intersectsWith(bounds)) return Double.NaN;
      }
      return floor;
   }

   private static boolean hazardous(Block block) {
      return block == Blocks.fire || block == Blocks.cactus || block.getMaterial() == Material.lava;
   }

   private static AxisAlignedBB riderSpace(MCH_EntityBaseVehicle vehicle, int seat, double x, double y, double z,
                                           float yaw, float pitch, boolean placement) {
      MCH_SeatInfo info = vehicle.getSeatInfo(seat);
      Entity rider = placement ? null : vehicle.getEntityBySeatId(seat);
      if (info == null || info instanceof MCH_SeatRackInfo || !placement && rider == null) return null;
      Vec3 local = info.pos;
      if (info.rotSeat && !placement) {
         Vec3 current = vehicle.getTransformedPosition(local.xCoord, local.yCoord, local.zCoord, 0, 0, 0, true);
         local = MCH_Lib.RotVec3(current, vehicle.getRotYaw(), vehicle.getRotPitch(), vehicle.getRotRoll());
      }
      Vec3 offset = MCH_Lib.RotVec3(local, -yaw, -pitch, 0);
      double width = rider == null ? .3 : Math.max(.25, rider.width * .5);
      double feet = y + offset.yCoord;
      double head = feet + (seat == 0 ? rider == null ? 1.8 : rider.height : 1.15);
      return AxisAlignedBB.getBoundingBox(x + offset.xCoord - width, feet, z + offset.zCoord - width,
            x + offset.xCoord + width, head, z + offset.zCoord + width);
   }

   private static double axleFloor(World world, double x, double z, double center, double sin, double cos,
                                  double axle, double width, double step, double drop) {
      x -= sin * axle;
      z += cos * axle;
      double margin = Math.max(.4, Math.abs(axle) * .5);
      double left = groundSurface(world, x + cos * width, z + sin * width, center + step + margin, center - drop - margin);
      double right = groundSurface(world, x - cos * width, z - sin * width, center + step + margin, center - drop - margin);
      if (!Double.isFinite(left)) return right;
      if (!Double.isFinite(right)) return left;
      return (left + right) * .5;
   }

   private static double groundSurface(World world, double x, double z, double top, double bottom) {
      int bx = MathHelper.floor_double(x), bz = MathHelper.floor_double(z);
      List<AxisAlignedBB> shapes = new java.util.ArrayList<>(4);
      AxisAlignedBB column = AxisAlignedBB.getBoundingBox(x - .001, bottom - 1, z - .001, x + .001, top + .001, z + .001);
      for (int y = Math.min(world.getActualHeight() - 1, MathHelper.floor_double(top)); y >= Math.max(0, MathHelper.floor_double(bottom) - 1); y--) {
         Block block = world.getBlock(bx, y, bz);
         if (hazardous(block)) return Double.NaN;
         if (!block.getMaterial().blocksMovement()) continue;
         block.addCollisionBoxesToList(world, bx, y, bz, column, shapes, null);
         double surface = Double.NEGATIVE_INFINITY;
         for (AxisAlignedBB shape : shapes) {
            if (shape.maxY <= top + .001 && shape.maxY >= bottom) surface = Math.max(surface, shape.maxY);
         }
         if (Double.isFinite(surface)) return surface;
         shapes.clear();
      }
      return Double.NaN;
   }

   /** Compatibility entry point for direct-fire operators. */
   public static boolean engage(Entity entity, EntityLivingBase rider, EntityLivingBase target) {
      return operate(entity, rider, target, MCH_GroundCrewWeapons.DIRECT).startsWith("fired ");
   }

   /** Checks occupied native stations and eligible weapon families before a crew commits to a contact. */
   public static boolean canEngage(Entity entity, Entity[] occupants, EntityLivingBase contact, int enabled) {
      return canEngage(entity, occupants, (Entity)contact, enabled);
   }

   public static boolean canEngage(Entity entity, Entity[] occupants, Entity target, int enabled) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      return vehicle != null && MCH_GroundCrewWeapons.canEngage(vehicle, occupants, target, enabled);
   }

   public static boolean stationCanEngage(Entity entity, EntityLivingBase rider, EntityLivingBase contact, int enabled) {
      return stationCanEngage(entity, rider, (Entity)contact, enabled);
   }

   public static boolean stationCanEngage(Entity entity, EntityLivingBase rider, Entity target, int enabled) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      return vehicle != null && externalOperator(rider) && MCH_GroundCrewWeapons.canEngage(vehicle, rider, target, enabled);
   }

   public static String stationRole(Entity entity, int seat) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null) return "unknown";
      Stations profile = stations(vehicle.getAcInfo());
      if (seat == 0 && profile.mobile) return "driver";
      if (passengerSeat(vehicle, seat)) return "passenger";
      for (int station : profile.seats) if (station == seat) return "gunner";
      return "crew";
   }

   public static String operate(Entity entity, EntityLivingBase rider, EntityLivingBase contact, int enabled) {
      return operate(entity, rider, (Entity)contact, enabled);
   }

   public static String operate(Entity entity, EntityLivingBase rider, Entity target, int enabled) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null || vehicle.worldObj.isRemote || !externalOperator(rider)) return "no NPC operator";
      return MCH_GroundCrewWeapons.operate(vehicle, rider, target, enabled);
   }

   /** Equipment and ammunition for the assigned NPC operators of an indirect-fire vehicle. */
   public static String[] describeIndirect(Entity entity, Entity[] crew) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      return vehicle == null || vehicle.worldObj.isRemote ? new String[0] : MCH_GroundCrewWeapons.describeIndirect(vehicle, crew);
   }

   /** Operates one native indirect-fire shot at a position, without designating an entity. */
   public static String operateIndirectAt(Entity entity, Entity[] crew, double x, double y, double z) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null || vehicle.worldObj.isRemote || !vehicle.isEntityAlive() || vehicle.isDestroyed()) {
         return "vehicle unavailable";
      }
      if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || y < 0 || y >= vehicle.worldObj.getActualHeight()
            || Math.abs(x) >= 30000000 || Math.abs(z) >= 30000000
            || !vehicle.worldObj.blockExists(MathHelper.floor_double(x), MathHelper.floor_double(y), MathHelper.floor_double(z))) {
         return "target unavailable";
      }
      return MCH_GroundCrewWeapons.operateIndirectAt(vehicle, crew, Vec3.createVectorHelper(x, y, z));
   }

   /** Runs the external crew's contact-area selection through the native indirect weapon stations. */
   public static String operateIndirectGroup(Entity entity, EntityLivingBase operator,
                                              java.util.function.BiFunction<Double, Double, Vec3> chooseImpact) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null || vehicle.worldObj.isRemote || !vehicle.isEntityAlive() || vehicle.isDestroyed()
            || !externalOperator(operator)) return "no NPC operator";
      return MCH_GroundCrewWeapons.operateIndirectGroup(vehicle, operator, chooseImpact);
   }

   public static void scan(Entity entity, EntityLivingBase rider) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle != null && !vehicle.worldObj.isRemote && externalOperator(rider)) MCH_GroundCrewWeapons.scan(vehicle, rider);
   }

   public static void trackGroundContact(Entity entity, EntityLivingBase rider, double x, double y, double z) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle != null && !vehicle.worldObj.isRemote && externalOperator(rider) && vehicle.isMountedEntity(rider)) {
         MCH_GroundCrewWeapons.track(vehicle, rider, Vec3.createVectorHelper(x, y, z));
      }
   }

   public static double awarenessRange(Entity entity, double limit) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null) return limit;
      double range = stations(vehicle.getAcInfo()).sensorRange;
      return Math.min(limit, range);
   }

   public static boolean recognize(Entity entity, EntityLivingBase contact) {
      return recognizeFromSeat(entity, null, contact);
   }

   public static boolean recognizeFromSeat(Entity entity, EntityLivingBase observer, EntityLivingBase contact) {
      return recognizeFromSeat(entity, observer, (Entity)contact);
   }

   public static boolean recognizeFromSeat(Entity entity, EntityLivingBase observer, Entity contact) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null || contact == null || contact.worldObj != vehicle.worldObj) return false;
      Entity target = combatTarget(contact);
      boolean mounted = observer != null && vehicle.isMountedEntity(observer);
      Vec3 from = mounted ? MCH_SightTrace.sensor(observer) : MCH_GroundCrewWeapons.aimPoint(vehicle, .9);
      if (MCH_GroundCrewWeapons.recognizeProfile(vehicle, from, target)) return true;
      if (!mounted) return false;
      int weaponId = vehicle.getCurrentWeaponID(observer);
      MCH_WeaponSet set = vehicle.getWeapon(weaponId);
      MCH_WeaponBase weapon = set == null ? null : set.getCurrentWeapon();
      if (weapon == null) return false;
      Vec3 muzzle = weapon.getShotPos(vehicle).addVector(vehicle.posX, vehicle.posY, vehicle.posZ);
      return from.squareDistanceTo(muzzle) > .5 && MCH_GroundCrewWeapons.recognizeProfile(vehicle, muzzle, target);
   }

   public static Entity combatTarget(EntityLivingBase contact) {
      return combatTarget((Entity)contact);
   }

   public static Entity combatTarget(Entity contact) {
      if (contact == null || contact instanceof MCH_EntityBaseVehicle) return contact;
      if (contact instanceof MCH_EntitySeat) return ((MCH_EntitySeat)contact).getParent();
      MCH_EntityBaseVehicle vehicle = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(contact);
      return vehicle != null && vehicle.isMountedEntity(contact) ? vehicle : contact;
   }

   public static boolean liveCombatVehicle(Entity target) {
      return target instanceof MCH_EntityBaseVehicle && target.isEntityAlive()
            && ((MCH_EntityBaseVehicle)target).getAcInfo() != null && !((MCH_EntityBaseVehicle)target).isDestroyed();
   }

   /** The pilot represents the hull, with an occupied combat station as the fallback. */
   public static Entity combatRider(Entity target) {
      if (!liveCombatVehicle(target)) return null;
      MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle)target;
      Entity pilot = vehicle.getRiddenByEntity();
      if (pilot instanceof EntityLivingBase && pilot.isEntityAlive()) return pilot;
      for (int seat : stations(vehicle.getAcInfo()).seats) {
         Entity rider = vehicle.getEntityBySeatId(seat);
         if (rider instanceof EntityLivingBase && rider.isEntityAlive()) return rider;
      }
      return null;
   }

   private static boolean vacant(MCH_EntityBaseVehicle vehicle, int seat) {
      Entity mount = seat == 0 ? vehicle : vehicle.getSeat(seat - 1);
      return mount != null && !mount.isDead && mount.riddenByEntity == null;
   }

   private static synchronized Stations stations(MCH_BaseVehicleInfo info) {
      return STATIONS.computeIfAbsent(info, MCH_GroundVehicleApi::discover);
   }

   private static Stations discover(MCH_BaseVehicleInfo info) {
      BitSet seats = new BitSet();
      for (Object entry : info.weaponSetList) {
         MCH_BaseVehicleInfo.WeaponSet set = (MCH_BaseVehicleInfo.WeaponSet)entry;
         MCH_WeaponInfo stats = MCH_WeaponInfoManager.get(set.type);
         if (!combatWeapon(stats)) continue;
         for (Object position : set.weapons) {
            MCH_BaseVehicleInfo.Weapon weapon = (MCH_BaseVehicleInfo.Weapon)position;
            if (weapon.seatID >= 0 && weapon.seatID < info.getNumSeat()
                  && !(info.seatList.get(weapon.seatID) instanceof MCH_SeatRackInfo)) {
               seats.set(weapon.seatID);
            }
         }
      }
      boolean mobile = !(info instanceof mcheli.vehicle.MCH_TurretInfo) && info.canMoveOnGround && info.speed > .05F;
      List<String> tags = Arrays.asList(info.category.toUpperCase(Locale.ROOT).split("[/\\.]+"));
      String category = classify(tags, mobile, !seats.isEmpty());
      String crew = crew(category);
      if (crew.isEmpty()) return new Stations(info, category, crew, mobile, new int[0]);
      if (mobile) seats.set(0);
      return new Stations(info, category, seats.isEmpty() ? "" : crew, mobile, seats.stream().toArray());
   }

   private static boolean combatWeapon(MCH_WeaponInfo stats) {
      return stats != null && !"dummy".equalsIgnoreCase(stats.type) && (stats.power > 0 || stats.explosion > 0);
   }

   private static String classify(List<String> tags, boolean mobile, boolean armed) {
      if (has(tags, "ADMIN", "EQ", "UGV", "NG", "GMLS", "SVTT", "TT", "TL", "ASM", "UCAVL", "NRG", "TBM", "TEL")) return "";
      if (has(tags, "C")) return "civilian";
      if (has(tags, "TD", "LTD", "ATD", "WTD")) return "tank_destroyer";
      if (has(tags, "AA", "AAG", "AAMG", "AAAC", "SAM", "SPAAG", "MSAM", "ASAM", "SPAA", "SPAAWS", "SPAAMS", "CIWS")) return "anti_air";
      if (has(tags, "M", "IM", "H", "HTA", "MLRS", "SPMRL", "MRL", "SPH", "SPG", "SPA", "SPM", "HTRACMLRS", "MCV")) {
         return mobile ? "self_propelled_artillery" : "static_artillery";
      }
      if (!mobile) return armed ? "emplacement" : "";
      if (has(tags, "IFV", "RIFV", "AIFV", "ARIFV")) return "ifv";
      if (has(tags, "APC", "AAPC", "HAPC", "ICV", "ACAV")) return "apc";
      if (has(tags, "GUT", "HUT", "HTT")) return "truck";
      if (has(tags, "IMV", "RCV", "AC", "CCV", "AASC")) return "armored_car";
      if (has(tags, "LT", "LCT", "ALT", "SPALT")) return "light_tank";
      if (has(tags, "MBT")) return "main_battle_tank";
      if (has(tags, "MED", "HT", "FT")) return "legacy_tank";
      if (has(tags, "TFV") || armed) return "technical";
      return has(tags, "LUV", "JTAC", "MEV") ? "military_transport" : "";
   }

   private static String crew(String category) {
      switch (category) {
         case "military_transport": case "truck": return "transport";
         case "technical": case "armored_car": return "light";
         case "light_tank": case "main_battle_tank": case "legacy_tank": case "tank_destroyer": return "tank";
         case "self_propelled_artillery": case "static_artillery": return "artillery";
         case "apc": case "ifv": case "emplacement": case "anti_air": return category;
         default: return "";
      }
   }

   private static boolean has(List<String> tags, String... options) {
      for (String option : options) if (tags.contains(option)) return true;
      return false;
   }

   private static final class Stations {
      final String category, crew;
      final boolean mobile;
      final int[] seats;
      final MCH_BoundingBox[] routeBoxes;
      final double clearance, sensorRange, frontAxle, rearAxle, wheelHalfWidth;
      final float hullDamageFactor;

      Stations(MCH_BaseVehicleInfo info, String category, String crew, boolean mobile, int[] seats) {
         this.category = category;
         this.crew = crew;
         this.mobile = mobile;
         this.seats = seats;
         double reach = 0;
         for (Object entry : info.weaponSetList) {
            MCH_BaseVehicleInfo.WeaponSet set = (MCH_BaseVehicleInfo.WeaponSet)entry;
            MCH_WeaponInfo stats = MCH_WeaponInfoManager.get(set.type);
            if (combatWeapon(stats)) reach = Math.max(reach, MCH_GroundCrewWeapons.range(stats));
         }
         // Unarmed transports still have observers. A mount's useful weapon range extends that envelope.
         this.sensorRange = Math.max(32, reach * 1.2);
         List<MCH_BoundingBox> body = new java.util.ArrayList<>();
         double radius = 0, front = .6, rear = -.6, halfWidth = .35;
         for (Object entry : info.wheels) {
            MCH_BaseVehicleInfo.Wheel wheel = (MCH_BaseVehicleInfo.Wheel)entry;
            front = Math.max(front, wheel.pos.zCoord);
            rear = Math.min(rear, wheel.pos.zCoord);
            halfWidth = Math.max(halfWidth, Math.abs(wheel.pos.xCoord));
         }
         this.frontAxle = front;
         this.rearAxle = rear;
         this.wheelHalfWidth = halfWidth;
         float[] hullFactors = new float[info.extraBoundingBox.size()];
         int hullCount = 0;
         for (Object entry : info.extraBoundingBox) {
            MCH_BoundingBox hull = (MCH_BoundingBox)entry;
            if (hull.boundingBoxType != mcheli.aircraft.EnumBoundingBoxType.DEFAULT) continue;
            hullFactors[hullCount++] = hull.damegeFactor;
            if (hull.height > .15 && hull.depth > .15 && hull.width > .15) body.add(hull.copy());
            radius = Math.max(radius, Math.hypot(Math.abs(hull.offsetX) + hull.width * .5,
                  Math.abs(hull.offsetZ) + hull.depth * .5));
         }
         this.routeBoxes = body.toArray(new MCH_BoundingBox[0]);
         this.clearance = Math.max(radius, Math.hypot(Math.max(front, -rear), halfWidth));
         float best = 1.0F;
         for (int i = 0; i < hullCount; i++) best = Math.max(best, hullFactors[i]);
         this.hullDamageFactor = best;
      }
   }
}
