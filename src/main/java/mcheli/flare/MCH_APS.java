package mcheli.flare;

import java.util.List;
import cpw.mods.fml.common.network.NetworkRegistry;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.network.packets.PacketAPSEffect;
import mcheli.network.packets.PacketAPSState;
import mcheli.weapon.MCH_EntityBaseBullet;
import mcheli.weapon.MCH_SightTrace;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Server-owned hard-kill active protection for one vehicle. */
public class MCH_APS {
    public enum State { DISARMED, ARMING, READY, RELOADING, EMPTY }

    private static final int TOGGLE_COOLDOWN = 4;
    private static final double MIN_SPEED_SQ = 1.0E-6D;
    private static final double MAX_PREDICTION_TICKS = 80.0D;
    private final World worldObj;
    private final MCH_EntityBaseVehicle aircraft;
    private State state = State.DISARMED;
    private boolean armed;
    private int armingTimer;
    private int reloadTimer;
    private int ammoRemaining = -1;
    private boolean ammoChanged;
    private int lastToggleTick = Integer.MIN_VALUE;
    private long lastInterceptionTick = Long.MIN_VALUE;
    private int reloadTicks;
    private int armingTicks;
    private int range;
    private int ammoCapacity = -1;

    public MCH_APS(World world, MCH_EntityBaseVehicle aircraft) {
        this.worldObj = world;
        this.aircraft = aircraft;
    }

    public void configure(int reload, int wait, int detectionRange, int ammo) {
        if (worldObj.isRemote) return;
        reloadTicks = clamp(reload, 0, 12000);
        armingTicks = clamp(wait, 0, 12000);
        range = clamp(detectionRange, 1, 128);
        int newCapacity = ammo < 0 ? -1 : clamp(ammo, 0, 1024);
        if (ammoCapacity != newCapacity) {
            ammoCapacity = newCapacity;
            if (ammoRemaining < 0 || ammoRemaining > ammoCapacity) {
                ammoChanged |= ammoRemaining != ammoCapacity;
                ammoRemaining = ammoCapacity;
            }
        }
    }

