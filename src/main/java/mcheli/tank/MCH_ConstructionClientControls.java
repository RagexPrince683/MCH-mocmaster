package mcheli.tank;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.Arrays;
import mcheli.MCH_ClientKeyBindings;
import mcheli.MCH_ClientKeyBindings.PolledBinding;
import mcheli.MCH_Key;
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
import org.lwjgl.opengl.Display;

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
    private final KeyBinding[] legacyKeys = {toggleKey, nextKey, increaseKey, decreaseKey, dischargeKey, boomKey, transportKey};
    private final KeyBinding patternKey = binding("pattern", Keyboard.KEY_F6);
    private final KeyBinding bankKey = binding("bank", Keyboard.KEY_F7);
    private final KeyBinding mouseKey = binding("mouse", Keyboard.KEY_F10);
    private final MCH_Key patternPress = new MCH_Key(patternKey);
    private final MCH_Key bankPress = new MCH_Key(bankKey);
    private final MCH_Key mousePress = new MCH_Key(mouseKey);
    private final KeyBinding[] negative = {binding("left_left", Keyboard.KEY_LEFT), binding("left_back", Keyboard.KEY_DOWN),
            binding("right_left", Keyboard.KEY_NUMPAD4), binding("right_back", Keyboard.KEY_NUMPAD2)};
    private final KeyBinding[] positive = {binding("left_right", Keyboard.KEY_RIGHT), binding("left_forward", Keyboard.KEY_UP),
            binding("right_right", Keyboard.KEY_NUMPAD6), binding("right_forward", Keyboard.KEY_NUMPAD8)};
    private final KeyBinding[] newKeys = {patternKey, bankKey, mouseKey, negative[0], positive[0], negative[1],
            positive[1], negative[2], positive[2], negative[3], positive[3]};
    private static final MCH_ClientKeyBindings[] SHARED_KEYS = {MCH_ClientKeyBindings.FARTHER, MCH_ClientKeyBindings.CLOSER,
            MCH_ClientKeyBindings.SCOREBOARD, MCH_ClientKeyBindings.TEAMS, MCH_ClientKeyBindings.SETTINGS};

    private final Minecraft minecraft;
    private final MCH_ConstructionJoystick joystick;
    private final float[] axisInput = new float[MCH_ConstructionDefinition.CONTROL_AXES];
    private final byte[] motion = new byte[MCH_ConstructionDefinition.MAX_JOINTS];
    private final byte[] lastMotion = new byte[MCH_ConstructionDefinition.MAX_JOINTS];
    private MCH_Key[] vehicleKeys;
    private MCH_EntityTank tank;
    private MCH_ConstructionDefinition definition;
    private boolean active;
    private boolean mouseJoystick;
    private int readyAxes;
    private float mouseX, mouseY;
    private boolean toggleHeld, nextHeld, boomHeld, dischargeHeld;
    private boolean togglePressed, nextPressed, boomPressed, dischargePressed;
    private int joint, boom, bank, drillMask, lastAction;

    MCH_ConstructionClientControls(Minecraft minecraft) {
        this.minecraft = minecraft;
        this.joystick = new MCH_ConstructionJoystick(minecraft.mcDataDir);
        for (KeyBinding key : legacyKeys) ClientRegistry.registerKeyBinding(key);
        for (KeyBinding key : newKeys) ClientRegistry.registerKeyBinding(key);
        MinecraftForge.EVENT_BUS.register(this);
    }

    private static KeyBinding binding(String name, int code) {
        return new PolledBinding("key.mcheli.construction." + name, code, CATEGORY);
    }

    void pollKeys(MCH_Key[] vehicleKeys) {
        this.vehicleKeys = vehicleKeys;
        patternPress.update();
        bankPress.update();
        mousePress.update();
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
        if (!minecraft.inGameHasFocus || !Display.isActive()) {
            release(mounted);
            return active;
        }
        if (togglePressed) {
            active = !active;
            if (!active) release(mounted);
        }
        if (!active) return false;
        int direction = (GameSettings.isKeyDown(increaseKey) ? 1 : 0) - (GameSettings.isKeyDown(decreaseKey) ? 1 : 0);
        if (definition.hasDrills()) selectDrill();
        else if (nextPressed) joint = mounted.getConstructionEquipment().nextManualJoint(joint);

        int[][] banks = definition.controlBanks(boom);
        if (banks.length > 0) {
            if (definition.excavatorControls && patternPress.isKeyDown() && available(patternKey)) {
                joystick.switchPattern();
                centerAxes();
            }
            if (banks.length > 1 && bankPress.isKeyDown() && available(bankKey)) {
                bank = (bank + 1) % banks.length;
                centerAxes();
            }
            if (mousePress.isKeyDown() && available(mouseKey)) {
                mouseJoystick = !mouseJoystick;
                centerAxes();
            }
        }
        if (nextPressed) joint = equipment.nextManualJoint(joint);
        sampleMotion(banks, direction);

        MCH_ConstructionEquipment equipment = mounted.getConstructionEquipment();
        int action;
        if (definition.hasDrills()) {
            action = drillAction();
        } else {
            action = equipment.supportsDischarge() && GameSettings.isKeyDown(dischargeKey)
                    ? MCH_ConstructionEquipment.DISCHARGE : MCH_ConstructionEquipment.WORK;
        }
        if (nextPressed || !Arrays.equals(motion, lastMotion) || action != lastAction || player.ticksExisted % 2 == 0) {
            send(mounted, banks.length == 0, direction, action);
        }
        return true;
    }

    private void sampleMotion(int[][] banks, int direction) {
        Arrays.fill(motion, (byte)0);
        if (banks.length > 0) {
            Arrays.fill(axisInput, 0);
            joystick.poll(axisInput);
            int[] layout = banks[bank];
            for (int axis = 0; axis < axisInput.length; ++axis) {
                int mapping = mapping(layout, axis);
                if (mapping == 0) continue;
                boolean negativeDown = MCH_Key.isKeyDown(negative[axis]) && available(negative[axis]);
                boolean positiveDown = MCH_Key.isKeyDown(positive[axis]) && available(positive[axis]);
                float input = axisInput[axis];
                if (negativeDown || positiveDown) input = (positiveDown ? 1 : 0) - (negativeDown ? 1 : 0);
                if ((readyAxes & (1 << axis)) == 0) {
                    if (input == 0) readyAxes |= 1 << axis;
                    continue;
                }
                if (mouseJoystick && !negativeDown && !positiveDown && axis >= 2) {
                    float mouse = (axis == 2 ? mouseX : mouseY) / joystick.mouseTravel;
                    if (mouse != 0) input = Math.max(-1, Math.min(1, mouse));
                }
                motion[Math.abs(mapping) - 1] = (byte)Math.round(input * Integer.signum(mapping)
                        * PacketConstructionControl.FULL_INPUT);
            }
        }
        mouseX = mouseY = 0;
        if (direction != 0) motion[joint] = (byte)(direction * PacketConstructionControl.FULL_INPUT);
    }

    private int mapping(int[] layout, int axis) {
        return layout[definition.excavatorControls && joystick.usesSae() && (axis & 1) != 0 ? 4 - axis : axis];
    }

    private boolean available(KeyBinding binding) {
        int code = binding.getKeyCode();
        if (code == 0) return false;
        for (MCH_Key key : vehicleKeys) if (key.getKeyCode() == code) return false;
        for (MCH_ClientKeyBindings key : SHARED_KEYS) if (key.getKeyCode() == code) return false;
        for (KeyBinding key : legacyKeys) if (key.getKeyCode() == code) return false;
        for (KeyBinding key : newKeys) if (key != binding && key.getKeyCode() == code) return false;
        for (KeyBinding key : minecraft.gameSettings.keyBindings) {
            if (!(key instanceof PolledBinding) && key.getKeyCode() == code) return false;
        }
        return true;
    }

    boolean captureMouse(EntityPlayer player, int dx, int dy) {
        if (!active || !mouseJoystick || player == null || tank == null || player.ridingEntity != tank
                || !tank.isPilot(player) || !tank.canMouseRot() || tank.ridingEntity != null
                || definition.controlBanks(boom).length == 0) return false;
        mouseX += joystick.invertMouseX ? -dx : dx;
        mouseY += joystick.invertMouseY ? -dy : dy;
        return true;
    }

    private void centerAxes() {
        readyAxes = 0;
        mouseX = mouseY = 0;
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

    private void selectDrill() {
        if (boomPressed) {
            boom = (boom + 1) % (definition.tools.size() + 1);
            joint = firstDrillJoint();
            bank = 0;
            centerAxes();
        } else if (nextPressed) {
            joint = nextDrillJoint();
        }
    }

    private int drillAction() {
        if (dischargePressed && boom < definition.tools.size()) drillMask ^= 1 << boom;
        boolean transport = GameSettings.isKeyDown(transportKey);
        int legs = definition.stabilizer;
        if (transport || motion[legs] * definition.joints.get(legs).rate > 0) drillMask = 0;
        return transport ? MCH_ConstructionEquipment.TRANSPORT : MCH_ConstructionEquipment.DRILL_MODE + drillMask;
    }

    void release(MCH_EntityTank mounted) {
        drillMask = 0;
        centerAxes();
        if (tank == mounted && lastAction != MCH_ConstructionEquipment.NO_ACTION) {
            Arrays.fill(motion, (byte)0);
            send(mounted, true, 0, MCH_ConstructionEquipment.NO_ACTION);
        }
    }

    void reset() {
        tank = null;
        definition = null;
        active = false;
        mouseJoystick = false;
        centerAxes();
        Arrays.fill(lastMotion, (byte)0);
        joint = boom = bank = drillMask = lastAction = 0;
    }

    boolean usesToggleKey(int keyCode) {
        return toggleKey.getKeyCode() == keyCode;
    }

    private void send(MCH_EntityTank mounted, boolean legacy, int direction, int action) {
        MCH_EntityTank target = mounted.getConstructionControlTarget(minecraft.thePlayer);
        int entityId = target.getEntityId();
        long remoteToken = mcheli.uav.MCH_RemoteClient.token();
        PacketConstructionControl packet = legacy
                ? new PacketConstructionControl(entityId, joint, direction, action, remoteToken)
                : new PacketConstructionControl(entityId, motion, action, remoteToken);
        MCH_MOD.newPacketHandler.sendToServer(packet);
        System.arraycopy(motion, 0, lastMotion, 0, motion.length);
        lastAction = action;
    }

    @SubscribeEvent
    public void drawHud(RenderGameOverlayEvent.Post event) {
        EntityPlayer player = minecraft.thePlayer;
        if (event.type != RenderGameOverlayEvent.ElementType.ALL || minecraft.gameSettings.hideGUI
                || player == null || tank == null || !tank.isPilot(player)
                || (player.ridingEntity != tank && mcheli.uav.MCH_RemoteControl.target(player) != tank)
                || tank.isDestroyed()) return;
        MCH_ConstructionEquipment equipment = tank.getConstructionControlTarget(player).getConstructionEquipment();
        if (equipment == null || equipment.definition != definition) return;
        String component = I18n.format("mcheli.construction.joint." + definition.joints.get(joint).name);
        String status = I18n.format(active ? "mcheli.construction.hud.active" : "mcheli.construction.hud.inactive",
                component, keyName(toggleKey));
        // Joystick help needs three extra lines. Keep it clear of the gauges and driving HUD.
        int y = definition.controlBanks(boom).length > 0 ? (active ? 56 : 16)
                : event.resolution.getScaledHeight() - (definition.hasDrills() ? 77 : 57);
        minecraft.fontRenderer.drawStringWithShadow(status, 6, y, 0xFFFFFF);
        if (active) {
            drawJoystickHud(y);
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

    private void drawJoystickHud(int y) {
        int[][] banks = definition.controlBanks(boom);
        if (banks.length == 0) return;
        String mouse = I18n.format(mouseJoystick ? "mcheli.construction.hud.mouse_stick"
                : "mcheli.construction.hud.mouse_camera", keyName(mouseKey));
        String layout = definition.excavatorControls
                ? I18n.format("mcheli.construction.hud.pattern", joystick.usesSae() ? "SAE" : "ISO", keyName(patternKey))
                : banks.length > 1 ? I18n.format("mcheli.construction.hud.bank", bank + 1, banks.length, keyName(bankKey)) : "";
        minecraft.fontRenderer.drawStringWithShadow(mouse + "   " + layout, 6, y - 40, 0xFFFFFF);
        minecraft.fontRenderer.drawStringWithShadow(I18n.format("mcheli.construction.hud.left",
                axisLabel(banks[bank], 0), axisLabel(banks[bank], 1)), 6, y - 30, 0xFFFFFF);
        minecraft.fontRenderer.drawStringWithShadow(I18n.format("mcheli.construction.hud.right",
                axisLabel(banks[bank], 2), axisLabel(banks[bank], 3)), 6, y - 20, 0xFFFFFF);
    }

    private String axisLabel(int[] layout, int axis) {
        int mapping = mapping(layout, axis);
        if (mapping == 0) return "—";
        String name = definition.joints.get(Math.abs(mapping) - 1).name;
        String label = I18n.format("mcheli.construction.joint." + name);
        return I18n.format("mcheli.construction.hud.axis", label, keyName(negative[axis]), keyName(positive[axis]));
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
