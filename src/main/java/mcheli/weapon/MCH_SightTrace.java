package mcheli.weapon;

import mcheli.MCH_Config;
import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_BaseVehicleBoundingBox;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_SeatInfo;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.function.Predicate;

/** World-space sensor traces. Never generates chunks or treats missing terrain as air. */
public final class MCH_SightTrace {
    public static final double MAX_RANGE = 16384.0D;

    public static final class Result {
        public final MovingObjectPosition hit;
        public final boolean complete;
        public final Vec3 end;
        Result(MovingObjectPosition hit, boolean complete, Vec3 end) {
            this.hit = hit;
            this.complete = complete;
            this.end = end;
        }
    }

    private MCH_SightTrace() {}

    public static Vec3 eye(Entity entity) {
        // Client players store an eye-height yOffset in posY; server players do not.
        return Vec3.createVectorHelper(entity.posX, entity.posY - entity.yOffset + entity.getEyeHeight(), entity.posZ);
    }

    public static Vec3 sensor(Entity user) {
        MCH_EntityBaseVehicle vehicle = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(user);
        if(vehicle == null || vehicle.getAcInfo() == null) return eye(user);
        MCH_BaseVehicleInfo.CameraPosition camera = vehicle.getCameraPosInfo(user);
        if(camera == null || camera.pos == null) return eye(user);
        MCH_SeatInfo seat = vehicle.getSeatInfo(user);
        Vec3 offset = !camera.hullRelative && seat != null && seat.rotSeat ? vehicle.calcOnTurretPos(camera.pos)
                : MCH_Lib.RotVec3(camera.pos, -vehicle.getRotYaw(), -vehicle.getRotPitch(), -vehicle.getRotRoll());
        return offset.addVector(vehicle.posX, vehicle.posY, vehicle.posZ);
    }

