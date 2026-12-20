package mcheli.uav;

import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.weapon.MCH_SightTrace;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.Vec3;

/** A straight tether with a session-local reel. Only the server creates or advances a reel. */
final class MCH_FiberUavLink {
    static final double ATTACH_RANGE = 6.0D;
    static final double DRONE_HEIGHT = 0.15D;

    final int length;
    private double paidOut, lastX, lastY, lastZ;
    private int lastCheckTick;
    private String failure;

    MCH_FiberUavLink(int length, EntityPlayer player, MCH_EntityBaseVehicle drone) {
        this.length = length;
        this.paidOut = controllerEnd(player).distanceTo(droneEnd(drone));
        this.lastX = drone.posX;
        this.lastY = drone.posY;
        this.lastZ = drone.posZ;
        this.lastCheckTick = player.ticksExisted;
    }

    static int length(MCH_EntityBaseVehicle drone) {
        return MCH_HandheldUavDeployment.supports(drone.getAcInfo()) ? drone.getAcInfo().fiberOpticCableLength : 0;
    }

    static String attachError(EntityPlayer player, MCH_EntityBaseVehicle drone) {
        if (length(drone) == 0) return null;
        Vec3 from = controllerEnd(player);
        Vec3 to = droneEnd(drone);
        if (from.squareDistanceTo(to) > ATTACH_RANGE * ATTACH_RANGE) return "Move within six blocks to attach fiber";
        return obstruction(player, from, to);
    }

    String check(EntityPlayer player, MCH_EntityBaseVehicle drone) {
        if (player.ticksExisted == lastCheckTick) return failure;
        lastCheckTick = player.ticksExisted;
        Vec3 from = controllerEnd(player);
        Vec3 to = droneEnd(drone);
        double dx = drone.posX - lastX;
        double dy = drone.posY - lastY;
        double dz = drone.posZ - lastZ;
        paidOut = Math.max(paidOut + Math.sqrt(dx * dx + dy * dy + dz * dz), from.distanceTo(to));
        lastX = drone.posX;
        lastY = drone.posY;
        lastZ = drone.posZ;
        failure = paidOut >= length ? "Fiber cable exhausted" : obstruction(player, from, to);
        return failure;
    }

    int remainingBlocks() {
        return (int)Math.ceil(Math.max(0.0D, length - paidOut));
    }

    private static String obstruction(EntityPlayer player, Vec3 from, Vec3 to) {
        MCH_SightTrace.Result trace = MCH_SightTrace.blocks(player.worldObj, from, to, false, true);
        if (!trace.complete) return "Fiber connection lost in unloaded terrain";
        return trace.hit != null ? "Fiber cable broken by terrain" : null;
    }

    static double controllerHeight(Entity player) {
        return player.boundingBox.minY - player.posY + 1.1D;
    }

    private static Vec3 controllerEnd(EntityPlayer player) {
        return Vec3.createVectorHelper(player.posX, player.posY + controllerHeight(player), player.posZ);
    }

    private static Vec3 droneEnd(MCH_EntityBaseVehicle drone) {
        return Vec3.createVectorHelper(drone.posX, drone.posY + DRONE_HEIGHT, drone.posZ);
    }
}
