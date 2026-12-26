package mcheli;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_BaseVehicleInfo.PartWeapon;
import mcheli.aircraft.MCH_BaseVehicleInfo.WeaponSet;
import mcheli.tank.MCH_TankInfo;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.weapon.MCH_WeaponInfo;

/** Advisory file-backed checks after the runtime parser has accepted the definition. */
final class MCH_AssetReferences {
   private static final Pattern OBJECT = Pattern.compile("^Object\\s+\"([^\"]+)\"\\s*\\{$");
   private static final String[] EXTENSIONS = {".mqo", ".obj", ".tcn"};

   private MCH_AssetReferences() {}

   static void validate(Path assets, Path modelOverride, List<String> lines,
         MCH_BaseVehicleInfo info, Map<String, MCH_WeaponInfo> weapons, Consumer<String> error) throws IOException {
      // The toolkit checks in-memory geometry before writing a planned model.
      boolean planned = Paths.get("planned").equals(modelOverride);
      Path directory = assets.resolve("models").resolve(info.getDirectoryName());
      Path model = modelOverride == null ? findModel(directory, info.name) : modelOverride;
      if(modelOverride == null) {
         Path textures = assets.resolve("textures");
         for(String value : info.getConfiguredTextures()) {
            for(String name : value.split("\\|", -1)) {
               Path base = name.startsWith("skinoverlays/") ? textures : textures.resolve(info.getDirectoryName());
               Path texture = base.resolve(name + ".png").normalize();
               if(!texture.startsWith(textures) || !Files.isRegularFile(texture)) {
                  error.accept("Missing texture: " + texture);
               }
            }
         }
      }
      if(info instanceof MCP_PlaneInfo) {
         String interior = ((MCP_PlaneInfo)info).interiorModelName;
         if(interior != null && findModel(directory, interior) == null) {
            error.accept("InteriorModel: missing " + directory.resolve(interior));
         }
      }
      Set<String> groups = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
      if(!planned) {
         if(model == null || !Files.isRegularFile(model)) {
            error.accept("Missing vehicle model for " + info.name + ": "
                  + (model == null ? directory.resolve(info.name) : model));
         } else {
            readGroups(model, groups);
         }
         if(info instanceof MCH_TankInfo) {
            String shared = ((MCH_TankInfo)info).sharedModelName;
            if(shared != null) {
               Path base = directory.resolve(shared + ".mqo");
               if(Files.isRegularFile(base)) readGroups(base, groups);
               else error.accept("SharedModel: missing " + base);
            }
         }
      }

      Map<String, Integer> allocations = new HashMap<>();
      Set<String> checkedAssemblies = new HashSet<>();
      for(int i = 0; i < lines.size(); i++) {
         String line = lines.get(i).trim();
         int equals = line.indexOf('=');
         if(equals < 0 || equals + 1 == line.length()) continue;
         String key = line.substring(0, equals).trim();
         String[] fields = info.splitParam(line.substring(equals + 1).trim());
         String location = "line " + (i + 1) + " " + key + ": ";
         String assembly;
         switch(key.toLowerCase(Locale.ROOT)) {
         case "addpartweapon":
         case "addpartrotweapon":
         case "addpartturretweapon":
         case "addpartturretrotweapon":
         case "addpartweaponmissile":
            if(fields.length < 7) continue;
            // Visibility-only parts can refer to a weapon without a mount on this vehicle.
            for(String name : info.splitParamSlash(fields[0].toLowerCase(Locale.ROOT))) {
               if(!"none".equals(name) && !weapons.containsKey(name) && info.getWeaponIdByName(name) < 0) {
                  error.accept(location + "unknown weapon or station " + name);
               }
            }
            continue;
         case "addpartweaponbay":
         case "addpartslideweaponbay":
            if(fields.length < ("addpartweaponbay".equalsIgnoreCase(key) ? 7 : 4)) continue;
            for(String name : info.splitParamSlash(fields[0])) {
               if(info.getWeaponIdByName(name) < 0) error.accept(location + "unmounted weapon " + name);
            }
            continue;
         case "addammorackstorage":
            if(fields.length != 3) continue;
            int id = info.getWeaponIdByName(fields[1]);
            if(id < 0) continue;
            WeaponSet station = info.getWeaponSetById(id);
            MCH_WeaponInfo weapon = weapons.get(station.type);
            if(weapon == null) continue;
            int total = allocations.merge(station.name, Integer.parseInt(fields[2]), Integer::sum);
            if(total > weapon.maxAmmo) {
               error.accept(location + station.name + " allocates " + total + " rounds, above MaxAmmo " + weapon.maxAmmo);
            }
            continue;
         case "addcomponenthitbox":
            assembly = fields[1];
            break;
         case "addturrethitbox":
            assembly = fields[0];
            break;
         case "addblowoutpanel":
            if(!planned) requireGroup(groups, fields[1], location, error);
            assembly = fields[2];
            break;
         case "adderamodel":
            if(!planned) requireGroup(groups, fields[2], location, error);
            assembly = fields[1];
            break;
         case "enableturretpop":
            if(!(info instanceof MCH_TankInfo) || !((MCH_TankInfo)info).enableTurretPop) continue;
            if(!planned) requireGroup(groups, "turret", location, error);
            assembly = "turret:weapon0";
            break;
         default:
            continue;
         }
         assembly = assembly.toLowerCase(Locale.ROOT);
         if(!assembly.startsWith("turret:") || !checkedAssemblies.add(assembly)) continue;
         PartWeapon part = info.getTurretBoxPart(assembly);
         if(part == null) {
            error.accept(location + "unknown rotating assembly " + assembly);
            continue;
         }
         for(String station : part.name) {
            if(info.getWeaponIdByName(station) < 0 && !"none".equals(station)) {
               error.accept(location + assembly + " refers to unmounted weapon " + station);
            }
         }
         if(!planned && !groups.contains("$" + part.modelName)
               && findModel(directory, info.name + "_" + part.modelName) == null) {
            error.accept(location + "missing model group $" + part.modelName + " or external part");
         }
      }
   }

   private static void requireGroup(Set<String> groups, String group, String location, Consumer<String> error) {
      if(!groups.contains("$" + group)) error.accept(location + "missing model group $" + group);
   }

   private static Path findModel(Path directory, String name) {
      for(String extension : EXTENSIONS) {
         Path file = directory.resolve(name + extension);
         if(Files.isRegularFile(file)) return file;
      }
      return null;
   }

   private static void readGroups(Path model, Set<String> groups) throws IOException {
      // Only group headers are needed. Avoid loading geometry or initializing the Minecraft client.
      boolean obj = model.toString().toLowerCase(Locale.ROOT).endsWith(".obj");
      try(BufferedReader reader = Files.newBufferedReader(model, StandardCharsets.ISO_8859_1)) {
         String line;
         while((line = reader.readLine()) != null) {
            line = line.trim();
            if(obj && (line.startsWith("g ") || line.startsWith("o $"))) {
               groups.add(line.substring(2).trim());
            } else if(!obj && line.startsWith("Object")) {
               Matcher header = OBJECT.matcher(line);
               if(header.matches()) groups.add(header.group(1));
            }
         }
      }
   }
}
