package mcheli.weapon;

import java.util.Random;
import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_VehicleComponent;
import mcheli.mob.MCH_EntityGunner;
import mcheli.vehicle.MCH_EntityTurret;
import mcheli.weapon.MCH_EntityCartridge;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponParam;
import mcheli.wrapper.W_McClient;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

public class MCH_WeaponSet {

   private static Random rand = new Random();
   private final String name;
   private final String stationLabel;
   private final String[] breechIds;
   public MCH_WeaponBase[] weapons;
   private int currentWeaponIndex;
   public float rotationYaw;
   public float rotationPitch;
   public float prevRotationYaw;
   public float prevRotationPitch;
   public float defaultRotationYaw;
   public float rotationTurretYaw;
   public float rotBay;
   public float prevRotBay;
   public MCH_WeaponSet.Recoil[] recoilBuf;
   protected int numAmmo;
   protected int numRestAllAmmo;
   private final boolean rackBacked;
   public int currentHeat;
   public int cooldownSpeed;
   public int countWait;
   public int countReloadWait;
   private int groupReloadWait;
   protected int[] lastUsedCount;
   private static final int WAIT_CLEAR_USED_COUNT = 4;
   public int soundWait;
   private int lastUsedOptionParameter1;
   private int lastUsedOptionParameter2;
   public float rotBarrelSpd;
   public float rotBarrel;
   public float prevRotBarrel;
   private MCH_EntityLineCharge lineCharge;
   private int lineChargeSpawnWait;


   public MCH_WeaponSet(MCH_WeaponBase[] weapon) {
      this(weapon, weapon[0].name);
   }

   public MCH_WeaponSet(MCH_WeaponBase[] weapon, String name) {
      this(weapon, name, null);
   }

   public MCH_WeaponSet(MCH_WeaponBase[] weapon, String name, String[] breechIds) {
      this(weapon, name, breechIds, false);
   }

   public MCH_WeaponSet(MCH_WeaponBase[] weapon, String name, String[] breechIds, boolean rackBacked) {
      this(weapon, name, breechIds, rackBacked, "");
   }

   public MCH_WeaponSet(MCH_WeaponBase[] weapon, String name, String[] breechIds, boolean rackBacked, String stationLabel) {
      this.lastUsedOptionParameter1 = 0;
      this.lastUsedOptionParameter2 = 0;
      this.name = name;
      this.stationLabel = stationLabel;
      this.weapons = weapon;
      this.breechIds = breechIds;
      this.rackBacked = rackBacked;
      this.currentWeaponIndex = 0;
      this.countWait = 0;
      this.countReloadWait = 0;
      this.lastUsedCount = new int[weapon.length];
      this.rotationYaw = 0.0F;
      this.prevRotationYaw = 0.0F;
      this.rotationPitch = 0.0F;
      this.prevRotationPitch = 0.0F;
      this.setAmmoNum(0);
      this.setRestAllAmmoNum(0);
      this.currentHeat = 0;
      this.soundWait = 0;
      this.cooldownSpeed = 1;
      this.rotBarrelSpd = 0.0F;
      this.rotBarrel = 0.0F;
      this.prevRotBarrel = 0.0F;
      this.recoilBuf = new MCH_WeaponSet.Recoil[weapon.length];

      for(int i = 0; i < this.recoilBuf.length; ++i) {
         this.recoilBuf[i] = new MCH_WeaponSet.Recoil(weapon[i].getInfo().recoilBufCount, weapon[i].getInfo().recoilBufCountSpeed);
      }

      this.defaultRotationYaw = 0.0F;
   }

   public MCH_WeaponSet(MCH_WeaponBase weapon) {
      this(new MCH_WeaponBase[]{weapon});
   }

   public boolean isEqual(String s) {
      return this.name.equalsIgnoreCase(s);
   }

