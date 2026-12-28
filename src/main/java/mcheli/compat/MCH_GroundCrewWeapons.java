package mcheli.compat;

import mcheli.MCH_Config;
import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_BoundingBox;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.mob.MCH_EntityGunner;
import mcheli.plane.MCP_EntityPlane;
import mcheli.weapon.MCH_LaserBallistics;
import mcheli.weapon.MCH_SightTrace;
import mcheli.weapon.MCH_TargetingServer;
import mcheli.weapon.MCH_WeaponAAMissile;
import mcheli.weapon.MCH_WeaponATMissile;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponEntitySeeker;
import mcheli.weapon.MCH_WeaponGuidanceSystem;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponMachineGun1;
import mcheli.weapon.MCH_WeaponMachineGun2;
import mcheli.weapon.MCH_WeaponParam;
import mcheli.weapon.MCH_WeaponSet;
import mcheli.weapon.MCH_WeaponTvMissile;
import mcheli.weapon.MCH_WeaponRocket;
import mcheli.weapon.MCH_EntityTvMissile;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** Adapts crew decisions to native weapon stations, traverse, aim and trigger handling. */
final class MCH_GroundCrewWeapons {
   static final int DIRECT = 1, INDIRECT = 2, GUIDED = 4;
   private static final int WIRE = 8;
   private static final Map<Entity, Selection> SELECTIONS = new WeakHashMap<>();
   private static final Map<Entity, Map<Integer, Arc>> ARCS = new WeakHashMap<>();

   private MCH_GroundCrewWeapons() {}

   private static final CopyOnWriteArrayList<Predicate<Entity>> BLOCK_NUCLEAR = new CopyOnWriteArrayList<>();
   private static final CopyOnWriteArrayList<ToIntFunction<Entity>> RESERVE_DELAY = new CopyOnWriteArrayList<>();
   private static final Map<MCH_WeaponSet, ReserveWait> RESERVE_WAITS = new WeakHashMap<>();

   static void registerSupply(Predicate<Entity> blockNuclear, ToIntFunction<Entity> reserveDelay) {
      BLOCK_NUCLEAR.addIfAbsent(blockNuclear);
      RESERVE_DELAY.addIfAbsent(reserveDelay);
   }

   private static boolean permitted(Entity operator, MCH_WeaponSet set) {
      return set.getInfo().nukeYield <= 0 || BLOCK_NUCLEAR.stream().noneMatch(policy -> policy.test(operator));
   }

   private static int reserveDelay(Entity operator) {
      for (ToIntFunction<Entity> policy : RESERVE_DELAY) {
         int delay = policy.applyAsInt(operator);
         if (delay > 0) return delay;
      }
      return 0;
   }

   private static boolean prepareReserves(Entity operator, MCH_WeaponSet set) {
      if (hasRounds(set)) {
         RESERVE_WAITS.remove(set);
         return true;
      }
      int delay = reserveDelay(operator);
      if (delay == 0) return false;
      long now = operator.worldObj.getTotalWorldTime();
      UUID owner = operator.getUniqueID();
      ReserveWait wait = RESERVE_WAITS.get(set);
      if (wait == null || !owner.equals(wait.operator)) {
         RESERVE_WAITS.put(set, new ReserveWait(owner, now + delay));
         return false;
      }
      if (now < wait.until || set.isInPreparation()) return false;
      RESERVE_WAITS.remove(set);
      set.setRestAllAmmoNum(set.getInfo().maxAmmo);
      set.reload();
      if (set.countReloadWait == 0) set.countReloadWait = 1;
      return true;
   }

   private static final class ReserveWait {
      final UUID operator;
      final long until;

      ReserveWait(UUID operator, long until) {
         this.operator = operator;
         this.until = until;
      }
   }

   static boolean canEngage(MCH_EntityBaseVehicle vehicle, Entity[] occupants, Entity contact, int enabled) {
      Entity target = MCH_GroundVehicleApi.combatTarget(contact);
      if (!validTarget(vehicle, contact, target)) return false;
      float armorFactor = MCH_GroundVehicleApi.groundArmorFactor(target);
      boolean artillery = artillery(vehicle);
      for (int index = 0; index < vehicle.getWeaponNum(); index++) {
         MCH_BaseVehicleInfo.Weapon mount = vehicle.getAcInfo().getWeaponById(index);
         if (mount == null) continue;
         MCH_WeaponSet set = vehicle.getWeapon(index);
         if (set == null || set.getCurrentWeapon() == null) continue;
         int seat = vehicle.getWeaponSeatID(set.getInfo(), mount);
         Entity rider = seat >= 0 && seat < occupants.length ? occupants[seat] : null;
         if (!MCH_EntityBaseVehicle.isWeaponOperator(rider) && mount.canUsePilot && occupants.length > 0) rider = occupants[0];
         if (MCH_GroundVehicleApi.externalOperator(rider)
               && eligible(vehicle, rider, target, set, kind(artillery, mount, set.getCurrentWeapon()), enabled, armorFactor, true)) return true;
      }
      return false;
   }

   static boolean canEngage(MCH_EntityBaseVehicle vehicle, Entity rider, Entity contact, int enabled) {
      Entity target = MCH_GroundVehicleApi.combatTarget(contact);
      if (!validTarget(vehicle, contact, target)) return false;
      float armorFactor = MCH_GroundVehicleApi.groundArmorFactor(target);
      boolean artillery = artillery(vehicle);
      for (int index = 0; index < vehicle.getWeaponNum(); index++) {
         MCH_BaseVehicleInfo.Weapon mount = vehicle.getAcInfo().getWeaponById(index);
         MCH_WeaponSet set = vehicle.getWeapon(index);
         if (mount != null && set != null && set.getCurrentWeapon() != null && ownsStation(vehicle, rider, mount, set)
               && eligible(vehicle, rider, target, set, kind(artillery, mount, set.getCurrentWeapon()), enabled, armorFactor, true)) return true;
      }
      return false;
   }

