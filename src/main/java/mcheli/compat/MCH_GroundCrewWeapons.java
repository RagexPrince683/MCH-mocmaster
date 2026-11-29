package mcheli.compat;

import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.vehicle.MCH_EntityTurret;
import mcheli.weapon.MCH_LaserBallistics;
import mcheli.weapon.MCH_SightTrace;
import mcheli.weapon.MCH_TargetingServer;
import mcheli.weapon.MCH_WeaponAAMissile;
import mcheli.weapon.MCH_WeaponATMissile;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponEntitySeeker;
import mcheli.weapon.MCH_WeaponGuidanceSystem;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponParam;
import mcheli.weapon.MCH_WeaponSet;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Adapts crew decisions to native weapon stations, traverse, aim and trigger handling. */
final class MCH_GroundCrewWeapons {
   static final int DIRECT = 1, INDIRECT = 2, GUIDED = 4;
   private static final Map<Entity, Map<Integer, Arc>> ARCS = new WeakHashMap<>();

   private MCH_GroundCrewWeapons() {}

   static boolean canEngage(MCH_EntityBaseVehicle vehicle, Entity[] occupants, EntityLivingBase contact, int enabled) {
      Entity target = MCH_GroundVehicleApi.combatTarget(contact);
      if (!validTarget(vehicle, contact, target)) return false;
      for (int index = 0; index < vehicle.getWeaponNum(); index++) {
         MCH_BaseVehicleInfo.Weapon mount = vehicle.getAcInfo().getWeaponById(index);
         if (mount == null) continue;
         MCH_WeaponSet set = vehicle.getWeapon(index);
         if (set == null || set.getCurrentWeapon() == null) continue;
         int seat = vehicle.getWeaponSeatID(set.getInfo(), mount);
         Entity rider = seat >= 0 && seat < occupants.length ? occupants[seat] : null;
         if (rider == null && mount.canUsePilot) rider = occupants[0];
         if (MCH_GroundVehicleApi.externalOperator(rider)
               && eligible(vehicle, rider, target, set, kind(vehicle, mount, set.getCurrentWeapon()), enabled)) return true;
      }
      return false;
   }

   static String operate(MCH_EntityBaseVehicle vehicle, EntityLivingBase rider, EntityLivingBase contact, int enabled) {
      Entity target = MCH_GroundVehicleApi.combatTarget(contact);
      if (!validTarget(vehicle, contact, target)) return "invalid target";
      int seat = vehicle.getSeatIdByEntity(rider);
      if (seat < 0 || vehicle.getEntityBySeatId(seat) != rider) return "seat mismatch";
      boolean artillery = artillery(vehicle);
      String rejection = "no compatible loaded weapon";
      for (int pass = 0; pass < 3; pass++) {
         int preferred = pass == 0 ? (artillery ? INDIRECT : GUIDED) : pass == 1 ? DIRECT : (artillery ? GUIDED : INDIRECT);
         for (int index = 0; index < vehicle.getWeaponNum(); index++) {
            MCH_BaseVehicleInfo.Weapon mount = vehicle.getAcInfo().getWeaponById(index);
            if (mount == null) continue;
            MCH_WeaponSet set = vehicle.getWeapon(index);
            if (set == null || set.getCurrentWeapon() == null) continue;
            int station = vehicle.getWeaponSeatID(set.getInfo(), mount);
            if (seat != station && !(seat == 0 && mount.canUsePilot && vehicle.getEntityBySeatId(station) == null)) continue;
            MCH_WeaponBase weapon = set.getCurrentWeapon();
            if (kind(vehicle, mount, weapon) != preferred || !eligible(vehicle, rider, target, set, preferred, enabled)) continue;
            String state = aimAndUse(vehicle, rider, target, mount, set, index, preferred);
            if (!state.startsWith("blocked") && !state.startsWith("outside") && !state.startsWith("no arc")) return state;
            rejection = state;
         }
      }
      return rejection;
   }

   private static boolean validTarget(MCH_EntityBaseVehicle vehicle, EntityLivingBase contact, Entity target) {
      return contact != null && contact.isEntityAlive() && contact.worldObj == vehicle.worldObj && target != vehicle
            && !target.isDead && !vehicle.isMountedEntity(contact);
   }

   private static boolean eligible(MCH_EntityBaseVehicle vehicle, Entity rider, Entity target, MCH_WeaponSet set,
                                   int kind, int enabled) {
      if ((kind & enabled) == 0 || set.getAmmoNumMax() > 0 && set.getAmmoNum() == 0 && set.getRestAllAmmoNum() == 0) return false;
      MCH_WeaponInfo info = set.getInfo();
      double range = kind == GUIDED ? Math.min(info.maxLockOnRange, info.maxEngagementRange > 0
            ? info.maxEngagementRange : info.maxLockOnRange) : info.maxTravelDistance;
      if (range > 0 && vehicle.getDistanceSqToEntity(target) > range * range) return false;
      if (kind == GUIDED) {
         MCH_WeaponGuidanceSystem seeker = ((MCH_WeaponEntitySeeker)set.getCurrentWeapon()).getGuidanceSystem();
         return seeker.canLockEntity(rider, target);
      }
      return true;
   }

   private static boolean artillery(MCH_EntityBaseVehicle vehicle) {
      return "artillery".equals(MCH_GroundVehicleApi.crewType(vehicle));
   }