    public static Vec3 direction(float yaw, float pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return Vec3.createVectorHelper(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
    }

    public static Vec3 end(Vec3 origin, float yaw, float pitch, double range) {
        Vec3 direction = direction(yaw, pitch);
        return origin.addVector(direction.xCoord * range, direction.yCoord * range, direction.zCoord * range);
    }

    public static Result blocks(World world, Vec3 from, Vec3 to, boolean liquids, boolean ignoreNoBox) {
        return trace(world, from, to, liquids, ignoreNoBox, false);
    }

    /** Optical sight through transparent cover keeps actual solid collision shapes. */
    public static boolean optical(World world, Vec3 from, Vec3 to) {
        Result result = trace(world, from, to, false, true, true);
        return result.complete && result.hit == null;
    }

    /** Direct ground crew fire follows the native projectile's breakable-block allowance. */
    public static boolean clearGroundShot(World world, Vec3 from, Vec3 to) {
        Result result = projectile(world, from, to, null);
        return result.complete && result.hit == null;
    }

    private static Result trace(World world, Vec3 from, Vec3 to, boolean liquids, boolean ignoreNoBox, boolean optical) {
        return trace(world, from, to, liquids, ignoreNoBox, optical, false, null);
    }

    /** A null breaker projects the path without modifying terrain. */
    public static Result projectile(World world, Vec3 from, Vec3 to, Predicate<MovingObjectPosition> breaker) {
        return visitProjectileBlocks(world, from, to, hit -> passesProjectileCover(world, hit, breaker));
    }

    /** The visitor returns true to keep sweeping past this block. */
    static Result visitProjectileBlocks(World world, Vec3 from, Vec3 to, Predicate<MovingObjectPosition> visitor) {
        return trace(world, from, to, false, false, false, true, visitor);
    }

    static boolean passesProjectileCover(World world, MovingObjectPosition hit, Predicate<MovingObjectPosition> breaker) {
        Block block = world.getBlock(hit.blockX, hit.blockY, hit.blockZ);
        return world.isAirBlock(hit.blockX, hit.blockY, hit.blockZ)
                || (MCH_Config.bulletBreakableBlocks.contains(block) && (breaker == null || breaker.test(hit)))
                || lightCover(block);
    }

    private static Result trace(World world, Vec3 from, Vec3 to, boolean liquids, boolean ignoreNoBox, boolean optical,
                                boolean projectile, Predicate<MovingObjectPosition> visitor) {
        if(world == null || !finite(from) || !finite(to) || from.squareDistanceTo(to) > MAX_RANGE * MAX_RANGE)
            return new Result(null, false, from);
        double dx = to.xCoord - from.xCoord, dy = to.yCoord - from.yCoord, dz = to.zCoord - from.zCoord;
        int x = MathHelper.floor_double(from.xCoord), y = MathHelper.floor_double(from.yCoord), z = MathHelper.floor_double(from.zCoord);
        int sx = dx > 0 ? 1 : dx < 0 ? -1 : 0, sy = dy > 0 ? 1 : dy < 0 ? -1 : 0, sz = dz > 0 ? 1 : dz < 0 ? -1 : 0;
        double tx = boundary(from.xCoord, x, dx, sx), ty = boundary(from.yCoord, y, dy, sy), tz = boundary(from.zCoord, z, dz, sz);
        double t = 0.0D;
        int limit = 4 + (int)(Math.abs(dx) + Math.abs(dy) + Math.abs(dz));
        for(int i = 0; i < limit; ++i) {
            if(y >= 0 && y < world.getActualHeight()) {
                if(!world.getChunkProvider().chunkExists(x >> 4, z >> 4))
                    return new Result(null, false, from.addVector(dx * t, dy * t, dz * t));
                Block block = world.getBlock(x, y, z);
                // Connected collision shapes can inspect neighboring blocks even when the ray stays in this chunk.
                if ((optical || projectile) && block.getMaterial().blocksMovement() && !block.isOpaqueCube()
                        && ((x & 15) == 0 || (x & 15) == 15 || (z & 15) == 0 || (z & 15) == 15)
                        && !world.checkChunksExist(x - 1, y, z - 1, x + 1, y, z + 1)) {
                    return new Result(null, false, from.addVector(dx * t, dy * t, dz * t));
                }
                if ((!optical || blocksOpticalSight(block, world, x, y, z))
                        && (!projectile || !lightCover(block) || MCH_Config.bulletBreakableBlocks.contains(block))
                        && (!ignoreNoBox || block.getCollisionBoundingBoxFromPool(world, x, y, z) != null)
                        && block.canCollideCheck(world.getBlockMetadata(x, y, z), liquids)) {
                    MovingObjectPosition hit = block.collisionRayTrace(world, x, y, z, from, to);
                    if (hit != null && (!projectile || !visitor.test(hit))) return new Result(hit, true, hit.hitVec);
                }
            }
            t = Math.min(tx, Math.min(ty, tz));
            if(t > 1.0D) return new Result(null, true, to);
            // Step every tied axis so diagonal rays do not stall on voxel corners.
            if(tx <= t) { x += sx; tx += Math.abs(1.0D / dx); }
            if(ty <= t) { y += sy; ty += Math.abs(1.0D / dy); }
            if(tz <= t) { z += sz; tz += Math.abs(1.0D / dz); }
        }
        return new Result(null, false, from.addVector(dx * t, dy * t, dz * t));
    }

    private static boolean blocksOpticalSight(Block block, World world, int x, int y, int z) {
        Material material = block.getMaterial();
        return material != Material.glass && !lightCover(block) && (material == Material.leaves || block.isOpaqueCube() || !block.renderAsNormalBlock()
                || block.getLightOpacity(world, x, y, z) > 1);
    }

    static boolean stopsPiercing(World world, MovingObjectPosition hit, Entity source, double x, double y, double z) {
        Block block = world.getBlock(hit.blockX, hit.blockY, hit.blockZ);
        if (world.isAirBlock(hit.blockX, hit.blockY, hit.blockZ)) return false;
        float hardness = block.getBlockHardness(world, hit.blockX, hit.blockY, hit.blockZ);
        return hardness < 0F || hardness >= MCH_Config.PiercingBlockHardnessLimit.prmDouble
                || block.getExplosionResistance(source, world, hit.blockX, hit.blockY, hit.blockZ, x, y, z)
                   >= MCH_Config.PiercingBlockBlastResistanceLimit.prmDouble;
    }

    private static boolean lightCover(Block block) {
        if (MCH_Config.LightCoverPassThrough != null && !MCH_Config.LightCoverPassThrough.prmBool) return false;
        Material material = block.getMaterial();
        return material == Material.glass || material == Material.leaves || material == Material.plants
                || material == Material.vine;
    }

    private static double boundary(double pos, int cell, double delta, int sign) {
        return sign == 0 ? Double.POSITIVE_INFINITY : ((sign > 0 ? cell + 1.0D : cell) - pos) / delta;
    }

    public static boolean finite(Vec3 v) {
        return v != null && Double.isFinite(v.xCoord) && Double.isFinite(v.yCoord) && Double.isFinite(v.zCoord);
    }

    public static boolean visible(World world, Vec3 from, Vec3 to) {
        return optical(world, from, to);
    }

    /** Slant range to the nearest real block or collidable entity surface. */
    public static Result range(World world, Entity user, Vec3 from, Vec3 to) {
        Result blocks = blocks(world, from, to, true, false);
        Vec3 stop = blocks.end;
        double distance = Math.sqrt(from.squareDistanceTo(stop));
        int steps = Math.max(1, (int)Math.ceil(distance / 32.0D));
        MCH_EntityBaseVehicle vehicle = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(user);
        for(int i = 0; i < steps; ++i) {
            Vec3 a = interpolate(from, stop, (double)i / steps), b = interpolate(from, stop, (double)(i + 1) / steps);
            AxisAlignedBB bounds = AxisAlignedBB.getBoundingBox(Math.min(a.xCoord, b.xCoord), Math.min(a.yCoord, b.yCoord), Math.min(a.zCoord, b.zCoord),
                    Math.max(a.xCoord, b.xCoord), Math.max(a.yCoord, b.yCoord), Math.max(a.zCoord, b.zCoord)).expand(1, 1, 1);
            MovingObjectPosition nearest = null;
            double best = Double.MAX_VALUE;
            for(Object value : world.getEntitiesWithinAABBExcludingEntity(user, bounds)) {
                Entity entity = (Entity)value;
                if(entity.isDead || !entity.canBeCollidedWith() || entity == vehicle || entity == user.ridingEntity
                        || entity instanceof mcheli.aircraft.MCH_EntitySeat || entity instanceof MCH_EntityBaseBullet
                        || entity instanceof mcheli.aircraft.MCH_EntityHitBox && ((mcheli.aircraft.MCH_EntityHitBox)entity).parent == vehicle
                        || vehicle != null && vehicle.isMountedEntity(entity)) continue;
                MovingObjectPosition hit = entity.boundingBox instanceof MCH_BaseVehicleBoundingBox
                        ? ((MCH_BaseVehicleBoundingBox)entity.boundingBox).calculateInteractionIntercept(a, b)
                        : entity.boundingBox.calculateIntercept(a, b);
                if(hit != null && from.squareDistanceTo(hit.hitVec) < best) {
                    best = from.squareDistanceTo(hit.hitVec);
                    nearest = new MovingObjectPosition(entity, hit.hitVec);
                }
            }
            if(nearest != null) return new Result(nearest, true, nearest.hitVec);
        }
        return blocks;
    }

    private static Vec3 interpolate(Vec3 a, Vec3 b, double t) {
        return a.addVector((b.xCoord - a.xCoord) * t, (b.yCoord - a.yCoord) * t, (b.zCoord - a.zCoord) * t);
    }
}