   static String operate(MCH_EntityBaseVehicle vehicle, EntityLivingBase rider, Entity contact, int enabled) {
      Entity target = MCH_GroundVehicleApi.combatTarget(contact);
      if (!validTarget(vehicle, contact, target)) return "invalid target";
      int seat = vehicle.getSeatIdByEntity(rider);
      if (seat < 0 || vehicle.getEntityBySeatId(seat) != rider) return "seat mismatch";
      boolean artillery = artillery(vehicle);
      float armorFactor = MCH_GroundVehicleApi.groundArmorFactor(target);
      boolean soft = Float.isNaN(armorFactor) && !(target instanceof MCH_EntityHeli) && !(target instanceof MCP_EntityPlane);
      Selection selection = SELECTIONS.computeIfAbsent(rider, ignored -> new Selection());
      int current = vehicle.getCurrentWeaponID(rider);
      long now = vehicle.worldObj.getTotalWorldTime();
      MCH_EntityTvMissile missile = vehicle.getTVMissile();
      if (missile != null && !missile.isDead && missile.shootingEntity == rider) {
         Vec3 from = Vec3.createVectorHelper(missile.posX, missile.posY, missile.posZ);
         Vec3 point = center(target);
         turn(vehicle, rider, yawTo(from, point), pitchTo(from, point));
         return "guiding " + missile.getName();
      }
      boolean committed = selection.target == target.getEntityId() && selection.index == current && now < selection.until;
      String waiting = null;
      String rejection = Float.isNaN(armorFactor) ? "no compatible loaded weapon" : "no effective anti-armor weapon";
      String obstacle = null;
      int tracked = -1;
      for (int pass = -1; pass <= 4; pass++) {
         for (int index = 0; index < vehicle.getWeaponNum(); index++) {
            MCH_BaseVehicleInfo.Weapon mount = vehicle.getAcInfo().getWeaponById(index);
            if (mount == null) continue;
            MCH_WeaponSet set = vehicle.getWeapon(index);
            if (set == null || set.getCurrentWeapon() == null) continue;
            if (!ownsStation(vehicle, rider, mount, set)) continue;
            MCH_WeaponBase weapon = set.getCurrentWeapon();
            int kind = kind(artillery, mount, weapon);
            if ((pass < 0 ? !committed || index != current : preference(artillery, soft, kind, weapon) != pass)
                  || !eligible(vehicle, rider, target, set, kind, enabled, armorFactor, false)) continue;
            if (tracked < 0) tracked = index;
            if (!inRange(vehicle, target, set.getInfo())) {
               if (obstacle == null) obstacle = "out of range " + weapon.name;
               continue;
            }
            if (!prepareReserves(rider, set)) {
               if (waiting == null) waiting = "reloading " + weapon.name;
               continue;
            }
            if (set.getAmmoNumMax() > 0 && set.getAmmoNum() == 0 && set.getRestAllAmmoNum() > 0 && set.countReloadWait == 0) {
               set.reload();
            }
            int wait = readinessDelay(set);
            if (index != current && wait > Math.max(8, set.getInfo().weaponSwitchCount) + 8) {
               if (waiting == null) waiting = "cooldown " + weapon.name;
               continue;
            }
            if (pass >= 0 && index == current && wait > 18 && !committed) {
               if (waiting == null) waiting = aimAndUse(vehicle, rider, target, mount, set, index, kind);
               if (waiting.startsWith("reloading") || waiting.startsWith("cooldown")) continue;
            }
            String state = aimAndUse(vehicle, rider, target, mount, set, index, kind);
            if (state.startsWith("blocked") || state.startsWith("outside") || state.startsWith("no arc")
                  || state.startsWith("ineffective ")) {
               if (obstacle == null || obstacle.startsWith("out of range")) obstacle = state;
               continue;
            }
            if (index != current || state.startsWith("switching")) {
               selection.index = index;
               selection.target = target.getEntityId();
               selection.until = now + Math.max(36, set.getInfo().weaponSwitchCount + 28);
            }
            return state;
         }
      }
      if (waiting != null && (waiting.startsWith("reloading") || waiting.startsWith("cooldown"))) return waiting;
      if (tracked >= 0) {
         MCH_WeaponBase weapon = vehicle.getWeapon(tracked).getCurrentWeapon();
         Vec3 muzzle = weapon.getShotPos(vehicle).addVector(vehicle.posX, vehicle.posY, vehicle.posZ);
         pointAt(vehicle, rider, vehicle.getAcInfo().getWeaponById(tracked), weapon, muzzle, center(target));
      }
      return obstacle == null ? rejection : obstacle;
   }

   private static int readinessDelay(MCH_WeaponSet set) {
      int delay = Math.max(Math.abs(set.countWait), set.countReloadWait);
      if (set.getInfo().maxHeatCount > 0 && set.currentHeat >= set.getInfo().maxHeatCount) {
         delay = Math.max(delay, set.currentHeat - set.getInfo().maxHeatCount + 1);
      }
      return delay;
   }

   private static final class Selection {
      int index = -1, target = -1;
      long until;
   }

   static void scan(MCH_EntityBaseVehicle vehicle, EntityLivingBase rider) {
      int seat = vehicle.getSeatIdByEntity(rider);
      if (seat < 0) return;
      int index = observationWeapon(vehicle, rider);
      if (index < 0) return;
      MCH_BaseVehicleInfo.Weapon mount = vehicle.getAcInfo().getWeaponById(index);
      float left = Math.max(-180, mount.minYaw), right = Math.min(180, mount.maxYaw);
      if (left > right) { left = mount.minYaw; right = mount.maxYaw; }
      double halfCycle = Math.max(14, (right - left) / Math.max(.25, traverseSpeed(vehicle, vehicle.getWeapon(index))) * 1.12);
      double phase = (vehicle.getCountOnUpdate() + vehicle.getEntityId() * 17L + seat * 47L) / halfCycle % 2;
      float yaw = vehicle.getRotYaw() + mount.defaultYaw + left + (right - left) * (float)(1 - Math.abs(phase - 1));
      if (mount.turret && seat != 0) yaw += turretOffset(vehicle, mount);
      float pitch = vehicle.groundAimReferencePitch(yaw) + MathHelper.clamp_float((float)(-3 + 3 * Math.cos(phase * Math.PI)),
            mount.minPitch, mount.maxPitch);
      turn(vehicle, rider, yaw, pitch);
   }

