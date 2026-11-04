package mcheli.weapon;

import mcheli.MCH_Config;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.flare.MCH_EntityChaff;
import mcheli.flare.MCH_EntityFlare;
import mcheli.vector.Vector3f;
import mcheli.wrapper.W_Entity;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import java.util.List;

public class MCH_EntityAAMissile extends MCH_EntityBaseBullet implements MCH_IEntityLockChecker {

   private static final double PLANE_SPEED_CONFIG_BASELINE = 1000.0D;
   private static final double MPH_TO_PLANE_SPEED_FACTOR = 1.74D;

   public MCH_EntityAAMissile(World par1World) {
      super(par1World);
      super.targetEntity = null;
   }

   public MCH_EntityAAMissile(World par1World, double posX, double posY, double posZ, double targetX, double targetY, double targetZ, float yaw, float pitch, double acceleration) {
      super(par1World, posX, posY, posZ, targetX, targetY, targetZ, yaw, pitch, acceleration);
      this.acceleration = acceleration * getPlaneSpeedScale();
      this.setMotion(targetX, targetY, targetZ);
   }

   private static double getPlaneSpeedScale() {
      return MCH_Config.AllPlaneSpeed.prmDouble / PLANE_SPEED_CONFIG_BASELINE * MPH_TO_PLANE_SPEED_FACTOR;
   }

   public void onUpdate() {
      super.onUpdate();
        if(isDead) return;
      if(this.getCountOnUpdate() > 4 && this.getInfo() != null && !this.getInfo().disableSmoke) {
         this.spawnExplosionParticle(this.getInfo().trajectoryParticleName, 3, 7.0F * this.getInfo().smokeSize * 0.5F);
      }

      if(!super.worldObj.isRemote && this.getInfo() != null) {
         if(isValidExistingTarget(super.targetEntity)) {
            double x = super.posX - super.targetEntity.posX;
            double y = super.posY - super.targetEntity.posY;
            double z = super.posZ - super.targetEntity.posZ;
            double distanceSq = x * x + y * y + z * z;
            if(distanceSq > getGuidanceDistance(1850.0D) * getGuidanceDistance(1850.0D)) {
               this.setDead();
            } else if(this.getCountOnUpdate() > this.getInfo().rigidityTime) {
               double fuseDistanceSq = (double)this.getInfo().proximityFuseDist * (double)this.getInfo().proximityFuseDist;
               if(this.getInfo().proximityFuseDist >= 0.1F && distanceSq < fuseDistanceSq) {
                  MovingObjectPosition mop = new MovingObjectPosition(super.targetEntity);
                  super.posX = (super.targetEntity.posX + super.posX) / 2.0D;
                  super.posY = (super.targetEntity.posY + super.posY) / 2.0D;
                  super.posZ = (super.targetEntity.posZ + super.posZ) / 2.0D;
                  this.onImpact(mop, 1.0F);
               } else {
                  this.guidanceToTarget(super.targetEntity.posX, super.targetEntity.posY, super.targetEntity.posZ);
               }
            }
         } else {
            if(super.targetEntity != null) setTargetEntity(null);
            if(getInfo().activeRadar && ticksExisted % Math.max(1, getInfo().scanInterval) == 0) {
               scanForTargets();
            }
         }
      }

   }

   private void scanForTargets() {
        Entity selected = MCH_TargetingServer.activeTarget(this, false, true, false);
        if(selected != null) setTargetEntity(selected);
    }

   private boolean isValidExistingTarget(Entity entity) {
      return MCH_WeaponGuidanceSystem.isEligibleMissileTarget(entity, shootingAircraft,
              getInfo(), false, true, false);
   }


   public MCH_BulletModel getDefaultBulletModel() {
      return MCH_DefaultBulletModels.AAMissile;
   }

   @Override
   protected boolean isHomingExpired() {
      return false;
   }

   @Override
   public boolean canLockEntity(Entity entity) {
      return false;
   }
}
