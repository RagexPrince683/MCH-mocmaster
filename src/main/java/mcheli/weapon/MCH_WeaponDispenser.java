package mcheli.weapon;

import mcheli.landmine.MCH_Landmines;
import mcheli.weapon.MCH_EntityDispensedItem;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponParam;
import net.minecraft.entity.Entity;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public class MCH_WeaponDispenser extends MCH_WeaponBase {

   public MCH_WeaponDispenser(World w, Vec3 v, float yaw, float pitch, String nm, MCH_WeaponInfo wi) {
      super(w, v, yaw, pitch, nm, wi);
      super.acceleration = 0.5F;
      super.explosionPower = 0;
      super.power = 0;
      super.interval = -90;
      if(w.isRemote) {
         super.interval -= 10;
      }

   }

   @Override
   public boolean use(MCH_WeaponParam prm) {
      if (!worldObj.isRemote && prm.entity != null && MCH_Landmines.fromItem(getInfo().resolveDispenseItem()) != null) {
         // Native placement starts from the server vehicle's current mount position.
         prm.setPosition(prm.entity.posX, prm.entity.posY, prm.entity.posZ);
      }
      return super.use(prm);
   }

   Vec3 getDispensedVelocity(Entity launcher, Vec3 direction, double speed) {
      double length = direction.lengthVector();
      return Vec3.createVectorHelper(launcher.motionX + (direction.xCoord * speed / length) * 0.5D,
            launcher.motionY + (direction.yCoord * speed / length) * 0.5D,
            launcher.motionZ + (direction.zCoord * speed / length) * 0.5D);
   }

   public boolean shot(MCH_WeaponParam prm) {
      if(!super.worldObj.isRemote) {
         this.playSound(prm.entity);
         Vec3 v = this.getLaunchDirection(prm);
         MCH_EntityDispensedItem e = new MCH_EntityDispensedItem(super.worldObj, prm.posX, prm.posY, prm.posZ, v.xCoord, v.yCoord, v.zCoord, prm.rotYaw, prm.rotPitch, super.getEffectiveLaunchAcceleration());
         e.setName(super.name);
         e.setParameterFromWeapon(this, prm.entity, prm.user);
         Vec3 velocity = this.getDispensedVelocity(prm.entity, v, e.acceleration);
         e.motionX = velocity.xCoord;
         e.motionY = velocity.yCoord;
         e.motionZ = velocity.zCoord;
         e.posX += e.motionX * 0.5D;
         e.posY += e.motionY * 0.5D;
         e.posZ += e.motionZ * 0.5D;
         super.worldObj.spawnEntityInWorld(e);
      }

      return true;
   }
}