   static void track(MCH_EntityBaseVehicle vehicle, EntityLivingBase rider, Vec3 point) {
      int index = observationWeapon(vehicle, rider);
      if (index < 0) return;
      MCH_WeaponBase weapon = vehicle.getWeapon(index).getCurrentWeapon();
      Vec3 muzzle = weapon.getShotPos(vehicle).addVector(vehicle.posX, vehicle.posY, vehicle.posZ);
      pointAt(vehicle, rider, vehicle.getAcInfo().getWeaponById(index), weapon, muzzle, point);
   }

   static boolean supportsIndirect(MCH_BaseVehicleInfo info) {
      for (Object entry : info.weaponSetList) {
         MCH_BaseVehicleInfo.WeaponSet set = (MCH_BaseVehicleInfo.WeaponSet)entry;
         MCH_WeaponInfo weapon = mcheli.weapon.MCH_WeaponInfoManager.get(set.type);
         if (weapon == null || !ballisticType(weapon.type)) continue;
         for (Object station : set.weapons) {
            MCH_BaseVehicleInfo.Weapon mount = (MCH_BaseVehicleInfo.Weapon)station;
            if (mount.seatID >= 0 && mount.seatID < info.getNumSeat()
                  && !(info.seatList.get(mount.seatID) instanceof mcheli.aircraft.MCH_SeatRackInfo)
                  && indirect(weapon, mount)) return true;
         }
      }
      return false;
   }

   static String[] describeIndirect(MCH_EntityBaseVehicle vehicle, Entity[] crew) {
      String[] result = {"unsupported", vehicle.getAcInfo().displayName, "", "0", "0"};
      if (!artillery(vehicle)) return result;
      int best = 0;
      for (int index = 0; index < vehicle.getWeaponNum(); index++) {
         MCH_BaseVehicleInfo.Weapon mount = vehicle.getAcInfo().getWeaponById(index);
         MCH_WeaponSet set = vehicle.getWeapon(index);
         if (!indirectMount(mount, set)) continue;
         EntityLivingBase operator = indirectOperator(vehicle, crew, mount, set);
         if (operator != null && !permitted(operator, set)) continue;
         int rank = operator == null ? 1 : hasRounds(set) || reserveDelay(operator) > 0 ? 3 : 2;
         if (rank <= best) continue;
         best = rank;
         result[0] = rank == 3 ? "ready" : rank == 2 ? "empty" : "no_operator";
         result[2] = set.getInfo().displayName;
         result[3] = Integer.toString(set.getAmmoNumMax() <= 0 ? -1 : set.getAmmoNum());
         result[4] = Integer.toString(set.getRestAllAmmoNum());
      }
      return result;
   }

   static String operateIndirectAt(MCH_EntityBaseVehicle vehicle, Entity[] crew, Vec3 point) {
      return operateIndirect(vehicle, crew, (coverage, range) -> point);
   }

   static String operateIndirectGroup(MCH_EntityBaseVehicle vehicle, EntityLivingBase operator,
                                      java.util.function.BiFunction<Double, Double, Vec3> chooseImpact) {
      return operateIndirect(vehicle, new Entity[]{operator}, chooseImpact);
   }

   private static String operateIndirect(MCH_EntityBaseVehicle vehicle, Entity[] crew,
                                         java.util.function.BiFunction<Double, Double, Vec3> chooseImpact) {
      if (!artillery(vehicle)) return "no compatible loaded weapon";
      String failure = "no NPC operator";
      for (int index = 0; index < vehicle.getWeaponNum(); index++) {
         MCH_BaseVehicleInfo.Weapon mount = vehicle.getAcInfo().getWeaponById(index);
         MCH_WeaponSet set = vehicle.getWeapon(index);
         if (!indirectMount(mount, set)) continue;
         EntityLivingBase operator = indirectOperator(vehicle, crew, mount, set);
         if (operator == null || !permitted(operator, set)) continue;
         String name = set.getCurrentWeapon().name;
         if (!hasRounds(set) && reserveDelay(operator) == 0) {
            if (failure.equals("no NPC operator")) failure = "empty " + name;
            continue;
         }
         double reach = nativeRange(set.getInfo());
         Vec3 point = chooseImpact.apply(impactCoverage(set.getInfo()), reach);
         if (point == null) {
            failure = "blocked group " + name;
            continue;
         }
         if (vehicle.getDistanceSq(point.xCoord, point.yCoord, point.zCoord) > reach * reach) {
            failure = "out of range " + name;
            continue;
         }
         if (!prepareReserves(operator, set)) {
            failure = "reloading " + name;
            continue;
         }
         String result = aimAndUse(vehicle, operator, null, point, mount, set, index, INDIRECT);
         if (!result.startsWith("outside ") && !result.startsWith("no arc ")) return result;
         failure = result;
      }
      return failure;
   }

   private static double impactCoverage(MCH_WeaponInfo info) {
      double blast = Math.max(2, info.explosion * 2);
      double cluster = info.bomblet == 0 ? 0 : Math.min(10, 2 + info.bombletDiff * 8);
      return Math.min(24, blast + cluster);
   }

   private static boolean indirectMount(MCH_BaseVehicleInfo.Weapon mount, MCH_WeaponSet set) {
      return mount != null && set != null && set.getCurrentWeapon() != null
            && kind(true, mount, set.getCurrentWeapon()) == INDIRECT;
   }

