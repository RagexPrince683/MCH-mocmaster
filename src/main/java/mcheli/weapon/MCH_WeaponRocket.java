package mcheli.weapon;

import mcheli.weapon.MCH_EntityRocket;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponParam;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public class MCH_WeaponRocket extends MCH_WeaponBase {

   public MCH_WeaponRocket(World w, Vec3 v, float yaw, float pitch, String nm, MCH_WeaponInfo wi) {
      super(w, v, yaw, pitch, nm, wi);
      super.acceleration = 4.0F;
      super.explosionPower = 3;
      super.power = 22;
      super.interval = 5;
      if(w.isRemote) {
         super.interval += 2;
      }

   }

   public String getName() {
      return super.getName() + (this.getCurrentMode() == 0?"":" [HEIAP]");
   }

   public boolean shot(MCH_WeaponParam prm) {
      if(!super.worldObj.isRemote) {
         this.playSound(prm.entity);
         Vec3 v = this.getLaunchDirection(prm);
         MCH_EntityRocket e = new MCH_EntityRocket(super.worldObj, prm.posX, prm.posY, prm.posZ, v.xCoord, v.yCoord, v.zCoord, prm.rotYaw, prm.rotPitch, super.getEffectiveLaunchAcceleration());
         e.setName(super.name);
         e.setParameterFromWeapon(this, prm.entity, prm.user);
         if(prm.option1 == 0 && super.numMode > 1) {
            e.piercing = 0;
         }

         Vec3 spawn = this.getStraightProjectileSpawn(prm, v);
         e.setPosition(spawn.xCoord, spawn.yCoord, spawn.zCoord);
         super.worldObj.spawnEntityInWorld(e);
      } else {
         super.optionParameter1 = this.getCurrentMode();
      }

      return true;
   }
}
