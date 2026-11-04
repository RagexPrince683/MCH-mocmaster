package mcheli.weapon;

import mcheli.wrapper.W_WorldFunc;
import net.minecraft.block.Block;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

public class MCH_EntityASMissile extends MCH_EntityBaseBullet {

   public double targetPosX;
   public double targetPosY;
   public double targetPosZ;


   public MCH_EntityASMissile(World par1World) {
      super(par1World);
      this.targetPosX = 0.0D;
      this.targetPosY = 0.0D;
      this.targetPosZ = 0.0D;
   }

   public float getGravity() {
      return this.getBomblet() == 1?-0.03F:super.getGravity();
   }

   public float getGravityInWater() {
      return this.getBomblet() == 1?-0.03F:super.getGravityInWater();
   }

   @Override
   public void onUpdate() {
      super.onUpdate();
      if(isDead) return;
      try {
         if(this.getInfo() != null && !this.getInfo().disableSmoke && this.getBomblet() == 0) {
            this.spawnExplosionParticle(this.getInfo().trajectoryParticleName, 3, 10.0F * this.getInfo().smokeSize * 0.5F);
         }

         if (ticksExisted < getInfo().rigidityTime) {
            return;
         }

         if(this.getInfo() != null && !super.worldObj.isRemote && super.isBomblet != 1) {
            {
               double dist = this.getDistance(this.targetPosX, this.targetPosY, this.targetPosZ);
               if(dist < (double)this.getInfo().proximityFuseDist) {
                  if(this.getInfo().bomblet > 0) {
                     for(int x = 0; x < this.getInfo().bomblet; ++x) {
                        this.sprinkleBomblet();
                     }
                  } else {
                     MovingObjectPosition movingObjectPosition = new MovingObjectPosition(this);
                     this.onImpact(movingObjectPosition, 1.0F);
                  }

                  this.setDead();
               } else {
                  double positionX;
                  double y;
                  double z;
                  double d;
                  if((double)this.getGravity() == 0.0D) {
                     positionX = 0.0D;

                     y = this.targetPosX - super.posX;
                     z = this.targetPosY + positionX - super.posY;
                     d = this.targetPosZ - super.posZ;
                     double d1 = (double)MathHelper.sqrt_double(y * y + z * z + d * d);
                     super.motionX = y * super.acceleration / d1;
                     super.motionY = z * super.acceleration / d1;
                     super.motionZ = d * super.acceleration / d1;
                  } else {
                     positionX = this.targetPosX - super.posX;
                     y = this.targetPosY - super.posY;
                     y *= 0.3D;
                     z = this.targetPosZ - super.posZ;
                     d = (double)MathHelper.sqrt_double(positionX * positionX + y * y + z * z);
                     super.motionX = positionX * super.acceleration / d;
                     super.motionZ = z * super.acceleration / d;
                  }
               }
            }
         }

         double result = (double)((float)Math.atan2(super.motionZ, super.motionX));
         super.rotationYaw = (float)(result * 180.0D / Math.PI) - 90.0F;
         double r = Math.sqrt(super.motionX * super.motionX + super.motionZ * super.motionZ);
         super.rotationPitch = -((float)(Math.atan2(super.motionY, r) * 180.0D / Math.PI));
         this.onUpdateBomblet();

      } catch (Exception e) {
         System.err.println("Exception in MCH_EntityASMissile.onUpdate(): " + e.getMessage());
         e.printStackTrace();
      }
   }

   public void sprinkleBomblet() {
      if(!super.worldObj.isRemote) {
         MCH_EntityASMissile e = new MCH_EntityASMissile(super.worldObj, super.posX, super.posY, super.posZ, super.motionX, super.motionY, super.motionZ, (float)super.rand.nextInt(360), 0.0F, super.acceleration);
         e.setParameterFromWeapon(this, super.shootingAircraft, super.shootingEntity);
         e.setName(this.getName());
         float MOTION = 0.5F;
         float RANDOM = this.getInfo().bombletDiff;
         e.motionX = super.motionX * 0.5D + (double)((super.rand.nextFloat() - 0.5F) * RANDOM);
         e.motionY = super.motionY * 0.5D / 2.0D + (double)((super.rand.nextFloat() - 0.5F) * RANDOM / 2.0F);
         e.motionZ = super.motionZ * 0.5D + (double)((super.rand.nextFloat() - 0.5F) * RANDOM);
         e.setBomblet();
         super.worldObj.spawnEntityInWorld(e);
      }

   }

   public MCH_EntityASMissile(World par1World, double posX, double posY, double posZ, double targetX, double targetY, double targetZ, float yaw, float pitch, double acceleration) {
      super(par1World, posX, posY, posZ, targetX, targetY, targetZ, yaw, pitch, acceleration);
   }

   public MCH_BulletModel getDefaultBulletModel() {
      return MCH_DefaultBulletModels.ASMissile;
   }

    @Override
    protected void writeProjectileData(net.minecraft.nbt.NBTTagCompound nbt) {
        super.writeProjectileData(nbt);
        nbt.setDouble("MCH_EntityASMissileX", targetPosX); nbt.setDouble("MCH_EntityASMissileY", targetPosY); nbt.setDouble("MCH_EntityASMissileZ", targetPosZ);
    }
    @Override
    protected void readProjectileData(net.minecraft.nbt.NBTTagCompound nbt) {
        super.readProjectileData(nbt);
        targetPosX = nbt.getDouble("MCH_EntityASMissileX"); targetPosY = nbt.getDouble("MCH_EntityASMissileY"); targetPosZ = nbt.getDouble("MCH_EntityASMissileZ");
    }
}