   /** Transfers state into a newly constructed station without filling it or firing switch callbacks. */
   public void restoreReloadState(MCH_WeaponSet old, int[] previousBarrels) {
      this.rotationYaw = old.rotationYaw;
      this.prevRotationYaw = old.prevRotationYaw;
      this.rotationPitch = old.rotationPitch;
      this.prevRotationPitch = old.prevRotationPitch;
      this.rotationTurretYaw = old.rotationTurretYaw;
      this.rotBay = old.rotBay;
      this.prevRotBay = old.prevRotBay;
      this.rotBarrelSpd = old.rotBarrelSpd;
      this.rotBarrel = old.rotBarrel;
      this.prevRotBarrel = old.prevRotBarrel;
      if(this.getFirstWeapon().getClass() != old.getFirstWeapon().getClass()) return;

      this.countWait = old.countWait;
      if (this.getInfo().group.equals(old.getInfo().group)) {
         this.groupReloadWait = old.groupReloadWait;
      }
      this.soundWait = old.soundWait;
      this.cooldownSpeed = old.cooldownSpeed;
      this.currentHeat = Math.min(old.currentHeat, this.getInfo().maxHeatCount);
      if(this.hasCompatibleAmmo(old.getInfo())) {
         int total = Math.min(this.getAllAmmoNum(), Math.max(0, old.numAmmo) + Math.max(0, old.numRestAllAmmo));
         this.numAmmo = Math.min(total, Math.min(this.getAmmoNumMax(), Math.max(0, old.numAmmo)));
         this.numRestAllAmmo = total - this.numAmmo;
         this.countReloadWait = this.getFirstWeapon().getReloadCount() > 0 ? old.countReloadWait : 0;
      }
      for(int i = 0; i < previousBarrels.length; ++i) {
         int index = previousBarrels[i];
         if(index < 0 || index >= old.weapons.length) continue;
         if(old.currentWeaponIndex == index) this.currentWeaponIndex = i;
         MCH_WeaponBase weapon = this.weapons[i];
         weapon.setCurrentMode(Math.min(old.weapons[index].getCurrentMode(), Math.max(0, weapon.numMode - 1)));
         this.lastUsedCount[i] = old.lastUsedCount[index];
         this.recoilBuf[i].recoilBufCount = Math.min(old.recoilBuf[index].recoilBufCount, this.recoilBuf[i].recoilBufCountMax);
         this.recoilBuf[i].recoilBuf = old.recoilBuf[index].recoilBuf;
         this.recoilBuf[i].prevRecoilBuf = old.recoilBuf[index].prevRecoilBuf;
      }
   }

   private boolean hasCompatibleAmmo(MCH_WeaponInfo previous) {
      MCH_WeaponInfo info = this.getInfo();
      if(!info.type.equals(previous.type)) return false;
      // Changing the cost of replenishing the same weapon leaves its existing rounds usable.
      if(info.name.equals(previous.name)) return true;
      if(info.roundItems.size() != previous.roundItems.size()) return false;
      for(int i = 0; i < info.roundItems.size(); ++i) {
         MCH_WeaponInfo.RoundItem current = (MCH_WeaponInfo.RoundItem)info.roundItems.get(i);
         MCH_WeaponInfo.RoundItem old = (MCH_WeaponInfo.RoundItem)previous.roundItems.get(i);
         if(!current.itemName.equals(old.itemName) || current.damage != old.damage) return false;
      }
      return true;
   }

   public int getAmmoNum() {
      return this.numAmmo;
   }

   public int getAmmoNumMax() {
      return this.getFirstWeapon().getNumAmmoMax();
   }

   public int getRestAllAmmoNum() {
      return this.numRestAllAmmo;
   }

   public int getAllAmmoNum() {
      return this.getFirstWeapon().getAllAmmoNum();
   }

   public int getAmmoStorageCapacity() {
      int nominal = this.getAllAmmoNum();
      return this.rackBacked ? this.getFirstWeapon().aircraft.getAmmoStorageCapacity(this.name, nominal) : nominal;
   }

   public void setAmmoNum(int n) {
      this.numAmmo = n;
   }

   public void setRestAllAmmoNum(int n) {
      int debugBefore = this.numRestAllAmmo;
      int m = this.getInfo().maxAmmo - this.getAmmoNum();
      // The ammo packet and component metadata may reach the client in either order.
      if(this.rackBacked && !this.getFirstWeapon().worldObj.isRemote) {
         m = Math.max(0, this.getAmmoStorageCapacity() - this.numAmmo);
         n = Math.max(0, n);
      }
      this.numRestAllAmmo = n <= m?n:m;
      MCH_Lib.DbgLog(this.getFirstWeapon().worldObj, "MCH_WeaponSet.setRestAllAmmoNum:%s %d->%d (%d)", new Object[]{this.getName(), Integer.valueOf(debugBefore), Integer.valueOf(this.numRestAllAmmo), Integer.valueOf(n)});
   }

