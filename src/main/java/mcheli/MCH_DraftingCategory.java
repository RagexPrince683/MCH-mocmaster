package mcheli;

import java.util.Locale;

public enum MCH_DraftingCategory {
   SMALL_CALIBER("Small Caliber Ammunition"),
   AUTOCANNON("Autocannon Ammunition"),
   CANNON("Cannon Ammunition"),
   ARTILLERY_MORTAR("Artillery & Mortar Ammo"),
   ROCKETS_MISSILES("Rockets and Missiles"),
   BOMBS_TORPEDOES("Bombs and Torpedoes"),
   COUNTERMEASURES("Countermeasures"),
   MINES_EXPLOSIVES("Mines and Explosives"),
   VEHICLE_COMPONENTS("Vehicle Components"),
   TOOLS_EQUIPMENT("Tools and Equipment"),
   FUEL_SUPPLIES("Fuel and Supplies"),
   MISCELLANEOUS("Miscellaneous");

   public final String label;

   MCH_DraftingCategory(String label) {
      this.label = label;
   }

   public static MCH_DraftingCategory parse(String value, String source) {
      try {
         return valueOf(value.trim().toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException ignored) {
         MCH_Lib.Log("Ignoring invalid DraftingCategory '%s' in %s", value, source);
         return null;
      }
   }

   // Existing ammunition directory names are part of the content format.
   public static MCH_DraftingCategory forItemPath(String path) {
      String[] segments = path.split("/");
      if (segments.length < 4 || !segments[segments.length - 3].equals("ammunition")) return null;
      switch (segments[segments.length - 2]) {
         case "small_arms": return SMALL_CALIBER;
         case "autocannons": return AUTOCANNON;
         case "tank_guns":
         case "naval": return CANNON;
         case "artillery": return ARTILLERY_MORTAR;
         case "rockets":
         case "missiles": return ROCKETS_MISSILES;
         case "bombs":
         case "torpedoes": return BOMBS_TORPEDOES;
         default: return null;
      }
   }
}
