package mcheli;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_VehicleInfoReload;
import mcheli.landmine.MCH_Landmines;
import mcheli.helicopter.MCH_HeliInfo;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.ship.MCH_ShipInfo;
import mcheli.tank.MCH_TankInfo;
import mcheli.vehicle.MCH_TurretInfo;
import mcheli.weapon.MCH_WeaponInfo;
import net.minecraft.launchwrapper.LaunchClassLoader;

/** Offline validation of built-in assets or a single in-memory toolkit candidate. */
public final class MCH_DefinitionValidator {
    private final Path assets;
    private final Map<String, MCH_WeaponInfo> weapons = new HashMap<>();
    private final Set<String> items = new HashSet<>();
    private int vehicles;
    private int failures;

    private MCH_DefinitionValidator(Path assets) {
        this.assets = assets;
    }

    public static void main(String[] args) throws Exception {
        // Forge's block registry requires a LaunchClassLoader, even for vanilla materials.
        URLClassLoader parent = (URLClassLoader) MCH_DefinitionValidator.class.getClassLoader();
        try (LaunchClassLoader loader = new LaunchClassLoader(parent.getURLs())) {
            Thread.currentThread().setContextClassLoader(loader);
            loader.loadClass(MCH_DefinitionValidator.class.getName()).getMethod("validate", String[].class)
                    .invoke(null, (Object) args);
        }
    }

    public static void validate(String[] args) throws IOException {
        Locale.setDefault(Locale.ROOT);
        java.util.Properties versions = new java.util.Properties();
        try (java.io.InputStream stream = MCH_DefinitionValidator.class.getResourceAsStream("/fmlversion.properties")) {
            if (stream != null) versions.load(stream);
        }
        cpw.mods.fml.common.Loader.injectData(versions.getProperty("fmlbuild.major.number", "0"),
                versions.getProperty("fmlbuild.minor.number", "0"), versions.getProperty("fmlbuild.revision.number", "0"),
                versions.getProperty("fmlbuild.build.number", "0"), cpw.mods.fml.common.Loader.MC_VERSION,
                versions.getProperty("fmlbuild.mcpversion", ""), new java.io.File("."), java.util.Collections.emptyList());
        net.minecraft.init.Bootstrap.func_151354_b();
        new MCH_Config("", ""); // Initialize the normal defaults without reading a user's configuration.
        MCH_Config.EnableMCHLibLog.prmBool = false;
        MCH_DefinitionValidator validator = new MCH_DefinitionValidator(Paths.get(args[0]));
        validator.run(args);
        if (validator.failures > 0) {
            throw new IllegalStateException(validator.failures + " definition errors");
        }
        System.out.printf("Validated %d weapons and %d vehicles%n", validator.weapons.size(), validator.vehicles);
    }

