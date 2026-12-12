package mcheli.weapon;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public class MCH_WeaponCreator {

   private interface Factory {
      MCH_WeaponBase create(World world, Vec3 pos, float yaw, float pitch, String name, MCH_WeaponInfo info);
   }

   private static final Map<String, Factory> FACTORIES = new HashMap<String, Factory>();
   static {
      FACTORIES.put("machinegun1", MCH_WeaponMachineGun1::new);
      FACTORIES.put("machinegun2", MCH_WeaponMachineGun2::new);
      FACTORIES.put("tvmissile", MCH_WeaponTvMissile::new);
      FACTORIES.put("torpedo", MCH_WeaponTorpedo::new);
      FACTORIES.put("cas", MCH_WeaponCAS::new);
      FACTORIES.put("rocket", MCH_WeaponRocket::new);
      FACTORIES.put(MCH_WeaponLineCharge.TYPE, MCH_WeaponLineCharge::new);
      FACTORIES.put("asmissile", MCH_WeaponASMissile::new);
      FACTORIES.put("aamissile", MCH_WeaponAAMissile::new);
      FACTORIES.put("atmissile", MCH_WeaponATMissile::new);
      FACTORIES.put("bomb", MCH_WeaponBomb::new);
      FACTORIES.put("mkrocket", MCH_WeaponMarkerRocket::new);
      FACTORIES.put("dummy", MCH_WeaponDummy::new);
      FACTORIES.put("smoke", MCH_WeaponSmoke::new);
      FACTORIES.put("dispenser", MCH_WeaponDispenser::new);
      FACTORIES.put(MCH_WeaponMineDrop.TYPE, MCH_WeaponMineDrop::new);
      FACTORIES.put(MCH_WeaponHarvester.TYPE, MCH_WeaponHarvester::new);
      FACTORIES.put(MCH_WeaponMower.TYPE, MCH_WeaponMower::new);
      FACTORIES.put(MCH_WeaponAgriculture.PLANTER_TYPE, MCH_WeaponAgriculture::new);
      FACTORIES.put(MCH_WeaponAgriculture.PLOW_TYPE, MCH_WeaponAgriculture::new);
      FACTORIES.put(MCH_WeaponAgriculture.COMBINED_TYPE, MCH_WeaponAgriculture::new);
      FACTORIES.put(MCH_WeaponAgriculture.CULTIVATOR_TYPE, MCH_WeaponAgriculture::new);
      FACTORIES.put(MCH_WeaponAgriculture.DRILL_TYPE, MCH_WeaponAgriculture::new);
      FACTORIES.put(MCH_WeaponAgriculture.BALER_TYPE, MCH_WeaponAgriculture::new);
      FACTORIES.put(MCH_WeaponAgriculture.SPRAYER_TYPE, MCH_WeaponAgriculture::new);
      FACTORIES.put(MCH_WeaponAgriculture.TOW_CONTROL_TYPE, MCH_WeaponAgriculture::new);
      FACTORIES.put("targetingpod", MCH_WeaponTargetingPod::new);
   }

   public static boolean canCreate(MCH_WeaponInfo info) {
      return info != null && FACTORIES.containsKey(info.type);
   }


   public static MCH_WeaponBase createWeapon(World w, String weaponName, Vec3 v, float yaw, float pitch, MCH_IEntityLockChecker lockChecker, boolean onTurret) {
      return createWeapon(w, MCH_WeaponInfoManager.get(weaponName), weaponName, v, yaw, pitch, lockChecker, onTurret);
   }

   public static MCH_WeaponBase createWeapon(World w, MCH_WeaponInfo info, String weaponName, Vec3 v,
         float yaw, float pitch, MCH_IEntityLockChecker lockChecker, boolean onTurret) {
      Factory factory = info == null ? null : FACTORIES.get(info.type);
      if(factory == null) return null;
      MCH_WeaponBase weapon = factory.create(w, v, yaw, pitch, weaponName, info);
      weapon.displayName = info.displayName;
      weapon.power = info.power;
      weapon.acceleration = info.acceleration;
      weapon.explosionPower = info.explosion;
      weapon.explosionPowerInWater = info.explosionInWater;
      weapon.interval = info.delay;
      weapon.setLockCountMax(info.lockTime);
      weapon.setLockChecker(lockChecker);
      weapon.numMode = info.modeNum;
      weapon.piercing = info.piercing;
      weapon.heatCount = info.heatCount;
      weapon.onTurret = onTurret;
      if(info.maxHeatCount > 0 && weapon.heatCount < 2) {
         weapon.heatCount = 2;
      }

      if(w.isRemote) {
         if(weapon.interval < 4) {
            ++weapon.interval;
         } else if(weapon.interval < 7) {
            weapon.interval += 2;
         } else if(weapon.interval < 10) {
            weapon.interval += 3;
         } else if(weapon.interval < 20) {
            weapon.interval += 6;
         } else {
            weapon.interval += 10;
            if(weapon.interval >= 40) {
               weapon.interval = -weapon.interval;
            }
         }

         ++weapon.heatCount;
         weapon.cartridge = info.cartridge;
      }

      weapon.modifyCommonParameters();
      return weapon;
   }
}
