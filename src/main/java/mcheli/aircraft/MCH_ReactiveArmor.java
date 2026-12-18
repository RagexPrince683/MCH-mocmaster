package mcheli.aircraft;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import mcheli.weapon.MCH_ProjectileDamage;
import net.minecraft.item.Item;

/** Definition data for one replaceable region. The component health pool owns depletion. */
final class MCH_ReactiveArmor {
   final String id;
   final float kinetic;
   final float chemical;
   final float blastThreshold;
   final String replacementId;
   final int replacementCount;
   long mask;

   private MCH_ReactiveArmor(String id, float kinetic, float chemical, float blastThreshold,
         String replacementId, int replacementCount) {
      this.id = id;
      this.kinetic = kinetic;
      this.chemical = chemical;
      this.blastThreshold = blastThreshold;
      this.replacementId = replacementId;
      this.replacementCount = replacementCount;
   }

   static MCH_ReactiveArmor parse(String data) {
      String[] fields = data.trim().split("\\s*,\\s*", -1);
      int countFields = fields.length;
      float blast = 20.0F;
      if(fields[countFields - 1].startsWith("blastThreshold=")) {
         blast = protection(fields[--countFields].substring("blastThreshold=".length()));
         if(blast == 0.0F) blast = Float.POSITIVE_INFINITY;
      }
      if(countFields != 3 && countFields != 5) throw new IllegalArgumentException("Invalid AddERA: " + data);
      float kinetic = protection(fields[1]);
      float chemical = protection(fields[2]);
      String item = countFields == 5 ? fields[3] : null;
      int count = countFields == 5 ? Integer.parseInt(fields[4]) : 0;
      if((kinetic == 0.0F && chemical == 0.0F) ||
            (item != null && (!item.matches("[a-z0-9_.-]+:[a-zA-Z0-9_./-]+") || count < 1 || count > 64))) {
         throw new IllegalArgumentException("Invalid AddERA: " + data);
      }
      return new MCH_ReactiveArmor(MCH_VehicleComponent.parseId(fields[0]), kinetic, chemical, blast, item, count);
   }

   private static float protection(String value) {
      float points = Float.parseFloat(value);
      if(!Float.isFinite(points) || points < 0 || points > 1000000.0F) {
         throw new IllegalArgumentException("Invalid ERA protection: " + value);
      }
      return points;
   }

   float protectionFor(MCH_ProjectileDamage.Category category) {
      switch(category) {
         case KINETIC: return this.kinetic;
         case CHEMICAL_ENERGY: return this.chemical;
         default: return 0.0F;
      }
   }

   Item replacementItem() {
      return this.replacementId == null ? null : (Item)Item.itemRegistry.getObject(this.replacementId);
   }

   static final class Model {
      final String id;
      final String assembly;
      final String group;

      private Model(String id, String assembly, String group) {
         this.id = id;
         this.assembly = assembly;
         this.group = group;
      }

      static Model parse(String data) {
         String[] fields = data.trim().split("\\s*,\\s*", -1);
         if(fields.length != 3 || !fields[2].matches("era_[a-z0-9_]+")) {
            throw new IllegalArgumentException("Invalid AddERAModel: " + data);
         }
         return new Model(MCH_VehicleComponent.parseId(fields[0]), fields[1].toLowerCase(Locale.ROOT), fields[2]);
      }
   }

   static Map<String, List<Model>> validate(MCH_BaseVehicleInfo info) {
      Map<String, List<Model>> byAssembly = new LinkedHashMap<>();
      Set<String> groups = new HashSet<>();
      Set<String> bound = new HashSet<>();
      int bit = info.protectedAmmoCompartments.definitions.size();
      for(MCH_ReactiveArmor region : info.reactiveArmor.values()) region.mask = 1L << bit++;
      for(Model model : info.reactiveArmorModels) {
         if(!info.reactiveArmor.containsKey(model.id) || !groups.add(model.group)
               || !("hull".equals(model.assembly) || info.getTurretBoxPart(model.assembly) != null)
               || info.componentBoxes.stream().noneMatch(box -> model.id.equals(box.componentId) && model.assembly.equals(box.assembly))) {
            throw new IllegalArgumentException("ERA model needs a unique group and a matching component hitbox: " + model.group);
         }
         bound.add(model.id);
         byAssembly.computeIfAbsent(model.assembly, key -> new ArrayList<>()).add(model);
      }
      if(!bound.equals(info.reactiveArmor.keySet())) throw new IllegalArgumentException("Each ERA region requires a model group");
      for(MCH_BoundingBox box : info.componentBoxes) {
         if(!info.reactiveArmor.containsKey(box.componentId)) continue;
         List<Model> models = byAssembly.get(box.assembly);
         if(models == null || models.stream().noneMatch(model -> model.id.equals(box.componentId))) {
            throw new IllegalArgumentException("ERA hitbox needs a model on its assembly: " + box.componentId);
         }
      }
      return byAssembly;
   }
}
