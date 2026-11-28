package mcheli.compat;

import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_BoundingBox;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.aircraft.MCH_ItemBaseVehicle;
import mcheli.aircraft.MCH_SeatRackInfo;
import mcheli.tank.MCH_EntityTank;
import mcheli.tank.MCH_TankInfoManager;
import mcheli.vehicle.MCH_EntityTurret;
import mcheli.vehicle.MCH_TurretInfoManager;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponInfoManager;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponSet;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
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

/** Server-thread integration points for ground vehicles and their native seats. */
public final class MCH_GroundVehicleApi {
   private static final String INDEPENDENT_RIDER = "MCHIndependentGroundRider";
   private static final String EXTERNAL_OPERATOR = "MCHExternalGroundOperator";
   private static final Map<MCH_BaseVehicleInfo, Stations> STATIONS = new WeakHashMap<>();
   private static final List<Predicate<Entity>> OPERATOR_PRESENTATION = new CopyOnWriteArrayList<>();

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

   public static Item item(String id) {
      MCH_BaseVehicleInfo info = definition(id);
      return info == null ? null : info.getItem();
   }

   /** The supplied bounds enclose the site horizontally. The block at y is the parking surface. */
   public static Entity place(World world, String id, int x, int y, int z, float yaw, AxisAlignedBB site) {
      MCH_BaseVehicleInfo info = definition(id);
      if (world.isRemote || info == null) return null;
      MCH_ItemBaseVehicle item = (MCH_ItemBaseVehicle)info.getItem();
      ItemStack stack = new ItemStack(item);
      MCH_EntityBaseVehicle vehicle = item.createAircraft(world, x + .5, y + 1, z + .5, stack);
      if (vehicle == null) return null;
      vehicle.initRotationYaw(yaw);
      vehicle.changeType(id);
      if (vehicle.isDead) return null;
      vehicle.onAcInfoReloaded();
      AxisAlignedBB body = vehicle.boundingBox;
      AxisAlignedBB space = AxisAlignedBB.getBoundingBox(body.minX, body.minY, body.minZ, body.maxX, body.maxY, body.maxZ);
      for (Object entry : info.extraBoundingBox) {
         MCH_BoundingBox part = ((MCH_BoundingBox)entry).copy();
         part.updatePosition(vehicle.posX, vehicle.posY, vehicle.posZ, yaw, 0, 0);
         space = space.func_111270_a(part.boundingBox);
      }
      if (space.minX < site.minX || space.minZ < site.minZ || space.maxX > site.maxX || space.maxZ > site.maxZ
            || space.maxY >= world.getActualHeight()) return null;
      for (int bx = MathHelper.floor_double(space.minX); bx < MathHelper.ceiling_double_int(space.maxX); bx++) {
         for (int bz = MathHelper.floor_double(space.minZ); bz < MathHelper.ceiling_double_int(space.maxZ); bz++) {
            if (!World.doesBlockHaveSolidTopSurface(world, bx, y, bz)) return null;
         }
      }
      space.minY = y + 1.0001;
      if (world.isAnyLiquid(space) || !world.checkNoEntityCollision(space)
            || !world.getCollidingBoundingBoxes(vehicle, space).isEmpty()) return null;
      vehicle.getAcDataFromItem(stack);
      vehicle.setFuel(vehicle.getMaxFuel() / 4);
      for (Object entry : info.weaponSetList) {
         MCH_BaseVehicleInfo.WeaponSet set = (MCH_BaseVehicleInfo.WeaponSet)entry;
         MCH_WeaponSet weapon = vehicle.getWeaponByName(set.type);
         if (weapon != null && combatWeapon(weapon.getInfo())) {
            weapon.supplyRestAllAmmo();
            weapon.reloadMag();
         }
      }
      vehicle.markFreshlyPlaced();
      return world.spawnEntityInWorld(vehicle) ? vehicle : null;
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
      OPERATOR_PRESENTATION.add(check);
   }

