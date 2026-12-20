package mcheli.uav;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import mcheli.MCH_Config;
import mcheli.aircraft.MCH_PacketPlayerControlBase;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.helicopter.MCH_HeliPacketPlayerControl;
import mcheli.tech.MCH_TechTierManager;
import mcheli.vehicle.MCH_PacketTurretPlayerControl;
import mcheli.wrapper.W_Network;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;

/** Server-owned links. Client state only identifies the local operator and camera target. */
public final class MCH_RemoteControl {
    private static final int TIMEOUT_TICKS = 40;
    private static final Map<EntityPlayerMP, Session> BY_PLAYER = new HashMap<>();
    private static final Map<MCH_EntityBaseVehicle, Session> BY_VEHICLE = new HashMap<>();
    private static final Map<EntityPlayerMP, Integer> LAST_LIST_TICK = new WeakHashMap<>();
    private static long nextToken;
    private static EntityPlayer clientPlayer;
    private static MCH_EntityBaseVehicle clientVehicle;

    private MCH_RemoteControl() {}

    public static void setClientLink(EntityPlayer player, MCH_EntityBaseVehicle vehicle) {
        clientPlayer = player;
        clientVehicle = vehicle;
    }

    public static MCH_EntityBaseVehicle target(Entity player) {
        if (!(player instanceof EntityPlayer)) return null;
        if (player.worldObj.isRemote) return player == clientPlayer ? clientVehicle : null;
        Session session = BY_PLAYER.get(player);
        return session != null ? session.vehicle : null;
    }

    public static EntityPlayer operator(MCH_EntityBaseVehicle vehicle) {
        if (vehicle.worldObj.isRemote) return clientVehicle == vehicle ? clientPlayer : null;
        Session session = BY_VEHICLE.get(vehicle);
        return session != null ? session.player : null;
    }

    public static MCH_EntityBaseVehicle onboardHost(EntityPlayer player) {
        if (!(player.ridingEntity instanceof MCH_EntitySeat)) return null;
        MCH_EntitySeat seat = (MCH_EntitySeat)player.ridingEntity;
        MCH_EntityBaseVehicle host = seat.getParent();
        return host != null && host.getAcInfo() != null && host.getAcInfo().onboardUavControl
                && !host.isDead && !host.isDestroyed() && seat.riddenByEntity == player
                && host.getSeatIdByEntity(player) == 1 && host.getSeatInfo(1) != null && host.getSeatInfo(1).gunner
                && host.riddenByEntity instanceof EntityPlayer && !host.riddenByEntity.isDead
                && host.riddenByEntity.ridingEntity == host ? host : null;
    }

    private static boolean available(EntityPlayerMP player) {
        MinecraftServer server = MinecraftServer.getServer();
        return server != null && !player.isDead && player.getHealth() > 0.0F
                && server.getConfigurationManager().playerEntityList.contains(player);
    }

    public static boolean isNativeUav(MCH_EntityBaseVehicle vehicle) {
        return vehicle.isUAV() || vehicle.isNewUAV();
    }

    private static UUID owner(MCH_EntityBaseVehicle vehicle) {
        return isNativeUav(vehicle) ? vehicle.getOwnerUUID() : vehicle.getVehicleOwnerUUID();
    }

    private static boolean authorized(EntityPlayerMP player, MCH_EntityBaseVehicle vehicle, boolean onboard) {
        UUID owner = owner(vehicle);
        if (player.getUniqueID().equals(owner)) return true;
        if (!onboard || !isNativeUav(vehicle) || owner == null || player.getTeam() == null) return false;
        for (Object entry : MinecraftServer.getServer().getConfigurationManager().playerEntityList) {
            EntityPlayer teammate = (EntityPlayer)entry;
            if (owner.equals(teammate.getUniqueID()) && player.isOnSameTeam(teammate)) return true;
        }
        return false;
    }

    private static boolean inRange(EntityPlayer player, MCH_EntityBaseVehicle vehicle) {
        double range = MCH_Config.RemoteControlRange.prmInt;
        return availableInWorld(player, vehicle) && player.getDistanceSqToEntity(vehicle) <= range * range;
    }

    private static boolean availableInWorld(EntityPlayer player, MCH_EntityBaseVehicle vehicle) {
        return vehicle != null && vehicle.worldObj == player.worldObj && !vehicle.isDead
                && player.worldObj.getEntityByID(vehicle.getEntityId()) == vehicle;
    }

