package mcheli.weapon;

import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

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
        double speed = MCH_EntityBaseBullet.initialMotionSpeed(launch);
        if (weapon.getInfo().speedDependsAircraft) {
            speed += Math.sqrt(vehicle.motionX * vehicle.motionX + vehicle.motionY * vehicle.motionY + vehicle.motionZ * vehicle.motionZ);
        }
        speed *= MCH_EntityBaseBullet.straightFlightStep(weapon.getInfo());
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
        double speed = MCH_EntityBaseBullet.initialMotionSpeed(launch), factor = MCH_EntityBaseBullet.straightFlightStep(info);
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
            if(MCH_EntityBaseBullet.appliesSpeedFactor(info, tick + 1)) {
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

    /** Horizontal distance from the muzzle to terrain contact, timed burst or payload release. */
    public static double predictImpactRange(MCH_WeaponBase weapon, MCH_WeaponParam params) {
        MCH_WeaponInfo info = weapon.getInfo();
        Entity launcher = params.entity;
        if (info == null || launcher == null) return -1;
        boolean straight = isBallisticWeapon(weapon);
        boolean dispenser = weapon instanceof MCH_WeaponDispenser;
        boolean bomb = weapon instanceof MCH_WeaponBomb;
        boolean tv = weapon instanceof MCH_WeaponTvMissile;
        if (!straight && !dispenser && !bomb && !tv) return -1;
        if ((tv && (params.option1 == 0 || info.laserGuidance)) || (bomb && info.destruct)) return -1;

        Vec3 muzzle = weapon.getShotPos(launcher).addVector(params.posX, params.posY, params.posZ);
        params.setPosition(muzzle.xCoord, muzzle.yCoord, muzzle.zCoord);
        Vec3 direction = weapon.getLaunchDirection(params);
        double launch = weapon.getEffectiveLaunchAcceleration();
        if (tv) {
            MCH_WeaponTvMissile missile = (MCH_WeaponTvMissile)weapon;
            missile.prepareMissileAngles(params);
            direction = missile.getMissileDirection(params.rotYaw, params.rotPitch);
            launch = missile.getMissileLaunchAcceleration(params.option1);
        }
        double acceleration = MCH_EntityBaseBullet.initialMotionSpeed(launch);
        double length = direction.lengthVector();
        Vec3 velocity = Vec3.createVectorHelper(direction.xCoord * acceleration / length,
                direction.yCoord * acceleration / length, direction.zCoord * acceleration / length);
        Vec3 position = weapon.getStraightProjectileSpawn(params, direction);
        if (dispenser) {
            velocity = ((MCH_WeaponDispenser)weapon).getDispensedVelocity(launcher, direction, acceleration);
            position = position.addVector(velocity.xCoord * 0.5D, velocity.yCoord * 0.5D, velocity.zCoord * 0.5D);
        } else if (bomb) {
            velocity = Vec3.createVectorHelper(launcher.motionX, launcher.motionY, launcher.motionZ);
        }
        if (info.speedDependsAircraft && launcher instanceof MCH_EntityBaseVehicle) {
            acceleration += Math.sqrt(launcher.motionX * launcher.motionX + launcher.motionY * launcher.motionY
                    + launcher.motionZ * launcher.motionZ);
            double speed = velocity.lengthVector();
            if (speed < 1.0E-9D) return -1;
            velocity.xCoord = velocity.xCoord * acceleration / speed;
            velocity.yCoord = velocity.yCoord * acceleration / speed;
            velocity.zCoord = velocity.zCoord * acceleration / speed;
        }

        double step = straight ? MCH_EntityBaseBullet.straightFlightStep(info) : 1.0D;
        Vec3 spawn = position;
        double maxRangeSq = (double)info.maxTravelDistance * info.maxTravelDistance;
        boolean rocket = weapon instanceof MCH_WeaponRocket;
        int[] piercing = {rocket && params.option1 == 0 && weapon.numMode > 1 ? 0 : weapon.piercing};
        float explosion = weapon instanceof MCH_WeaponMachineGun2 && info.modeNum >= 2 && params.option1 == 0
                ? -weapon.explosionPower : weapon.explosionPower;
        int releaseTick = (rocket || dispenser || bomb || tv) && info.bomblet > 0 ? info.bombletSTime : 0;
        int impactFuse = 0;
        for (int tick = 1; tick < info.maxProjectileTicks; ++tick) {
            if (!MCH_SightTrace.finite(position) || !MCH_SightTrace.finite(velocity) || position.yCoord < 0
                    || horizontalDistanceSq(spawn, position) >= maxRangeSq) return -1;
            if ((impactFuse > 0 && --impactFuse == 0) || (info.timeFuse > 0 && tick > info.timeFuse)) {
                return Math.sqrt(horizontalDistanceSq(muzzle, position));
            }
            if (info.explosionAltitude > 0 && altitudeFuseTriggered(weapon, position, info.explosionAltitude)) {
                return Math.sqrt(horizontalDistanceSq(muzzle, position));
            }

            // The dispenser advances its position at spawn and updates its bounding box after moving.
            boolean inWater = applyWaterCurrent(weapon.worldObj, dispenser && tick == 1 ? muzzle : position, velocity);
            if (!inWater && MCH_EntityBaseBullet.appliesSpeedFactor(info, tick)) {
                double speed = velocity.lengthVector();
                if (speed > 0.0D) {
                    velocity.xCoord += velocity.xCoord / speed * info.speedFactor;
                    velocity.yCoord += velocity.yCoord / speed * info.speedFactor;
                    velocity.zCoord += velocity.zCoord / speed * info.speedFactor;
                    acceleration += info.speedFactor;
                }
            }
            velocity.yCoord += inWater ? info.gravityInWater : info.gravity;

            Vec3 from = position;
            Vec3 next = position.addVector(velocity.xCoord * step, velocity.yCoord * step, velocity.zCoord * step);
            MCH_SightTrace.Result segment;
            if (info.delayFuse > 0) {
                segment = MCH_SightTrace.projectile(weapon.worldObj, from, next, null);
                if (segment.hit != null) {
                    if (impactFuse == 0) impactFuse = info.delayFuse;
                    next = bounce(from, velocity, segment.hit.sideHit, info.bound, step);
                }
            } else {
                segment = MCH_SightTrace.visitProjectileBlocks(weapon.worldObj, from, next, hit -> {
                    if (MCH_SightTrace.passesProjectileCover(weapon.worldObj, hit, null)) return true;
                    if (dispenser || piercing[0] <= 0
                            || MCH_SightTrace.stopsPiercing(weapon.worldObj, hit, launcher, from.xCoord, from.yCoord, from.zCoord)) {
                        return false;
                    }
                    piercing[0] = explosion > 0.0F ? piercing[0] - 1 : 0;
                    return true;
                });
                if (segment.hit != null) return Math.sqrt(horizontalDistanceSq(muzzle, segment.hit.hitVec));
            }
            if (!segment.complete) return -1;
            position = next;
            if (tick == releaseTick) return Math.sqrt(horizontalDistanceSq(muzzle, position));

            double drag = MCH_EntityBaseBullet.horizontalDrag(bomb, dispenser, acceleration);
            velocity.xCoord *= drag;
            velocity.zCoord *= drag;
            if (inWater && (bomb || dispenser)) {
                velocity.xCoord *= info.velocityInWater;
                velocity.yCoord *= info.velocityInWater;
                velocity.zCoord *= info.velocityInWater;
            }
        }
        return -1;
    }

    private static double horizontalDistanceSq(Vec3 start, Vec3 end) {
        double dx = end.xCoord - start.xCoord, dz = end.zCoord - start.zCoord;
        return dx * dx + dz * dz;
    }

    private static boolean altitudeFuseTriggered(MCH_WeaponBase weapon, Vec3 pos, int altitude) {
        int x = (int)(pos.xCoord + 0.5D), y = (int)(pos.yCoord + 0.5D), z = (int)(pos.zCoord + 0.5D);
        return y >= 0 && y < weapon.worldObj.getActualHeight()
                && weapon.worldObj.checkChunksExist(x - 1, y, z - 1, x + 1, y, z + 1)
                && MCH_Lib.getBlockY(weapon.worldObj, pos, 3, -altitude, true) != Blocks.air;
    }

    private static boolean applyWaterCurrent(World world, Vec3 pos, Vec3 velocity) {
        // Match Entity.handleWaterMovement's one-block box and World.handleMaterialAcceleration's scan.
        int minX = MathHelper.floor_double(pos.xCoord - 0.499D), maxX = MathHelper.floor_double(pos.xCoord + 1.499D);
        int minY = MathHelper.floor_double(pos.yCoord + 0.4000000059604645D + 0.001D);
        int maxY = MathHelper.floor_double(pos.yCoord + 2.0D - 0.4000000059604645D - 0.001D);
        int minZ = MathHelper.floor_double(pos.zCoord - 0.499D), maxZ = MathHelper.floor_double(pos.zCoord + 1.499D);
        if (!world.checkChunksExist(minX, minY, minZ, maxX, maxY, maxZ)) return false;

        boolean wet = false;
        Vec3 flow = null;
        for (int x = minX; x < maxX; ++x) {
            for (int y = minY; y < maxY; ++y) {
                for (int z = minZ; z < maxZ; ++z) {
                    Block block = world.getBlock(x, y, z);
                    if (block.getMaterial() != Material.water
                            || maxY < (float)(y + 1) - BlockLiquid.getLiquidHeightPercent(world.getBlockMetadata(x, y, z))) continue;
                    wet = true;
                    if ((block == Blocks.water || block == Blocks.flowing_water)
                            && world.checkChunksExist(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1)) {
                        if (flow == null) flow = Vec3.createVectorHelper(0, 0, 0);
                        // The vanilla liquid callback accumulates flow without consulting the entity.
                        block.velocityToAddToEntity(world, x, y, z, null, flow);
                    }
                }
            }
        }
        if (flow != null) {
            Vec3 current = flow.normalize();
            velocity.xCoord += current.xCoord * 0.014D;
            velocity.yCoord += current.yCoord * 0.014D;
            velocity.zCoord += current.zCoord * 0.014D;
        }
        return wet;
    }

    private static Vec3 bounce(Vec3 from, Vec3 velocity, int side, float bound, double step) {
        // Match boundBullet: side faces can advance the position when already moving away.
        double x = 0, z = 0;
        switch (side) {
            case 0:
            case 1:
                if (hitsFace(velocity.yCoord, side)) velocity.yCoord *= -bound;
                break;
            case 2:
            case 3:
                if (hitsFace(velocity.zCoord, side)) velocity.zCoord *= -bound;
                else z = velocity.zCoord;
                break;
            case 4:
            case 5:
                if (hitsFace(velocity.xCoord, side)) velocity.xCoord *= -bound;
                else x = velocity.xCoord;
                break;
            default:
                break;
        }
        return from.addVector(x + velocity.xCoord * step, velocity.yCoord * step, z + velocity.zCoord * step);
    }

    private static boolean hitsFace(double motion, int side) {
        return (side & 1) == 0 ? motion > 0.0D : motion < 0.0D;
    }
}