   private static EntityLivingBase indirectOperator(MCH_EntityBaseVehicle vehicle, Entity[] crew,
                                                     MCH_BaseVehicleInfo.Weapon mount, MCH_WeaponSet set) {
      Entity operator = vehicle.getEntityBySeatId(vehicle.getWeaponSeatID(set.getInfo(), mount));
      if (operator == null && mount.canUsePilot) operator = vehicle.getRiddenByEntity();
      if (!(operator instanceof EntityLivingBase) || !operator.isEntityAlive() || !MCH_GroundVehicleApi.externalOperator(operator)) return null;
      for (Entity member : crew) if (member == operator) return (EntityLivingBase)operator;
      return null;
   }

   private static boolean hasRounds(MCH_WeaponSet set) {
      return set.getAmmoNumMax() <= 0 || set.getAmmoNum() > 0 || set.getRestAllAmmoNum() > 0;
   }

   private static int observationWeapon(MCH_EntityBaseVehicle vehicle, EntityLivingBase rider) {
      int selected = vehicle.getCurrentWeaponID(rider);
      MCH_BaseVehicleInfo.Weapon mount = vehicle.getAcInfo().getWeaponById(selected);
      MCH_WeaponSet set = selected >= 0 ? vehicle.getWeapon(selected) : null;
      boolean artillery = artillery(vehicle);
      if (mount != null && set != null && set.getCurrentWeapon() != null && ownsStation(vehicle, rider, mount, set)
            && kind(artillery, mount, set.getCurrentWeapon()) != 0) return selected;
      for (int index = 0; index < vehicle.getWeaponNum(); index++) {
         MCH_BaseVehicleInfo.Weapon candidate = vehicle.getAcInfo().getWeaponById(index);
         MCH_WeaponSet candidateSet = vehicle.getWeapon(index);
         if (candidate != null && candidateSet != null && candidateSet.getCurrentWeapon() != null
               && ownsStation(vehicle, rider, candidate, candidateSet)
               && kind(artillery, candidate, candidateSet.getCurrentWeapon()) != 0) {
            vehicle.switchWeapon(rider, index);
            return index;
         }
      }
      return -1;
   }

   private static boolean ownsStation(MCH_EntityBaseVehicle vehicle, Entity rider, MCH_BaseVehicleInfo.Weapon mount,
                                      MCH_WeaponSet set) {
      Entity operator = vehicle.getEntityBySeatId(vehicle.getWeaponSeatID(set.getInfo(), mount));
      return rider == operator || !MCH_EntityBaseVehicle.isWeaponOperator(operator) && mount.canUsePilot && rider == vehicle.getRiddenByEntity();
   }

   private static int preference(boolean artillery, boolean soft, int kind, MCH_WeaponBase weapon) {
      if (artillery && kind == INDIRECT) return 0;
      if (kind == GUIDED || kind == WIRE) return soft ? 4 : 1;
      if (kind == DIRECT) {
         boolean rapidGun = (weapon instanceof MCH_WeaponMachineGun1 || weapon instanceof MCH_WeaponMachineGun2)
               && Math.abs(weapon.interval) <= 15;
         if (soft) return weapon.explosionPower > 0 ? 1 : rapidGun && weapon.power < 40 ? 2 : 3;
         return weapon.power >= 30 ? 2 : weapon.explosionPower > 0 ? 3 : 4;
      }
      return 3;
   }

   private static boolean validTarget(MCH_EntityBaseVehicle vehicle, Entity contact, Entity target) {
      return contact != null && target != null && target != vehicle && target.worldObj == vehicle.worldObj
            && target.isEntityAlive() && !vehicle.isMountedEntity(contact)
            && (!(target instanceof MCH_EntityBaseVehicle) || MCH_GroundVehicleApi.liveCombatVehicle(target));
   }

   private static boolean eligible(MCH_EntityBaseVehicle vehicle, Entity rider, Entity target, MCH_WeaponSet set,
                                   int kind, int enabled, float armorFactor, boolean checkRange) {
      if (((kind == WIRE ? GUIDED : kind) & enabled) == 0 || !permitted(rider, set)
            || (!hasRounds(set) && reserveDelay(rider) == 0)) return false;
      MCH_WeaponInfo info = set.getInfo();
      if (checkRange && !inRange(vehicle, target, info)) return false;
      MCH_WeaponBase weapon = set.getCurrentWeapon();
      if (!Float.isNaN(armorFactor) && checksArmor(weapon)) {
         MCH_EntityBaseVehicle armored = (MCH_EntityBaseVehicle)target;
         float power = MCH_Config.applyDamageVsEntity(armored, DamageSource.generic, weapon.power) * info.getDamageFactor(armored);
         // Only reject rounds that cannot do damage even against the most vulnerable hull zone.
         if (armored.getAcInfo().applyHullArmor(power, armorFactor) < 1.0F) return false;
      }
      if (kind == GUIDED) {
         return ((MCH_WeaponEntitySeeker)weapon).getGuidanceSystem().canLockEntity(rider, target);
      }
      return true;
   }

   private static double nativeRange(MCH_WeaponInfo info) {
      return info.maxEngagementRange > 0 ? Math.min(info.maxTravelDistance, info.maxEngagementRange) : info.maxTravelDistance;
   }

