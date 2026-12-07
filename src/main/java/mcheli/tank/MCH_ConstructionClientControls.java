package mcheli.tank;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.Arrays;
import java.util.Locale;
import mcheli.MCH_ClientKeyBindings;
import mcheli.MCH_ClientKeyBindings.PolledBinding;
import mcheli.MCH_Key;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_VehicleItemSupply;
import mcheli.network.packets.PacketConstructionControl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.Display;

@SideOnly(Side.CLIENT)
public final class MCH_ConstructionClientControls {
    private static final String CATEGORY = "key.categories.mcheli.construction";
    private final KeyBinding toggleKey = binding("toggle", Keyboard.KEY_NUMPAD0);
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
    private final float[] previousInput = new float[axisInput.length];
    private final float[] analogInput = new float[axisInput.length];
    private final int[] fallbackLayout = new int[axisInput.length];
    private final byte[] motion = new byte[MCH_ConstructionDefinition.MAX_JOINTS];
    private final byte[] lastMotion = new byte[MCH_ConstructionDefinition.MAX_JOINTS];
    private MCH_Key[] vehicleKeys;
    private MCH_EntityTank tank;
    private MCH_EntityTank target;
    private MCH_ConstructionDefinition definition;
    private boolean active;
    private boolean mouseJoystick;
    private boolean rotaryRunning;
    private int readyAxes, connectedAxes;
    private float mouseX, mouseY;
    private boolean toggleHeld, nextHeld, boomHeld, dischargeHeld;
    private boolean togglePressed, nextPressed, boomPressed, dischargePressed;
    private int joint = -1, boom, bank, drillMask, lastAction;

    MCH_ConstructionClientControls(Minecraft minecraft) {
        this.minecraft = minecraft;
        this.joystick = new MCH_ConstructionJoystick(minecraft.mcDataDir);
        for (KeyBinding key : legacyKeys) ClientRegistry.registerKeyBinding(key);
        for (KeyBinding key : newKeys) ClientRegistry.registerKeyBinding(key);
    }

    private static KeyBinding binding(String name, int code) {
        return new PolledBinding("key.mcheli.construction." + name, code, CATEGORY);
    }

