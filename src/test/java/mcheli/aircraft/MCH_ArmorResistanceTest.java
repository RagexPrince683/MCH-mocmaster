package mcheli.aircraft;

import mcheli.tank.MCH_TankInfo;
import mcheli.weapon.MCH_ProjectileDamage;
import mcheli.weapon.MCH_WeaponInfo;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MCH_ArmorResistanceTest {
   @Test
   public void resistanceFollowsTheSelectedCategoryAndBoxCopy() {
      MCH_BaseVehicleInfo vehicle = new MCH_TankInfo("test_resistance");
      vehicle.loadItemData("AddTurretHitBox", "turret, 0, 2, 0, 2, 1, 2, kineticResistance=75, chemicalResistance=25");
      vehicle.loadItemData("AddComponentHitBox", "test_module, hull, 0, 1, 0, 1, 1, 1, chemicalResistance=100");
      String[] hullFields = "0,1,0,2,1,.5,kineticResistance=25,chemicalResistance=75".split(",");
      assertEquals(6, MCH_ArmorResistance.positionalCount(hullFields));
      MCH_BoundingBox hull = new MCH_BoundingBox(0, 1, 0, 2, 1, 2, 0.5F,
            null, "hull", MCH_ArmorResistance.parse(hullFields, 6)).copy();
      MCH_BoundingBox turret = vehicle.turretBoxes.get(0).copy();
      MCH_BoundingBox component = vehicle.componentBoxes.get(0).copy();
      assertEquals(2.0F, hull.depth, 0.0F);
      assertEquals(0.5F, hull.damegeFactor, 0.0F);
      assertEquals(60.0F, hull.applyProjectileResistance(80.0F, profile("Kinetic", "100")), 0.0F);
      assertEquals(20.0F, hull.applyProjectileResistance(80.0F, profile("ChemicalEnergy", "100")), 0.0F);
      assertEquals(20.0F, turret.applyProjectileResistance(80.0F, profile("Kinetic", "100")), 0.0F);
      assertEquals(60.0F, turret.applyProjectileResistance(80.0F, profile("ChemicalEnergy", "100")), 0.0F);
      assertEquals(0.0F, component.applyProjectileResistance(80.0F, profile("ChemicalEnergy", "100")), 0.0F);
      assertEquals(80.0F, component.applyProjectileResistance(80.0F, profile("Kinetic", "100")), 0.0F);
   }

   @Test
   public void incompleteConfigurationAndOtherCategoriesKeepLegacyDamage() {
      MCH_BaseVehicleInfo vehicle = new MCH_TankInfo("test_fallback");
      vehicle.loadItemData("AddTurretHitBox", "turret, 0, 2, 0, 2, 1, 2, kineticResistance=30");
      MCH_BoundingBox hull = new MCH_BoundingBox(0, 1, 0, 2, 1, 3, 0.5F);
      MCH_BoundingBox turret = vehicle.turretBoxes.get(0);
      assertEquals(3.0F, hull.depth, 0.0F);
      assertEquals(80.0F, hull.applyProjectileResistance(80.0F, profile("Kinetic", "50")), 0.0F);
      assertEquals(80.0F, turret.applyProjectileResistance(80.0F, profile("Kinetic", null)), 0.0F);
      assertEquals(80.0F, turret.applyProjectileResistance(80.0F, profile(null, "50")), 0.0F);
      assertEquals(80.0F, turret.applyProjectileResistance(80.0F, profile("Explosive", "50")), 0.0F);
      assertEquals(80.0F, turret.applyProjectileResistance(80.0F, profile("Other", "50")), 0.0F);
      assertEquals(-2.0F, turret.applyProjectileResistance(-2.0F, profile("Kinetic", "50")), 0.0F);
   }

   @Test(expected = IllegalArgumentException.class)
   public void rejectsDuplicateResistanceKeys() {
      MCH_BaseVehicleInfo vehicle = new MCH_TankInfo("test_invalid");
      vehicle.loadItemData("AddTurretHitBox", "turret, 0, 2, 0, 2, 1, 2, kineticResistance=25, kineticResistance=0");
   }

   private static MCH_ProjectileDamage profile(String category, String penetration) {
      MCH_WeaponInfo weapon = new MCH_WeaponInfo("test_ammo");
      if(penetration != null) weapon.loadItemData("GameplayPenetration", penetration);
      if(category != null) weapon.loadItemData("DamageCategory", category);
      return weapon.getProjectileDamage();
   }
}
