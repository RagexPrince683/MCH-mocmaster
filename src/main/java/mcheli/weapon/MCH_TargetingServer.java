package mcheli.weapon;

import java.util.*;
import mcheli.MCH_Config;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.network.packets.PacketSensorRequest;
import mcheli.network.packets.PacketSensorResult;
import mcheli.tool.rangefinder.MCH_ItemRangeFinder;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Server-thread sensor work. Network requests coalesce to one slot per operator. */
public final class MCH_TargetingServer {
    public static final int RANGE = 1, LOCK = 2, ELEVATION = 3, MARK = 4;
    private static final Map<EntityPlayerMP, PacketSensorRequest> PENDING = new LinkedHashMap<EntityPlayerMP, PacketSensorRequest>();
    private static final Map<EntityPlayerMP, Session> SESSIONS = new IdentityHashMap<EntityPlayerMP, Session>();
    private static final Map<World, Index> INDICES = new IdentityHashMap<World, Index>();
    private static long clock;
    private MCH_TargetingServer() {}

    public static synchronized void enqueue(EntityPlayerMP player, PacketSensorRequest request) {
        if(player != null && request.action >= RANGE && request.action <= MARK
                && (PENDING.containsKey(player) || PENDING.size() < 256)) {
            PacketSensorRequest previous = PENDING.get(player);
            if(previous != null && (previous.action==MARK || previous.action==ELEVATION) && request.action==RANGE) return;
            if(previous == null || !previous.estimatedPosition || request.estimatedPosition || previous.action != request.action)
                PENDING.put(player, request);
        }
    }

    public static synchronized void clear() { PENDING.clear(); SESSIONS.clear(); INDICES.clear(); clock = 0; }

    public static void tick() {
        ++clock;
        List<Map.Entry<EntityPlayerMP, PacketSensorRequest>> work;
        synchronized(MCH_TargetingServer.class) {
            work = new ArrayList<Map.Entry<EntityPlayerMP, PacketSensorRequest>>(PENDING.entrySet());
            PENDING.clear();
        }
        int budget = 16;
        for(Map.Entry<EntityPlayerMP, PacketSensorRequest> entry : work) {
            EntityPlayerMP player = entry.getKey();
            if(player.isDead || player.playerNetServerHandler == null || player.playerNetServerHandler.netManager == null
                    || !player.playerNetServerHandler.netManager.isChannelOpen()) continue;
            Session session = SESSIONS.get(player);
            if(session == null) { session = new Session(); SESSIONS.put(player, session); }
            if(clock - session.lastRequest < 5) { enqueue(player, entry.getValue()); continue; }
            if(budget-- <= 0) { enqueue(player, entry.getValue()); continue; }
            int elapsed = (int)Math.min(5, clock - session.lastRequest);
            session.lastRequest = clock;
            process(player, entry.getValue(), session, elapsed);
        }
        Iterator<Map.Entry<EntityPlayerMP, Session>> iterator = SESSIONS.entrySet().iterator();
        while(iterator.hasNext()) if(clock - iterator.next().getValue().lastRequest > 20) iterator.remove();
        if(SESSIONS.isEmpty()) INDICES.clear();
        else INDICES.keySet().retainAll(activeWorlds());
    }

    private static Set<World> activeWorlds() {
        Set<World> worlds = Collections.newSetFromMap(new IdentityHashMap<World, Boolean>());
        for(EntityPlayerMP player : SESSIONS.keySet()) worlds.add(player.worldObj);
        return worlds;
    }

