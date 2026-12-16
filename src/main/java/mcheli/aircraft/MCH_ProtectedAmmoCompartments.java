package mcheli.aircraft;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.Vec3;

/** Optional vehicle definition data. Live damage and burn state belong to component health. */
final class MCH_ProtectedAmmoCompartments {
   final Map<String, Compartment> definitions = new LinkedHashMap<>();
   final Map<String, Compartment> byRack = new LinkedHashMap<>();
   final Map<String, List<Panel>> panelsByAssembly = new LinkedHashMap<>();

   boolean load(String item, String data) {
      if(!item.equals("addprotectedammocompartment") && !item.equals("addblowoutpanel")
            && !item.equals("addcompartmentresidualdamage")) return false;
      String[] fields = data.trim().split("\\s*,\\s*", -1);
      Compartment compartment = definitions.computeIfAbsent(MCH_VehicleComponent.parseId(fields[0]), Compartment::new);
      switch(item) {
      case "addprotectedammocompartment":
         if(fields.length < 4 || compartment.burnTicks != 0) throw invalid(item, data);
         compartment.hullDamage = readInt(fields[1], 1, 100000);
         compartment.burnTicks = readInt(fields[2], 1, 1200);
         for(String rack : Arrays.copyOfRange(fields, 3, fields.length)) {
            if(!compartment.racks.add(MCH_VehicleComponent.parseId(rack))) throw invalid(item, data);
         }
         break;
      case "addblowoutpanel":
         if(fields.length != 9 || !fields[1].matches("blowout_[a-z0-9_]+")) throw invalid(item, data);
         compartment.panels.add(new Panel(compartment, fields[1], fields[2], readVector(fields, 3), readVector(fields, 6)));
         break;
      case "addcompartmentresidualdamage":
         if(fields.length != 3) throw invalid(item, data);
         String componentId = MCH_VehicleComponent.parseId(fields[1]);
         if(compartment.residualDamage.putIfAbsent(componentId, readInt(fields[2], 1, 100000)) != null) {
            throw invalid(item, data);
         }
         break;
      }
      return true;
   }

   void validate(MCH_BaseVehicleInfo info, Set<String> boundRacks) {
      byRack.clear();
      panelsByAssembly.clear();
      Set<String> groups = new HashSet<>();
      int index = 0;
      for(Compartment compartment : definitions.values()) {
         if(compartment.burnTicks == 0 || compartment.panels.isEmpty()) {
            throw invalid("protected ammunition compartment (requires definition and panel)", compartment.id);
         }
         for(String rack : compartment.racks) {
            if(!boundRacks.contains(rack) || byRack.putIfAbsent(rack, compartment) != null) {
               throw invalid("protected ammunition rack (requires unique compartment membership)", rack);
            }
         }
         for(Panel panel : compartment.panels) {
            if(!groups.add(panel.group) || (!"hull".equals(panel.assembly) && info.getTurretBoxPart(panel.assembly) == null)
                  || panel.direction.lengthVector() == 0.0D) {
               throw invalid("blowout panel (requires unique group, valid assembly and direction)", panel.group);
            }
            panelsByAssembly.computeIfAbsent(panel.assembly, key -> new ArrayList<>()).add(panel);
         }
         compartment.panelMask = 1L << index++;
         for(String id : compartment.residualDamage.keySet()) {
            MCH_VehicleComponent.Definition component = info.componentDefinitions.get(id);
            if(component == null || component.type == MCH_VehicleComponent.Type.AMMO_RACK) {
               throw invalid("compartment residual damage target (requires a non-ammunition component)", id);
            }
         }
      }
   }

   void clear() {
      definitions.clear();
      byRack.clear();
      panelsByAssembly.clear();
   }

   private static int readInt(String field, int min, int max) {
      int value = Integer.parseInt(field);
      if(value < min || value > max) throw invalid("compartment value", field);
      return value;
   }

   private static Vec3 readVector(String[] fields, int start) {
      double x = readCoordinate(fields[start]);
      double y = readCoordinate(fields[start + 1]);
      double z = readCoordinate(fields[start + 2]);
      return Vec3.createVectorHelper(x, y, z);
   }

   private static double readCoordinate(String field) {
      double value = Double.parseDouble(field);
      if(!Double.isFinite(value) || Math.abs(value) > 100000.0D) throw invalid("panel coordinate", field);
      return value;
   }

   private static IllegalArgumentException invalid(String field, String value) {
      return new IllegalArgumentException("Invalid " + field + ": " + value);
   }

   static final class Compartment {
      final String id;
      final Set<String> racks = new LinkedHashSet<>();
      final List<Panel> panels = new ArrayList<>();
      final Map<String, Integer> residualDamage = new LinkedHashMap<>();
      int hullDamage;
      int burnTicks;
      long panelMask;

      Compartment(String id) {
         this.id = id;
      }
   }

   static final class Panel {
      final Compartment compartment;
      final String group;
      final String assembly;
      final Vec3 position;
      final Vec3 direction;

      Panel(Compartment compartment, String group, String assembly, Vec3 position, Vec3 direction) {
         this.compartment = compartment;
         this.group = group;
         this.assembly = assembly;
         this.position = position;
         this.direction = direction.normalize();
      }
   }
}
