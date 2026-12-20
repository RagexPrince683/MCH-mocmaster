package mcheli.uav;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_ClientKeyBindings;
import mcheli.MCH_Key;
import mcheli.MCH_Lib;
import mcheli.MCH_Packet;
import mcheli.MCH_PacketHandler;
import mcheli.MCH_ViewEntityDummy;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_PacketPlayerControlBase;
import mcheli.wrapper.W_Network;
import mcheli.wrapper.W_PacketBase;
import mcheli.wrapper.W_Reflection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovementInput;

@SideOnly(Side.CLIENT)
public final class MCH_RemoteClient {
    private static final Minecraft MC = Minecraft.getMinecraft();
    private static MCH_PacketRemoteStatus.Vehicle selected;
    private static MCH_EntityBaseVehicle vehicle;
    private static EntityClientPlayerMP player;
    private static Entity mount;
    private static ItemStack controller;
    private static MovementInput movement;
    private static final MovementInput NO_MOVEMENT = new MovementInput();
    private static long token;
    private static int connectTick, perspective;
    private static boolean consolePressed, exitPressed;
    private static float yaw, pitch, prevYaw, prevPitch, thirdPersonDistance;
    private static float bodyYaw, bodyPitch, prevBodyYaw, prevBodyPitch, headYaw, prevHeadYaw;
    private static boolean aiming;

    private MCH_RemoteClient() {}

    public static void open(boolean onboard) {
        if (token == 0 && MC.thePlayer != null) MC.displayGuiScreen(new MCH_GuiRemoteControl(onboard));
    }

    public static void receive(MCH_PacketRemoteStatus status) {
        if (status.state == MCH_PacketRemoteStatus.FIBER_LINK) {
            MCH_FiberCableRenderer.receive(MC, status);
            return;
        }
        if (status.state == MCH_PacketRemoteStatus.PANEL || status.state == MCH_PacketRemoteStatus.DEPLOY_FAILED) {
            if (MC.currentScreen instanceof MCH_GuiRemoteControl) ((MCH_GuiRemoteControl)MC.currentScreen).update(status);
            return;
        }
        if (status.state == MCH_PacketRemoteStatus.DISCONNECTED) {
            if (token == status.token) stop(false, status.message);
            return;
        }
        if (!(MC.currentScreen instanceof MCH_GuiRemoteControl) || MC.thePlayer == null) {
            sendEnd(status.token);
            return;
        }
        player = MC.thePlayer;
        mount = player.ridingEntity;
        controller = mount == null ? player.getCurrentEquippedItem() : null;
        selected = status.vehicles.get(0);
        token = status.token;
        connectTick = player.ticksExisted;
        perspective = MC.gameSettings.thirdPersonView;
        thirdPersonDistance = W_Reflection.getThirdPersonDistance();
        movement = player.movementInput;
        player.movementInput = NO_MOVEMENT;
        MC.gameSettings.thirdPersonView = 0;
        MC.displayGuiScreen(null);
    }

