package mcheli.uav;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.Collections;
import java.util.List;
import mcheli.wrapper.W_Network;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

@SideOnly(Side.CLIENT)
final class MCH_GuiRemoteControl extends GuiScreen {
    private final boolean onboard;
    private List<MCH_PacketRemoteStatus.Vehicle> vehicles = Collections.emptyList();
    private String status = "Checking connection...";
    private String deploymentMessage = "";
    private int index, refreshTicks, deployWaitTicks;
    private int droneSlot = -1;
    private GuiButton connect, previous, next, deploy, selectDrone;

    MCH_GuiRemoteControl(boolean onboard) {
        this.onboard = onboard;
    }

    @Override
    public void initGui() {
        int x = width / 2;
        int y = height / 2;
        previous = new GuiButton(0, x - 107, y + 31, 24, 20, "<");
        next = new GuiButton(1, x + 83, y + 31, 24, 20, ">");
        connect = new GuiButton(2, x - 77, y + 31, 154, 20, "Take remote control");
        buttonList.add(previous);
        buttonList.add(next);
        buttonList.add(connect);
        if (!onboard) {
            selectDrone = new GuiButton(4, x - 107, y + 55, 130, 20, "");
            deploy = new GuiButton(5, x + 27, y + 55, 80, 20, "Deploy drone");
            buttonList.add(selectDrone);
            buttonList.add(deploy);
        }
        buttonList.add(new GuiButton(3, x - 77, y + (onboard ? 55 : 79), 154, 20, "Close"));
        refreshButtons();
        refreshTicks = 0;
    }

    @Override
    public void updateScreen() {
        if (deployWaitTicks > 0 && --deployWaitTicks == 0) {
            deploymentMessage = "No deployment response from the server.";
            refreshButtons();
        }
        if (refreshTicks-- <= 0) {
            W_Network.sendToServer(new MCH_PacketRemoteRequest(MCH_PacketRemoteRequest.LIST, onboard));
            refreshTicks = 20;
        }
    }

    void update(MCH_PacketRemoteStatus packet) {
        if (packet.state == MCH_PacketRemoteStatus.DEPLOY_FAILED) {
            deployWaitTicks = 0;
            deploymentMessage = packet.message;
            refreshButtons();
            return;
        }
        MCH_PacketRemoteStatus.Vehicle old = selected();
        vehicles = packet.vehicles;
        index = Math.min(index, Math.max(0, vehicles.size() - 1));
        if (old != null) {
            for (int i = 0; i < vehicles.size(); i++) {
                if (old.uuid.equals(vehicles.get(i).uuid)) {
                    index = i;
                    break;
                }
            }
        }
        status = packet.message;
        refreshButtons();
    }

    private MCH_PacketRemoteStatus.Vehicle selected() {
        return vehicles.isEmpty() ? null : vehicles.get(index);
    }

    private void refreshButtons() {
        previous.visible = next.visible = onboard;
        previous.enabled = index > 0;
        next.enabled = index + 1 < vehicles.size();
        connect.enabled = deployWaitTicks == 0 && selected() != null && "Ready".equals(selected().status);
        if (onboard) return;
        ItemStack drone = selectedDrone();
        if (!MCH_HandheldUavDeployment.isDroneItem(drone)) {
            droneSlot = nextDroneSlot();
            drone = selectedDrone();
        }
        boolean moreDrones = drone != null && nextDroneSlot() != droneSlot;
        selectDrone.displayString = drone == null ? "No small UAV in inventory"
                : fontRendererObj.trimStringToWidth(drone.getDisplayName(), moreDrones ? 108 : 120)
                        + (moreDrones ? " >" : "");
        selectDrone.enabled = deployWaitTicks == 0 && moreDrones;
        deploy.enabled = deployWaitTicks == 0 && drone != null
                && MCH_ItemRemoteControl.isController(mc.thePlayer.getCurrentEquippedItem());
    }

    private ItemStack selectedDrone() {
        return droneSlot >= 0 ? mc.thePlayer.inventory.getStackInSlot(droneSlot) : null;
    }

    private int nextDroneSlot() {
        ItemStack[] inventory = mc.thePlayer.inventory.mainInventory;
        for (int offset = 1; offset <= inventory.length; offset++) {
            int slot = (droneSlot + offset) % inventory.length;
            if (MCH_HandheldUavDeployment.isDroneItem(inventory[slot])) return slot;
        }
        return -1;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) index--;
        if (button.id == 1) index++;
        if (button.id == 2 && selected() != null) {
            MCH_PacketRemoteRequest request = new MCH_PacketRemoteRequest(MCH_PacketRemoteRequest.START, onboard);
            request.entityId = selected().entityId;
            request.uuid = selected().uuid;
            W_Network.sendToServer(request);
            connect.enabled = false;
            return;
        }
        if (button.id == 3) mc.displayGuiScreen(null);
        if (button.id == 4) {
            droneSlot = nextDroneSlot();
            deploymentMessage = "";
        }
        ItemStack drone = selectedDrone();
        if (button.id == 5 && MCH_HandheldUavDeployment.isDroneItem(drone)) {
            MCH_PacketRemoteRequest request = new MCH_PacketRemoteRequest(MCH_PacketRemoteRequest.DEPLOY, false);
            request.controllerSlot = mc.thePlayer.inventory.currentItem;
            request.droneSlot = droneSlot;
            request.droneItemId = Item.getIdFromItem(drone.getItem());
            request.uuid = MCH_ItemRemoteControl.pairing(mc.thePlayer.getCurrentEquippedItem());
            deployWaitTicks = 60;
            deploymentMessage = "Deploying drone...";
            W_Network.sendToServer(request);
        }
        refreshButtons();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int x = width / 2;
        int y = height / 2;
        drawCenteredString(fontRendererObj, onboard ? "Onboard UAV Control" : "Remote Vehicle Controller", x, y - 56, 0xFFFFFF);
        MCH_PacketRemoteStatus.Vehicle vehicle = selected();
        if (vehicle == null) {
            drawCenteredString(fontRendererObj, status, x, y - 7, 0xE0E0E0);
        } else {
            drawCenteredString(fontRendererObj, vehicle.name, x, y - 38, 0xFFFFFF);
            drawCenteredString(fontRendererObj, vehicle.status, x, y - 24, 0xC5F0D1);
            drawCenteredString(fontRendererObj, "HP " + vehicle.hp + "/" + vehicle.maxHp
                    + "   Fuel " + MCH_RemoteClient.fuel(vehicle.fuel, vehicle.maxFuel), x, y - 9, 0xFFFFFF);
            drawCenteredString(fontRendererObj, "Modes: " + vehicle.modes, x, y + 7, 0xE0E0E0);
        }
        if (!onboard) {
            String message = deploymentMessage.isEmpty() ? "Aim at nearby ground before opening the controller." : deploymentMessage;
            drawCenteredString(fontRendererObj, message, x, y + 19, 0xE0E0E0);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