    public static MCH_WeaponBase weapon(Entity player) {
        if(player == null) return null;
        MCH_EntityBaseVehicle vehicle = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(player);
        if(vehicle == null) {
            if(!(player instanceof net.minecraft.entity.player.EntityPlayer)) return null;
            net.minecraft.entity.player.EntityPlayer operator = (net.minecraft.entity.player.EntityPlayer)player;
            if(!MCH_WeaponGuidanceSystem.isHandheldOperator(operator) || operator.getHeldItem().getItemDamage() >= operator.getHeldItem().getMaxDamage()) return null;
            if(player.worldObj.isRemote) return MCH_MOD.proxy.handheldSensorWeapon();
            if(!(player instanceof EntityPlayerMP)) return null;
            Session session = SESSIONS.get(player);
            if(session == null) { session = new Session(); SESSIONS.put((EntityPlayerMP)player, session); }
            if(session.held != operator.getHeldItem() || session.handheld == null || session.handheld.worldObj != player.worldObj) {
                session.held = operator.getHeldItem();
                session.handheld = MCH_WeaponCreator.createWeapon(player.worldObj, mcheli.lweapon.MCH_ItemLightWeaponBase.getName(session.held),
                    Vec3.createVectorHelper(0,0,0), 0,0,null,false);
                if(session.handheld instanceof MCH_WeaponEntitySeeker)
                    ((MCH_WeaponEntitySeeker)session.handheld).guidanceSystem.lockRange = 4988.0D;
            }
            return session.handheld;
        }
        if(vehicle.isDead || vehicle.isDestroyed() || vehicle.getSeatIdByEntity(player) < 0) return null;
        MCH_WeaponSet set = vehicle.getCurrentWeapon(player);
        return set != null ? set.getCurrentWeapon() : null;
    }

