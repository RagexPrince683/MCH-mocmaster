package mcheli.weapon;

import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import net.minecraft.entity.Entity;
import net.minecraft.util.Vec3;

/** One-shot elevation solution using the projectile's discrete update order, without target lead. */
public final class MCH_LaserBallistics {
    private MCH_LaserBallistics() {}

    public static boolean supported(MCH_WeaponBase weapon) {
        return isBallisticWeapon(weapon) && weapon.getInfo() != null && weapon.getInfo().laserRangefinding;
    }

    public static boolean isBallisticWeapon(MCH_WeaponBase weapon) {
        return weapon instanceof MCH_WeaponMachineGun1 || weapon instanceof MCH_WeaponMachineGun2
                || weapon instanceof MCH_WeaponRocket;
    }

    public static float solve(MCH_WeaponBase weapon, Entity user, Vec3 target) {
        if(!supported(weapon)) return Float.NaN;
        MCH_EntityBaseVehicle vehicle = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(user);
        if(vehicle == null || vehicle.getAcInfo() == null) return Float.NaN;
        MCH_BaseVehicleInfo.Weapon mount = vehicle.getAcInfo().getWeaponById(vehicle.getCurrentWeaponID(user));
        if(mount == null) return Float.NaN;
        Vec3 muzzle = weapon.getShotPos(vehicle).addVector(vehicle.posX, vehicle.posY, vehicle.posZ);
        double dx = target.xCoord - muzzle.xCoord, dz = target.zCoord - muzzle.zCoord;
        double distance = Math.sqrt(dx * dx + dz * dz), height = target.yCoord - muzzle.yCoord;
        if(distance < 1 || distance > weapon.getInfo().maxTravelDistance) return Float.NaN;
        double min = Math.max(-89, vehicle.getRotPitch() + mount.minPitch + weapon.fixRotationPitch);
        double max = Math.min(89, vehicle.getRotPitch() + mount.maxPitch + weapon.fixRotationPitch);
        // Search from the direct sight toward higher elevation; choose the first (low-arc) solution.
        double direct = -Math.toDegrees(Math.atan2(height, distance));
        double lower = Math.min(max, direct), previousPitch = lower;
        double previous = heightAt(weapon, vehicle, distance, previousPitch) - height;
        if(!Double.isFinite(previous)) return Float.NaN;
        for(double pitch = lower - 0.5D; pitch >= min - 0.5D; pitch -= 0.5D) {
            double currentPitch = Math.max(min, pitch);
            double error = heightAt(weapon, vehicle, distance, currentPitch) - height;
            if(Double.isFinite(error) && error >= 0 && previous <= 0) {
                double lo = currentPitch, hi = previousPitch;
                for(int i = 0; i < 30; ++i) {
                    double mid = (lo + hi) * 0.5D;
                    if(heightAt(weapon, vehicle, distance, mid) - height >= 0) lo = mid; else hi = mid;
                }
                return (float)((lo + hi) * 0.5D - weapon.fixRotationPitch);
            }
            previous = error; previousPitch = currentPitch;
            if(currentPitch == min) break;
        }
        return Float.NaN;
    }

    /** Estimates flight time for a direct-fire lead from the native launch velocity. */
    public static double directFlightEstimate(MCH_WeaponBase weapon, MCH_EntityBaseVehicle vehicle, Vec3 muzzle, Vec3 target) {
        double launch = weapon.getEffectiveLaunchAcceleration();
        double speed = Math.min(3.9D, launch);
        if (weapon.getInfo().speedDependsAircraft) {
            speed += Math.sqrt(vehicle.motionX * vehicle.motionX + vehicle.motionY * vehicle.motionY + vehicle.motionZ * vehicle.motionZ);
        }
        speed *= launch > 4 ? launch / 4 : 1;
        return Math.sqrt(muzzle.squareDistanceTo(target)) / Math.max(.01, speed);
    }

    /** Refine the direct sight angle into a low trajectory using the native projectile integrator. */
    public static float solveDirect(MCH_WeaponBase weapon, MCH_EntityBaseVehicle vehicle, Vec3 muzzle, Vec3 target) {
        double distance = Math.hypot(target.xCoord - muzzle.xCoord, target.zCoord - muzzle.zCoord);
        double height = target.yCoord - muzzle.yCoord;
        double pitch = -Math.toDegrees(Math.atan2(height, distance));
        if (distance < .1) return (float)(pitch - weapon.fixRotationPitch);
        for (int iteration = 0; iteration < 8; iteration++) {
            double error = heightAt(weapon, vehicle, distance, pitch) - height;
            if (!Double.isFinite(error)) break;
            if (Math.abs(error) < .05) return (float)(pitch - weapon.fixRotationPitch);
            double next = Math.max(-89, Math.min(89, pitch + Math.toDegrees(Math.atan2(error, distance))));
            if (next == pitch) break;
            pitch = next;
        }
        return Float.NaN;
    }