   static double range(MCH_WeaponInfo info) {
      double reach = nativeRange(info);
      if ("aamissile".equalsIgnoreCase(info.type) || "atmissile".equalsIgnoreCase(info.type)) {
         return Math.min(reach, info.maxLockOnRange);
      }
      if ("tvmissile".equalsIgnoreCase(info.type)) return Math.min(reach, info.maxGuidanceDistance > 0 ? info.maxGuidanceDistance : 1200);
      if (!ballisticType(info.type)) return 0;
      if (info.maxEngagementRange == 0 && !info.explicitTravelDistance) {
         int fallback = info.power <= 35 && info.explosion <= 0 ? MCH_Config.GroundCrewMachineGunRange.prmInt
               : info.delay <= 15 && !"rocket".equalsIgnoreCase(info.type) ? MCH_Config.GroundCrewAutocannonRange.prmInt
               : MCH_Config.GroundCrewHeavyWeaponRange.prmInt;
         reach = Math.min(reach, MathHelper.clamp_int(fallback, 16, 8192));
      }
      if (info.speedFactor <= 0 && !info.speedDependsAircraft) {
         int flight = Math.min(info.maxProjectileTicks - 1, info.timeFuse > 0 ? info.timeFuse : info.maxProjectileTicks - 1);
         double launch = MCH_WeaponBase.getEffectiveLaunchAcceleration(info, info.acceleration);
         reach = Math.min(reach, flight * Math.min(3.9, launch) * (launch > 4 ? launch / 4 : 1));
      }
      return reach;
   }

   private static boolean inRange(MCH_EntityBaseVehicle vehicle, Entity target, MCH_WeaponInfo weapon) {
      double reach = range(weapon);
      double dx = target.posX - vehicle.posX, dz = target.posZ - vehicle.posZ;
      if (dx * dx + dz * dz > reach * reach) return false;
      if (!ballisticType(weapon.type)) return vehicle.getDistanceSqToEntity(target) <= reach * reach;
      double slant = weapon.maxEngagementRange;
      return slant <= 0 || vehicle.getDistanceSqToEntity(target) <= slant * slant;
   }

   private static boolean artillery(MCH_EntityBaseVehicle vehicle) {
      return "artillery".equals(MCH_GroundVehicleApi.crewType(vehicle));
   }

   private static int kind(boolean artillery, MCH_BaseVehicleInfo.Weapon mount, MCH_WeaponBase weapon) {
      MCH_WeaponInfo info = weapon.getInfo();
      if (info == null || info.power <= 0 && info.explosion <= 0) return 0;
      if (weapon instanceof MCH_WeaponAAMissile || weapon instanceof MCH_WeaponATMissile) return GUIDED;
      if (weapon instanceof MCH_WeaponTvMissile && !info.laserGuidance) return WIRE;
      if (!MCH_LaserBallistics.isBallisticWeapon(weapon)) return 0;
      return artillery && indirect(info, mount) ? INDIRECT : DIRECT;
   }

   private static boolean indirect(MCH_WeaponInfo info, MCH_BaseVehicleInfo.Weapon mount) {
      return info.gravity < 0 && mount.minPitch < -40 && info.explosion > 0 && mount.maxPitch > mount.minPitch
            && mount.maxYaw >= mount.minYaw;
   }

   private static boolean ballisticType(String type) {
      return "rocket".equalsIgnoreCase(type) || "machinegun1".equalsIgnoreCase(type) || "machinegun2".equalsIgnoreCase(type);
   }

   private static String aimAndUse(MCH_EntityBaseVehicle vehicle, EntityLivingBase rider, Entity target,
                                   MCH_BaseVehicleInfo.Weapon mount, MCH_WeaponSet set, int index, int kind) {
      Vec3 point = center(target);
      String result = aimAndUse(vehicle, rider, target, point, mount, set, index, kind);
      if ((kind != DIRECT && kind != WIRE) || !alternatePoint(result)) return result;
      for (double height : new double[]{.82, .25}) {
         String alternate = aimAndUse(vehicle, rider, target, aimPoint(target, height), mount, set, index, kind);
         if (!alternatePoint(alternate)) return alternate;
      }
      if (target instanceof MCH_EntityBaseVehicle) {
         for (MCH_BoundingBox part : ((MCH_EntityBaseVehicle)target).getCalculatedExtraBoundingBoxes()) {
            if (part.boundingBoxType != mcheli.aircraft.EnumBoundingBoxType.DEFAULT) continue;
            String alternate = aimAndUse(vehicle, rider, target, profilePoint(part.boundingBox), mount, set, index, kind);
            if (!alternatePoint(alternate)) return alternate;
         }
      }
      return result;
   }

   private static boolean alternatePoint(String result) {
      return result.startsWith("blocked") || result.startsWith("outside pitch") || result.startsWith("ineffective ");
   }

