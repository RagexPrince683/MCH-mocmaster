package mcheli.weapon;

import java.util.List;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Config;
import mcheli.MCH_Lib;
import mcheli.MCH_MOD;
import mcheli.weapon.MCH_BulletModel;
import mcheli.weapon.MCH_DefaultBulletModels;
import mcheli.weapon.MCH_EntityBaseBullet;
import mcheli.wrapper.W_MovingObjectPosition;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public class MCH_EntityBullet extends MCH_EntityBaseBullet {

   //MCH_EntityBaseBullet bullet = this;


   public MCH_EntityBullet(World par1World) {
      super(par1World);
   }

   public MCH_EntityBullet(World par1World, double pX, double pY, double pZ, double targetX, double targetY, double targetZ, float yaw, float pitch, double acceleration) {
      super(par1World, pX, pY, pZ, targetX, targetY, targetZ, yaw, pitch, acceleration);
   }

   public void onUpdate() {
      super.onUpdate();
      if(!super.isDead && !super.worldObj.isRemote && this.getCountOnUpdate() > 1 && this.getInfo() != null && super.explosionPower > 0) {
         float pDist = this.getInfo().proximityFuseDist;
         if((double)pDist > 0.1D) {
            ++pDist;
            float rng = pDist + MathHelper.abs(this.getInfo().acceleration);
            List list = super.worldObj.getEntitiesWithinAABBExcludingEntity(this, super.boundingBox.expand((double)rng, (double)rng, (double)rng));

            for(int i = 0; i < list.size(); ++i) {
               Entity entity1 = (Entity)list.get(i);
               if(this.canBeCollidedEntity(entity1) && entity1.getDistanceSqToEntity(this) < (double)(pDist * pDist)) {
                  MCH_Lib.DbgLog(super.worldObj, "MCH_EntityBullet.onUpdate:proximityFuse:" + entity1, new Object[0]);
                  super.posX = (entity1.posX + super.posX) / 2.0D;
                  super.posY = (entity1.posY + super.posY) / 2.0D;
                  super.posZ = (entity1.posZ + super.posZ) / 2.0D;
                  MovingObjectPosition mop = W_MovingObjectPosition.newMOP((int)super.posX, (int)super.posY, (int)super.posZ, 0, W_WorldFunc.getWorldVec3EntityPos(this), false);
                  this.onImpact(mop, 1.0F);
                  break;
               }
            }
         }
      }



   }

   @Override
   @SideOnly(Side.CLIENT)
   public boolean isInRangeToRenderDist(double distance){
      return true;
   }

   protected void onUpdateCollided() {
      super.onUpdateCollided();
   }

   public MCH_BulletModel getDefaultBulletModel() {
      return MCH_DefaultBulletModels.Bullet;
   }
}