    private int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }

    public boolean requestToggle(Entity requester) {
        if (worldObj.isRemote || !canToggle(requester)) return false;
        int now = aircraft.ticksExisted;
        if (lastToggleTick != Integer.MIN_VALUE && now - lastToggleTick < TOGGLE_COOLDOWN) return false;
        lastToggleTick = now;
        return armed ? disarm() : arm();
    }

    private boolean canToggle(Entity requester) {
        return aircraft.canUseAPS() && requester != null && requester == aircraft.getRiddenByEntity();
    }

    public boolean arm() {
        if (worldObj.isRemote || !aircraft.canUseAPS() || armed || ammoCapacity == 0) return false;
        armed = true;
        armingTimer = armingTicks;
        updateState();
        W_WorldFunc.MOD_playSoundEffect(worldObj, aircraft.posX, aircraft.posY, aircraft.posZ, "aps_activate", 10.0F, 1.0F);
        syncState();
        return true;
    }

    public boolean disarm() {
        if (worldObj.isRemote || !armed) return false;
        armed = false;
        armingTimer = 0;
        updateState();
        W_WorldFunc.MOD_playSoundEffect(worldObj, aircraft.posX, aircraft.posY, aircraft.posZ, "aps_deactivate", 10.0F, 1.0F);
        syncState();
        return true;
    }

    public void onUpdate() {
        if (worldObj.isRemote) {
            if (armingTimer > 0) --armingTimer;
            if (reloadTimer > 0) --reloadTimer;
            return;
        }
        if (!aircraft.canUseAPS()) {
            boolean wasActive = state != State.DISARMED;
            reset();
            if (wasActive || ammoChanged) syncState();
            return;
        }
        State old = state;
        int oldArming = armingTimer, oldReload = reloadTimer;
        if (armingTimer > 0) --armingTimer;
        if (reloadTimer > 0 && lastInterceptionTick != worldObj.getTotalWorldTime()) --reloadTimer;
        updateState();
        MCH_EntityBaseBullet threat = findBestThreat();
        if (threat != null && interceptThreat(threat)) return;
        if (ammoChanged || old != state || oldArming > 0 && armingTimer == 0 || oldReload > 0 && reloadTimer == 0) {
            syncState();
        }
    }

    private void updateState() {
        if (!armed) state = State.DISARMED;
        else if (!hasAmmo()) state = State.EMPTY;
        else if (armingTimer > 0) state = State.ARMING;
        else if (reloadTimer > 0) state = State.RELOADING;
        else state = State.READY;
    }

    public MCH_EntityBaseBullet findBestThreat() {
        if (!canEngage()) return null;
        Vec3 origin = getRangeOrigin();
        double extent = range + 1.0D;
        AxisAlignedBB search = AxisAlignedBB.getBoundingBox(origin.xCoord - extent, origin.yCoord - extent, origin.zCoord - extent,
                origin.xCoord + extent, origin.yCoord + extent, origin.zCoord + extent);
        List<?> threats = worldObj.getEntitiesWithinAABB(MCH_EntityBaseBullet.class, search);
        MCH_EntityBaseBullet best = null;
        double bestTime = Double.POSITIVE_INFINITY;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (Object candidate : threats) {
            MCH_EntityBaseBullet bullet = (MCH_EntityBaseBullet)candidate;
            Vec3 point = bulletPosition(bullet);
            double distance = origin.squareDistanceTo(point);
            if (!(distance <= range * range) || !isEligible(bullet)) continue;
            double time = predictThreat(bullet);
            if (!(time > 0.0D) || !hasLineOfSight(point)) continue;
            if (best == null || time < bestTime || time == bestTime && (distance < bestDistance
                    || distance == bestDistance && bullet.getEntityId() < best.getEntityId())) {
                best = bullet;
                bestTime = time;
                bestDistance = distance;
            }
        }
        return best;
    }

    public boolean isValidThreat(MCH_EntityBaseBullet bullet) {
        if (!isEligible(bullet)) return false;
        Vec3 point = bulletPosition(bullet);
        return getRangeOrigin().squareDistanceTo(point) <= range * range
                && predictThreat(bullet) > 0.0D && hasLineOfSight(point);
    }

    private boolean isEligible(MCH_EntityBaseBullet bullet) {
        return bullet != null && bullet.worldObj == worldObj
                && bullet.canBeInterceptedByAPS(aircraft) && isHostileThreat(bullet);
    }

    private boolean canEngage() {
        return !worldObj.isRemote && aircraft.canUseAPS() && isReady() && hasAmmo()
                && lastInterceptionTick != worldObj.getTotalWorldTime();
    }

    private boolean hasLineOfSight(Vec3 point) {
        MCH_SightTrace.Result trace = MCH_SightTrace.blocks(worldObj, point, getVehicleCenter(), false, false);
        return trace.complete && trace.hit == null;
    }

    private Vec3 getRangeOrigin() {
        return Vec3.createVectorHelper(aircraft.posX, aircraft.posY, aircraft.posZ);
    }

    private Vec3 bulletPosition(MCH_EntityBaseBullet bullet) {
        return Vec3.createVectorHelper(bullet.posX, bullet.posY, bullet.posZ);
    }

    public boolean isHostileThreat(MCH_EntityBaseBullet bullet) {
        if (bullet.wasFiredBy(aircraft)) return false;
        Entity shooterVehicle = resolveVehicle(bullet.shootingAircraft);
        Entity shooter = bullet.shootingEntity;
        if (shooterVehicle == aircraft || shooter == aircraft || aircraft.isMountedEntity(shooter)) return false;
        Entity mountedVehicle = resolveVehicle(shooter);
        if (mountedVehicle == aircraft) return false;
        if (shooter instanceof EntityLivingBase && aircraft.isMountedSameTeamEntity((EntityLivingBase)shooter)) return false;
        if (shooterVehicle instanceof MCH_EntityBaseVehicle) {
            MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle)shooterVehicle;
            for (int i = 0; i <= vehicle.getSeatNum(); ++i) {
                Entity occupant = vehicle.getEntityBySeatId(i);
                if (occupant instanceof EntityLivingBase && aircraft.isMountedSameTeamEntity((EntityLivingBase)occupant)) return false;
            }
        }
        return true;
    }

    private Entity resolveVehicle(Entity entity) {
        if (entity instanceof MCH_EntityBaseVehicle) return entity;
        if (entity instanceof MCH_EntitySeat) return ((MCH_EntitySeat)entity).getParent();
        return MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(entity);
    }

    /** Returns ticks to a vehicle contact or to a close approach. */
    public double predictThreat(MCH_EntityBaseBullet bullet) {
        Vec3 center = getVehicleCenter();
        double rx = bullet.posX - center.xCoord, ry = bullet.posY - center.yCoord, rz = bullet.posZ - center.zCoord;
        double vx = bullet.motionX * bullet.accelerationFactor - aircraft.motionX;
        double vy = bullet.motionY * bullet.accelerationFactor - aircraft.motionY;
        double vz = bullet.motionZ * bullet.accelerationFactor - aircraft.motionZ;
        double speedSq = vx * vx + vy * vy + vz * vz;
        if (!Double.isFinite(speedSq) || speedSq < MIN_SPEED_SQ) return -1.0D;
        Vec3 start = bulletPosition(bullet);
        Vec3 end = start.addVector(vx * MAX_PREDICTION_TICKS, vy * MAX_PREDICTION_TICKS, vz * MAX_PREDICTION_TICKS);
        MovingObjectPosition contact = aircraft.boundingBox.calculateIntercept(start, end);
        if (contact != null) {
            double contactTime = Math.sqrt(start.squareDistanceTo(contact.hitVec) / speedSq);
            if (contactTime > 0.0D) return contactTime;
        }
        // Preserve the existing warning margin for near approaches, including proximity-fuzed shots.
        double time = -(rx * vx + ry * vy + rz * vz) / speedSq;
        if (time <= 0.0D || time > MAX_PREDICTION_TICKS) return -1.0D;
        double cx = rx + vx * time, cy = ry + vy * time, cz = rz + vz * time;
        double radius = Math.max(aircraft.boundingBox.maxX - aircraft.boundingBox.minX,
                Math.max(aircraft.boundingBox.maxY - aircraft.boundingBox.minY,
                        aircraft.boundingBox.maxZ - aircraft.boundingBox.minZ)) * 0.5D + 1.0D;
        return cx * cx + cy * cy + cz * cz <= radius * radius ? time : -1.0D;
    }

    private Vec3 getVehicleCenter() {
        return Vec3.createVectorHelper((aircraft.boundingBox.minX + aircraft.boundingBox.maxX) * 0.5D,
                (aircraft.boundingBox.minY + aircraft.boundingBox.maxY) * 0.5D,
                (aircraft.boundingBox.minZ + aircraft.boundingBox.maxZ) * 0.5D);
    }

    public boolean interceptThreat(MCH_EntityBaseBullet bullet) {
        return canEngage() && isValidThreat(bullet) && intercept(bullet, bulletPosition(bullet));
    }

    /** Covers a projectile that reaches the vehicle between scans. The caller resolves nearer impacts first. */
    public boolean interceptBeforeImpact(MCH_EntityBaseBullet bullet, Vec3 start, Vec3 contact) {
        if (!canEngage() || !isEligible(bullet)) return false;
        Vec3 origin = getRangeOrigin();
        double rangeSq = range * range;
        Vec3 point = start;
        if (origin.squareDistanceTo(start) > rangeSq) {
            double dx = contact.xCoord - start.xCoord, dy = contact.yCoord - start.yCoord, dz = contact.zCoord - start.zCoord;
            double lengthSq = dx * dx + dy * dy + dz * dz;
            if (!(lengthSq > 0.0D)) return false;
            double closest = ((origin.xCoord - start.xCoord) * dx + (origin.yCoord - start.yCoord) * dy
                    + (origin.zCoord - start.zCoord) * dz) / lengthSq;
            if (closest <= 0.0D) return false;
            Vec3 nearest = start.addVector(dx * closest, dy * closest, dz * closest);
            double depthSq = rangeSq - origin.squareDistanceTo(nearest);
            if (depthSq <= 0.0D) return false;
            double entry = closest - Math.sqrt(depthSq / lengthSq);
            if (entry >= 1.0D) return false;
            // Nudge inside the boundary to avoid rejecting the entry due to roundoff.
            double fraction = Math.min(Math.min(closest, 1.0D), entry + 1.0E-6D);
            point = start.addVector(dx * fraction, dy * fraction, dz * fraction);
        }
        return origin.squareDistanceTo(point) <= rangeSq && hasLineOfSight(point) && intercept(bullet, point);
    }

    private boolean intercept(MCH_EntityBaseBullet bullet, Vec3 point) {
        if (!bullet.interceptByAPS()) return false;
        lastInterceptionTick = worldObj.getTotalWorldTime();
        double x = point.xCoord, y = point.yCoord, z = point.zCoord;
        if (ammoRemaining > 0) --ammoRemaining;
        reloadTimer = reloadTicks;
        updateState();
        W_WorldFunc.MOD_playSoundEffect(worldObj, x, y, z, "aps_shoot", 10.0F, 1.0F);
        MCH_MOD.getPacketHandler().sendToAllAround(new PacketAPSEffect(x, y, z),
                new NetworkRegistry.TargetPoint(aircraft.dimension, x, y, z, 96.0D));
        syncState();
        return true;
    }

    public void refillAmmo() {
        if (worldObj.isRemote) return;
        if (ammoCapacity >= 0 && ammoRemaining < ammoCapacity) { ammoRemaining = ammoCapacity; updateState(); syncState(); }
    }

    public void reset() {
        armed = false; armingTimer = 0; reloadTimer = 0; lastToggleTick = Integer.MIN_VALUE; updateState();
    }

    public void loadAmmo(int ammo) { ammoRemaining = ammoCapacity < 0 ? -1 : clamp(ammo, 0, ammoCapacity); reset(); }
    public void applyClientState(int ordinal, boolean isArmed, int ammo, int arming, int reload) {
        if (!worldObj.isRemote) return;
        state = ordinal >= 0 && ordinal < State.values().length ? State.values()[ordinal] : State.DISARMED;
        armed = isArmed; ammoRemaining = ammo; armingTimer = arming; reloadTimer = reload;
    }
    public void syncState() {
        if (worldObj.isRemote) return;
        ammoChanged = false;
        MCH_MOD.getPacketHandler().sendToDimension(new PacketAPSState(aircraft, this), aircraft.dimension);
    }
    public State getState() { return state; }
    public boolean isArmed() { return armed; }
    public boolean isReady() { return state == State.READY; }
    public boolean isArming() { return state == State.ARMING; }
    public boolean isReloading() { return state == State.RELOADING; }
    public boolean isEmpty() { return state == State.EMPTY; }
    public boolean hasAmmo() { return ammoRemaining < 0 || ammoRemaining > 0; }
    public int getAmmoRemaining() { return ammoRemaining; }
    public int getArmingTimer() { return armingTimer; }
    public int getReloadTimer() { return reloadTimer; }
}
