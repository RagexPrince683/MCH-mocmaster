package mcheli;

import java.util.Locale;

/** Fixed display groups independent of the configurable technology progression tiers. */
public enum MCH_DraftingEra {
   WORLD_WAR_I("I  World War I", 1918),
   INTERWAR("II  Interwar", 1938),
   WORLD_WAR_II("III  World War II", 1945),
   EARLY_COLD_WAR("IV  Early Cold War", 1969),
   LATE_COLD_WAR("V  Late Cold War", 1991),
   POST_COLD_WAR("VI  Post-Cold War", 2009),
   MODERN("VII  Modern", 2024),
   NEXT_GENERATION("VIII  Next Generation", Integer.MAX_VALUE),
   UNCLASSIFIED("Unclassified", Integer.MAX_VALUE);

   public final String label;
   private final int lastYear;

   MCH_DraftingEra(String label, int lastYear) {
      this.label = label;
      this.lastYear = lastYear;
   }

   public static MCH_DraftingEra fromServiceYear(Integer year) {
      if (year == null || year < 1914) return UNCLASSIFIED;
      for (MCH_DraftingEra era : values()) {
         if (year <= era.lastYear) return era;
      }
      return UNCLASSIFIED;
   }

   public static MCH_DraftingEra parse(String value, String vehicle) {
      try {
         return valueOf(value.trim().toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException ignored) {
         MCH_Lib.Log("Ignoring invalid DraftingEra '%s' for %s", value, vehicle);
         return null;
      }
   }
}