   public static boolean externalOperator(Entity rider) {
      if (rider == null || rider instanceof EntityPlayer || vehicleOf(rider.ridingEntity) == null) return false;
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

   /** Uses native throttle, brake and steering controls for the assigned NPC in the driver's seat. */
   public static void drive(Entity entity, double x, double z) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (!(vehicle instanceof MCH_EntityTank) || !stations(vehicle.getAcInfo()).mobile || vehicle.worldObj.isRemote
            || !hasIndependentRider(vehicle)) return;
      MCH_EntityTank tank = (MCH_EntityTank)vehicle;
      double dx = x - tank.posX;
      double dz = z - tank.posZ;
      boolean moving = dx * dx + dz * dz > 16;
      float error = MathHelper.wrapAngleTo180_float((float)Math.toDegrees(Math.atan2(-dx, dz)) - tank.getRotYaw());
      boolean forward = moving && (Math.abs(error) < 40 || tank.hasCarDrivetrain() && Math.abs(error) < 115);
      if (tank.hasCarDrivetrain()) tank.setCarControlInput(tank.riddenByEntity, forward, false, !moving);
      tank.throttleUp = forward;
      tank.throttleDown = false;
      tank.moveLeft = moving && error < -4;
      tank.moveRight = moving && error > 4;
      tank.setBrake(!moving);
      if (!tank.hasCarDrivetrain() && !moving) tank.setCurrentThrottle(0);
   }

   /** Aim and fire a direct-fire weapon using MCHeli's native weapon state, ammo and cooldowns. */
   public static boolean engage(Entity entity, EntityLivingBase rider, EntityLivingBase target) {
      MCH_EntityBaseVehicle vehicle = ground(entity);
      if (vehicle == null || vehicle.worldObj.isRemote || !externalOperator(rider) || !rider.isEntityAlive()
            || target.worldObj != vehicle.worldObj || !target.isEntityAlive() || vehicle.isMountedEntity(target)) return false;
      int seat = vehicle.getSeatIdByEntity(rider);
      if (seat < 0) return false;
      MCH_BaseVehicleInfo info = vehicle.getAcInfo();
      for (int index = 0; index < vehicle.getWeaponNum(); index++) {
         MCH_BaseVehicleInfo.Weapon spec = info.getWeaponById(index);
         if (spec == null || spec.seatID != seat) continue;
         MCH_WeaponInfo stats = vehicle.getWeaponInfoById(index);
         if (!combatWeapon(stats)) continue;
         MCH_BaseVehicleInfo.WeaponSet definition = info.getWeaponSetById(index);
         MCH_WeaponSet set = vehicle.getWeaponByName(definition.type);
         if (set == null || set.getCurrentWeapon() == null || set.getCurrentWeapon().getGuidanceSystem() != null) continue;
         MCH_WeaponBase weapon = set.getCurrentWeapon();
         Vec3 offset = weapon.getShotPos(vehicle);
         double muzzleX = vehicle.posX + offset.xCoord, muzzleY = vehicle.posY + offset.yCoord, muzzleZ = vehicle.posZ + offset.zCoord;
         double dx = target.posX - muzzleX, dy = target.posY + target.height * .6 - muzzleY, dz = target.posZ - muzzleZ;
         float yaw = MathHelper.wrapAngleTo180_float((float)Math.toDegrees(Math.atan2(-dx, dz)) - weapon.fixRotationYaw);
         float pitch = (float)-Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))) - weapon.fixRotationPitch;
         float heading = vehicle.getRotYaw();
         float relativeYaw = MathHelper.wrapAngleTo180_float(yaw - heading - spec.defaultYaw);
         float relativePitch = pitch - vehicle.getRotPitch();
         if (relativeYaw < spec.minYaw - 4 || relativeYaw > spec.maxYaw + 4
               || relativePitch < spec.minPitch - 4 || relativePitch > spec.maxPitch + 4) continue;
         if (vehicle.worldObj.rayTraceBlocks(Vec3.createVectorHelper(muzzleX, muzzleY, muzzleZ),
               Vec3.createVectorHelper(target.posX, target.posY + target.height * .6, target.posZ)) != null) continue;
         if (vehicle.getCurrentWeaponID(rider) != index) vehicle.switchWeapon(rider, index);
         rider.rotationYaw = rider.rotationYawHead = yaw;
         rider.rotationPitch = pitch;
         if (Math.abs(MathHelper.wrapAngleTo180_float(yaw - vehicle.rotationYaw - set.rotationYaw)) > 5
               || Math.abs(pitch - vehicle.rotationPitch - set.rotationPitch) > 5) return false;
         if (set.getAmmoNumMax() > 0 && set.getAmmoNum() <= 0) {
            if (set.getRestAllAmmoNum() > 0 && !set.isInPreparation()) set.reload();
            continue;
         }
         return vehicle.useCurrentWeapon(rider);
      }
      return false;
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
      if (crew.isEmpty()) return new Stations(category, crew, mobile, new int[0]);
      if (mobile) seats.set(0);
      return new Stations(category, seats.isEmpty() ? "" : crew, mobile, seats.stream().toArray());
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

      Stations(String category, String crew, boolean mobile, int[] seats) {
         this.category = category;
         this.crew = crew;
         this.mobile = mobile;
         this.seats = seats;
      }
   }
}