   private static String aimAndUse(MCH_EntityBaseVehicle vehicle, EntityLivingBase rider, Entity target, Vec3 point,
                                   MCH_BaseVehicleInfo.Weapon mount, MCH_WeaponSet set, int index, int kind) {
      MCH_WeaponBase weapon = set.getCurrentWeapon();
      Vec3 muzzle = weapon.getShotPos(vehicle).addVector(vehicle.posX, vehicle.posY, vehicle.posZ);
      Vec3 unledPoint = point;
      boolean direct = kind == DIRECT || kind == WIRE;
      if (direct) point = lead(weapon, vehicle, muzzle, target, point);
      float yaw = yawTo(muzzle, point) - weapon.fixRotationYaw;
      float pitch = pitchTo(muzzle, point) - weapon.fixRotationPitch;
      float turret = mount.turret && !mount.usesMountFrame() && vehicle.getRiddenByEntity() == rider
            ? wrap(yaw - vehicle.getRotYaw()) : turretOffset(vehicle, mount);
      float localYaw = mount.usesMountFrame() ? MCH_WeaponSet.directionYaw(vehicle.getWeaponAimInHull(yaw, pitch))
            : yaw - vehicle.getRotYaw();
      float yawInMount = wrap(localYaw - mount.defaultYaw - turret);
      if (!withinYaw(mount, yawInMount, .05F)) {
         float hullYaw = wrap(yaw - turret - mount.defaultYaw - (mount.minYaw + mount.maxYaw) * .5F);
         return "outside yaw " + weapon.name + " hull=" + hullYaw;
      }
      float reference = vehicle.groundAimReferencePitch(yaw);
      if (direct) {
         pitch = MCH_LaserBallistics.solveDirect(weapon, vehicle, muzzle, point);
         if (!Float.isFinite(pitch)) return "no arc " + weapon.name;
      } else if (kind == INDIRECT) {
         pitch = artilleryPitch(vehicle, weapon, index, point, muzzle, mount, reference);
         if (!Float.isFinite(pitch)) return "no arc " + weapon.name;
      }
      float pitchInMount = mount.usesMountFrame() ? MCH_WeaponSet.directionPitch(vehicle.getWeaponAimInHull(yaw, pitch))
            : pitch - reference;
      if (pitchInMount < mount.minPitch || pitchInMount > mount.maxPitch) {
         return "outside pitch " + weapon.name;
      }
      float simulatedYaw = vehicle.rotationYaw + set.rotationYaw;
      float simulatedPitch = vehicle.groundAimReferencePitch(simulatedYaw) + set.rotationPitch;
      if(mount.usesMountFrame()) {
         MCH_WeaponParam bore = new MCH_WeaponParam();
         bore.entity = vehicle;
         bore.user = rider;
         set.prepareShotAngles(bore, weapon, 1.0F);
         simulatedYaw = bore.rotYaw - weapon.fixRotationYaw;
         simulatedPitch = bore.rotPitch - weapon.fixRotationPitch;
      }
      float yawTolerance = kind == INDIRECT ? .8F : 1.5F, pitchTolerance = yawTolerance;
      Vec3 shotEnd = point;
      if (direct) {
         AxisAlignedBB bounds = targetBounds(target);
         double distance = Math.hypot(point.xCoord - muzzle.xCoord, point.zCoord - muzzle.zCoord);
         double width = Math.min(bounds.maxX - bounds.minX, bounds.maxZ - bounds.minZ);
         double height = bounds.maxY - bounds.minY;
         yawTolerance = (float)Math.min(yawTolerance, Math.toDegrees(Math.atan2(width * .42, distance)));
         pitchTolerance = (float)Math.min(pitchTolerance, Math.toDegrees(Math.atan2(height * .32, distance)));
         // Reject blocked solutions before applying aim. This lets an exposed upper or lower section remain actionable.
         if (!MCH_LaserBallistics.clearDirectPath(weapon, vehicle, muzzle, point, pitch)) return "blocked projectile path " + weapon.name;
         if (effectiveArmorDamage(target, weapon, muzzle, unledPoint, point) < 1) return "ineffective against exposed armor " + weapon.name;
         int error = MCH_GroundVehicleApi.operatorAimError(rider);
         if (error != 0) {
            float yawError = MCH_GroundVehicleApi.aimYaw(error);
            if (!(mount.turret && !mount.usesMountFrame() && vehicle.getRiddenByEntity() == rider)) {
               yawError = MathHelper.clamp_float(yawInMount + yawError, mount.minYaw, mount.maxYaw) - yawInMount;
            }
            yaw += yawError;
            reference = vehicle.groundAimReferencePitch(yaw);
            pitch = reference + MathHelper.clamp_float(pitch + MCH_GroundVehicleApi.aimPitch(error) - reference,
                  mount.minPitch, mount.maxPitch);
         }
         Vec3 heading = MCH_SightTrace.direction(simulatedYaw + weapon.fixRotationYaw, 0);
         shotEnd = muzzle.addVector(heading.xCoord * distance, point.yCoord - muzzle.yCoord, heading.zCoord * distance);
      }
      if (vehicle.getCurrentWeaponID(rider) != index) {
         vehicle.switchWeapon(rider, index);
         turn(vehicle, rider, yaw, pitch);
         return "switching " + weapon.name;
      }
      int mode = desiredMode(weapon, target, muzzle);
      MCH_EntityTvMissile activeWire = kind == WIRE && mode == 0 ? vehicle.getTVMissile() : null;
      if (activeWire != null && !activeWire.isDead) return "cooldown " + weapon.name;
      if (weapon.getCurrentMode() != mode && set.canUse() && !set.isInPreparation()) {
         vehicle.switchCurrentWeaponMode(rider);
         return "switching mode " + weapon.name;
      }
      boolean aligned = Math.abs(wrap(yaw - simulatedYaw)) <= yawTolerance
            && Math.abs(pitch - simulatedPitch) <= pitchTolerance;
      if (!aligned) {
         turn(vehicle, rider, yaw, pitch);
         return "aiming " + weapon.name;
      }
      if (set.getInfo().maxHeatCount > 0 && set.currentHeat >= set.getInfo().maxHeatCount) return "cooldown " + weapon.name;
      if (set.countReloadWait > 0) return "reloading " + weapon.name;
      if (set.getAmmoNumMax() > 0 && set.getAmmoNum() <= 0) {
         if (set.getRestAllAmmoNum() > 0 && !set.isInPreparation()) set.reload();
         return "reloading " + weapon.name;
      }
      if (!set.canUse()) return "cooldown " + weapon.name;
      if (direct && !MCH_LaserBallistics.clearDirectPath(weapon, vehicle, muzzle, shotEnd, simulatedPitch)) {
         turn(vehicle, rider, yaw, pitch);
         return "aiming " + weapon.name;
      }
      MCH_WeaponParam shot = new MCH_WeaponParam();
      shot.option1 = weapon.getCurrentMode();
      if (kind == GUIDED) {
         MCH_WeaponEntitySeeker seeker = (MCH_WeaponEntitySeeker)weapon;
         // The native seeker uses operator view for cone checks. Keep that input scoped to native lock and launch.
         return useSeeker(vehicle, rider, target, set, seeker, shot, yaw, pitch);
      }
      return trigger(vehicle, rider, set, shot);
   }