    public static void tick() {
        EntityClientPlayerMP local = MC.thePlayer;
        boolean console = MCH_Key.isKeyDown(MCH_ClientKeyBindings.REMOTE_CONTROL.binding);
        boolean exit = MCH_Key.isKeyDown(MCH_ClientKeyBindings.EXIT.binding);
        boolean openPressed = console && !consolePressed;
        boolean releasePressed = exit && !exitPressed;
        consolePressed = console;
        exitPressed = exit;
        if (token == 0L) {
            if (openPressed && local != null && MC.currentScreen == null) {
                if (MCH_RemoteControl.onboardHost(local) != null) open(true);
                else if (local.ridingEntity == null && MCH_ItemRemoteControl.isController(local.getCurrentEquippedItem())) open(false);
            }
            return;
        }
        if (local != player || MC.theWorld != player.worldObj || player.isDead) {
            stop(false, null);
            return;
        }
        if (openPressed || releasePressed || MC.currentScreen != null || player.ridingEntity != mount
                || (mount == null && player.getCurrentEquippedItem() != controller)) {
            stop(true, "Disconnected");
            return;
        }
        Entity tracked = MC.theWorld.getEntityByID(selected.entityId);
        if (vehicle == null) {
            if (tracked instanceof MCH_EntityBaseVehicle && !selected.commonId.isEmpty()
                    && selected.commonId.equals(((MCH_EntityBaseVehicle)tracked).getCommonUniqueId())) {
                vehicle = (MCH_EntityBaseVehicle)tracked;
                if (vehicle.getAcInfo() != null) {
                    yaw = prevYaw = vehicle.getLastRiderYaw();
                    pitch = prevPitch = vehicle.getLastRiderPitch();
                    MCH_RemoteControl.setClientLink(player, vehicle);
                    vehicle.beginRemoteOperation();
                } else {
                    vehicle = null;
                }
            }
            if (vehicle == null && player.ticksExisted - connectTick >= 30) stop(true, "Vehicle is not tracked");
            if (vehicle == null) return;
        }
        if (vehicle != tracked || vehicle.isDead || vehicle.isDestroyed()) {
            stop(true, "Connection lost");
            return;
        }
        if (player.ticksExisted % 4 == 0) {
            sendAim();
        }
    }

    private static void sendAim() {
        MCH_PacketRemoteRequest heartbeat = new MCH_PacketRemoteRequest(MCH_PacketRemoteRequest.HEARTBEAT, false);
        heartbeat.token = token;
        heartbeat.yaw = aiming ? player.rotationYaw : yaw;
        heartbeat.pitch = aiming ? player.rotationPitch : pitch;
        W_Network.sendToServer(heartbeat);
    }

    public static long token() {
        return token;
    }

    public static void stop(boolean notifyServer, String message) {
        if (token == 0L) return;
        if (notifyServer) sendEnd(token);
        popAim();
        MCH_RemoteControl.setClientLink(null, null);
        if (vehicle != null) vehicle.endRemoteOperation(player);
        if (player.movementInput == NO_MOVEMENT) player.movementInput = movement;
        MC.gameSettings.thirdPersonView = perspective;
        if (MC.renderViewEntity instanceof MCH_ViewEntityDummy) MCH_Lib.setRenderViewEntity(MC.thePlayer);
        W_Reflection.setCameraRoll(0.0F);
        W_Reflection.setCameraZoom(1.0F);
        W_Reflection.setThirdPersonDistance(thirdPersonDistance);
        MCH_Lib.enableFirstPersonItemRender();
        if (message != null && MC.thePlayer == player) player.addChatMessage(new ChatComponentText("RC: " + message));
        token = 0L;
        player = null;
        vehicle = null;
        selected = null;
        controller = null;
        movement = null;
        mount = null;
    }

    private static void sendEnd(long sessionToken) {
        MCH_PacketRemoteRequest end = new MCH_PacketRemoteRequest(MCH_PacketRemoteRequest.END, false);
        end.token = sessionToken;
        W_Network.sendToServer(end);
    }

    public static W_PacketBase wrap(W_PacketBase packet) {
        if (vehicle == null || !(packet instanceof MCH_Packet)
                || !MCH_PacketHandler.isRemoteInput(((MCH_Packet)packet).getMessageID())) return packet;
        MCH_PacketRemoteRequest input = new MCH_PacketRemoteRequest(MCH_PacketRemoteRequest.INPUT, false);
        input.token = token;
        if (packet instanceof MCH_PacketPlayerControlBase && ((MCH_PacketPlayerControlBase)packet).useWeapon) sendAim();
        input.input = packet.createData();
        return input;
    }

    public static void pushAim() {
        if (vehicle == null || aiming) return;
        bodyYaw = player.rotationYaw;
        bodyPitch = player.rotationPitch;
        prevBodyYaw = player.prevRotationYaw;
        prevBodyPitch = player.prevRotationPitch;
        headYaw = player.rotationYawHead;
        prevHeadYaw = player.prevRotationYawHead;
        player.rotationYaw = yaw;
        player.rotationPitch = pitch;
        player.prevRotationYaw = prevYaw;
        player.prevRotationPitch = prevPitch;
        aiming = true;
    }

