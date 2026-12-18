package mcheli.aircraft;

import mcheli.weapon.MCH_ProjectileDamage;

/** Optional protection points on one authored damage region. */
final class MCH_ArmorResistance {
   static final MCH_ArmorResistance NONE = new MCH_ArmorResistance(-1.0F, -1.0F);
   private final float kinetic;
   private final float chemical;

   private MCH_ArmorResistance(float kinetic, float chemical) {
      this.kinetic = kinetic;
      this.chemical = chemical;
   }

   static int positionalCount(String[] fields) {
      for(int i = 0; i < fields.length; ++i) {
         if(fields[i].contains("=")) return i;
      }
      return fields.length;
   }

   static MCH_ArmorResistance parse(String[] fields, int start) {
      if(start == fields.length) return NONE;
      float kinetic = -1.0F;
      float chemical = -1.0F;
      for(int i = start; i < fields.length; ++i) {
         String[] property = fields[i].split("=", 2);
         if(property.length != 2) throw new IllegalArgumentException("Invalid armor resistance: " + fields[i]);
         float value = Float.parseFloat(property[1].trim());
         if(!Float.isFinite(value) || value < 0.0F || value > 1000000.0F) {
            throw new IllegalArgumentException("Invalid armor resistance: " + fields[i]);
         }
         String key = property[0].trim();
         if("kineticResistance".equalsIgnoreCase(key) && kinetic < 0.0F) kinetic = value;
         else if("chemicalResistance".equalsIgnoreCase(key) && chemical < 0.0F) chemical = value;
         else throw new IllegalArgumentException("Unknown or repeated armor resistance: " + key);
      }
      return new MCH_ArmorResistance(kinetic, chemical);
   }

   float apply(float damage, MCH_ProjectileDamage projectile) {
      return this.apply(damage, projectile, 0.0F);
   }

   float apply(float damage, MCH_ProjectileDamage projectile, float reactiveProtection) {
      if(damage <= 0.0F || projectile.penetration <= 0.0F) return damage;
      float resistance;
      switch(projectile.category) {
         case KINETIC: resistance = kinetic; break;
         case CHEMICAL_ENERGY: resistance = chemical; break;
         default: return damage;
      }
      resistance = Math.max(0.0F, resistance) + reactiveProtection;
      if(resistance <= 0.0F) return damage;
      return resistance >= projectile.penetration ? 0.0F : damage * (1.0F - resistance / projectile.penetration);
   }
}
