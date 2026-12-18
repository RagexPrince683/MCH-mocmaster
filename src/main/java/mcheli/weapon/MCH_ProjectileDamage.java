package mcheli.weapon;

import java.util.Locale;
import net.minecraft.entity.Entity;
import net.minecraft.util.DamageSource;

/** Immutable gameplay values carried by a projectile. */
public final class MCH_ProjectileDamage {
   public enum Category {
      LEGACY, KINETIC, CHEMICAL_ENERGY, EXPLOSIVE, OTHER;

      public static Category parse(String text) {
         String key = text.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
         if("CHEMICALENERGY".equals(key)) return CHEMICAL_ENERGY;
         return valueOf(key);
      }
   }

   public static final MCH_ProjectileDamage LEGACY = new MCH_ProjectileDamage(Category.LEGACY, 0.0F);
   public final Category category;
   public final float penetration;

   MCH_ProjectileDamage(Category category, float penetration) {
      this.category = category;
      this.penetration = penetration;
   }

   static float parsePenetration(String text) {
      float value = Float.parseFloat(text);
      if(!Float.isFinite(value) || value <= 0.0F || value > 1000000.0F) {
         throw new IllegalArgumentException("Invalid GameplayPenetration: " + text);
      }
      return value;
   }

   public boolean hasArmorPenetration() {
      return this.penetration > 0.0F && (this.category == Category.KINETIC || this.category == Category.CHEMICAL_ENERGY);
   }

   public static MCH_ProjectileDamage fromSource(DamageSource source) {
      if(source.isExplosion()) return LEGACY;
      Entity projectile = source.getSourceOfDamage();
      return projectile instanceof MCH_EntityBaseBullet ? ((MCH_EntityBaseBullet)projectile).getProjectileDamage() : LEGACY;
   }
}