    public static boolean clearDirectPath(MCH_WeaponBase weapon, MCH_EntityBaseVehicle vehicle, Vec3 muzzle, Vec3 target,
                                          float pitch) {
        double distance = Math.hypot(target.xCoord - muzzle.xCoord, target.zCoord - muzzle.zCoord);
        return distance < .1 ? MCH_SightTrace.clearGroundShot(weapon.worldObj, muzzle, target)
                : Double.isFinite(heightAt(weapon, vehicle, distance, pitch + weapon.fixRotationPitch, muzzle, target));
    }

    public static double heightAt(MCH_WeaponBase weapon, MCH_EntityBaseVehicle vehicle, double distance, double pitch) {
        return heightAt(weapon, vehicle, distance, pitch, null, null);
    }

    /** Find a clear low or high arc within the physical weapon mount's elevation limits. */
    public static float solveArc(MCH_WeaponBase weapon, MCH_EntityBaseVehicle vehicle, Vec3 muzzle, Vec3 target,
                                 float minPitch, float maxPitch) {
        if (!isBallisticWeapon(weapon) || weapon.getInfo().gravity >= 0) return Float.NaN;
        double horizontal = Math.hypot(target.xCoord - muzzle.xCoord, target.zCoord - muzzle.zCoord);
        double height = target.yCoord - muzzle.yCoord;
        if (horizontal < 2 || horizontal > weapon.getInfo().maxTravelDistance) return Float.NaN;
        double offset = vehicle.getRotPitch() + weapon.fixRotationPitch;
        double min = Math.max(-89, minPitch + offset);
        double max = Math.min(89, maxPitch + offset);
        if (min > max) return Float.NaN;
        double previousPitch = Math.min(max, -Math.toDegrees(Math.atan2(height, horizontal)));
        if (previousPitch < min) return Float.NaN;
        double previous = heightAt(weapon, vehicle, horizontal, previousPitch) - height;
        while (previousPitch > min) {
            double pitch = Math.max(min, previousPitch - 3);
            double error = heightAt(weapon, vehicle, horizontal, pitch) - height;
            if (Double.isFinite(previous) && Double.isFinite(error) && ((previous < 0) != (error < 0))) {
                double lo = pitch, hi = previousPitch;
                for (int i = 0; i < 12; i++) {
                    double mid = (lo + hi) * .5;
                    double at = heightAt(weapon, vehicle, horizontal, mid) - height;
                    if ((at < 0) == (error < 0)) lo = mid;
                    else hi = mid;
                }
                double aim = (lo + hi) * .5;
                if (Double.isFinite(heightAt(weapon, vehicle, horizontal, aim, muzzle, target))) {
                    return (float)(aim - weapon.fixRotationPitch);
                }
            }
            previous = error;
            previousPitch = pitch;
        }
        return Float.NaN;
    }

    private static double heightAt(MCH_WeaponBase weapon, MCH_EntityBaseVehicle vehicle, double distance,
                                   double pitch, Vec3 muzzle, Vec3 target) {
        MCH_WeaponInfo info = weapon.getInfo();
        double launch = weapon.getEffectiveLaunchAcceleration();
        if(launch <= 0) return Double.NaN;
        double speed = Math.min(3.9D, launch), factor = launch > 4 ? launch / 4 : 1;
        boolean bullet = weapon instanceof MCH_WeaponMachineGun1 || weapon instanceof MCH_WeaponMachineGun2;
        double radians = Math.toRadians(pitch), vx = Math.cos(radians) * speed, vy = -Math.sin(radians) * speed;
        // Guns advance half a velocity step at spawn; rockets start at the muzzle.
        double x = bullet ? vx * 0.5D : 0, y = bullet ? vy * 0.5D : 0;
        if(info.speedDependsAircraft) {
            double inherited = Math.sqrt(vehicle.motionX * vehicle.motionX + vehicle.motionY * vehicle.motionY + vehicle.motionZ * vehicle.motionZ);
            vx *= (speed + inherited) / speed; vy *= (speed + inherited) / speed;
        }
        double ux = target == null ? 0 : (target.xCoord - muzzle.xCoord) / distance;
        double uz = target == null ? 0 : (target.zCoord - muzzle.zCoord) / distance;
        Vec3 from = muzzle == null ? null : muzzle.addVector(ux * x, y, uz * x);
        int piercing = weapon.piercing;
        int limit = Math.min(info.maxProjectileTicks - 1, info.timeFuse > 0 ? info.timeFuse : info.maxProjectileTicks - 1);
        for(int tick = 0; tick < limit; ++tick) {
            if(tick + 1 > info.speedFactorStartTick && tick + 1 < info.speedFactorEndTick) {
                double v = Math.sqrt(vx * vx + vy * vy);
                if(v > 0) { vx += vx / v * info.speedFactor; vy += vy / v * info.speedFactor; }
            }
            vy += info.gravity;
            if (x >= info.maxTravelDistance) return Double.NaN;
            double nextX = x + vx * factor, nextY = y + vy * factor;
            if(nextX <= x || !Double.isFinite(nextY) || nextY < -65536) return Double.NaN;
            boolean arrived = nextX >= distance;
            if(arrived) {
                nextY = y + (nextY - y) * (distance - x) / (nextX - x);
                nextX = distance;
            }
            if (muzzle != null) {
                if (nextX > info.maxTravelDistance) return Double.NaN;
                Vec3 to = muzzle.addVector(ux * nextX, nextY, uz * nextX);
                MCH_SightTrace.Result segment = MCH_SightTrace.projectile(weapon.worldObj, from, to, null);
                if (!segment.complete) return Double.NaN;
                if (segment.hit != null) {
                    piercing = blockPiercing(weapon, vehicle, info, piercing, from, segment);
                    if (piercing < 0) return Double.NaN;
                }
                from = to;
            }
            if (arrived) return nextY;
            x = nextX; y = nextY;
        }
        return Double.NaN;
    }