   private static int desiredMode(MCH_WeaponBase weapon, Entity target, Vec3 muzzle) {
      int current = weapon.getCurrentMode();
      if (weapon.numMode != 2 || weapon.getInfo().fixMode > 0) return current;
      boolean armored = !Float.isNaN(MCH_GroundVehicleApi.groundArmorFactor(target));
      if (weapon instanceof MCH_WeaponMachineGun2 && weapon.explosionPower > 0) return armored ? 0 : 1;
      if (weapon instanceof MCH_WeaponRocket) return armored ? 1 : 0;
      if (weapon instanceof MCH_WeaponTvMissile) {
         return muzzle.squareDistanceTo(center(target)) < 32 * 32 && Math.hypot(target.motionX, target.motionZ) < .12 ? 1 : 0;
      }
      return current;
   }

   private static String useSeeker(MCH_EntityBaseVehicle vehicle, EntityLivingBase rider, Entity target,
                                   MCH_WeaponSet set, MCH_WeaponEntitySeeker seeker, MCH_WeaponParam shot,
                                   float yaw, float pitch) {
      String name = set.getCurrentWeapon().name;
      float previousYaw = rider.rotationYaw, previousPitch = rider.rotationPitch;
      try {
         rider.rotationYaw = yaw;
         rider.rotationPitch = pitch;
         MCH_TargetingServer.CrewLock lock = MCH_TargetingServer.updateCrewLock(rider, seeker, target);
         if (lock == MCH_TargetingServer.CrewLock.REJECTED) return "blocked lock " + name;
         if (lock == MCH_TargetingServer.CrewLock.ACQUIRING) return "acquiring " + name;
         shot.option1 = target.getEntityId();
         shot.option2 = set.getCurrentWeapon().getCurrentMode();
         return trigger(vehicle, rider, set, shot);
      } finally {
         rider.rotationYaw = previousYaw;
         rider.rotationPitch = previousPitch;
      }
   }

   private static String trigger(MCH_EntityBaseVehicle vehicle, EntityLivingBase rider, MCH_WeaponSet set, MCH_WeaponParam shot) {
      String name = set.getCurrentWeapon().name;
      if (!permitted(rider, set)) return "no compatible loaded weapon";
      if (!set.canUse()) return "cooldown " + name;
      shot.entity = vehicle;
      shot.user = rider;
      shot.setPosition(vehicle.posX, vehicle.posY, vehicle.posZ);
      return (vehicle.useCurrentWeapon(shot) ? "fired " : "native trigger rejected ") + name;
   }

   private static Vec3 lead(MCH_WeaponBase weapon, MCH_EntityBaseVehicle vehicle, Vec3 muzzle, Entity target, Vec3 point) {
      return MCH_EntityGunner.leadWeaponTarget(point, target, MCH_LaserBallistics.directFlightEstimate(weapon, vehicle, muzzle, point));
   }

   static Vec3 center(Entity target) {
      return aimPoint(target, .5);
   }

   private static float effectiveArmorDamage(Entity target, MCH_WeaponBase weapon, Vec3 origin, Vec3 current, Vec3 predicted) {
      if (Float.isNaN(MCH_GroundVehicleApi.groundArmorFactor(target)) || !checksArmor(weapon)) return Float.POSITIVE_INFINITY;
      MCH_EntityBaseVehicle hull = (MCH_EntityBaseVehicle)target;
      // Translate the predicted aiming point back to the current hull before checking impact geometry.
      Vec3 start = origin.addVector(current.xCoord - predicted.xCoord, current.yCoord - predicted.yCoord, current.zCoord - predicted.zCoord);
      float factor = 1;
      double nearest = Double.POSITIVE_INFINITY;
      for (MCH_BoundingBox part : hull.getCalculatedExtraBoundingBoxes()) {
         if (part.boundingBoxType != mcheli.aircraft.EnumBoundingBoxType.DEFAULT) continue;
         net.minecraft.util.MovingObjectPosition hit = part.calculateIntercept(start, current);
         if (hit == null) continue;
         double distance = start.squareDistanceTo(hit.hitVec);
         if (distance < nearest) {
            nearest = distance;
            factor = part.getDamageFactor(hit.sideHit);
         }
      }
      float power = MCH_Config.applyDamageVsEntity(hull, DamageSource.generic, weapon.power) * weapon.getInfo().getDamageFactor(hull);
      return hull.getAcInfo().applyHullArmor(power, factor);
   }

   private static boolean checksArmor(MCH_WeaponBase weapon) {
      return weapon.explosionPower <= 0 || weapon instanceof MCH_WeaponMachineGun2
            && weapon.numMode == 2 && weapon.getInfo().fixMode == 0;
   }

   private static AxisAlignedBB targetBounds(Entity target) {
      if (target instanceof MCH_EntityBaseVehicle) {
         MCH_BoundingBox hull = ((MCH_EntityBaseVehicle)target).getPrimaryBoundingBox();
         if (hull != null) return hull.boundingBox;
      }
      return target.boundingBox;
   }

   static boolean recognizeProfile(Entity vehicle, Vec3 from, Entity target) {
      if (MCH_SightTrace.optical(vehicle.worldObj, from, aimPoint(target, .55))
            || MCH_SightTrace.optical(vehicle.worldObj, from, aimPoint(target, .88))) return true;
      if (!(target instanceof MCH_EntityBaseVehicle)) return false;
      for (MCH_BoundingBox part : ((MCH_EntityBaseVehicle)target).getCalculatedExtraBoundingBoxes()) {
         if (part.boundingBoxType != mcheli.aircraft.EnumBoundingBoxType.DEFAULT) continue;
         if (MCH_SightTrace.optical(vehicle.worldObj, from, profilePoint(part.boundingBox))) return true;
      }
      return false;
   }

   private static Vec3 profilePoint(AxisAlignedBB box) {
      return Vec3.createVectorHelper((box.minX + box.maxX) * .5, box.minY + (box.maxY - box.minY) * .8,
            (box.minZ + box.maxZ) * .5);
   }

   static Vec3 aimPoint(Entity target, double height) {
      AxisAlignedBB bounds = targetBounds(target);
      return Vec3.createVectorHelper((bounds.minX + bounds.maxX) * .5, bounds.minY + (bounds.maxY - bounds.minY) * height,
            (bounds.minZ + bounds.maxZ) * .5);
   }

