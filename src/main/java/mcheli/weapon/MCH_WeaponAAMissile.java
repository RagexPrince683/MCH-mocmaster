package mcheli.weapon;

import mcheli.wrapper.W_Entity;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public class MCH_WeaponAAMissile extends MCH_WeaponEntitySeeker {

   public MCH_WeaponAAMissile(World w, Vec3 v, float yaw, float pitch, String nm, MCH_WeaponInfo wi) {
      super(w, v, yaw, pitch, nm, wi);
      super.power = 12;
      super.acceleration = 2.5F;
      super.explosionPower = 4;
      super.interval = 5;
      if(w.isRemote) {
         super.interval += 5;
      }

      super.guidanceSystem.canLockInAir = true;
      super.guidanceSystem.ridableOnly = wi.ridableOnly;
   }

   public boolean isCooldownCountReloadTime() {
      return true;
   }

   public void update(int countWait) {
      super.update(countWait);
   }

   @Override
   public boolean shot(MCH_WeaponParam prm) {
      boolean result = false;
      if(!super.worldObj.isRemote) {
         if(prm == null || prm.user == null || prm.entity == null) {
            return false;
         }
         if(getInfo().passiveRadar || getInfo().activeRadar) {
            Entity validated = prm.option1 != 0 ? MCH_TargetingServer.launchTarget(prm.user,this,prm.option1) : null;
            if(prm.option1 != 0 && super.guidanceSystem.usesServerLock(prm.user)
                && !super.guidanceSystem.canLaunchAt(prm.user,validated)) return false;
            this.playSound(prm.entity);

            float yaw, pitch;
            if(this.usesMountFrame()) {
               yaw = prm.rotYaw;
               pitch = prm.rotPitch;
            } else if(getInfo().enableOffAxis) {
               yaw = prm.user.rotationYaw + super.fixRotationYaw;
               pitch = prm.user.rotationPitch + super.fixRotationPitch;
            } else {
               yaw = prm.entity.rotationYaw + super.fixRotationYaw;
               pitch = prm.entity.rotationPitch + super.fixRotationPitch;
            }
            double tX = -MathHelper.sin(yaw / 180.0F * 3.1415927F) * MathHelper.cos(pitch / 180.0F * 3.1415927F);
            double tZ = MathHelper.cos(yaw / 180.0F * 3.1415927F) * MathHelper.cos(pitch / 180.0F * 3.1415927F);
            double tY = -MathHelper.sin(pitch / 180.0F * 3.1415927F);
            MCH_EntityAAMissile e = new MCH_EntityAAMissile(super.worldObj, prm.posX, prm.posY, prm.posZ, tX, tY, tZ, yaw, pitch, super.getEffectiveLaunchAcceleration());
            if (yaw > 180.0F) {
               yaw -= 360.0F;
            } else if (yaw < -180.0F) {
               yaw += 360.0F;
            }
            e.setName(super.name);
            e.setParameterFromWeapon(this, prm.entity, prm.user);
            if(validated != null) e.setTargetEntity(validated);
            super.worldObj.spawnEntityInWorld(e);
            result = true;
         } else {
            if(prm.option1 == 0) {
               return false;
            }
            Entity tgtEnt = MCH_TargetingServer.launchTarget(prm.user, this, prm.option1);
            if (super.guidanceSystem.canLaunchAt(prm.user, tgtEnt)) {
               this.playSound(prm.entity);
               float yaw, pitch;
               if(this.usesMountFrame()) {
                  yaw = prm.rotYaw;
                  pitch = prm.rotPitch;
               } else if(getInfo().enableOffAxis) {
                  yaw = prm.user.rotationYaw + super.fixRotationYaw;
                  pitch = prm.user.rotationPitch + super.fixRotationPitch;
               } else {
                  yaw = prm.entity.rotationYaw + super.fixRotationYaw;
                  pitch = prm.entity.rotationPitch + super.fixRotationPitch;
               }
               double tX = (double) (-MathHelper.sin(yaw / 180.0F * 3.1415927F) * MathHelper.cos(pitch / 180.0F * 3.1415927F));
               double tZ = (double) (MathHelper.cos(yaw / 180.0F * 3.1415927F) * MathHelper.cos(pitch / 180.0F * 3.1415927F));
               double tY = (double) (-MathHelper.sin(pitch / 180.0F * 3.1415927F));
               MCH_EntityAAMissile e = new MCH_EntityAAMissile(super.worldObj, prm.posX, prm.posY, prm.posZ, tX, tY, tZ, yaw, pitch, super.getEffectiveLaunchAcceleration());
               if (yaw > 180.0F) {
                  yaw -= 360.0F;
               } else if (yaw < -180.0F) {
                  yaw += 360.0F;
               }
               e.setName(super.name);
               e.setParameterFromWeapon(this, prm.entity, prm.user);
               e.setTargetEntity(tgtEnt);
               super.worldObj.spawnEntityInWorld(e);
               result = true;
            }
         }
      } else {
         if(getInfo().passiveRadar || getInfo().activeRadar) {
            super.optionParameter1 = super.guidanceSystem.isLockComplete() ? super.guidanceSystem.getLaunchTargetId() : 0;
            result = true;
         } else {
            super.optionParameter1 = 0;
            if(super.guidanceSystem.lock(prm.user) && super.guidanceSystem.isLockComplete()) {
               result = true;
               super.optionParameter1 = super.guidanceSystem.getLaunchTargetId();
            }
         }
      }

      return result;
   }

   @Override
   public boolean lock(MCH_WeaponParam prm) {
      if(!super.worldObj.isRemote) {
         // do nothing
      } else {
         if(getInfo().passiveRadar || getInfo().activeRadar) {
            super.guidanceSystem.lock(prm.user);
            if(guidanceSystem.usesServerLock(prm.user)) return false;
            if(guidanceSystem.isLockComplete()) {
               Entity target = guidanceSystem.lastLockEntity;
               //Gets AA missile fired by player
               for (MCH_EntityBaseBullet bullet : getShootBullets(worldObj, prm.user, getInfo().maxLockOnRange)) {
                  bullet.clientSetTargetEntity(target);
                  super.optionParameter1 = W_Entity.getEntityId(target);
               }
            }
            else {
               for (MCH_EntityBaseBullet bullet : getShootBullets(worldObj, prm.user, getInfo().maxLockOnRange)) {
                  bullet.clientSetTargetEntity(null);
                  super.optionParameter1 = 0;
               }
            }
         }
      }
      return false;
   }

   @Override
   public void onUnlock(MCH_WeaponParam prm) {
      if(worldObj.isRemote) {
         if (guidanceSystem != null && prm.user != null) {
            if (!guidanceSystem.isLockComplete()) {
               for (MCH_EntityBaseBullet bullet : getShootBullets(worldObj, prm.user, getInfo().maxLockOnRange)) {
                  bullet.clientSetTargetEntity(null);
                  super.optionParameter1 = 0;
               }
            }
         }
      }
   }
}
