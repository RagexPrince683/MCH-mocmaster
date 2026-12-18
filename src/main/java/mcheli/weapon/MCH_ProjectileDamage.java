package mcheli.weapon;

import java.util.Locale;
import net.minecraft.entity.Entity;
import net.minecraft.util.DamageSource;

/** Damage categories carried by native projectiles. */
public final class MCH_ProjectileDamage {
   private MCH_ProjectileDamage() {}

   public enum Category {
      LEGACY, KINETIC, CHEMICAL_ENERGY, EXPLOSIVE, OTHER;

      public static Category parse(String text) {
         String key = text.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
         if("CHEMICALENERGY".equals(key)) return CHEMICAL_ENERGY;
         return valueOf(key);
      }
   }

   public static Category fromSource(DamageSource source) {
      if(source.isExplosion()) return Category.LEGACY;
      Entity projectile = source.getSourceOfDamage();
      return projectile instanceof MCH_EntityBaseBullet
            ? ((MCH_EntityBaseBullet)projectile).getDamageCategory() : Category.LEGACY;
   }
}