    private static void process(EntityPlayerMP player, PacketSensorRequest request, Session session, int elapsed) {
        PacketSensorResult result = new PacketSensorResult();
        result.action = request.action; result.serial = request.serial; result.dimension = player.dimension;
        MCH_WeaponBase weapon = weapon(player);
        if(request.action == LOCK) {
            if(!MCH_WeaponGuidanceSystem.supportsServerLock(weapon)) return;
            MCH_WeaponGuidanceSystem seeker = ((MCH_WeaponEntitySeeker)weapon).guidanceSystem;
            boolean same = session.weapon == weapon && session.world == player.worldObj && clock - session.lastLock <= 10;
            if(!same) { session.target = null; session.count = 0; }
            session.weapon = weapon; session.world = player.worldObj; session.lastLock = clock;
            if(session.target != null) {
                seeker.setValidationTarget(session.target);
                boolean complete = session.count >= seeker.getLockCountMax();
                if(!(complete ? seeker.canMaintain(player, session.target) : seeker.canAcquire(player, session.target))) {
                    session.target = null; session.count = 0;
                }
            }
            boolean acquiredNow = session.target == null;
            if(session.target == null) {
                Index index = index(player.worldObj);
                if(request.targetUuid != null) {
                    Entity candidate = loadedEntity(player.worldObj, request.targetUuid.toString());
                    if(candidate instanceof MCH_EntityBaseVehicle && seeker.canAcquire(player, candidate)) session.target = candidate;
                }
                double best = Double.MAX_VALUE;
                int checked = 0;
                Vec3 origin = MCH_SightTrace.sensor(player);
                int radius = (int)Math.ceil(Math.min(8192, seeker.lockRange) / 256);
                int cx = floorCell(origin.xCoord), cz = floorCell(origin.zCoord);
                boolean hinted = session.target != null;
                outer: for(int x = cx - radius; !hinted && x <= cx + radius; ++x) for(int z = cz - radius; z <= cz + radius; ++z) {
                    List<Entity> entities = index.cells.get(key(x, z));
                    if(entities == null) continue;
                    for(Entity target : entities) {
                        if(++checked > 4096) break outer;
                        double distance = target.getDistanceSq(origin.xCoord, origin.yCoord, origin.zCoord);
                        if(distance < best && seeker.canAcquire(player, target)) { session.target = target; best = distance; }
                    }
                }
            }
            if(session.target != null) {
                seeker.setValidationTarget(session.target);
                result.countMax = seeker.getLockCountMax();
                session.count = Math.min(result.countMax, session.count + (same && !acquiredNow ? elapsed : 1));
                result.count = session.count; result.targetId = session.target.getEntityId(); result.quality = 1;
                result.targetUuid = session.target.getUniqueID();
                Vec3 target = Vec3.createVectorHelper(session.target.posX, session.target.posY + session.target.height * 0.5D, session.target.posZ);
                setPosition(result, MCH_SightTrace.sensor(player), target);
            }
        } else {
            boolean handheld = player.getHeldItem() != null && player.getHeldItem().getItem() instanceof MCH_ItemRangeFinder
                    && player.isUsingItem() && player.getHeldItem().getItemDamage() < player.getHeldItem().getMaxDamage();
            if(request.action == RANGE && !handheld) return;
            if(request.action == ELEVATION && weapon == null) return;
            boolean pod = weapon instanceof MCH_WeaponTargetingPod && (weapon.getInfo().target & 64) != 0;
            if(request.action == MARK && !handheld && !pod) return;
            if(request.action == MARK && clock - session.lastMark < 20) return;
            Vec3 from = handheld ? MCH_SightTrace.eye(player) : MCH_SightTrace.sensor(player);
            double range = Math.max(1, Math.min(8192, MCH_Config.RangeFinderMaxRange.prmDouble));
            if(request.action == MARK && !handheld) range = Math.max(1, Math.min(8192, weapon.getInfo().length));
            Vec3 end = MCH_SightTrace.end(from, player.rotationYaw, player.rotationPitch, range);
            MCH_SightTrace.Result trace = MCH_SightTrace.range(player.worldObj, player, from, end);
            if(trace.hit != null) {
                result.quality = 1;
                result.targetId = trace.hit.entityHit != null ? trace.hit.entityHit.getEntityId() : 0;
                setPosition(result, from, trace.hit.hitVec);
            } else if(request.estimatedPosition) {
                Vec3 estimate = Vec3.createVectorHelper(request.x, request.y, request.z);
                Vec3 direction = MCH_SightTrace.direction(player.rotationYaw, player.rotationPitch);
                double dx = estimate.xCoord - from.xCoord, dy = estimate.yCoord - from.yCoord, dz = estimate.zCoord - from.zCoord;
                // Estimates are points, never entity IDs, damage claims, or permission to see through known terrain.
                if(MCH_TargetGeometry.acceptsEstimate(dx,dy,dz,direction.xCoord,direction.yCoord,direction.zCoord,range)
                        && !trace.complete) {
                    result.quality = 2;
                    // Loaded endpoints can refine a DH point even when intervening chunks are absent.
                    int bx = net.minecraft.util.MathHelper.floor_double(estimate.xCoord);
                    int bz = net.minecraft.util.MathHelper.floor_double(estimate.zCoord);
                    if(player.worldObj.getChunkProvider().chunkExists(bx >> 4, bz >> 4)) {
                        Vec3 near = estimate.addVector(-direction.xCoord * 2, -direction.yCoord * 2, -direction.zCoord * 2);
                        Vec3 far = estimate.addVector(direction.xCoord * 2, direction.yCoord * 2, direction.zCoord * 2);
                        MCH_SightTrace.Result endpoint = MCH_SightTrace.range(player.worldObj, player, near, far);
                        if(endpoint.hit != null) {
                            estimate = endpoint.hit.hitVec; result.quality = 1;
                            result.targetId = endpoint.hit.entityHit != null ? endpoint.hit.entityHit.getEntityId() : 0;
                        }
                    }
                    setPosition(result, from, estimate);
                }
            }
            if(request.action == ELEVATION && result.quality != 0) {
                result.elevation = MCH_LaserBallistics.solve(weapon, player, Vec3.createVectorHelper(result.x, result.y, result.z));
                if(Float.isFinite(result.elevation)) player.rotationPitch = result.elevation;
            }
            if(request.action == MARK) {
                session.lastMark = clock;
                mcheli.wrapper.W_WorldFunc.MOD_playSoundAtEntity(player, result.quality != 0 ? "pi" : "ng", 1, 1);
                // Coordinates marked as quality 2 are client-observed terrain, not
                // a verified server block. They grant no entity lock or damage authority.
                for(Object object : player.worldObj.playerEntities) {
                    EntityPlayerMP recipient = (EntityPlayerMP)object;
                    if(recipient == player || player.isOnSameTeam(recipient)) MCH_MOD.getPacketHandler().sendTo(result, recipient);
                }
                return;
            }
        }
        MCH_MOD.getPacketHandler().sendTo(result, player);
    }