    private void run(String[] args) throws IOException {
        boolean single = args.length > 1;
        Path identity = single ? Paths.get(args[2]) : null;
        for (Path file : definitions("item")) items.add(MCH_ResourceHelper.getEntryName(file.getFileName().toString()));
        for (Path file : definitions("weapons")) {
            if (!file.equals(identity)) readWeapon(file, read(file));
        }
        if (single) {
            Path output = Paths.get(args[1]);
            Path model = args[3].isEmpty() ? null : Paths.get(args[3]);
            List<String> lines = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))
                    .lines().collect(Collectors.toList());
            String family = identity.getParent().getFileName().toString();
            if ("weapons".equals(family)) readWeapon(output, lines);
            else readVehicle(output, identity, model, lines, factory(family));
            return;
        }
        for (String family : Arrays.asList("helicopters", "planes", "ships", "tanks", "vehicles", "turrets")) {
            for (Path file : definitions(family)) readVehicle(file, file, null, read(file), factory(family));
        }
        if (weapons.isEmpty() || vehicles == 0) throw new IllegalStateException("Incomplete asset tree: " + assets);
    }

    private static Function<String, MCH_BaseVehicleInfo> factory(String family) {
        switch (family) {
            case "helicopters": return MCH_HeliInfo::new;
            case "planes": return MCP_PlaneInfo::new;
            case "ships": return MCH_ShipInfo::new;
            case "tanks": return MCH_TankInfo::new;
            case "vehicles":
            case "turrets": return MCH_TurretInfo::new;
            default: throw new IllegalArgumentException("Unknown vehicle family: " + family);
        }
    }

    private List<Path> definitions(String family) throws IOException {
        Path directory = assets.resolve(family);
        if (!Files.isDirectory(directory)) return new ArrayList<>();
        try (Stream<Path> files = Files.walk(directory)) {
            return files.filter(Files::isRegularFile).filter(p -> p.toString().endsWith(".txt"))
                    .sorted().collect(Collectors.toList());
        }
    }

    private List<String> read(Path file) {
        try {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    Files.newInputStream(file), StandardCharsets.UTF_8))) {
                return reader.lines().collect(Collectors.toList());
            }
        } catch (IOException e) {
            error(file, e.toString());
            return new ArrayList<>();
        }
    }

    private void readWeapon(Path file, List<String> lines) {
        MCH_WeaponInfo info = new MCH_WeaponInfo(MCH_ResourceHelper.getEntryName(file.getFileName().toString()));
        if (!parse(file, lines, info)) return;
        try {
            info.checkData();
            if (weapons.putIfAbsent(info.name, info) != null) error(file, "Duplicate weapon ID: " + info.name);
        } catch (RuntimeException e) {
            error(file, e.toString());
        }
    }

    private void readVehicle(Path file, Path identity, Path model, List<String> lines,
                             Function<String, MCH_BaseVehicleInfo> factory) {
        MCH_BaseVehicleInfo info = factory.apply(MCH_ResourceHelper.getEntryName(identity.getFileName().toString()));
        if (!parse(file, lines, info)) return;
        try {
            if (!info.isValidData()) throw new IllegalArgumentException("Invalid vehicle");
            MCH_VehicleInfoReload.validateParts(info);
            MCH_VehicleInfoReload.validateWeapons(info, weapons);
            MCH_AssetReferences.validate(assets, model, lines, info, weapons, message -> error(file, message));
            vehicles++;
        } catch (Exception e) {
            error(file, validationLocation(lines, e.getMessage()) + e);
        }
    }

    private boolean parse(Path file, List<String> lines, MCH_BaseInfo info) {
        int before = failures;
        info.filePath = file.toString();
        for (int i = 0; i < lines.size(); i++) {
            String text = lines.get(i).trim();
            if (text.startsWith("\uFEFF")) text = text.substring(1).trim();
            int equals = text.indexOf('=');
            if (equals < 0 || text.startsWith(";") || text.startsWith("#") || text.startsWith("//")) continue;
            String key = text.substring(0, equals).trim().toLowerCase(Locale.ROOT);
            String data = text.substring(equals + 1).trim();
            try {
                if (data.isEmpty()) throw new IllegalArgumentException("Missing argument");
                if (info instanceof MCH_BaseVehicleInfo) {
                    ((MCH_BaseVehicleInfo) info).loadCheckedVehicleLine(key, data, weapons);
                } else {
                    info.loadChecked(key, data);
                    if ("item".equals(key) || "rounditem".equals(key)) {
                        String id = info.splitParam(data)[1].toLowerCase(Locale.ROOT);
                        if (id.startsWith("mcheli:") && !items.contains(id.substring(7))
                                && !MCH_Landmines.hasBuiltInName(id.substring(7))) {
                            throw new IllegalArgumentException("Unknown ammunition item: " + id);
                        }
                    }
                }
            } catch (RuntimeException e) {
                error(file, (i + 1) + ": " + text + " (" + e + ")");
            }
        }
        if (info instanceof MCH_WeaponInfo && ((MCH_WeaponInfo) info).type.isEmpty()) {
            error(file, "Missing weapon Type");
        }
        return failures == before;
    }

    private static String validationLocation(List<String> lines, String message) {
        if (message == null) return "";
        String id = message.substring(message.lastIndexOf(' ') + 1).toLowerCase(Locale.ROOT);
        String match = "";
        for (int i = 0; i < lines.size(); i++) {
            String row = lines.get(i).trim();
            if (!row.startsWith(";") && row.contains("=") && row.toLowerCase(Locale.ROOT).contains(id)) {
                String location = (i + 1) + ": " + row + " ";
                if (message.contains("hitbox") && row.toLowerCase(Locale.ROOT).startsWith("addcomponenthitbox")) {
                    return location;
                }
                if (match.isEmpty()) match = location;
            }
        }
        return match;
    }

    private void error(Path file, String message) {
        failures++;
        System.err.println(file + ": " + message);
    }
}