    private static String status(EntityPlayerMP player, MCH_EntityBaseVehicle vehicle, boolean onboard) {
        boolean fiber = vehicle != null && !onboard && MCH_FiberUavLink.length(vehicle) > 0;
        if (!(fiber ? availableInWorld(player, vehicle) : inRange(player, vehicle))) return "Out of range or unloaded";
        if (vehicle.isDestroyed()) return "Destroyed";
        if (vehicle.getAcInfo() == null || !(vehicle.hasDroneModule() || isNativeUav(vehicle))) return "Module missing";
        if (!authorized(player, vehicle, onboard)) return "Access denied";
        if (!MCH_TechTierManager.isUnlocked(vehicle.getAcInfo(), player, player.worldObj)) return "Technology locked";
        Session session = BY_VEHICLE.get(vehicle);
        if (session != null && session.player == player) return "Connected";
        if (session != null || vehicle.hasRemoteControlOccupants()) return "Control station occupied";
        if (fiber) {
            String error = MCH_FiberUavLink.attachError(player, vehicle);
            if (error != null) return error;
        }
        return "Ready";
    }

    private static boolean canUseHandheld(EntityPlayer player) {
        return player.ridingEntity == null && MCH_ItemRemoteControl.isController(player.getCurrentEquippedItem());
    }

