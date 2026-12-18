package mcheli.weapon;

import mcheli.MCH_PlayerViewHandler;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public class MCH_WeaponMachineGun1 extends MCH_WeaponBase {

   public MCH_WeaponMachineGun1(World w, Vec3 v, float yaw, float pitch, String nm, MCH_WeaponInfo wi) {
      super(w, v, yaw, pitch, nm, wi);
      super.power = 8;
      super.acceleration = 4.0F;
      super.explosionPower = 0;
      super.interval = 0;
   }

   public boolean shot(MCH_WeaponParam prm) {
      if(!super.worldObj.isRemote) {
         Vec3 v = this.getLaunchDirection(prm);
         MCH_EntityBullet e = new MCH_EntityBullet(super.worldObj, prm.posX, prm.posY, prm.posZ, v.xCoord, v.yCoord, v.zCoord, prm.rotYaw, prm.rotPitch, super.getEffectiveLaunchAcceleration());
         e.setName(super.name);
         e.setParameterFromWeapon(this, prm.entity, prm.user);
         Vec3 spawn = this.getStraightProjectileSpawn(prm, v);
         e.setPosition(spawn.xCoord, spawn.yCoord, spawn.zCoord);
         super.worldObj.spawnEntityInWorld(e);
         this.playSound(prm.entity);
      } else {
         MCH_PlayerViewHandler.applyRecoil(getInfo().getRecoilPitch(), getInfo().getRecoilYaw(), getInfo().recoilRecoverFactor);
      }
      return true;
   }
}
