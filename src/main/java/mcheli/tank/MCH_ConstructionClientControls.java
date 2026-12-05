package mcheli.tank;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_ClientKeyBindings.PolledBinding;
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
    private final KeyBinding toggleKey = new PolledBinding("key.mcheli.construction.toggle", Keyboard.KEY_H, CATEGORY);
    private final KeyBinding nextKey = new PolledBinding("key.mcheli.construction.next", Keyboard.KEY_X, CATEGORY);
    private final KeyBinding increaseKey = new PolledBinding("key.mcheli.construction.increase", Keyboard.KEY_B, CATEGORY);
    private final KeyBinding decreaseKey = new PolledBinding("key.mcheli.construction.decrease", Keyboard.KEY_Z, CATEGORY);
    private final KeyBinding dischargeKey = new PolledBinding("key.mcheli.construction.discharge", Keyboard.KEY_G, CATEGORY);
    private final KeyBinding boomKey = new PolledBinding("key.mcheli.construction.boom", Keyboard.KEY_N, CATEGORY);
    private final KeyBinding transportKey = new PolledBinding("key.mcheli.construction.transport", Keyboard.KEY_I, CATEGORY);

    private final Minecraft minecraft;
    private MCH_EntityTank tank;
    private MCH_ConstructionDefinition definition;
    private boolean active;
    private boolean toggleHeld, nextHeld, boomHeld, dischargeHeld;
    private boolean togglePressed, nextPressed, boomPressed, dischargePressed;
    private int joint, boom, drillMask, lastDirection, lastAction;

    MCH_ConstructionClientControls(Minecraft minecraft) {
        this.minecraft = minecraft;
        for (KeyBinding key : new KeyBinding[]{toggleKey, nextKey, increaseKey, decreaseKey, dischargeKey, boomKey, transportKey}) {
            ClientRegistry.registerKeyBinding(key);
        }
        MinecraftForge.EVENT_BUS.register(this);
    }

    void pollKeys() {
        boolean toggle = GameSettings.isKeyDown(toggleKey);
        boolean next = GameSettings.isKeyDown(nextKey);
        boolean selectBoom = GameSettings.isKeyDown(boomKey);
        boolean discharge = GameSettings.isKeyDown(dischargeKey);
        togglePressed = toggle && !toggleHeld;
        nextPressed = next && !nextHeld;
        boomPressed = selectBoom && !boomHeld;
        dischargePressed = discharge && !dischargeHeld;
        toggleHeld = toggle;
        nextHeld = next;
        boomHeld = selectBoom;
        dischargeHeld = discharge;
    }

    boolean update(EntityPlayer player, MCH_EntityTank mounted) {
        MCH_ConstructionEquipment equipment = mounted.getConstructionControlTarget(player).getConstructionEquipment();
        MCH_ConstructionDefinition currentDefinition = equipment.definition;
        if (tank != mounted || definition != currentDefinition) {
            reset();
            tank = mounted;
            definition = currentDefinition;
            if (definition.hasDrills()) joint = firstDrillJoint();
        }
        if (togglePressed) {
            active = !active;
            if (!active) release(mounted);
        }
        if (!active) return false;
        int direction = (GameSettings.isKeyDown(increaseKey) ? 1 : 0) - (GameSettings.isKeyDown(decreaseKey) ? 1 : 0);
        if (definition.hasDrills()) {
            updateDrill(player, mounted, direction);
            return true;
        }
        if (nextPressed) joint = equipment.nextManualJoint(joint);
        int action = equipment.supportsDischarge()
                && GameSettings.isKeyDown(dischargeKey) ? MCH_ConstructionEquipment.DISCHARGE : MCH_ConstructionEquipment.WORK;
        if (nextPressed || direction != lastDirection || action != lastAction || player.ticksExisted % 2 == 0) {
            send(mounted, direction, action);
        }
        return true;
    }

    private int firstDrillJoint() {
        if (boom == definition.tools.size()) return definition.stabilizer;
        int first = definition.tools.get(boom).joint;
        while (definition.joints.get(first).parent >= 0) first = definition.joints.get(first).parent;
        return first;
    }

    private int nextDrillJoint() {
        if (boom == definition.tools.size()) return definition.stabilizer;
        for (int i = definition.tools.get(boom).joint; i >= 0; i = definition.joints.get(i).parent) {
            if (definition.joints.get(i).parent == joint) return i;
        }
        return firstDrillJoint();
    }

    private void updateDrill(EntityPlayer player, MCH_EntityTank mounted, int direction) {
        if (boomPressed) {
            boom = (boom + 1) % (definition.tools.size() + 1);
            joint = firstDrillJoint();
        } else if (nextPressed) {
            joint = nextDrillJoint();
        }
        if (dischargePressed && boom < definition.tools.size()) drillMask ^= 1 << boom;
        boolean transport = GameSettings.isKeyDown(transportKey);
        if (transport || joint == definition.stabilizer && direction * definition.joints.get(joint).rate > 0) drillMask = 0;
        int action = transport ? MCH_ConstructionEquipment.TRANSPORT : MCH_ConstructionEquipment.DRILL_MODE + drillMask;
        if (boomPressed || nextPressed || direction != lastDirection || action != lastAction || player.ticksExisted % 2 == 0) {
            send(mounted, direction, action);
        }
    }

    void release(MCH_EntityTank mounted) {
        drillMask = 0;
        if (tank == mounted && lastAction != MCH_ConstructionEquipment.NO_ACTION) {
            send(mounted, 0, MCH_ConstructionEquipment.NO_ACTION);
        }
    }

    void reset() {
        tank = null;
        definition = null;
        active = false;
        joint = boom = drillMask = lastDirection = lastAction = 0;
    }

    boolean usesToggleKey(int keyCode) {
        return toggleKey.getKeyCode() == keyCode;
    }

    private void send(MCH_EntityTank mounted, int direction, int action) {
        MCH_EntityTank target = mounted.getConstructionControlTarget(minecraft.thePlayer);
        MCH_MOD.newPacketHandler.sendToServer(new PacketConstructionControl(target.getEntityId(), joint, direction, action));
        lastDirection = direction;
        lastAction = action;
    }

    @SubscribeEvent
    public void drawHud(RenderGameOverlayEvent.Post event) {
        EntityPlayer player = minecraft.thePlayer;
        if (event.type != RenderGameOverlayEvent.ElementType.ALL || minecraft.gameSettings.hideGUI
                || player == null || tank == null || player.ridingEntity != tank || tank.isDestroyed()) return;
        MCH_ConstructionEquipment equipment = tank.getConstructionControlTarget(player).getConstructionEquipment();
        if (equipment == null || equipment.definition != definition) return;
        String component = I18n.format("mcheli.construction.joint." + definition.joints.get(joint).name);
        String status = I18n.format(active ? "mcheli.construction.hud.active" : "mcheli.construction.hud.inactive",
                component, keyName(toggleKey));
        int y = event.resolution.getScaledHeight() - (definition.hasDrills() ? 77 : 57);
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
        if (equipment.hasPlanter()) {
            String state = I18n.format(equipment.planterReady() ? "mcheli.agriculture.hud.planter_ready"
                    : "mcheli.agriculture.hud.planter_stowed");
            minecraft.fontRenderer.drawStringWithShadow(state, 6, y + 20, 0xFFFFFF);
        }
        if (definition.hasDrills()) {
            drawDrillHud(equipment, y);
        } else if (definition.harvester != null) {
            int cargo = tank.getDataWatcher().getWatchableObjectInt(MCH_CombineHarvest.STATUS_WATCHER_ID);
            boolean full = (cargo & MCH_CombineHarvest.CARGO_FULL) != 0;
            String harvestState = I18n.format((cargo & MCH_CombineHarvest.HARVESTING) != 0 ? "mcheli.agriculture.hud.harvesting"
                    : (cargo & MCH_CombineHarvest.HEADER_UP) != 0 ? "mcheli.agriculture.hud.header_up"
                    : "mcheli.agriculture.hud.harvest_ready");
            String capacity = I18n.format(full ? "mcheli.agriculture.hud.cargo_full" : "mcheli.agriculture.hud.cargo",
                    harvestState, cargo & MCH_CombineHarvest.CARGO_SLOTS, tank.getSizeInventory());
            minecraft.fontRenderer.drawStringWithShadow(capacity, 6, y - 10, full ? 0xFF6666 : 0xFFFFFF);
        } else if (definition.primaryTool().operation == MCH_ConstructionDefinition.Operation.PAVE) {
            MCH_ConstructionDefinition.Tool tool = definition.primaryTool();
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

    private void drawDrillHud(MCH_ConstructionEquipment equipment, int y) {
        int status = tank.getDataWatcher().getWatchableObjectInt(MCH_ConstructionDrill.STATUS_WATCHER_ID);
        boolean full = (status & MCH_ConstructionDrill.CARGO_FULL) != 0;
        boolean legs = (status & MCH_ConstructionDrill.STABILIZED) != 0;
        String support = I18n.format(legs ? "mcheli.construction.drill.deployed"
                : equipment.locksVehicle() ? "mcheli.construction.drill.moving_legs" : "mcheli.construction.drill.retracted");
        String cargo = I18n.format(full ? "mcheli.construction.drill.cargo_full" : "mcheli.construction.drill.cargo",
                support, status & MCH_ConstructionDrill.CARGO_SLOTS, tank.getSizeInventory());
        minecraft.fontRenderer.drawStringWithShadow(cargo, 6, y - 10, full ? 0xFF6666 : 0xFFFFFF);
        if (!active) return;
        String controls = I18n.format("mcheli.construction.drill.controls", keyName(boomKey), keyName(dischargeKey), keyName(transportKey));
        minecraft.fontRenderer.drawStringWithShadow(controls, 6, y + 20, 0xFFFFFF);
        for (int i = 0; i < definition.tools.size(); ++i) {
            int state = (status >>> (8 + i * 7)) & 127;
            String key;
            switch (state) {
                case MCH_ConstructionDrill.IDLE: key = (drillMask & (1 << i)) != 0 ? "armed" : "idle"; break;
                case MCH_ConstructionDrill.SEEKING: key = "seeking"; break;
                case MCH_ConstructionDrill.BLOCKED: key = "blocked"; break;
                case MCH_ConstructionDrill.NO_CAPACITY: key = "no_capacity"; break;
                case MCH_ConstructionDrill.END_OF_FEED: key = "end_of_feed"; break;
                default: key = "progress"; break;
            }
            String label = I18n.format("mcheli.construction.drill.boom." + definition.tools.get(i).label);
            String text = I18n.format("mcheli.construction.drill.line", i == boom ? "> " : "", label,
                    I18n.format("mcheli.construction.drill." + key, state - MCH_ConstructionDrill.CUTTING));
            minecraft.fontRenderer.drawStringWithShadow(text, 6, y + 30 + i * 10, i == boom ? 0xFFF0A6 : 0xFFFFFF);
        }
    }

    private static String keyName(KeyBinding key) {
        return GameSettings.getKeyDisplayString(key.getKeyCode());
    }
}
