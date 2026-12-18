package mcheli;

import cpw.mods.fml.client.registry.ClientRegistry;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;

/** The native binding supplies the current code; vehicle handlers still own contextual input. */
public enum MCH_ClientKeyBindings {
    UP("vehicle.up", "vehicle", 17, "KeyUp"),
    DOWN("vehicle.down", "vehicle", 31, "KeyDown"),
    RIGHT("vehicle.right", "vehicle", 32, "KeyRight"),
    LEFT("vehicle.left", "vehicle", 30, "KeyLeft"),
    VEHICLE_MODE("vehicle.mode", "vehicle", 35, "KeySwitchGunner"),
    SECONDARY("vehicle.secondary", "vehicle", 57, "KeySwitchHovering"),
    HELI_EJECT("aircraft.heli_eject", "aircraft", 54, "KeyEjectHeli"),
    USE("equipment.use", "equipment", -100, "KeyAttack"),
    FIRE("weapons.fire", "weapons", -99, "KeyUseWeapon"),
    TARGET_LOCK("weapons.lock", "weapons", -100, "KeyCurrentWeaponLock"),
    DOOR_LOCK("vehicle.lock", "vehicle", 24, "KeyVehicleLock"),
    RADAR("weapons.radar", "weapons", 25, "KeyRadar"),
    PREVIOUS("weapons.previous", "weapons", -98, "KeySwitchWeapon1"),
    NEXT("weapons.next", "weapons", 34, "KeySwitchWeapon2"),
    WEAPON_MODE("weapons.mode", "weapons", 45, "KeySwitchWeaponMode"),
    ZOOM("view.zoom", "view", 44, "KeyZoom"),
    GUNNER_SIGHT("view.gunner_sight", "view", Keyboard.KEY_SEMICOLON, null),
    CAMERA_MODE("view.mode", "view", 46, "KeyCameraMode"),
    EXIT("vehicle.exit", "vehicle", 21, "KeyUnmountMob"),
    REMOTE_CONTROL("vehicle.remote_control", "vehicle", 43, null),
    FLARES("weapons.flares", "weapons", 47, "KeyFlare"),
    CHAFF("weapons.chaff", "weapons", 47, "KeyChaff"),
    MAINTENANCE("equipment.maintenance", "equipment", 47, "KeyMaintenance"),
    PROTECTION("weapons.protection", "weapons", 47, "KeyAPS"),
    UTILITY("vehicle.utility", "vehicle", 33, "KeyExtra"),
    FARTHER("view.farther", "view", 201, "KeyCameraDistanceUp"),
    CLOSER("view.closer", "view", 209, "KeyCameraDistanceDown"),
    FREELOOK("view.freelook", "view", 29, "KeyFreeLook"),
    LOOK_AHEAD("view.look_ahead", "view", 56, "KeyPlaneLookAhead"),
    MOUSE_AIM("aircraft.mouse_aim", "aircraft", 49, "KeyPlaneMouseAim"),
    BOMB_RETICLE("weapons.bomb_reticle", "weapons", 37, "KeyBombReticleMode"),
    INVENTORY("vehicle.inventory", "vehicle", 19, "KeyGUI"),
    GEAR("aircraft.gear", "aircraft", 48, "KeyGearUpDown"),
    LOAD_RACK("equipment.load_rack", "equipment", 36, "KeyPutToRack"),
    UNLOAD_RACK("equipment.unload_rack", "equipment", 22, "KeyDownFromRack"),
    SCOREBOARD("general.scoreboard", "general", 38, "KeyScoreboard"),
    TEAMS("general.teams", "general", 50, "KeyMultiplayManager"),
    ASCEND("equipment.ascend", "equipment", 200, "KeySubmarineAscend"),
    DESCEND("equipment.descend", "equipment", 208, "KeySubmarineDescend"),
    SETTINGS("general.settings", "general", 0, null);

    public final KeyBinding binding;
    private final String legacyName;
    private static boolean migrationChecked;

    MCH_ClientKeyBindings(String name, String category, int code, String legacyName) {
        this.binding = new PolledBinding("key.mcheli." + name, code, "key.categories.mcheli." + category);
        this.legacyName = legacyName;
    }

    public int getKeyCode() {
        return binding.getKeyCode();
    }

    public static void register() {
        for (MCH_ClientKeyBindings key : values()) ClientRegistry.registerKeyBinding(key.binding);
    }

    /**
     * Runs on the first client tick, after FML loads the complete options.txt keybinding list.
     * Keep the legacy file intact until native persistence has been checked.
     */
    public static void migrateLegacy(Minecraft mc) {
        if (migrationChecked) return;
        migrationChecked = true;
        KeyBinding.resetKeyBindingArrayAndHash();

        File options = new File(mc.mcDataDir, "options.txt");
        File legacy = new File(MCH_Config.configFilePath);
        Path stamp = new File(legacy.getParentFile(), "mcheli-keybindings-migrated").toPath();
        if (Files.exists(stamp)) return;

        try {
            Map<String, Integer> stored = readCodes(options, ':');
            Map<String, Integer> previous = readCodes(legacy, '=');
            for (MCH_ClientKeyBindings key : values()) {
                String optionName = "key_" + key.binding.getKeyDescription();
                Integer code = stored.get(optionName.toLowerCase(Locale.ROOT));
                if (code == null && key.legacyName != null) {
                    code = previous.get(key.legacyName.toLowerCase(Locale.ROOT));
                }
                key.binding.setKeyCode(code != null ? code : key.binding.getKeyCodeDefault());
            }
            KeyBinding.resetKeyBindingArrayAndHash();
            mc.gameSettings.saveOptions();
            Map<String, Integer> saved = readCodes(options, ':');
            for (MCH_ClientKeyBindings key : values()) {
                Integer code = saved.get(("key_" + key.binding.getKeyDescription()).toLowerCase(Locale.ROOT));
                if (code == null || code != key.getKeyCode()) throw new IOException("Native binding was not saved");
            }
            Files.createFile(stamp);
        } catch (IOException failure) {
            MCH_Lib.Log("Could not complete native keybinding migration: " + failure.getMessage());
        }
    }

    private static Map<String, Integer> readCodes(File file, char separator) throws IOException {
        Map<String, Integer> result = new HashMap<String, Integer>();
        if (!file.exists()) return result;
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                int split = line.indexOf(separator);
                if (split < 0) continue;
                String name = line.substring(0, split).trim().toLowerCase(Locale.ROOT);
                if (!name.startsWith("key")) continue;
                try {
                    int code = Integer.parseInt(line.substring(split + 1).trim());
                    if (code >= -100 && (code <= -85 || code >= 0 && code < Keyboard.KEYBOARD_SIZE)) {
                        result.put(name, code);
                    }
                } catch (NumberFormatException ignored) {
                    // A malformed legacy line leaves this action at its default.
                }
            }
        }
        return result;
    }

    /** Registered for the Controls screen and options.txt, sampled by the owning MCHeli context. */
    public static final class PolledBinding extends KeyBinding {
        public PolledBinding(String description, int code, String category) {
            super(description, code, category);
        }
    }
}