   private static int kind(MCH_EntityBaseVehicle vehicle, MCH_BaseVehicleInfo.Weapon mount, MCH_WeaponBase weapon) {
      MCH_WeaponInfo info = weapon.getInfo();
      if (info == null || info.power <= 0 && info.explosion <= 0) return 0;
      if (weapon instanceof MCH_WeaponAAMissile || weapon instanceof MCH_WeaponATMissile) return GUIDED;
      if (!MCH_LaserBallistics.isBallisticWeapon(weapon)) return 0;
      return artillery(vehicle) && info.gravity < 0 && mount.minPitch < -40 && info.explosion > 0 ? INDIRECT : DIRECT;
   }

   private static String aimAndUse(MCH_EntityBaseVehicle vehicle, EntityLivingBase rider, Entity target,
                                   MCH_BaseVehicleInfo.Weapon mount, MCH_WeaponSet set, int index, int kind) {
      MCH_WeaponBase weapon = set.getCurrentWeapon();
      Vec3 point = Vec3.createVectorHelper(target.posX, (target.boundingBox.minY + target.boundingBox.maxY) * .5, target.posZ);
      Vec3 muzzle = weapon.getShotPos(vehicle).addVector(vehicle.posX, vehicle.posY, vehicle.posZ);
      double dx = point.xCoord - muzzle.xCoord, dy = point.yCoord - muzzle.yCoord, dz = point.zCoord - muzzle.zCoord;
      float yaw = wrap((float)Math.toDegrees(Math.atan2(-dx, dz)) - weapon.fixRotationYaw);
      float pitch = (float)-Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))) - weapon.fixRotationPitch;
      // Fixed-axis turret types already use the operator's look as their native orientation when firing.
      boolean riderAligned = vehicle instanceof MCH_EntityTurret && (mount.minYaw == 0 || mount.maxYaw == 0);
      float heading = vehicle.getRotYaw();
      float turret = mount.turret
            ? wrap((vehicle.getRiddenByEntity() == rider ? yaw : vehicle.getLastRiderYaw()) - heading) : 0;
      float yawInMount = wrap(yaw - heading - mount.defaultYaw - turret);
      if (!riderAligned && (yawInMount < mount.minYaw - 2 || yawInMount > mount.maxYaw + 2)) return "outside yaw " + weapon.name;
      if (kind == INDIRECT) {
         pitch = artilleryPitch(vehicle, weapon, index, point, muzzle, mount);
         if (!Float.isFinite(pitch)) return "no arc " + weapon.name;
      } else if (!MCH_SightTrace.visible(vehicle.worldObj, muzzle, point)) {
         return "blocked sight " + weapon.name;
      }
      float pitchInMount = wrap(pitch - vehicle.getRotPitch());
      if (!riderAligned && (pitchInMount < mount.minPitch - 2 || pitchInMount > mount.maxPitch + 2)) {
         return "outside pitch " + weapon.name;
      }
      if (vehicle.getCurrentWeaponID(rider) != index) vehicle.switchWeapon(rider, index);
      rider.rotationYaw = rider.rotationYawHead = yaw;
      rider.rotationPitch = pitch;
      float tolerance = kind == INDIRECT ? .8F : 2.0F;
      if (!riderAligned && (Math.abs(wrap(yaw - vehicle.rotationYaw - set.rotationYaw)) > tolerance
            || Math.abs(wrap(pitch - vehicle.rotationPitch - set.rotationPitch)) > tolerance)) return "aiming " + weapon.name;
      if (set.getAmmoNumMax() > 0 && set.getAmmoNum() <= 0) {
         if (set.getRestAllAmmoNum() > 0 && !set.isInPreparation()) set.reload();
         return "reloading " + weapon.name;
      }
      MCH_WeaponParam shot = new MCH_WeaponParam();
      if (kind == GUIDED) {
         MCH_WeaponEntitySeeker seeker = (MCH_WeaponEntitySeeker)weapon;
         if (!MCH_TargetingServer.updateCrewLock(rider, seeker, target)) return "acquiring " + weapon.name;
         shot.option1 = target.getEntityId();
         shot.option2 = weapon.getCurrentMode();
      }
      if (!set.canUse()) return "cooldown " + weapon.name;
      shot.entity = vehicle;
      shot.user = rider;
      shot.setPosition(vehicle.posX, vehicle.posY, vehicle.posZ);
      return (vehicle.useCurrentWeapon(shot) ? "fired " : "native trigger rejected ") + weapon.name;
   }

   private static float artilleryPitch(MCH_EntityBaseVehicle vehicle, MCH_WeaponBase weapon, int index, Vec3 point,
                                       Vec3 muzzle, MCH_BaseVehicleInfo.Weapon mount) {
      Map<Integer, Arc> byWeapon = ARCS.computeIfAbsent(vehicle, ignored -> new HashMap<>());
      Arc arc = byWeapon.computeIfAbsent(index, ignored -> new Arc());
      int tick = vehicle.getCountOnUpdate();
      if (arc.point == null || tick - arc.tick >= 12 || arc.point.squareDistanceTo(point) > 2.25
            || arc.muzzle.squareDistanceTo(muzzle) > 1.0) {
         arc.point = point;
         arc.muzzle = muzzle;
         arc.tick = tick;
         arc.pitch = MCH_LaserBallistics.solveArc(weapon, vehicle, muzzle, point, mount.minPitch, mount.maxPitch);
      }
      return arc.pitch;
   }

   private static float wrap(float angle) {
      return MathHelper.wrapAngleTo180_float(angle);
   }

   private static final class Arc {
      int tick;
      Vec3 point, muzzle;
      float pitch;
   }
}