    private static void setPosition(PacketSensorResult result, Vec3 origin, Vec3 position) {
        result.x = position.xCoord; result.y = position.yCoord; result.z = position.zCoord;
        result.range = Math.sqrt(origin.squareDistanceTo(position));
    }

    public enum CrewLock { REJECTED, ACQUIRING, LOCKED }

    public static CrewLock updateCrewLock(Entity user, MCH_WeaponEntitySeeker seeker, Entity target) {
        if (user == null || user.worldObj.isRemote || !mcheli.compat.MCH_GroundVehicleApi.externalOperator(user)
                || weapon(user) != seeker) return CrewLock.REJECTED;
        return seeker.guidanceSystem.updateCrewLock(user, target);
    }

    private static Entity crewLockTarget(Entity user, MCH_WeaponBase weapon) {
        if (!mcheli.compat.MCH_GroundVehicleApi.externalOperator(user) || weapon(user) != weapon
                || !MCH_WeaponGuidanceSystem.supportsServerLock(weapon)) return null;
        return ((MCH_WeaponEntitySeeker)weapon).guidanceSystem.crewLockTarget(user);
    }

    public static boolean authorized(Entity user, MCH_WeaponBase weapon, Entity target) {
        if (target != null && mcheli.compat.MCH_GroundVehicleApi.externalOperator(user)) return target == crewLockTarget(user, weapon);
        if(!(user instanceof EntityPlayerMP) || target == null) return false;
        Session session = SESSIONS.get(user);
        if(session == null || session.weapon != weapon || session.world != user.worldObj || session.target != target
                || clock - session.lastLock > 10) return false;
        ((MCH_WeaponEntitySeeker)weapon).guidanceSystem.setValidationTarget(target);
        if(session.count < ((MCH_WeaponEntitySeeker)weapon).guidanceSystem.getLockCountMax()) return false;
        ((MCH_WeaponEntitySeeker)weapon).guidanceSystem.setValidationTarget(target);
        return weapon(user) == weapon && ((MCH_WeaponEntitySeeker)weapon).guidanceSystem.canMaintain(user, target);
    }

    /** Resolve the launch against the validated session, not a recycled client ID. */
    public static Entity launchTarget(Entity user, MCH_WeaponBase weapon, int id) {
        if(user == null || user.worldObj == null) return null;
        if(!MCH_WeaponGuidanceSystem.supportsServerLock(weapon)
            || !((MCH_WeaponEntitySeeker)weapon).guidanceSystem.usesServerLock(user)) return user.worldObj.getEntityByID(id);
        if (mcheli.compat.MCH_GroundVehicleApi.externalOperator(user)) {
            Entity target = crewLockTarget(user, weapon);
            return target != null && target.getEntityId() == id ? target : null;
        }
        Session session = SESSIONS.get(user);
        if(session == null || session.target == null || session.target.getEntityId() != id) return null;
        Entity target = loadedEntity(user.worldObj, session.target.getUniqueID().toString());
        return target == session.target && authorized(user, weapon, target) ? target : null;
    }

    public static Entity illuminatedTarget(MCH_EntityBaseBullet bullet) {
        if (mcheli.compat.MCH_GroundVehicleApi.externalOperator(bullet.shootingEntity)) {
            MCH_WeaponBase selected = weapon(bullet.shootingEntity);
            return selected != null && selected.getInfo() == bullet.getInfo() ? crewLockTarget(bullet.shootingEntity, selected) : null;
        }
        if(!(bullet.shootingEntity instanceof EntityPlayerMP)) return null;
        Session session = SESSIONS.get(bullet.shootingEntity);
        if(session == null || session.weapon == null || session.weapon.getInfo() != bullet.getInfo()
                || !authorized(bullet.shootingEntity, session.weapon, session.target)) return null;
        return session.target;
    }