   private static float yawTo(Vec3 from, Vec3 to) {
      return (float)Math.toDegrees(Math.atan2(from.xCoord - to.xCoord, to.zCoord - from.zCoord));
   }

   private static float pitchTo(Vec3 from, Vec3 to) {
      return (float)-Math.toDegrees(Math.atan2(to.yCoord - from.yCoord, Math.hypot(to.xCoord - from.xCoord, to.zCoord - from.zCoord)));
   }

   private static float turretOffset(MCH_EntityBaseVehicle vehicle, MCH_BaseVehicleInfo.Weapon mount) {
      return vehicle.getWeaponYawCenter(mount) - mount.defaultYaw;
   }

   private static boolean withinYaw(MCH_BaseVehicleInfo.Weapon mount, float yaw, float tolerance) {
      return yaw >= mount.minYaw - tolerance && yaw <= mount.maxYaw + tolerance;
   }

   private static void pointAt(MCH_EntityBaseVehicle vehicle, EntityLivingBase rider, MCH_BaseVehicleInfo.Weapon mount,
                               MCH_WeaponBase weapon, Vec3 muzzle, Vec3 point) {
      float heading = vehicle.getRotYaw();
      float yaw = yawTo(muzzle, point) - weapon.fixRotationYaw;
      float pitch = pitchTo(muzzle, point) - weapon.fixRotationPitch;
      if(mount.usesMountFrame()) {
         Vec3 direction = vehicle.getWeaponAimInHull(yaw, pitch);
         float center = vehicle.getWeaponYawCenter(mount);
         float traverse = wrap(MCH_WeaponSet.directionYaw(direction) - center);
         float elevation = MathHelper.clamp_float(MCH_WeaponSet.directionPitch(direction), mount.minPitch, mount.maxPitch);
         direction = MCH_Lib.RotVec3(0, 0, 1, -center - MathHelper.clamp_float(traverse, mount.minYaw, mount.maxYaw), -elevation);
         direction = MCH_Lib.RotVec3(direction, -heading, -vehicle.getRotPitch(), -vehicle.getRotRoll());
         turn(vehicle, rider, MCH_WeaponSet.directionYaw(direction), MCH_WeaponSet.directionPitch(direction));
         return;
      }
      if (!mount.turret || rider != vehicle.getRiddenByEntity()) {
         float base = heading + mount.defaultYaw + turretOffset(vehicle, mount);
         yaw = base + MathHelper.clamp_float(wrap(yaw - base), mount.minYaw, mount.maxYaw);
      }
      float elevation = vehicle.groundAimReferencePitch(yaw);
      turn(vehicle, rider, yaw, elevation + MathHelper.clamp_float(pitch - elevation, mount.minPitch, mount.maxPitch));
   }

   private static void turn(MCH_EntityBaseVehicle vehicle, EntityLivingBase rider, float yaw, float pitch) {
      int aim = MCH_GroundVehicleApi.operatorAim(rider);
      float fromYaw = aim == MCH_GroundVehicleApi.NO_AIM ? vehicle.getRotYaw() : MCH_GroundVehicleApi.aimYaw(aim);
      float fromPitch = aim == MCH_GroundVehicleApi.NO_AIM ? vehicle.getRotPitch() : MCH_GroundVehicleApi.aimPitch(aim);
      MCH_WeaponSet set = vehicle.getCurrentWeapon(rider);
      MCH_WeaponBase barrel = set.getCurrentWeapon();
      if(aim == MCH_GroundVehicleApi.NO_AIM && barrel != null && barrel.usesMountFrame()) {
         MCH_WeaponParam bore = new MCH_WeaponParam();
         bore.entity = vehicle;
         bore.user = rider;
         set.prepareShotAngles(bore, barrel, 1.0F);
         fromYaw = bore.rotYaw - barrel.fixRotationYaw;
         fromPitch = bore.rotPitch - barrel.fixRotationPitch;
      }
      float speed = traverseSpeed(vehicle, set);
      MCH_GroundVehicleApi.setOperatorAim(rider, MCH_EntityGunner.stepAim(fromYaw, yaw, speed),
            MCH_EntityGunner.stepAim(fromPitch, pitch, speed));
   }

   static float traverseSpeed(MCH_EntityBaseVehicle vehicle, MCH_WeaponSet set) {
      float multiplier = set == null || set.getInfo() == null ? 1 : set.getInfo().cameraRotationSpeedPitch;
      return Math.min(10F, vehicle.getAcInfo().cameraRotationSpeed * multiplier / 10F);
   }

   private static float artilleryPitch(MCH_EntityBaseVehicle vehicle, MCH_WeaponBase weapon, int index, Vec3 point,
                                       Vec3 muzzle, MCH_BaseVehicleInfo.Weapon mount, float reference) {
      Map<Integer, Arc> byWeapon = ARCS.computeIfAbsent(vehicle, ignored -> new HashMap<>());
      Arc arc = byWeapon.computeIfAbsent(index, ignored -> new Arc());
      int tick = vehicle.getCountOnUpdate();
      if (arc.point == null || tick - arc.tick >= 12 || arc.point.squareDistanceTo(point) > 2.25
            || arc.muzzle.squareDistanceTo(muzzle) > 1.0 || Math.abs(arc.reference - reference) > 1F) {
         arc.point = point;
         arc.muzzle = muzzle;
         arc.tick = tick;
         arc.reference = reference;
         float offset = reference - vehicle.getRotPitch();
         arc.pitch = MCH_LaserBallistics.solveArc(weapon, vehicle, muzzle, point, mount.minPitch + offset, mount.maxPitch + offset);
      }
      return arc.pitch;
   }

   private static float wrap(float angle) {
      return MathHelper.wrapAngleTo180_float(angle);
   }

   private static final class Arc {
      int tick;
      Vec3 point, muzzle;
      float pitch, reference;
   }
}
