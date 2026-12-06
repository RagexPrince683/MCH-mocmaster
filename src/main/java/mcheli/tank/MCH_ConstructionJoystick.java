package mcheli.tank;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import mcheli.MCH_Lib;
import net.java.games.input.Component;
import net.java.games.input.Controller;
import net.java.games.input.ControllerEnvironment;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

/** Client-local joystick preferences and optional polling of Minecraft's bundled JInput backend. */
@SideOnly(Side.CLIENT)
final class MCH_ConstructionJoystick {
    private static final String[] AXIS_NAMES = {"leftX", "leftY", "rightX", "rightY"};
    private final Configuration config;
    private final Property sae;
    private final boolean enabled;
    final float mouseTravel;
    final boolean invertMouseX, invertMouseY;
    private final Axis[] axes = new Axis[AXIS_NAMES.length];
    private final List<Device> devices = new ArrayList<>();
    private boolean discovered;

    MCH_ConstructionJoystick(File gameDirectory) {
        config = new Configuration(new File(gameDirectory, "config/mcheli-construction.cfg"));
        sae = config.get("controls", "saePattern", false, "Use the SAE excavator pattern instead of ISO.");
        mouseTravel = config.getFloat("mouseCountsForFullSpeed", "controls", 36, 1, 512,
                "Mouse counts per client tick for full right-stick input. Lower values increase sensitivity.");
        invertMouseX = config.getBoolean("invertMouseX", "controls", false, "Reverse horizontal mouse joystick input.");
        invertMouseY = config.getBoolean("invertMouseY", "controls", false, "Reverse vertical mouse joystick input.");
        enabled = config.getBoolean("enabled", "controller", false,
                "Enable JInput polling and log detected controller and axis indices when operating equipment.");
        for (int i = 0; i < axes.length; ++i) axes[i] = new Axis(config, "controller." + AXIS_NAMES[i]);
        if (config.hasChanged()) config.save();
    }

    boolean usesSae() {
        return sae.getBoolean(false);
    }

    void switchPattern() {
        sae.set(!usesSae());
        config.save();
    }

    /** Axis values are positive right/forward; keys and mouse can override an axis independently. */
    int poll(float[] input) {
        if (!enabled) return 0;
        int connectedAxes = 0;
        try {
            if (!discovered) discover();
            for (Device device : devices) device.polled = false;
            for (int i = 0; i < axes.length; ++i) {
                Axis axis = axes[i];
                if (axis.device < 0 || axis.device >= devices.size() || axis.index < 0) continue;
                Device device = devices.get(axis.device);
                if (axis.index >= device.axes.length) continue;
                if (!device.polled) {
                    device.available = device.controller.poll();
                    device.polled = true;
                }
                if (device.available) {
                    connectedAxes |= 1 << i;
                    input[i] = axis.shape(device.axes[axis.index].getPollData());
                }
            }
        } catch (RuntimeException | LinkageError failure) {
            devices.clear();
            discovered = true;
            java.util.Arrays.fill(input, 0);
            MCH_Lib.Log("Construction joystick input unavailable: %s", failure.toString());
            return 0;
        }
        return connectedAxes;
    }

    private void discover() {
        discovered = true;
        for (Controller controller : ControllerEnvironment.getDefaultEnvironment().getControllers()) {
            if (controller.getType() != Controller.Type.STICK && controller.getType() != Controller.Type.GAMEPAD) continue;
            Device device = new Device(controller);
            if (device.axes.length == 0) continue;
            MCH_Lib.Log("Construction controller %d: %s", devices.size(), controller.getName());
            for (int i = 0; i < device.axes.length; ++i) {
                MCH_Lib.Log("  Axis %d: %s", i, device.axes[i].getName());
            }
            devices.add(device);
        }
        if (devices.isEmpty()) MCH_Lib.Log("No construction joysticks or gamepads detected.");
    }

    private static final class Device {
        final Controller controller;
        final Component[] axes;
        boolean polled, available;

        Device(Controller controller) {
            this.controller = controller;
            List<Component> analog = new ArrayList<>();
            for (Component component : controller.getComponents()) {
                if (component.getIdentifier() instanceof Component.Identifier.Axis
                        && component.isAnalog() && !component.isRelative()) analog.add(component);
            }
            axes = analog.toArray(new Component[0]);
        }
    }

    private static final class Axis {
        final int device, index;
        final boolean inverted;
        final float deadZone, sensitivity;

        Axis(Configuration config, String category) {
            device = config.getInt("device", category, -1, -1, Integer.MAX_VALUE, "Controller index from the game log. -1 disables this axis.");
            index = config.getInt("axis", category, -1, -1, Integer.MAX_VALUE, "Analog axis index from the game log. -1 disables this axis.");
            inverted = config.getBoolean("invert", category, false, "Reverse this axis. Positive must be right or forward.");
            deadZone = config.getFloat("deadZone", category, 0.12F, 0, 0.95F, "Centered travel ignored before movement starts.");
            sensitivity = config.getFloat("sensitivity", category, 1, 0.05F, 5, "Gain applied after the dead zone.");
        }

        float shape(float value) {
            if (!Float.isFinite(value)) return 0;
            float magnitude = (Math.min(1, Math.abs(value)) - deadZone) / (1 - deadZone);
            float scaled = Math.max(0, Math.min(1, magnitude * sensitivity));
            return Math.copySign(scaled, inverted ? -value : value);
        }
    }
}
