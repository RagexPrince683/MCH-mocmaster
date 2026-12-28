package mcheli.weapon;

import net.minecraft.util.MathHelper;

import mcheli.MCH_Config;
import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.wrapper.W_McClient;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.entity.Entity;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public abstract class MCH_WeaponBase {

   protected static final Random rand = new Random();
   public final World worldObj;
   public final Vec3 position;
   private Vec3 muzzlePivot;
   private Vec3 muzzlePitchPivot;
   private Vec3 muzzleOffset;
   private MCH_WeaponSet muzzlePose;
   public final float fixRotationYaw;
   public final float fixRotationPitch;
   public final String name;
   public final MCH_WeaponInfo weaponInfo;
   public int chemYield;
   public double chemSpeed;
   public int chemType;
   public String displayName;
   public int power;
   public float acceleration;
   public int explosionPower;
   public int explosionPowerInWater;
   public String explosionType;
   public int nukeYield;
   public int interval;
   public int numMode;
   public int lockTime;
   public int piercing;
   public int heatCount;
   public MCH_Cartridge cartridge;
   public boolean onTurret;
   public MCH_EntityBaseVehicle aircraft;
   public int tick;
   public int optionParameter1;
   public int optionParameter2;
    private int currentMode;
   public boolean canPlaySound;
   public List<MCH_EntityBaseBullet> shootBullets = new ArrayList<>();


   public MCH_WeaponBase(World w, Vec3 v, float yaw, float pitch, String nm, MCH_WeaponInfo wi) {
      this.worldObj = w;
      this.position = v;
      this.fixRotationYaw = yaw;
      this.fixRotationPitch = pitch;
      this.name = nm;
      this.weaponInfo = wi;
      this.displayName = wi != null?wi.displayName:"";
      this.power = 0;
      this.acceleration = 0.0F;
      this.explosionPower = 0;
      this.explosionPowerInWater = 0;
      this.explosionType = wi.explosionType;
      this.nukeYield = wi.nukeYield;
      //this.chemSpeed = wi.chemSpeed;
      //this.chemType = wi.chemType;
      this.interval = 1;
      this.numMode = 0;
      this.lockTime = 0;
      this.heatCount = 0;
      this.cartridge = null;
      this.tick = 0;
      this.optionParameter1 = 0;
      this.optionParameter2 = 0;
      this.setCurrentMode(0);
      this.canPlaySound = true;
   }

   public MCH_WeaponInfo getInfo() {
      return this.weaponInfo;
   }

   public static double getEffectiveLaunchAcceleration(MCH_WeaponInfo weaponInfo, double originalAcceleration) {
      double effectiveAcceleration = originalAcceleration;
      if(weaponInfo != null && weaponInfo.useGlobalArtilleryRangeModifier) {
         effectiveAcceleration *= Math.max(0.01D, MCH_Config.ArtilleryRangeModifier.prmDouble);
      }
      return effectiveAcceleration;
   }

   public double getEffectiveLaunchAcceleration() {
      return getEffectiveLaunchAcceleration(this.weaponInfo, (double)this.acceleration);
   }

   public String getName() {
      return this.displayName;
   }

  // public MCH_WeaponParam setAccuracy(MCH_WeaponParam prm) {
  //    if(weaponInfo.accuracy > 0.0F) {
  //       double accuracy = weaponInfo.accuracy;
  //       if(prm.entity.motionX > 0 || prm.entity.motionZ > 0) {
  //          if(weaponInfo.stabilizer != 0) {
  //             accuracy *= (100 / weaponInfo.stabilizer);
  //          }else {
  //             accuracy *= 100;
  //          }
  //       }
  //       prm.rotYaw += (rand.nextFloat() - 0.5F) * accuracy;
  //       prm.rotPitch += (rand.nextFloat() - 0.5F) * accuracy;
  //    }
  //    return prm;
  // }

   public abstract boolean shot(MCH_WeaponParam result1);

   public boolean lock(MCH_WeaponParam prm) {
      return false;
   }

   public void onUnlock(MCH_WeaponParam prm) {
   }

   public void setLockChecker(MCH_IEntityLockChecker checker) {}

   public void setLockCountMax(int n) {}

   public int getLockCount() {
      return 0;
   }

   public int getLockCountMax() {
      return 0;
   }

   public final int getNumAmmoMax() {
      return this.getInfo().round;
   }

   public int getCurrentMode() {
      return this.getInfo() != null && this.getInfo().fixMode > 0?this.getInfo().fixMode:this.currentMode;
   }

   public void setCurrentMode(int currentMode) {
      this.currentMode = currentMode;
   }

   public final int getAllAmmoNum() {
      return this.getInfo().maxAmmo;
   }

   public final int getReloadCount() {
      return this.getInfo().reloadTime;
   }

   public final MCH_SightType getSightType() {
      return this.getInfo().sight;
   }

   public MCH_IGuidanceSystem getGuidanceSystem() {
      return null;
   }

   public void update(int countWait) {
      if(countWait != 0) {
         ++this.tick;
      }

   }

   public boolean isCooldownCountReloadTime() {
      return false;
   }

   public void modifyCommonParameters() {
      this.modifyParameters();

   }

   public void modifyParameters() {}

   public boolean switchMode() {
      if(this.getInfo() != null && this.getInfo().fixMode > 0) {
         return false;
      } else {
         int beforeMode = this.getCurrentMode();
         if(this.numMode > 0) {
            this.setCurrentMode((this.getCurrentMode() + 1) % this.numMode);
         } else {
            this.setCurrentMode(0);
         }

         if(beforeMode != this.getCurrentMode()) {
            this.onSwitchMode();
         }

         return beforeMode != this.getCurrentMode();
      }
   }

   public void onSwitchMode() {}

   public boolean use(MCH_WeaponParam prm) {
      Vec3 v = this.getShotPos(prm.entity);
      prm.posX += v.xCoord;
      prm.posY += v.yCoord;
      prm.posZ += v.zCoord;

      if(this.shot(prm)) {
         this.tick = 0;
         return true;
      } else {
         return false;
      }
   }

   public void setMuzzlePivot(Vec3 pivot, MCH_WeaponSet pose) {
      this.setMuzzlePivot(pivot, pivot, pose);
   }

   public void setMuzzlePivot(Vec3 pivot, Vec3 pitchPivot, MCH_WeaponSet pose) {
      this.muzzlePivot = pivot;
      this.muzzlePitchPivot = pitchPivot;
      // Express the neutral barrel offset in the same frame used to apply its elevation.
      this.muzzleOffset = pitchPivot == null ? null : MCH_Lib.RotVec3(this.position.xCoord - pitchPivot.xCoord, this.position.yCoord - pitchPivot.yCoord,
            this.position.zCoord - pitchPivot.zCoord, pose.defaultRotationYaw, 0.0F);
      this.muzzlePose = pose;
   }

   public boolean usesMountFrame() {
      return this.muzzlePose != null && (this.muzzlePose.defaultRotationYaw != 0.0F
            || this.muzzlePitchPivot != this.muzzlePivot);
   }

   public Vec3 getShotPos(Entity entity) {
      MCH_EntityBaseVehicle vehicle = entity instanceof MCH_EntityBaseVehicle ? (MCH_EntityBaseVehicle)entity : null;
      return this.getShotPos(vehicle, entity.rotationYaw, entity.rotationPitch, vehicle == null ? 0 : vehicle.getRotRoll(),
            vehicle == null || !this.onTurret ? 0 : vehicle.groundTurretYaw(), 1.0F);
   }

   public Vec3 getShotPos(MCH_EntityBaseVehicle vehicle, float yaw, float pitch, float roll, float turretYaw, float partial) {
      if(vehicle != null && this.onTurret && this.muzzlePose == null) {
         return vehicle.calcOnTurretPos(this.position, turretYaw, yaw, pitch, roll);
      }
      Vec3 v = this.position;
      if(this.muzzlePose != null) {
         boolean sharedTurret = vehicle != null && this.onTurret;
         float parentYaw = sharedTurret
               ? interpolateAim(vehicle.getSharedTurretYaw(true), vehicle.getSharedTurretYaw(false), partial) : 0;
         // Apply elevation about the trunnion, then carry it around the traverse pivot.
         if(this.muzzlePivot != null) {
            Vec3 offset = MCH_Lib.RotVec3(this.muzzleOffset, -this.muzzlePose.defaultRotationYaw, -this.muzzlePose.getAimPitch(partial));
            offset = MCH_Lib.RotVec3(offset.addVector(this.muzzlePitchPivot.xCoord - this.muzzlePivot.xCoord,
                  this.muzzlePitchPivot.yCoord - this.muzzlePivot.yCoord, this.muzzlePitchPivot.zCoord - this.muzzlePivot.zCoord),
                  -this.muzzlePose.getTraverseYaw(partial, sharedTurret, parentYaw), 0.0F);
            v = this.muzzlePivot.addVector(offset.xCoord, offset.yCoord, offset.zCoord);
         }
         if(sharedTurret) {
            v = vehicle.rotateWithSharedTurret(v, parentYaw);
         }
      }
      return MCH_Lib.RotVec3(v, -yaw, -pitch, -roll);
   }

   static float interpolateAim(float previous, float current, float partial) {
      return partial >= 1.0F ? current : previous + MathHelper.wrapAngleTo180_float(current - previous) * partial;
   }

   public Vec3 getLaunchDirection(MCH_WeaponParam shot) {
      return MCH_Lib.RotVec3(0.0D, 0.0D, 1.0D, -shot.rotYaw, -shot.rotPitch, -shot.rotRoll);
   }

   /** Legacy gun rows can use an origin inside the model and retain the original launch advance. */
   public Vec3 getStraightProjectileSpawn(MCH_WeaponParam shot, Vec3 direction) {
      double advance = this.getStraightProjectileAdvance() * MCH_EntityBaseBullet.initialMotionSpeed(this.getEffectiveLaunchAcceleration());
      double scale = advance / direction.lengthVector();
      return Vec3.createVectorHelper(shot.posX + direction.xCoord * scale, shot.posY + direction.yCoord * scale,
            shot.posZ + direction.zCoord * scale);
   }

   double getStraightProjectileAdvance() {
      return (this.muzzlePivot == null || !this.usesMountFrame())
            && (this instanceof MCH_WeaponMachineGun1 || this instanceof MCH_WeaponMachineGun2) ? 0.5D : 0.0D;
   }

   public void playSound(Entity e) {
      this.playSound(e, this.getInfo().soundFileName);
   }

   public void playSound(Entity e, String snd) {
      if(!e.worldObj.isRemote && this.canPlaySound && this.getInfo() != null) {
         float prnd = this.getInfo().soundPitchRandom;
         W_WorldFunc.MOD_playSoundEffect(this.worldObj, e.posX, e.posY, e.posZ, snd, this.getInfo().soundVolume, this.getInfo().soundPitch * (1.0F - prnd) + rand.nextFloat() * prnd);
      }

   }

   public void playSoundClient(Entity e, float volume, float pitch) {
      if(e.worldObj.isRemote && this.getInfo() != null) {
         W_McClient.MOD_playSoundFX(this.getInfo().soundFileName, volume, pitch);
      }
   }

   public double getLandInDistance(MCH_WeaponParam prm) {
      return MCH_LaserBallistics.predictImpactRange(this, prm);
   }
}