    public static Entity activeTarget(MCH_EntityBaseBullet bullet, boolean ground, boolean air, boolean water) {
        MCH_WeaponInfo info = bullet.getInfo();
        Vec3 origin = Vec3.createVectorHelper(bullet.posX, bullet.posY, bullet.posZ);
        double speed = Math.sqrt(bullet.motionX * bullet.motionX + bullet.motionY * bullet.motionY + bullet.motionZ * bullet.motionZ);
        if(speed < 1.0E-9D) return null;
        Index index = index(bullet.worldObj);
        int radius = (int)Math.ceil(Math.min(8192, info.maxLockOnRange) / 256.0D), checked = 0;
        int cx = floorCell(bullet.posX), cz = floorCell(bullet.posZ);
        double best = Math.cos(Math.toRadians(info.maxLockOnAngle));
        Entity selected = null;
        outer: for(int x = cx - radius; x <= cx + radius; ++x) for(int z = cz - radius; z <= cz + radius; ++z) {
            List<Entity> cell = index.cells.get(key(x, z));
            if(cell == null) continue;
            for(Entity target : cell) {
                if(++checked > 4096) break outer;
                if(!MCH_WeaponGuidanceSystem.isEligibleMissileTarget(target, bullet.shootingAircraft, info, ground, air, water)) continue;
                Vec3 position = Vec3.createVectorHelper(target.posX, target.posY + target.height * 0.5D, target.posZ);
                double dx = position.xCoord - origin.xCoord, dy = position.yCoord - origin.yCoord, dz = position.zCoord - origin.zCoord;
                double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                double range = info.maxLockOnRange * Math.max(0, 1.0D - MCH_WeaponGuidanceSystem.getEntityStealth(target));
                if(distance <= 0 || distance > range) continue;
                double dot = (dx * bullet.motionX + dy * bullet.motionY + dz * bullet.motionZ) / (speed * distance);
                if(dot > best && MCH_SightTrace.visible(bullet.worldObj, origin, position)) { best = dot; selected = target; }
            }
        }
        return selected;
    }

    public static Entity loadedEntity(World world, String uuid) {
        if(uuid == null || uuid.isEmpty()) return null;
        Entity entity = index(world).identities.get(uuid);
        return entity != null && !entity.isDead && world.getEntityByID(entity.getEntityId()) == entity ? entity : null;
    }

    private static final class Session {
        long lastRequest = -100, lastLock = -100, lastMark = -100;
        MCH_WeaponBase weapon;
        World world;
        Entity target;
        int count;
        net.minecraft.item.ItemStack held;
        MCH_WeaponBase handheld;
    }

    private static int floorCell(double coordinate) { return (int)Math.floor(coordinate / 256.0D); }
    private static long key(int x, int z) { return ((long)x << 32) ^ (z & 0xffffffffL); }
    private static Index index(World world) {
        Index index = INDICES.get(world);
        if(index == null || clock - index.tick >= 5) {
            index = new Index(); index.tick = clock;
            for(Object object : world.loadedEntityList) {
                Entity entity = (Entity)object;
                if(entity.isDead) continue;
                index.identities.put(entity.getUniqueID().toString(), entity);
                long key = key(floorCell(entity.posX), floorCell(entity.posZ));
                List<Entity> cell = index.cells.get(key);
                if(cell == null) { cell = new ArrayList<Entity>(); index.cells.put(key, cell); }
                cell.add(entity);
            }
            INDICES.put(world, index);
        }
        return index;
    }
    private static final class Index {
        long tick;
        final Map<Long, List<Entity>> cells = new HashMap<Long, List<Entity>>();
        final Map<String, Entity> identities = new HashMap<String, Entity>();
    }
}