    private static MCH_EntityBaseVehicle pairedTarget(EntityPlayerMP player) {
        UUID uuid = MCH_ItemRemoteControl.pairing(player.getCurrentEquippedItem());
        if (uuid == null) return null;
        for (MCH_EntityBaseVehicle vehicle : nearby(player)) {
            if (uuid.equals(vehicle.getUniqueID())) return vehicle;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static List<MCH_EntityBaseVehicle> nearby(EntityPlayerMP player) {
        double range = MCH_Config.RemoteControlRange.prmInt;
        AxisAlignedBB box = player.boundingBox.expand(range, range, range);
        return player.worldObj.getEntitiesWithinAABB(MCH_EntityBaseVehicle.class, box);
    }

    public static void request(EntityPlayerMP player, MCH_PacketRemoteRequest request) {
        if (request.action == MCH_PacketRemoteRequest.END) {
            Session session = BY_PLAYER.get(player);
            if (session != null && session.token == request.token) end(session, "Disconnected");
            return;
        }
        if (request.action == MCH_PacketRemoteRequest.HEARTBEAT) {
            Session session = validate(player, request.token);
            if (session != null && Float.isFinite(request.yaw) && Float.isFinite(request.pitch)) {
                session.vehicle.prevLastRiderYaw = session.vehicle.lastRiderYaw;
                session.vehicle.prevLastRiderPitch = session.vehicle.lastRiderPitch;
                session.vehicle.lastRiderYaw = MathHelper.wrapAngleTo180_float(request.yaw);
                session.vehicle.lastRiderPitch = MathHelper.clamp_float(request.pitch, -90.0F, 90.0F);
                session.lastContact = player.ticksExisted;
            }
            return;
        }
        if (!available(player) || player.isPlayerSleeping()) return;
        if (request.action == MCH_PacketRemoteRequest.LIST) {
            Integer previous = LAST_LIST_TICK.get(player);
            if (previous != null && player.ticksExisted - previous < 10) return;
            LAST_LIST_TICK.put(player, player.ticksExisted);
        }
        if (request.action == MCH_PacketRemoteRequest.DEPLOY) {
            if (!canUseHandheld(player) || BY_PLAYER.containsKey(player) || player.openContainer != player.inventoryContainer) {
                deploymentFailed(player, "Handheld controller unavailable.");
            } else {
                MCH_HandheldUavDeployment.deploy(player, request);
            }
            return;
        }
        MCH_EntityBaseVehicle host = request.onboard ? onboardHost(player) : null;
        boolean hasConsole = request.onboard ? host != null : canUseHandheld(player);
        if (!hasConsole) {
            send(player, MCH_PacketRemoteStatus.panel("Console unavailable", new ArrayList<>()));
            return;
        }
        if (request.action == MCH_PacketRemoteRequest.LIST) {
            List<MCH_PacketRemoteStatus.Vehicle> entries = new ArrayList<>();
            String message = request.onboard ? "No friendly UAV in range" : "No vehicle paired";
            if (request.onboard) {
                List<MCH_EntityBaseVehicle> candidates = new ArrayList<>();
                for (MCH_EntityBaseVehicle vehicle : nearby(player)) {
                    if (vehicle != host && (isNativeUav(vehicle) || vehicle.hasDroneModule())
                            && inRange(player, vehicle) && authorized(player, vehicle, true)) candidates.add(vehicle);
                }
                candidates.sort(Comparator.comparingDouble(player::getDistanceSqToEntity));
                for (MCH_EntityBaseVehicle vehicle : candidates) {
                    if (entries.size() == MCH_PacketRemoteStatus.MAX_VEHICLES) break;
                    entries.add(describe(vehicle, status(player, vehicle, true), false));
                }
            } else if (MCH_ItemRemoteControl.pairing(player.getCurrentEquippedItem()) != null) {
                MCH_EntityBaseVehicle paired = pairedTarget(player);
                if (paired != null && inRange(player, paired) && authorized(player, paired, false)) {
                    entries.add(describe(paired, status(player, paired, false), MCH_FiberUavLink.length(paired) > 0));
                }
                message = paired == null || !inRange(player, paired) ? "Out of range or unloaded" : "Access denied";
            }
            send(player, MCH_PacketRemoteStatus.panel(message, entries));
            return;
        }
        if (request.action != MCH_PacketRemoteRequest.START || BY_PLAYER.containsKey(player)
                || player.openContainer != player.inventoryContainer) return;
        Entity target = request.onboard ? player.worldObj.getEntityByID(request.entityId) : pairedTarget(player);
        MCH_EntityBaseVehicle vehicle = target instanceof MCH_EntityBaseVehicle ? (MCH_EntityBaseVehicle)target : null;
        if (vehicle != null && (vehicle == host || vehicle.getEntityId() != request.entityId
                || !vehicle.getUniqueID().equals(request.uuid))) vehicle = null;
        String result = status(player, vehicle, request.onboard);
        if (!"Ready".equals(result)) {
            send(player, MCH_PacketRemoteStatus.panel(result, new ArrayList<>()));
            return;
        }
        connect(player, vehicle, host);
    }

    static void deploymentFailed(EntityPlayerMP player, String message) {
        send(player, MCH_PacketRemoteStatus.deployFailed(message));
    }

    static void connect(EntityPlayerMP player, MCH_EntityBaseVehicle vehicle, MCH_EntityBaseVehicle host) {
        Session session = new Session(player, vehicle, host, ++nextToken);
        BY_PLAYER.put(player, session);
        BY_VEHICLE.put(vehicle, session);
        vehicle.beginRemoteOperation();
        boolean fiber = session.fiber != null;
        send(player, MCH_PacketRemoteStatus.connected(session.token,
                describe(vehicle, fiber ? "Fiber connected" : "Connected", fiber)));
        if (fiber) broadcastFiber(session, session.fiber.remainingBlocks());
    }

    static boolean canPair(EntityPlayer player, MCH_EntityBaseVehicle vehicle) {
        return player.getUniqueID().equals(owner(vehicle)) && (vehicle.hasDroneModule() || isNativeUav(vehicle));
    }

    private static MCH_PacketRemoteStatus.Vehicle describe(MCH_EntityBaseVehicle vehicle, String status, boolean fiber) {
        String modes = fiber ? "Fiber optic, pilot, camera" : "Pilot, camera";
        if (vehicle.getAcInfo() != null && vehicle.getAcInfo().isEnableGunnerMode) modes += ", gunner";
        if (vehicle instanceof mcheli.helicopter.MCH_EntityHeli) modes += ", hover";
        if (vehicle instanceof mcheli.tank.MCH_EntityTank
                && ((mcheli.tank.MCH_EntityTank)vehicle).getConstructionEquipment() != null) modes += ", equipment";
        return new MCH_PacketRemoteStatus.Vehicle(vehicle.getEntityId(), vehicle.getUniqueID(),
                vehicle.getCommonUniqueId(),
                vehicle.getAcInfo() != null ? vehicle.getAcInfo().displayName : vehicle.getTypeName(),
                vehicle.getHP(), vehicle.getMaxHP(), vehicle.getFuel(), vehicle.getMaxFuel(), status, modes);
    }

    private static void send(EntityPlayerMP player, MCH_PacketRemoteStatus packet) {
        W_Network.sendToPlayer(packet, player);
    }

    public static MCH_EntityBaseVehicle validateInput(EntityPlayer player, long token) {
        if (!(player instanceof EntityPlayerMP)) return null;
        Session session = validate((EntityPlayerMP)player, token);
        return session != null ? session.vehicle : null;
    }

    public static void sanitize(EntityPlayer player, MCH_EntityBaseVehicle vehicle, MCH_PacketPlayerControlBase input) {
        if (vehicle == null || target(player) != vehicle) return;
        input.isUnmount = 0;
        input.ejectSeat = false;
        input.openGui = false;
        input.toggleVehicleAccessLock = false;
        input.putDownRack = 0;
        input.useWeaponPosX = vehicle.posX;
        input.useWeaponPosY = vehicle.posY;
        input.useWeaponPosZ = vehicle.posZ;
        if (input instanceof MCH_HeliPacketPlayerControl) ((MCH_HeliPacketPlayerControl)input).unhitchChainId = -1;
        if (input instanceof MCH_PacketTurretPlayerControl) {
            MCH_PacketTurretPlayerControl turret = (MCH_PacketTurretPlayerControl)input;
            turret.unhitchChainId = -1;
            turret.weaponAimYaw = vehicle.lastRiderYaw;
            turret.weaponAimPitch = vehicle.lastRiderPitch;
        }
    }

    private static Session validate(EntityPlayerMP player, long token) {
        Session session = BY_PLAYER.get(player);
        if (session == null || session.token != token) return null;
        String failure = linkFailure(session);
        if (failure != null) {
            end(session, failure);
            return null;
        }
        return session;
    }

    private static String linkFailure(Session session) {
        if (!valid(session)) return session.fiber == null ? "Connection lost" : "Fiber connection lost";
        return session.fiber == null ? null : session.fiber.check(session.player, session.vehicle);
    }

    private static boolean valid(Session session) {
        EntityPlayerMP player = session.player;
        MCH_EntityBaseVehicle vehicle = session.vehicle;
        return available(player) && !player.isPlayerSleeping()
                && (session.fiber != null ? availableInWorld(player, vehicle) : inRange(player, vehicle)) && !vehicle.isDestroyed()
                && vehicle.getAcInfo() != null
                && (vehicle.hasDroneModule() || isNativeUav(vehicle)) && !vehicle.hasRemoteControlOccupants()
                && authorized(player, vehicle, session.host != null)
                && player.openContainer == player.inventoryContainer
                && (session.host != null ? onboardHost(player) == session.host && player.ridingEntity == session.mount
                    : canUseHandheld(player) && player.getCurrentEquippedItem() == session.controller
                        && vehicle.getUniqueID().equals(MCH_ItemRemoteControl.pairing(session.controller)))
                && MCH_TechTierManager.isUnlocked(vehicle.getAcInfo(), player, player.worldObj)
                && player.ticksExisted - session.lastContact < TIMEOUT_TICKS;
    }

    public static void tick() {
        for (Session session : new ArrayList<>(BY_PLAYER.values())) {
            String failure = linkFailure(session);
            if (failure != null) {
                end(session, failure);
            } else if (session.fiber != null && session.player.ticksExisted % 10 == 0) {
                broadcastFiber(session, session.fiber.remainingBlocks());
            }
        }
    }

    public static void release(MCH_EntityBaseVehicle vehicle) {
        Session session = BY_VEHICLE.get(vehicle);
        if (session != null) end(session, session.fiber == null ? "Connection lost" : "Fiber connection lost");
    }

    public static void clear() {
        for (Session session : new ArrayList<>(BY_PLAYER.values())) end(session, "Disconnected");
        LAST_LIST_TICK.clear();
    }

    private static void end(Session session, String status) {
        BY_PLAYER.remove(session.player);
        BY_VEHICLE.remove(session.vehicle);
        session.vehicle.endRemoteOperation(session.player);
        if (session.fiber != null) broadcastFiber(session, -1);
        if (available(session.player)) send(session.player, MCH_PacketRemoteStatus.disconnected(session.token, status));
    }

    private static void broadcastFiber(Session session, int remaining) {
        MCH_EntityBaseVehicle drone = session.vehicle;
        W_Network.sendToAllAround(MCH_PacketRemoteStatus.fiberLink(session.token, drone.dimension,
                session.player.getEntityId(), drone.getEntityId(), remaining), drone, session.fiber.length + 32.0D);
    }

    private static final class Session {
        final EntityPlayerMP player;
        final MCH_EntityBaseVehicle vehicle;
        final MCH_EntityBaseVehicle host;
        final Entity mount;
        final ItemStack controller;
        final MCH_FiberUavLink fiber;
        final long token;
        int lastContact;

        Session(EntityPlayerMP player, MCH_EntityBaseVehicle vehicle, MCH_EntityBaseVehicle host, long token) {
            this.player = player;
            this.vehicle = vehicle;
            this.host = host;
            this.mount = player.ridingEntity;
            this.controller = player.getCurrentEquippedItem();
            this.token = token;
            this.lastContact = player.ticksExisted;
            int length = host == null ? MCH_FiberUavLink.length(vehicle) : 0;
            this.fiber = length > 0 ? new MCH_FiberUavLink(length, player, vehicle) : null;
        }
    }
}