    private static int blockPiercing(MCH_WeaponBase weapon, Entity source, MCH_WeaponInfo info, int remaining,
                                     Vec3 from, MCH_SightTrace.Result hit) {
        if (remaining <= 0 || info.delayFuse > 0
                || MCH_SightTrace.stopsPiercing(weapon.worldObj, hit.hit, source, from.xCoord, from.yCoord, from.zCoord)) {
            return -1;
        }
        // The native non-explosive block impact consumes its remaining piercing budget at this impact.
        return weapon.explosionPower > 0 ? remaining - 1 : 0;
    }

    /** Existing mortar instrument: horizontal impact distance, with a same-height fallback. */
    public static double predictImpactRange(MCH_WeaponBase weapon, MCH_WeaponParam params) {
        MCH_WeaponInfo info = weapon.getInfo();
        if(info == null || info.gravity >= 0 || params.entity == null) return -1;
        Vec3 offset = weapon.getShotPos(params.entity);
        Vec3 position = offset.addVector(params.posX, params.posY, params.posZ);
        Vec3 origin = Vec3.createVectorHelper(position.xCoord, position.yCoord, position.zCoord);
        double launch = weapon.getEffectiveLaunchAcceleration(), speed = Math.min(3.9D, launch);
        if(speed <= 0) return -1;
        double factor = (weapon instanceof MCH_WeaponMachineGun1 || weapon instanceof MCH_WeaponMachineGun2 || weapon instanceof MCH_WeaponRocket)
                && launch > 4 ? launch / 4 : 1;
        Vec3 direction = MCH_SightTrace.direction(params.rotYaw, params.rotPitch);
        double vx = direction.xCoord * speed, vy = direction.yCoord * speed, vz = direction.zCoord * speed;
        if(vy <= 0) return -1;
        if(weapon instanceof MCH_WeaponMachineGun1 || weapon instanceof MCH_WeaponMachineGun2)
            position = position.addVector(vx * 0.5D, vy * 0.5D, vz * 0.5D);
        if(info.speedDependsAircraft) {
            Entity vehicle = params.entity;
            double inherited = Math.sqrt(vehicle.motionX * vehicle.motionX + vehicle.motionY * vehicle.motionY + vehicle.motionZ * vehicle.motionZ);
            vx *= (speed + inherited) / speed; vy *= (speed + inherited) / speed; vz *= (speed + inherited) / speed;
        }
        int piercing = weapon.piercing;
        int limit = Math.min(info.maxProjectileTicks - 1, info.timeFuse > 0 ? info.timeFuse : info.maxProjectileTicks - 1);
        for(int tick = 0; tick < limit; ++tick) {
            if(tick + 1 > info.speedFactorStartTick && tick + 1 < info.speedFactorEndTick) {
                double velocity = Math.sqrt(vx * vx + vy * vy + vz * vz);
                if(velocity > 0) { vx += vx / velocity * info.speedFactor; vy += vy / velocity * info.speedFactor; vz += vz / velocity * info.speedFactor; }
            }
            vy += info.gravity;
            Vec3 next = position.addVector(vx * factor, vy * factor, vz * factor);
            MCH_SightTrace.Result result = MCH_SightTrace.projectile(weapon.worldObj, position, next, null);
            if (!result.complete) return -1;
            Vec3 impact = null;
            if (result.hit != null) {
                piercing = blockPiercing(weapon, params.user == null ? params.entity : params.user, info, piercing, position, result);
                if (piercing < 0) impact = result.hit.hitVec;
            }
            if(impact == null && next.yCoord <= origin.yCoord) {
                double t = (origin.yCoord - position.yCoord) / (next.yCoord - position.yCoord);
                impact = position.addVector((next.xCoord - position.xCoord) * t, (next.yCoord - position.yCoord) * t, (next.zCoord - position.zCoord) * t);
            }
            if(impact != null) {
                double dx = impact.xCoord - origin.xCoord, dz = impact.zCoord - origin.zCoord;
                return Math.sqrt(dx * dx + dz * dz);
            }
            if(origin.squareDistanceTo(next) > info.maxTravelDistance * info.maxTravelDistance) return -1;
            position = next;
        }
        return -1;
    }
}
