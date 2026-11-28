package mcheli.tank;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_VehicleItemSupply;
import mcheli.network.packets.PacketConstructionControl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.input.Keyboard;

@SideOnly(Side.CLIENT)
public final class MCH_ConstructionClientControls {
    private static final String CATEGORY = "key.categories.mcheli.construction";
    private final KeyBinding toggleKey = new KeyBinding("key.mcheli.construction.toggle", Keyboard.KEY_H, CATEGORY);
    private final KeyBinding nextKey = new KeyBinding("key.mcheli.construction.next", Keyboard.KEY_X, CATEGORY);
    private final KeyBinding increaseKey = new KeyBinding("key.mcheli.construction.increase", Keyboard.KEY_B, CATEGORY);
    private final KeyBinding decreaseKey = new KeyBinding("key.mcheli.construction.decrease", Keyboard.KEY_Z, CATEGORY);
    private final KeyBinding dischargeKey = new KeyBinding("key.mcheli.construction.discharge", Keyboard.KEY_G, CATEGORY);

    private final Minecraft minecraft;
    private MCH_EntityTank tank;
    private MCH_ConstructionDefinition definition;
    private boolean active;
    private boolean toggleHeld, nextHeld, togglePressed, nextPressed;
    private int joint, lastDirection, lastAction;

    MCH_ConstructionClientControls(Minecraft minecraft) {
        this.minecraft = minecraft;
        for (KeyBinding key : new KeyBinding[]{toggleKey, nextKey, increaseKey, decreaseKey, dischargeKey}) {
            ClientRegistry.registerKeyBinding(key);
        }
        MinecraftForge.EVENT_BUS.register(this);
    }

    void pollKeys() {
        boolean toggle = GameSettings.isKeyDown(toggleKey);
        boolean next = GameSettings.isKeyDown(nextKey);
        togglePressed = toggle && !toggleHeld;
        nextPressed = next && !nextHeld;
        toggleHeld = toggle;
        nextHeld = next;
    }

    boolean update(EntityPlayer player, MCH_EntityTank mounted) {
        MCH_ConstructionDefinition currentDefinition = mounted.getConstructionEquipment().definition;
        if (tank != mounted || definition != currentDefinition) {
            reset();
            tank = mounted;
            definition = currentDefinition;
        }
        if (togglePressed) {
            active = !active;
            if (!active) release(mounted);
        }
        if (!active) return false;
        MCH_ConstructionEquipment equipment = mounted.getConstructionEquipment();
        if (nextPressed) joint = equipment.nextManualJoint(joint);
        int direction = (GameSettings.isKeyDown(increaseKey) ? 1 : 0) - (GameSettings.isKeyDown(decreaseKey) ? 1 : 0);
        int action = equipment.supportsDischarge()
                && GameSettings.isKeyDown(dischargeKey) ? MCH_ConstructionEquipment.DISCHARGE : MCH_ConstructionEquipment.WORK;
        if (nextPressed || direction != lastDirection || action != lastAction || player.ticksExisted % 2 == 0) {
            send(mounted, direction, action);
        }
        return true;
    }

    void release(MCH_EntityTank mounted) {
        if (tank == mounted && lastAction != MCH_ConstructionEquipment.NO_ACTION) {
            send(mounted, 0, MCH_ConstructionEquipment.NO_ACTION);
        }
    }

    void reset() {
        tank = null;
        definition = null;
        active = false;
        joint = lastDirection = lastAction = 0;
    }

    boolean usesToggleKey(int keyCode) {
        return toggleKey.getKeyCode() == keyCode;
    }

    private void send(MCH_EntityTank mounted, int direction, int action) {
        MCH_MOD.newPacketHandler.sendToServer(new PacketConstructionControl(mounted.getEntityId(), joint, direction, action));
        lastDirection = direction;
        lastAction = action;
    }

    @SubscribeEvent
    public void drawHud(RenderGameOverlayEvent.Post event) {
        EntityPlayer player = minecraft.thePlayer;
        if (event.type != RenderGameOverlayEvent.ElementType.ALL || minecraft.gameSettings.hideGUI
                || player == null || tank == null || player.ridingEntity != tank || tank.isDestroyed()) return;
        MCH_ConstructionEquipment equipment = tank.getConstructionEquipment();
        if (equipment == null || equipment.definition != definition) return;
        String component = I18n.format("mcheli.construction.joint." + definition.joints.get(joint).name);
        String status = I18n.format(active ? "mcheli.construction.hud.active" : "mcheli.construction.hud.inactive",
                component, keyName(toggleKey));
        int y = event.resolution.getScaledHeight() - 57;
        minecraft.fontRenderer.drawStringWithShadow(status, 6, y, 0xFFFFFF);
        if (active) {
            String motion = I18n.format("mcheli.construction.hud.motion", keyName(nextKey), keyName(increaseKey), keyName(decreaseKey));
            minecraft.fontRenderer.drawStringWithShadow(motion, 6, y + 10, 0xFFFFFF);
            if (equipment.supportsDischarge()) {
                String discharge = I18n.format(equipment.hasHarvester() ? "mcheli.agriculture.hud.discharge"
                        : "mcheli.construction.hud.discharge", keyName(dischargeKey));
                minecraft.fontRenderer.drawStringWithShadow(discharge, 6, y + 20, 0xFFFFFF);
            }
        }
        if (definition.harvester != null) {
            int cargo = tank.getDataWatcher().getWatchableObjectInt(MCH_CombineHarvest.STATUS_WATCHER_ID);
            boolean full = (cargo & MCH_CombineHarvest.CARGO_FULL) != 0;
            String harvestState = I18n.format((cargo & MCH_CombineHarvest.HARVESTING) != 0 ? "mcheli.agriculture.hud.harvesting"
                    : (cargo & MCH_CombineHarvest.HEADER_UP) != 0 ? "mcheli.agriculture.hud.header_up"
                    : "mcheli.agriculture.hud.harvest_ready");
            String capacity = I18n.format(full ? "mcheli.agriculture.hud.cargo_full" : "mcheli.agriculture.hud.cargo",
                    harvestState, cargo & MCH_CombineHarvest.CARGO_SLOTS, tank.getSizeInventory());
            minecraft.fontRenderer.drawStringWithShadow(capacity, 6, y - 10, full ? 0xFF6666 : 0xFFFFFF);
        } else if (definition.tool.operation == MCH_ConstructionDefinition.Operation.PAVE) {
            MCH_ConstructionDefinition.Tool tool = definition.tool;
            boolean lowered = tool.isWorkingAngle(equipment.angle(tool.joint));
            String state = I18n.format(!active ? "mcheli.construction.hud.paving.disabled"
                    : lowered ? "mcheli.construction.hud.paving.ready" : "mcheli.construction.hud.paving.raised");
            MCH_VehicleItemSupply supply = MCH_VehicleItemSupply.PAVING;
            ItemStack stack = supply.getItem(tank);
            String paving = stack == null ? I18n.format("mcheli.construction.hud.paving.empty", state)
                    : I18n.format("mcheli.construction.hud.paving.material", state, stack.getDisplayName(), supply.getCount(tank));
            minecraft.fontRenderer.drawStringWithShadow(paving, 6, y + 20, stack == null ? 0xFF6666 : 0xFFFFFF);
        }
    }

    private static String keyName(KeyBinding key) {
        return GameSettings.getKeyDisplayString(key.getKeyCode());
    }
}