    void pollKeys(MCH_Key[] vehicleKeys) {
        this.vehicleKeys = vehicleKeys;
        patternPress.update();
        bankPress.update();
        mousePress.update();
        boolean toggle = held(toggleKey);
        boolean next = held(nextKey);
        boolean selectBoom = held(boomKey);
        boolean discharge = held(dischargeKey);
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
        MCH_EntityTank currentTarget = mounted.getConstructionControlTarget(player);
        MCH_ConstructionEquipment equipment = currentTarget.getConstructionEquipment();
        MCH_ConstructionDefinition currentDefinition = equipment.definition;
        if (tank != mounted || target != currentTarget || definition != currentDefinition) {
            reset();
            tank = mounted;
            target = currentTarget;
            definition = currentDefinition;
            selectNextJoint();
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
        if (definition.hasDrills() && boomPressed) {
            boom = (boom + 1) % (definition.tools.size() + 1);
            bank = 0;
            joint = -1;
            selectNextJoint();
            centerAxes();
        } else if (nextPressed && joint >= 0) {
            selectNextJoint();
            if (definition.controlBanks(boom).length == 0) centerAxes();
        }
        int[][] banks = definition.controlBanks(boom);
        if (definition.layout == MCH_ConstructionDefinition.Layout.EXCAVATOR && patternPress.isKeyDown() && available(patternKey)) {
            joystick.switchPattern();
            centerAxes();
        }
        if (banks.length > 1 && bankPress.isKeyDown() && available(bankKey)) {
            bank = (bank + 1) % banks.length;
            centerAxes();
        }
        if (hasRightStick() && mousePress.isKeyDown() && available(mouseKey)) {
            mouseJoystick = !mouseJoystick;
            centerAxes();
        }
        sampleMotion();

        int action;
        if (definition.hasDrills()) {
            action = drillAction();
        } else if (definition.rotaryDrive.length > 0) {
            if (dischargePressed) rotaryRunning = !rotaryRunning;
            action = rotaryRunning ? MCH_ConstructionEquipment.ROTARY_WORK : MCH_ConstructionEquipment.WORK;
        } else {
            action = equipment.supportsDischarge() && held(dischargeKey)
                    ? MCH_ConstructionEquipment.DISCHARGE : MCH_ConstructionEquipment.WORK;
        }
        if (!Arrays.equals(motion, lastMotion) || action != lastAction || player.ticksExisted % 2 == 0) {
            send(action);
        }
        return true;
    }

    private void sampleMotion() {
        Arrays.fill(motion, (byte)0);
        System.arraycopy(axisInput, 0, previousInput, 0, axisInput.length);
        Arrays.fill(axisInput, 0);
        Arrays.fill(analogInput, 0);
        connectedAxes = joystick.poll(analogInput);
        int direction = joint < 0 ? 0 : (held(increaseKey) ? 1 : 0) - (held(decreaseKey) ? 1 : 0);
        int[] layout = layout();
        for (int axis = 0; axis < axisInput.length; ++axis) {
            int mapping = mapping(layout, axis);
            if (mapping == 0) continue;
            boolean negativeDown = held(negative[axis]);
            boolean positiveDown = held(positive[axis]);
            boolean fallback = layout == fallbackLayout && axis == 3 && direction != 0;
            float input = analogInput[axis];
            if (negativeDown || positiveDown) input = (positiveDown ? 1 : 0) - (negativeDown ? 1 : 0);
            if (fallback) input = direction;
            if ((readyAxes & (1 << axis)) == 0) {
                if (!negativeDown && !positiveDown && !fallback && analogInput[axis] == 0) readyAxes |= 1 << axis;
                continue;
            }
            if (mouseJoystick && !negativeDown && !positiveDown && !fallback && axis >= 2) {
                float mouse = (axis == 2 ? mouseX : mouseY) / joystick.mouseTravel;
                if (mouse != 0) input = Math.max(-1, Math.min(1, mouse));
            }
            byte command = (byte)Math.round(input * PacketConstructionControl.FULL_INPUT);
            axisInput[axis] = command / (float)PacketConstructionControl.FULL_INPUT;
            motion[Math.abs(mapping) - 1] = (byte)(command * Integer.signum(mapping));
        }
        mouseX = mouseY = 0;
        if (layout != fallbackLayout && direction != 0) motion[joint] = (byte)(direction * PacketConstructionControl.FULL_INPUT);
    }

    private int[] layout() {
        int[][] banks = definition.controlBanks(boom);
        if (banks.length > 0) return banks[bank];
        fallbackLayout[3] = joint + 1;
        return fallbackLayout;
    }

    private int mapping(int[] layout, int axis) {
        return layout[definition.layout == MCH_ConstructionDefinition.Layout.EXCAVATOR
                && joystick.usesSae() && (axis & 1) != 0 ? 4 - axis : axis];
    }

    private boolean hasRightStick() {
        int[] layout = layout();
        return mapping(layout, 2) != 0 || mapping(layout, 3) != 0;
    }

    private boolean held(KeyBinding binding) {
        return MCH_Key.isKeyDown(binding) && available(binding);
    }

    private boolean available(KeyBinding binding) {
        int code = binding.getKeyCode();
        if (!availableAlongsideVehicleControls(binding)) return false;
        // Give the mode switch priority over controls that require equipment mode.
        if (binding == toggleKey) return true;
        if (usesToggleKey(code)) return false;
        for (KeyBinding key : legacyKeys) if (key != binding && key != toggleKey && key.getKeyCode() == code) return false;
        for (KeyBinding key : newKeys) if (key != binding && key.getKeyCode() == code) return false;
        return true;
    }

    private boolean availableAlongsideVehicleControls(KeyBinding binding) {
        int code = binding.getKeyCode();
        if (code == 0) return false;
        KeyBinding sharedDefault = sharedDefault(binding);
        for (MCH_Key key : vehicleKeys) {
            if (key.getKeyCode() == code && !key.matches(sharedDefault)) return false;
        }
        for (MCH_ClientKeyBindings key : SHARED_KEYS) if (key.getKeyCode() == code) return false;
        for (KeyBinding key : minecraft.gameSettings.keyBindings) {
            if (!(key instanceof PolledBinding) && key.getKeyCode() == code) return false;
        }
        return true;
    }

    private KeyBinding sharedDefault(KeyBinding binding) {
        int key = binding.getKeyCode();
        if (binding == toggleKey && key == Keyboard.KEY_H) return MCH_ClientKeyBindings.VEHICLE_MODE.binding;
        if (binding == dischargeKey && key == Keyboard.KEY_G) return MCH_ClientKeyBindings.NEXT.binding;
        if ((binding == toggleKey || binding == nextKey) && key == Keyboard.KEY_X) return MCH_ClientKeyBindings.WEAPON_MODE.binding;
        if (binding == increaseKey && key == Keyboard.KEY_B) return MCH_ClientKeyBindings.GEAR.binding;
        if (binding == decreaseKey && key == Keyboard.KEY_Z) return MCH_ClientKeyBindings.ZOOM.binding;
        return null;
    }

    boolean captureMouse(EntityPlayer player, int dx, int dy) {
        if (!active || !mouseJoystick || player == null || tank == null || player.ridingEntity != tank
                || !tank.isPilot(player) || !tank.canMouseRot() || tank.ridingEntity != null
                || !hasRightStick()) return false;
        mouseX += joystick.invertMouseX ? -dx : dx;
        mouseY += joystick.invertMouseY ? -dy : dy;
        return true;
    }

    private void centerAxes() {
        readyAxes = 0;
        connectedAxes = 0;
        Arrays.fill(axisInput, 0);
        Arrays.fill(previousInput, 0);
        Arrays.fill(analogInput, 0);
        mouseX = mouseY = 0;
    }

    private void selectNextJoint() {
        int count = definition.joints.size();
        for (int i = 1; i <= count; ++i) {
            int candidate = (joint + i) % count;
            if (!definition.manualJoint(candidate)) continue;
            if (definition.hasDrills()) {
                int member = boom == definition.tools.size() ? definition.stabilizer : definition.tools.get(boom).joint;
                while (member >= 0 && member != candidate) member = definition.joints.get(member).parent;
                if (member < 0) continue;
            }
            boolean mapped = false;
            for (int[] layout : definition.controlBanks(boom)) {
                for (int axis : layout) mapped |= Math.abs(axis) == candidate + 1;
            }
            if (!mapped) {
                joint = candidate;
                return;
            }
        }
        joint = -1;
    }

    private int drillAction() {
        if (dischargePressed && boom < definition.tools.size()) drillMask ^= 1 << boom;
        if (held(transportKey)) {
            drillMask = 0;
            centerAxes();
            Arrays.fill(motion, (byte)0);
            return MCH_ConstructionEquipment.TRANSPORT;
        }
        int legs = definition.stabilizer;
        if (motion[legs] * definition.joints.get(legs).rate > 0) drillMask = 0;
        return MCH_ConstructionEquipment.DRILL_MODE + drillMask;
    }

    void release(MCH_EntityTank mounted) {
        drillMask = 0;
        rotaryRunning = false;
        centerAxes();
        if (tank == mounted && lastAction != MCH_ConstructionEquipment.NO_ACTION) {
            Arrays.fill(motion, (byte)0);
            send(MCH_ConstructionEquipment.NO_ACTION);
        }
    }

    void reset() {
        tank = null;
        target = null;
        definition = null;
        active = false;
        mouseJoystick = false;
        rotaryRunning = false;
        centerAxes();
        Arrays.fill(lastMotion, (byte)0);
        joint = -1;
        boom = bank = drillMask = lastAction = 0;
    }

    boolean usesToggleKey(int keyCode) {
        return toggleKey.getKeyCode() == keyCode && availableAlongsideVehicleControls(toggleKey);
    }

    boolean usesZoomKey(int keyCode) {
        return active && joint >= 0 && decreaseKey.getKeyCode() == keyCode && available(decreaseKey);
    }

    boolean usesDischargeKey(int keyCode) {
        return active && dischargeKey.getKeyCode() == keyCode && available(dischargeKey);
    }

    private void send(int action) {
        MCH_MOD.newPacketHandler.sendToServer(new PacketConstructionControl(target.getEntityId(), motion, action,
                mcheli.uav.MCH_RemoteClient.token()));
        System.arraycopy(motion, 0, lastMotion, 0, motion.length);
        lastAction = action;
    }

    boolean drawHud(EntityPlayer player, MCH_EntityTank mounted, int width, int height, float partialTicks) {
        if (tank != mounted || definition == null || !tank.isPilot(player)
                || (player.ridingEntity != tank && mcheli.uav.MCH_RemoteControl.target(player) != tank)
                || tank.getConstructionControlTarget(player) != target) return false;
        MCH_ConstructionEquipment equipment = target.getConstructionEquipment();
        if (equipment == null || equipment.definition != definition) return false;

        String mode = layoutName();
        drawText(I18n.format(active ? "mcheli.construction.hud.active" : "mcheli.construction.hud.inactive",
                mode, bindingName(toggleKey)), 6, 6, width - 12, 0xFFFFFF);
        int y = 17;
        if (active) {
            String health = I18n.format("mcheli.construction.hud.health", tank.getHP(), tank.getMaxHP());
            if (tank.getMaxFuel() > 0) {
                health += "   " + I18n.format("mcheli.construction.hud.fuel", tank.getFuel(), tank.getMaxFuel());
            }
            drawText(health, 6, y, width - 12, 0xFFFFFF);
            y += 11;
            String drive = equipment.locksVehicle() ? I18n.format("mcheli.construction.hud.drive_locked")
                    : I18n.format("mcheli.construction.hud.drive", vehicleKey(MCH_ClientKeyBindings.UP),
                            vehicleKey(MCH_ClientKeyBindings.DOWN), vehicleKey(MCH_ClientKeyBindings.LEFT),
                            vehicleKey(MCH_ClientKeyBindings.RIGHT));
            if (tank.hasBrake()) drive += "   " + I18n.format("mcheli.construction.hud.brake", vehicleKey(MCH_ClientKeyBindings.SECONDARY));
            if (tank.getSizeInventory() > 0) {
                drive += "   " + I18n.format("mcheli.construction.hud.inventory", vehicleKey(MCH_ClientKeyBindings.INVENTORY));
            }
            if (tank.canSwitchCameraPos() && !usesToggleKey(MCH_ClientKeyBindings.VEHICLE_MODE.getKeyCode())) {
                drive += "   " + I18n.format("mcheli.construction.hud.camera", vehicleKey(MCH_ClientKeyBindings.VEHICLE_MODE));
            }
            drawText(drive, 6, y, width - 12, 0xFFFFFF);
            y += 12;

            int cardWidth = Math.min(190, (width - 20) / 2);
            int[] layout = layout();
            drawStick(layout, 0, 6, y, cardWidth, partialTicks);
            drawStick(layout, 2, width - 6 - cardWidth, y, cardWidth, partialTicks);
            y += 64;

            int[][] banks = definition.controlBanks(boom);
            if (definition.layout == MCH_ConstructionDefinition.Layout.EXCAVATOR) {
                y = line(y, width, 0xFFFFFF, I18n.format("mcheli.construction.hud.pattern",
                        joystick.usesSae() ? "SAE" : "ISO", bindingName(patternKey)));
            } else if (banks.length > 1) {
                y = line(y, width, 0xFFFFFF, I18n.format("mcheli.construction.hud.bank", bank + 1, banks.length, bindingName(bankKey)));
            }
            if (hasRightStick() && player.ridingEntity == tank && tank.canMouseRot()) {
                y = line(y, width, 0xFFFFFF, I18n.format(mouseJoystick ? "mcheli.construction.hud.mouse_stick"
                        : "mcheli.construction.hud.mouse_camera", bindingName(mouseKey)));
            }
            if (joint >= 0) {
                y = line(y, width, 0xFFFFFF, I18n.format("mcheli.construction.hud.manual", jointName(joint),
                        bindingName(nextKey), bindingName(decreaseKey), bindingName(increaseKey)));
            }
            if (definition.rotaryDrive.length > 0) {
                y = line(y, width, rotaryRunning ? 0x8EE0C3 : 0xFFFFFF, I18n.format(rotaryRunning
                        ? "mcheli.construction.hud.stop_wheel" : "mcheli.construction.hud.start_wheel", bindingName(dischargeKey)));
            } else if (equipment.supportsDischarge()) {
                y = line(y, width, 0xFFFFFF, I18n.format(equipment.hasHarvester() ? "mcheli.agriculture.hud.discharge"
                        : "mcheli.construction.hud.discharge", bindingName(dischargeKey)));
            }
            if (equipment.hasHarvester() || equipment.hasPlanter() || equipment.hasAgriculture()) {
                y = line(y, width, 0xFFFFFF, I18n.format("mcheli.construction.hud.agriculture",
                        vehicleKey(MCH_ClientKeyBindings.FIRE)));
            }
        }

        if (equipment.hasPlanter()) {
            line(y, width, 0xFFFFFF, I18n.format(equipment.planterReady() ? "mcheli.agriculture.hud.planter_ready"
                    : "mcheli.agriculture.hud.planter_stowed"));
        }
        if (definition.hasDrills()) {
            drawDrillHud(equipment, y, width, height);
        } else if (definition.harvester != null) {
            int cargo = target.getDataWatcher().getWatchableObjectInt(MCH_CombineHarvest.STATUS_WATCHER_ID);
            boolean full = (cargo & MCH_CombineHarvest.CARGO_FULL) != 0;
            String harvestState = I18n.format((cargo & MCH_CombineHarvest.HARVESTING) != 0 ? "mcheli.agriculture.hud.harvesting"
                    : (cargo & MCH_CombineHarvest.HEADER_UP) != 0 ? "mcheli.agriculture.hud.header_up"
                    : "mcheli.agriculture.hud.harvest_ready");
            line(y, width, full ? 0xFF6666 : 0xFFFFFF, I18n.format(full ? "mcheli.agriculture.hud.cargo_full"
                    : "mcheli.agriculture.hud.cargo", harvestState, cargo & MCH_CombineHarvest.CARGO_SLOTS, target.getSizeInventory()));
        } else if (definition.primaryTool().operation == MCH_ConstructionDefinition.Operation.PAVE) {
            MCH_ConstructionDefinition.Tool tool = definition.primaryTool();
            boolean lowered = tool.isWorkingAngle(equipment.angle(tool.joint));
            String state = I18n.format(!active ? "mcheli.construction.hud.paving.disabled"
                    : lowered ? "mcheli.construction.hud.paving.ready" : "mcheli.construction.hud.paving.raised");
            MCH_VehicleItemSupply supply = MCH_VehicleItemSupply.PAVING;
            ItemStack stack = supply.getItem(target);
            line(y, width, stack == null ? 0xFF6666 : 0xFFFFFF, stack == null
                    ? I18n.format("mcheli.construction.hud.paving.empty", state)
                    : I18n.format("mcheli.construction.hud.paving.material", state, stack.getDisplayName(), supply.getCount(target)));
        }
        return active;
    }

    private String layoutName() {
        String name = I18n.format("mcheli.construction.layout." + definition.layout.name().toLowerCase(Locale.ROOT));
        if (definition.hasDrills()) {
            String selection;
            if (lastAction == MCH_ConstructionEquipment.TRANSPORT) {
                selection = I18n.format("mcheli.construction.drill.stowing");
            } else if (boom == definition.tools.size()) {
                selection = jointName(definition.stabilizer);
            } else {
                selection = I18n.format("mcheli.construction.drill.boom." + definition.tools.get(boom).label);
            }
            return name + " / " + selection;
        }
        return name;
    }

    private void drawStick(int[] layout, int axis, int x, int y, int width, float partial) {
        Gui.drawRect(x, y, x + width, y + 59, 0xA0182026);
        Gui.drawRect(x, y, x + width, y + 1, 0xFF64828A);
        drawText(I18n.format(axis == 0 ? "mcheli.construction.hud.left_stick"
                : "mcheli.construction.hud.right_stick"), x + 6, y + 5, width - 12, 0xE1EAEC);

        int cx = x + 21, cy = y + 34;
        Gui.drawRect(cx - 15, cy - 13, cx + 16, cy + 14, 0xFF3C4D53);
        Gui.drawRect(cx - 13, cy - 15, cx + 14, cy + 16, 0xFF3C4D53);
        Gui.drawRect(cx - 13, cy - 13, cx + 14, cy + 14, 0xFF202C33);
        Gui.drawRect(cx - 13, cy, cx + 14, cy + 1, 0xFF455A61);
        Gui.drawRect(cx, cy - 13, cx + 1, cy + 14, 0xFF455A61);
        int h = mapping(layout, axis), v = mapping(layout, axis + 1);
        int dx = Math.round(10 * interpolatedInput(axis, partial));
        int dy = Math.round(-10 * interpolatedInput(axis + 1, partial));
        Gui.drawRect(cx + dx - 3, cy + dy - 3, cx + dx + 4, cy + dy + 4, 0xFF9DE8CC);

        boolean analogX = h != 0 && (connectedAxes & 1 << axis) != 0;
        boolean analogY = v != 0 && (connectedAxes & 1 << (axis + 1)) != 0;
        if (analogX || analogY) {
            int ax = cx + (analogX ? Math.round(10 * analogInput[axis]) : 0);
            int ay = cy - (analogY ? Math.round(10 * analogInput[axis + 1]) : 0);
            Gui.drawRect(ax - 4, ay - 4, ax + 5, ay - 3, 0xFF85BDFF);
            Gui.drawRect(ax - 4, ay + 4, ax + 5, ay + 5, 0xFF85BDFF);
            Gui.drawRect(ax - 4, ay - 3, ax - 3, ay + 4, 0xFF85BDFF);
            Gui.drawRect(ax + 4, ay - 3, ax + 5, ay + 4, 0xFF85BDFF);
        }

        int row = y + 16;
        if (v != 0) row = drawDirection(v, axis + 1, true, "forward", x + 42, row, width - 46);
        if (h != 0) {
            row = drawDirection(h, axis, false, "left", x + 42, row, width - 46);
            row = drawDirection(h, axis, true, "right", x + 42, row, width - 46);
        }
        if (v != 0) drawDirection(v, axis + 1, false, "back", x + 42, row, width - 46);
    }

    private float interpolatedInput(int axis, float partial) {
        return previousInput[axis] + (axisInput[axis] - previousInput[axis]) * partial;
    }

    private int drawDirection(int mapping, int axis, boolean positiveInput, String arrow, int x, int y, int width) {
        int index = Math.abs(mapping) - 1;
        boolean positiveJoint = positiveInput == (mapping > 0);
        String direction = definition.direction(index, positiveJoint);
        String movement = I18n.format("mcheli.construction.move." +
                (direction != null ? direction : positiveJoint ? "positive" : "negative"), jointName(index));
        String directionName = I18n.format("mcheli.construction.hud.direction." + arrow);
        boolean engaged = positiveInput ? axisInput[axis] > 0 : axisInput[axis] < 0;
        drawText(I18n.format("mcheli.construction.hud.direction", directionName, movement,
                bindingName(positiveInput ? positive[axis] : negative[axis])),
                x, y, width, engaged ? 0x9DE8CC : 0xFFFFFF);
        return y + 10;
    }

    private String jointName(int index) {
        String name = definition.joints.get(index).name;
        String key = "mcheli.construction.joint." + name;
        String translation = I18n.format(key);
        return key.equals(translation) ? name.replace('_', ' ') : translation;
    }

    private void drawDrillHud(MCH_ConstructionEquipment equipment, int y, int width, int height) {
        int status = target.getDataWatcher().getWatchableObjectInt(MCH_ConstructionDrill.STATUS_WATCHER_ID);
        boolean full = (status & MCH_ConstructionDrill.CARGO_FULL) != 0;
        boolean legs = (status & MCH_ConstructionDrill.STABILIZED) != 0;
        String support = I18n.format(legs ? "mcheli.construction.drill.deployed"
                : equipment.locksVehicle() ? "mcheli.construction.drill.moving_legs" : "mcheli.construction.drill.retracted");
        y = line(y, width, full ? 0xFF6666 : 0xFFFFFF, I18n.format(full ? "mcheli.construction.drill.cargo_full"
                : "mcheli.construction.drill.cargo", support, status & MCH_ConstructionDrill.CARGO_SLOTS, target.getSizeInventory()));
        if (!active) return;
        y = line(y, width, 0xFFFFFF, I18n.format("mcheli.construction.drill.select_stow",
                bindingName(boomKey), bindingName(transportKey)));
        if (boom < definition.tools.size()) {
            y = line(y, width, 0xFFFFFF, I18n.format("mcheli.construction.drill.toggle", bindingName(dischargeKey)));
        }
        for (int i = 0; i < definition.tools.size() && y < height - 32; ++i) {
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
            y = line(y, width, i == boom ? 0xFFF0A6 : 0xFFFFFF, I18n.format("mcheli.construction.drill.line",
                    i == boom ? "> " : "", label, I18n.format("mcheli.construction.drill." + key, state - MCH_ConstructionDrill.CUTTING)));
        }
    }

    private int line(int y, int width, int color, String text) {
        drawText(text, 6, y, width - 12, color);
        return y + 10;
    }

    private void drawText(String text, int x, int y, int maxWidth, int color) {
        if (maxWidth <= 0) return;
        int textWidth = minecraft.fontRenderer.getStringWidth(text);
        if (textWidth <= maxWidth) {
            minecraft.fontRenderer.drawStringWithShadow(text, x, y, color);
            return;
        }
        float scale = Math.max(0.75F, (float)maxWidth / textWidth);
        org.lwjgl.opengl.GL11.glPushMatrix();
        try {
            org.lwjgl.opengl.GL11.glTranslatef(x, y, 0);
            org.lwjgl.opengl.GL11.glScalef(scale, scale, 1);
            minecraft.fontRenderer.drawStringWithShadow(
                    minecraft.fontRenderer.trimStringToWidth(text, (int)Math.ceil(maxWidth / scale)), 0, 0, color);
        } finally {
            org.lwjgl.opengl.GL11.glPopMatrix();
        }
    }

    private String bindingName(KeyBinding key) {
        String name = GameSettings.getKeyDisplayString(key.getKeyCode());
        return available(key) ? name : I18n.format("mcheli.construction.hud.unavailable_key", name);
    }

    private static String vehicleKey(MCH_ClientKeyBindings key) {
        return GameSettings.getKeyDisplayString(key.getKeyCode());
    }
}
