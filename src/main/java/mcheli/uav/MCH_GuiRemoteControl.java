package mcheli.uav;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.Collections;
import java.util.List;
import mcheli.wrapper.W_Network;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

@SideOnly(Side.CLIENT)
final class MCH_GuiRemoteControl extends GuiScreen {
    private final boolean onboard;
    private List<MCH_PacketRemoteStatus.Vehicle> vehicles = Collections.emptyList();
    private String status = "Checking connection...";
    private int index, refreshTicks;
    private GuiButton connect, previous, next;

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
        buttonList.add(new GuiButton(3, x - 77, y + 55, 154, 20, "Close"));
        refreshButtons();
        refreshTicks = 0;
    }

    @Override
    public void updateScreen() {
        if (refreshTicks-- <= 0) {
            W_Network.sendToServer(new MCH_PacketRemoteRequest(MCH_PacketRemoteRequest.LIST, onboard));
            refreshTicks = 20;
        }
    }

    void update(MCH_PacketRemoteStatus packet) {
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
        connect.enabled = selected() != null && "Ready".equals(selected().status);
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
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
