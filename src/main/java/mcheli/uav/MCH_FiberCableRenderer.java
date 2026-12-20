package mcheli.uav;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.HashMap;
import java.util.Map;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public final class MCH_FiberCableRenderer {
    private static final Map<Long, Cable> CABLES = new HashMap<>();
    private static World world;

    private MCH_FiberCableRenderer() {}

    public static void unloadWorld(World unloaded) {
        if (world == unloaded) useWorld(null);
    }

    private static void useWorld(World current) {
        if (world != current) {
            world = current;
            CABLES.clear();
        }
    }

    static void receive(Minecraft mc, MCH_PacketRemoteStatus packet) {
        useWorld(mc.theWorld);
        if (world == null || world.provider.dimensionId != packet.fiberDimension) return;
        if (packet.fiberRemaining < 0) {
            CABLES.remove(packet.token);
        } else {
            CABLES.put(packet.token, new Cable(packet.fiberControllerId, packet.fiberDroneId, packet.fiberRemaining,
                    world.getTotalWorldTime() + 25L));
        }
    }

    static int remaining(long token) {
        Cable cable = CABLES.get(token);
        return cable == null ? -1 : cable.remaining;
    }

    public static void draw(Minecraft mc, float partialTicks) {
        useWorld(mc.theWorld);
        if (world == null || CABLES.isEmpty() || mc.renderViewEntity == null) return;
        long now = world.getTotalWorldTime();
        CABLES.values().removeIf(cable -> cable.expires <= now);
        if (CABLES.isEmpty()) return;

        Entity view = mc.renderViewEntity;
        double x = interpolate(view.lastTickPosX, view.posX, partialTicks);
        double y = interpolate(view.lastTickPosY, view.posY, partialTicks);
        double z = interpolate(view.lastTickPosZ, view.posZ, partialTicks);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glLineWidth(1.0F);
        GL11.glColor3f(0.38F, 0.31F, 0.24F);
        GL11.glBegin(GL11.GL_LINES);
        for (Cable cable : CABLES.values()) {
            Entity controller = world.getEntityByID(cable.controllerId);
            Entity drone = world.getEntityByID(cable.droneId);
            if (!(controller instanceof EntityPlayer) || !(drone instanceof MCH_EntityBaseVehicle)
                    || controller.isDead || drone.isDead || ((MCH_EntityBaseVehicle)drone).isDestroyed()) continue;
            vertex(controller, MCH_FiberUavLink.controllerHeight(controller), partialTicks, x, y, z);
            vertex(drone, MCH_FiberUavLink.DRONE_HEIGHT, partialTicks, x, y, z);
        }
        GL11.glEnd();
        GL11.glPopAttrib();
    }

    private static void vertex(Entity entity, double offsetY, float partial, double x, double y, double z) {
        GL11.glVertex3d(interpolate(entity.lastTickPosX, entity.posX, partial) - x,
                interpolate(entity.lastTickPosY, entity.posY, partial) + offsetY - y,
                interpolate(entity.lastTickPosZ, entity.posZ, partial) - z);
    }

    private static double interpolate(double previous, double current, float partial) {
        return previous + (current - previous) * partial;
    }

    private static final class Cable {
        final int controllerId, droneId, remaining;
        final long expires;

        Cable(int controllerId, int droneId, int remaining, long expires) {
            this.controllerId = controllerId;
            this.droneId = droneId;
            this.remaining = remaining;
            this.expires = expires;
        }
    }
}