   public int getSupplySpace() {
      return Math.max(0, this.getAmmoStorageCapacity() - this.numAmmo - this.numRestAllAmmo);
   }

   public void discardAmmo(int count) {
      int reserve = Math.min(count, this.numRestAllAmmo);
      this.numRestAllAmmo -= reserve;
      this.numAmmo = Math.max(0, this.numAmmo - (count - reserve));
   }

   public void enforceAmmoStorageCapacity() {
      if(this.rackBacked) {
         this.discardAmmo(Math.max(0, this.numAmmo + this.numRestAllAmmo - this.getAmmoStorageCapacity()));
      }
   }

   public int getSupplyPackagesNeeded() {
      int supplied = this.getInfo().suppliedNum;
      return (this.getSupplySpace() + supplied - 1) / supplied;
   }

   public void supplyRestAllAmmo() {
      this.supplyRestAllAmmo(1);
   }

   public void supplyRestAllAmmo(int packages) {
      int added = (int)Math.min(this.getSupplySpace(), (long)packages * this.getInfo().suppliedNum);
      if(added > 0) {
         this.setRestAllAmmoNum(this.getRestAllAmmoNum() + added);
      }
   }

   public boolean isInPreparation() {
      return this.countWait < 0 || this.getReloadWait() > 0 || isDeployingLineCharge();
   }

   public int getReloadWait() {
      return Math.max(this.countReloadWait, this.groupReloadWait);
   }

   public String getName() {
      MCH_WeaponBase w = this.getCurrentWeapon();
      if(w == null) return "";
      return this.stationLabel.isEmpty() ? w.getName() : w.getName() + " (" + this.stationLabel + ")";
   }

   public boolean canUse() {
      return this.countWait == 0 && !isDeployingLineCharge()
            && (this.getReloadWait() == 0 || this.getInfo().group.isEmpty());
   }

   private boolean isDeployingLineCharge() {
      return this.lineCharge != null || this.lineChargeSpawnWait > 0;
   }

   void trackLineCharge(MCH_EntityLineCharge charge) {
      this.lineCharge = charge;
      this.lineChargeSpawnWait = 0;
      this.countReloadWait = 0;
   }

   private void updateLineCharge() {
      if (this.lineCharge != null) {
         if (!this.lineCharge.isDead && this.lineCharge.worldObj.getEntityByID(this.lineCharge.getEntityId()) == this.lineCharge) return;
         this.lineCharge = null;
      } else if (this.lineChargeSpawnWait <= 0 || --this.lineChargeSpawnWait > 0) {
         return;
      }
      if (this.getAmmoNum() <= 0) this.reload();
   }

   public boolean isLongDelayWeapon() {
      return this.getInfo().delay > 4;
   }

   public void reload() {
      if (isDeployingLineCharge()) return;
      MCH_WeaponBase crtWpn = this.getCurrentWeapon();
      if (this.countReloadWait > 0 && !crtWpn.getInfo().group.isEmpty()) return;
      if(this.getAmmoNumMax() > 0 && this.getAmmoNum() < this.getAmmoNumMax() && crtWpn.getReloadCount() > 0) {
         this.countReloadWait = crtWpn.getReloadCount();
         if(crtWpn.worldObj.isRemote) {
            this.setAmmoNum(0);
         }

         if(!crtWpn.worldObj.isRemote) {
            this.countReloadWait -= 20;
            if(this.countReloadWait <= 0) {
               this.countReloadWait = 1;
            }
         }
      }

   }

   public void reloadMag() {
      if (isDeployingLineCharge()) return;
      int restAmmo = this.getRestAllAmmoNum();
      int nAmmo = this.getAmmoNumMax() - this.getAmmoNum();
      if(nAmmo > 0) {
         if(nAmmo > restAmmo) {
            nAmmo = restAmmo;
         }

         this.setAmmoNum(this.getAmmoNum() + nAmmo);
         this.setRestAllAmmoNum(this.getRestAllAmmoNum() - nAmmo);
      }

   }

   public void switchMode() {
      boolean isChanged = false;
      MCH_WeaponBase[] cntSwitch = this.weapons;
      int iteratedValueCount = cntSwitch.length;

      for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
         MCH_WeaponBase w = cntSwitch[iteratedValueIndex];
         if(w != null) {
            isChanged = w.switchMode() || isChanged;
         }
      }

