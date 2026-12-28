package mcheli.weapon;

import mcheli.MCH_Lib;
import mcheli.wrapper.W_MovingObjectPosition;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

public class MCH_WeaponASMissile extends MCH_WeaponBase {

   // Constructor; initializes weapon attributes
   public MCH_WeaponASMissile(World world, Vec3 position, float yaw, float pitch, String name, MCH_WeaponInfo weaponInfo) {
      super(world, position, yaw, pitch, name, weaponInfo);
      this.acceleration = 3.0F;  // Acceleration
      this.explosionPower = 9;   // Explosion power
      this.power = 40;           // Weapon power
      this.interval = -350;      // Firing interval
      if (world.isRemote) {
         this.interval -= 10;     // If client side, reduces firing interval
      }
   }

   // Whether to count reload time
   public boolean isCooldownCountReloadTime() {
      return true;
   }

   // Update function
   public void update(int countWait) {
      super.update(countWait);
   }

   // Shot function
   public boolean shot(MCH_WeaponParam params) {

      float yaw = this.usesMountFrame() ? params.rotYaw : params.user.rotationYaw;
      float pitch = this.usesMountFrame() ? params.rotPitch : params.user.rotationPitch;

      Vec3 direction = MCH_SightTrace.direction(yaw, pitch);
      double targetX = direction.xCoord, targetY = direction.yCoord, targetZ = direction.zCoord;
      Vec3 origin = this.usesMountFrame() ? Vec3.createVectorHelper(params.posX, params.posY, params.posZ)
            : MCH_SightTrace.sensor(params.user);
      double range = getInfo().maxGuidanceDistance > 0 ? getInfo().maxGuidanceDistance : 1500;
      MCH_SightTrace.Result trace = MCH_SightTrace.range(worldObj, params.user, origin, MCH_SightTrace.end(origin, yaw, pitch, range));
      if(trace.hit == null) return false;
      MovingObjectPosition hitResult = trace.hit;

      // If raycast hits a valid block and it is not underwater
      if (!this.worldObj.isRemote) {
         // Creates missile entity and sets parameters
         MCH_EntityASMissile missile = new MCH_EntityASMissile(this.worldObj, params.posX, params.posY, params.posZ, targetX, targetY, targetZ, yaw, pitch, this.getEffectiveLaunchAcceleration());
         missile.setName(this.name);
         missile.setParameterFromWeapon(this, params.entity, params.user);

         // Sets missile target position
         missile.targetPosX = hitResult.hitVec.xCoord;
         missile.targetPosY = hitResult.hitVec.yCoord;
         missile.targetPosZ = hitResult.hitVec.zCoord;

         // Adds missile to world
         this.worldObj.spawnEntityInWorld(missile);

         // Plays weapon firing sound
         playSound(params.entity);
      }
      return true;  // Hit and successfully launched missile
   }


   public static ArrayList<MovingObjectPosition> rayTraceAllBlocks(World world, Vec3 start, Vec3 end, boolean liquids, boolean ignoreNoBox, boolean lastMiss) {
      ArrayList<MovingObjectPosition> hits = new ArrayList<MovingObjectPosition>();
      Vec3 cursor = Vec3.createVectorHelper(start.xCoord, start.yCoord, start.zCoord);
      double length = cursor.distanceTo(end);
      if(length < 1.0E-9D || length > MCH_SightTrace.MAX_RANGE) return hits;
      Vec3 direction = Vec3.createVectorHelper((end.xCoord - cursor.xCoord) / length, (end.yCoord - cursor.yCoord) / length, (end.zCoord - cursor.zCoord) / length);
      for(int i = 0; i < 16384; ++i) {
         MCH_SightTrace.Result result = MCH_SightTrace.blocks(world, cursor, end, liquids, ignoreNoBox);
         if(result.hit == null) break;
         hits.add(result.hit);
         // Advance past this voxel, preserving the all-blocks API without mutating the input vectors.
         double step = 1.0E-5D;
         double tx = direction.xCoord == 0 ? Double.POSITIVE_INFINITY : ((direction.xCoord > 0 ? result.hit.blockX + 1 : result.hit.blockX) - result.hit.hitVec.xCoord) / direction.xCoord;
         double ty = direction.yCoord == 0 ? Double.POSITIVE_INFINITY : ((direction.yCoord > 0 ? result.hit.blockY + 1 : result.hit.blockY) - result.hit.hitVec.yCoord) / direction.yCoord;
         double tz = direction.zCoord == 0 ? Double.POSITIVE_INFINITY : ((direction.zCoord > 0 ? result.hit.blockZ + 1 : result.hit.blockZ) - result.hit.hitVec.zCoord) / direction.zCoord;
         step += Math.max(0, Math.min(tx, Math.min(ty, tz)));
         cursor = result.hit.hitVec.addVector(direction.xCoord * step, direction.yCoord * step, direction.zCoord * step);
         if(start.distanceTo(cursor) >= length) break;
      }
      return hits;
   }
}