    public static void popAim() {
        if (!aiming) return;
        yaw = player.rotationYaw;
        pitch = player.rotationPitch;
        prevYaw = player.prevRotationYaw;
        prevPitch = player.prevRotationPitch;
        player.rotationYaw = bodyYaw;
        player.rotationPitch = bodyPitch;
        player.prevRotationYaw = prevBodyYaw;
        player.prevRotationPitch = prevBodyPitch;
        player.rotationYawHead = headYaw;
        player.prevRotationYawHead = prevHeadYaw;
        aiming = false;
    }

    public static void camera(boolean updatePosition) {
        if (vehicle == null) return;
        MCH_ViewEntityDummy camera = MCH_ViewEntityDummy.getInstance(player.worldObj);
        if (updatePosition) camera.update(vehicle.camera);
        int blockX = MathHelper.floor_double(camera.posX);
        int blockY = MathHelper.floor_double(camera.posY);
        int blockZ = MathHelper.floor_double(camera.posZ);
        AxisAlignedBB obstruction = player.worldObj.getBlock(blockX, blockY, blockZ)
                .getCollisionBoundingBoxFromPool(player.worldObj, blockX, blockY, blockZ);
        if (obstruction != null && camera.posX > obstruction.minX && camera.posX < obstruction.maxX
                && camera.posY >= obstruction.minY && camera.posY < obstruction.maxY
                && camera.posZ > obstruction.minZ && camera.posZ < obstruction.maxZ) {
            MCH_ViewEntityDummy.setCameraPosition(camera.posX, obstruction.maxY + 0.05D, camera.posZ);
        }
        camera.rotationYaw = aiming ? player.rotationYaw : yaw;
        camera.prevRotationYaw = aiming ? player.prevRotationYaw : prevYaw;
        camera.rotationPitch = aiming ? player.rotationPitch : pitch;
        camera.prevRotationPitch = aiming ? player.prevRotationPitch : prevPitch;
        MCH_Lib.setRenderViewEntity(camera);
        MCH_Lib.disableFirstPersonItemRender(player.getCurrentEquippedItem());
    }

    public static void drawHud() {
        if (vehicle == null || MC.gameSettings.hideGUI) return;
        ScaledResolution screen = new ScaledResolution(MC, MC.displayWidth, MC.displayHeight);
        String exitKey = GameSettings.getKeyDisplayString(MCH_ClientKeyBindings.EXIT.getKeyCode());
        String exit = "  [" + exitKey + " to exit]";
        int cable = MCH_FiberCableRenderer.remaining(token);
        String linkLabel = "Fiber connected".equals(selected.status) ? "Fiber connected: " : "RC connected: ";
        String name = MC.fontRenderer.trimStringToWidth(linkLabel + selected.name,
                Math.max(0, screen.getScaledWidth() - MC.fontRenderer.getStringWidth(exit) - 12));
        String label = name + exit;
        String mode = vehicle.getIsGunnerMode(player) ? "Gunner" : vehicle.isHoveringMode() ? "Hover" : "Pilot";
        String telemetry = "HP " + vehicle.getHP() + "/" + vehicle.getMaxHP() + "   Fuel "
                + fuel(vehicle.getFuel(), vehicle.getMaxFuel()) + "   " + mode;
        if (cable >= 0) telemetry += "   Cable " + cable + " blocks";
        int center = screen.getScaledWidth() / 2;
        int halfWidth = Math.max(MC.fontRenderer.getStringWidth(label), MC.fontRenderer.getStringWidth(telemetry)) / 2 + 4;
        Gui.drawRect(center - halfWidth, 2, center + halfWidth, 25, 0xAF151B20);
        MC.fontRenderer.drawStringWithShadow(label, center - MC.fontRenderer.getStringWidth(label) / 2, 5, 0xC5F0D1);
        MC.fontRenderer.drawStringWithShadow(telemetry, center - MC.fontRenderer.getStringWidth(telemetry) / 2, 15, 0xFFFFFF);
    }

    static String fuel(int fuel, int capacity) {
        return capacity > 0 ? fuel + "/" + capacity : "Not required";
    }
}