      if(isChanged) {
         byte count = 15;
         if(this.countWait >= -count) {
            if(this.countWait > count) {
               this.countWait = -this.countWait;
            } else {
               this.countWait = -count;
            }
         }

         if(this.getCurrentWeapon().worldObj.isRemote) {
            W_McClient.DEF_playSoundFX("random.click", 1.0F, 1.0F);
         }
      }

   }

   public void onSwitchWeapon(boolean isRemote, boolean isCreative) {

      int cntSwitch = getCurrentWeapon().getInfo().weaponSwitchCount;

      if(this.countWait >= -cntSwitch) {
         if(this.countWait > cntSwitch) {
            this.countWait = -this.countWait;
         } else {
            this.countWait = -cntSwitch;
         }
      }

      this.currentWeaponIndex = 0;
      if(isCreative) {
         this.setAmmoNum(this.getAmmoNumMax());
         this.enforceAmmoStorageCapacity();
      }

   }

   public boolean isUsed(int index) {
      MCH_WeaponBase w = this.getFirstWeapon();
      if(w != null && index < this.lastUsedCount.length) {
         int cnt = this.lastUsedCount[index];
         return w.interval >= 4 && cnt > w.interval / 2 || cnt >= 4;
      } else {
         return false;
      }
   }

   public void update(Entity shooter, boolean isSelected, boolean isUsed) {
      if(this.getCurrentWeapon().getInfo() != null) {
         if(this.countReloadWait > 0) {
            --this.countReloadWait;
            if(this.countReloadWait == 0) {
               this.reloadMag();
            }
         }
         if (this.groupReloadWait > 0) {
            --this.groupReloadWait;
         }
         updateLineCharge();

         for(int iteratedValues = 0; iteratedValues < this.lastUsedCount.length; ++iteratedValues) {
            if(this.lastUsedCount[iteratedValues] > 0) {
               if(this.lastUsedCount[iteratedValues] == 4 && this.breechIds == null) {
                  if(0 == this.getCurrentWeaponIndex() && this.canUse() && (this.getAmmoNum() > 0 || this.getAllAmmoNum() <= 0)) {
                     --this.lastUsedCount[iteratedValues];
                  }
               } else {
                  --this.lastUsedCount[iteratedValues];
               }
            }
         }

         if(this.currentHeat > 0) {
            if(this.currentHeat < this.getCurrentWeapon().getInfo().maxHeatCount) {
               ++this.cooldownSpeed;
            }

            this.currentHeat -= this.cooldownSpeed / 20 + 1;
            if(this.currentHeat < 0) {
               this.currentHeat = 0;
            }
         }

         if(this.countWait > 0) {
            --this.countWait;
         }

         if(this.countWait < 0) {
            ++this.countWait;
         }

         this.prevRotationYaw = this.rotationYaw;
         this.prevRotationPitch = this.rotationPitch;
         if(this.weapons != null && this.weapons.length > 0) {
            MCH_WeaponBase[] weaponBase = this.weapons;
            int iteratedValueCount = weaponBase.length;

            for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
               MCH_WeaponBase w = weaponBase[iteratedValueIndex];
               if(w != null) {
                  w.update(this.countWait);
                  if (isSelected && w == this.getCurrentWeapon() && MCH_WeaponAgriculture.usesCargoSeeds(w)) {
                     ((MCH_WeaponAgriculture)w).updateSeedSupply();
                  }
               }
            }
         }

         if(this.soundWait > 0) {
            --this.soundWait;
         }

         if (this.getFirstWeapon() instanceof MCH_WeaponMower) {
            MCH_WeaponBase mower = this.getFirstWeapon();
            this.rotBarrelSpd = mower.aircraft instanceof mcheli.tank.MCH_EntityTank
                  && ((mcheli.tank.MCH_EntityTank)mower.aircraft).isMowerActive() ? 58.0F : 0.0F;
         } else if(isUsed && this.rotBarrelSpd < 75.0F) {
            this.rotBarrelSpd += (float)(25 + rand.nextInt(3));
            if(this.rotBarrelSpd > 74.0F) {
               this.rotBarrelSpd = 74.0F;
            }
         }

         this.prevRotBarrel = this.rotBarrel;
         this.rotBarrel += this.rotBarrelSpd;
         if(this.rotBarrel >= 360.0F) {
            this.rotBarrel -= 360.0F;
            this.prevRotBarrel -= 360.0F;
         }

         if(this.rotBarrelSpd > 0.0F) {
            --this.rotBarrelSpd;
            if(this.rotBarrelSpd < 0.0F) {
               this.rotBarrelSpd = 0.0F;
            }
         }

      }
   }

   public void updateWeapon(Entity shooter, boolean isUsed, int index) {
      MCH_WeaponBase crtWpn = this.getWeapon(index);
      float rb;
      if(isUsed && shooter.worldObj.isRemote && crtWpn != null && crtWpn.cartridge != null) {
         Vec3 r = crtWpn.getShotPos(shooter);
         rb = shooter.rotationYaw;
         float pitch = shooter.rotationPitch;
         if(shooter instanceof MCH_EntityTurret && shooter.riddenByEntity != null) {
            ;
         }

         MCH_EntityCartridge.spawnCartridge(shooter.worldObj, crtWpn.cartridge, shooter.posX + r.xCoord, shooter.posY + r.yCoord, shooter.posZ + r.zCoord, shooter.motionX, shooter.motionY, shooter.motionZ, rb + this.rotationYaw, pitch + this.rotationPitch);
      }

      if(index < this.recoilBuf.length) {
         MCH_WeaponSet.Recoil recoil = this.recoilBuf[index];
         recoil.prevRecoilBuf = recoil.recoilBuf;
         if(isUsed && recoil.recoilBufCount <= 0) {
            recoil.recoilBufCount = recoil.recoilBufCountMax;
         }

         if(recoil.recoilBufCount > 0) {
            if(recoil.recoilBufCountMax <= 1) {
               recoil.recoilBuf = 1.0F;
            } else if(recoil.recoilBufCountMax == 2) {
               recoil.recoilBuf = recoil.recoilBufCount == 2?1.0F:0.6F;
            } else {
               if(recoil.recoilBufCount > recoil.recoilBufCountMax / 2) {
                  recoil.recoilBufCount -= recoil.recoilBufCountSpeed;
               }

               rb = (float)recoil.recoilBufCount / (float)recoil.recoilBufCountMax;
               recoil.recoilBuf = MathHelper.sin(rb * 3.1415927F);
            }

            --recoil.recoilBufCount;
         } else {
            recoil.recoilBuf = 0.0F;
         }
      }

   }

   public boolean lock(MCH_WeaponParam prm) {
      MCH_WeaponBase crtWpn = this.getCurrentWeapon();
      if(crtWpn != null && crtWpn.getInfo() != null ) { //todo here?
         return crtWpn.lock(prm);
      }
      return false;
   }

   public void onUnlock(MCH_WeaponParam prm) {
      MCH_WeaponBase crtWpn = this.getCurrentWeapon();
      if(crtWpn != null && crtWpn.getInfo() != null) {
         crtWpn.onUnlock(prm);
      }
   }

   private int getAvailableBarrel(long tick) {
      int index = this.currentWeaponIndex;
      if(this.breechIds == null) return index;
      for(int checked = 0; checked < this.weapons.length; ++checked) {
         MCH_VehicleComponent breech = this.getGunBreech(index);
         if(breech == null || breech.canCycleBreech(tick)) return index;
         index = (index + 1) % this.weapons.length;
      }
      return -1;
   }

   public MCH_WeaponBase getSightBarrel(long tick) {
      int index = this.getAvailableBarrel(tick);
      return this.getWeapon(index < 0 ? this.currentWeaponIndex : index);
   }

   public float getAimYaw(float partial) {
      return MCH_WeaponBase.interpolateAim(this.prevRotationYaw, this.rotationYaw, partial);
   }

   public float getAimPitch(float partial) {
      return MCH_WeaponBase.interpolateAim(this.prevRotationPitch, this.rotationPitch, partial);
   }

   /** Rotation of a mesh already authored at the mount's neutral heading. */
   public float getTraverseYaw(float partial, boolean sharedTurret, float parentYaw) {
      return this.getAimYaw(partial) - this.defaultRotationYaw
            + (sharedTurret ? this.rotationTurretYaw - parentYaw : 0);
   }

   public static float directionYaw(Vec3 direction) {
      return (float)Math.toDegrees(Math.atan2(-direction.xCoord, direction.zCoord));
   }

   public static float directionPitch(Vec3 direction) {
      return (float)Math.toDegrees(Math.atan2(-direction.yCoord, Math.hypot(direction.xCoord, direction.zCoord)));
   }

   public void prepareShotAngles(MCH_WeaponParam prm, MCH_WeaponBase barrel, float partial) {
      Entity entity = prm.entity;
      float weaponYaw = this.getAimYaw(partial);
      float weaponPitch = this.getAimPitch(partial);
      if(barrel.usesMountFrame() && entity instanceof MCH_EntityBaseVehicle) {
         MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle)entity;
         if(barrel.onTurret) weaponYaw += this.rotationTurretYaw;
         Vec3 local = MCH_Lib.RotVec3(0, 0, 1, -weaponYaw - barrel.fixRotationYaw, -weaponPitch - barrel.fixRotationPitch);
         Vec3 direction = MCH_Lib.RotVec3(local, -vehicle.calcRotYaw(partial), -vehicle.calcRotPitch(partial), -vehicle.calcRotRoll(partial));
         prm.rotYaw = directionYaw(direction);
         prm.rotPitch = directionPitch(direction);
         prm.rotRoll = 0;
         return;
      }
      float yaw = entity != null ? MCH_WeaponBase.interpolateAim(entity.prevRotationYaw, entity.rotationYaw, partial) : 0.0F;
      float pitch = entity != null ? MCH_WeaponBase.interpolateAim(entity.prevRotationPitch, entity.rotationPitch, partial) : 0.0F;
      if(entity instanceof MCH_EntityBaseVehicle
            && mcheli.compat.MCH_GroundVehicleApi.operatorAim(prm.user) != mcheli.compat.MCH_GroundVehicleApi.NO_AIM) {
         float angle = -MathHelper.wrapAngleTo180_float(weaponYaw) * (float)Math.PI / 180.0F;
         pitch = pitch * MathHelper.cos(angle) - ((MCH_EntityBaseVehicle)entity).calcRotRoll(partial) * MathHelper.sin(angle);
      }
      prm.rotYaw = yaw + weaponYaw + barrel.fixRotationYaw;
      prm.rotPitch = pitch + weaponPitch + barrel.fixRotationPitch;
   }

   public boolean use(MCH_WeaponParam prm) {
      if (isDeployingLineCharge()) return false;
      MCH_WeaponBase selected = this.getCurrentWeapon();
      if(selected == null) return false;
      long tick = selected.worldObj.getTotalWorldTime();
      int firingIndex = this.getAvailableBarrel(tick);
      if(firingIndex < 0) {
         prm.breechBlocked = true;
         return false;
      }
      MCH_VehicleComponent breech = this.getGunBreech(firingIndex);
      MCH_WeaponBase crtWpn = this.getWeapon(firingIndex);
      if(crtWpn != null && crtWpn.getInfo() != null) {
         MCH_WeaponInfo info = crtWpn.getInfo();
         if((this.getAmmoNumMax() <= 0 || this.getAmmoNum() > 0) && (info.maxHeatCount <= 0 || this.currentHeat < info.maxHeatCount)) {
            crtWpn.canPlaySound = this.soundWait == 0;
            this.prepareShotAngles(prm, crtWpn, 1.0F);
            if(info.accuracy > 0.0F) {
               prm.rotYaw += (rand.nextFloat() - 0.5F) * info.accuracy;
               prm.rotPitch += (rand.nextFloat() - 0.5F) * info.accuracy;
            }

            prm.rotYaw = MathHelper.wrapAngleTo180_float(prm.rotYaw);
            prm.rotPitch = MathHelper.wrapAngleTo180_float(prm.rotPitch);
            if(crtWpn.use(prm)) {
               if(breech != null) breech.recordBreechShot(tick, crtWpn.interval);
               if(info.maxHeatCount > 0) {
                  this.cooldownSpeed = 1;
                  this.currentHeat += crtWpn.heatCount;
                  if(this.currentHeat >= info.maxHeatCount) {
                     this.currentHeat += 30;
                  }
               }

               if(info.soundDelay > 0 && this.soundWait == 0) {
                  this.soundWait = info.soundDelay;
               }

               this.lastUsedOptionParameter1 = crtWpn.optionParameter1;
               this.lastUsedOptionParameter2 = crtWpn.optionParameter2;
               this.lastUsedCount[firingIndex] = crtWpn.interval > 0?crtWpn.interval:-crtWpn.interval;
               if(crtWpn.isCooldownCountReloadTime() && crtWpn.getReloadCount() - 10 > this.lastUsedCount[firingIndex]) {
                  this.lastUsedCount[firingIndex] = crtWpn.getReloadCount() - 10;
               }

               prm.firedBarrel = firingIndex;
               this.currentWeaponIndex = (firingIndex + 1) % this.weapons.length;
               this.countWait = crtWpn.interval;
               this.countReloadWait = 0;
               if(this.getAmmoNum() > 0) {
                  this.setAmmoNum(this.getAmmoNum() - 1);
               }

               if(this.getAmmoNum() <= 0) {
                  if(prm.isInfinity && this.getRestAllAmmoNum() < this.getAmmoNumMax()) {
                     this.setRestAllAmmoNum(this.getAmmoNumMax());
                  }

                  if (!(crtWpn instanceof MCH_WeaponLineCharge)) {
                     this.reload();
                     prm.reload = true;
                     if (prm.user instanceof MCH_EntityGunner)
                        this.countWait += ((this.countWait >= 0) ? 1 : -1) * crtWpn.getReloadCount();
                  }
               }

               if (crtWpn instanceof MCH_WeaponLineCharge) {
                  if (crtWpn.worldObj.isRemote) {
                     this.lineChargeSpawnWait = 40;
                  } else {
                     trackLineCharge(prm.lineCharge);
                  }
               }

               prm.result = true;
            }
         }
      }

      return prm.result;
   }

   public void applyGroupCooldown(MCH_WeaponSet fired) {
      String group = this.getInfo().group;
      if (group.isEmpty() || !group.equals(fired.getInfo().group)) return;

      // Use the shot's actual interval, including client timing and zero-delay guns firing in one tick.
      int delay = Math.max(1, Math.abs(fired.countWait));
      if (delay > Math.abs(this.countWait)) {
         this.countWait = fired.countWait < 0 ? -delay : delay;
      }
      // Only the firing selection reloads its magazine. The other selections wait for that reload.
      if (fired != this) {
         this.groupReloadWait = Math.max(this.groupReloadWait, fired.countReloadWait);
      }
   }

   public int getLastUsedOptionParameter1() {
      return this.lastUsedOptionParameter1;
   }

   public int getLastUsedOptionParameter2() {
      return this.lastUsedOptionParameter2;
   }

   public MCH_WeaponBase getFirstWeapon() {
      return this.getWeapon(0);
   }

   public int getCurrentWeaponIndex() {
      return this.currentWeaponIndex;
   }

   public MCH_VehicleComponent getGunBreech(int barrel) {
      if(this.breechIds == null || this.breechIds[barrel] == null) return null;
      MCH_EntityBaseVehicle vehicle = this.weapons[barrel].aircraft;
      return vehicle.getComponent(this.breechIds[barrel]);
   }

   public MCH_WeaponBase getCurrentWeapon() {
      return this.getWeapon(this.currentWeaponIndex);
   }

   public MCH_WeaponBase getWeapon(int idx) {
      return this.weapons != null && this.weapons.length > 0 && idx < this.weapons.length?this.weapons[idx]:null;
   }

   public int getWeaponNum() {
      return this.weapons != null?this.weapons.length:0;
   }

   public MCH_WeaponInfo getInfo() {
      return this.getFirstWeapon().getInfo();
   }

   public double getLandInDistance(MCH_WeaponParam prm) {
      MCH_WeaponBase selected = this.getCurrentWeapon();
      if (selected == null) return -1.0D;
      MCH_WeaponBase barrel = this.getSightBarrel(selected.worldObj.getTotalWorldTime());
      return this.getLandInDistance(prm, barrel);
   }

   public double getLandInDistance(MCH_WeaponParam prm, MCH_WeaponBase barrel) {
      if (barrel == null || barrel.getInfo() == null) return -1.0D;
      this.prepareShotAngles(prm, barrel, 1.0F);
      prm.rotYaw = MathHelper.wrapAngleTo180_float(prm.rotYaw);
      prm.rotPitch = MathHelper.wrapAngleTo180_float(prm.rotPitch);
      prm.option1 = barrel.getCurrentMode();
      return barrel.getLandInDistance(prm);
   }


   public class Recoil {

      public int recoilBufCount;
      public final int recoilBufCountMax;
      public final int recoilBufCountSpeed;
      public float recoilBuf;
      public float prevRecoilBuf;


      public Recoil(int max, int spd) {
         this.recoilBufCountMax = max;
         this.recoilBufCountSpeed = spd;
      }
   }
}
