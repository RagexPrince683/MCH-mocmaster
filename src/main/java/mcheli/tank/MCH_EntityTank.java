package mcheli.tank;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.Iterator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import mcheli.MCH_Config;
import mcheli.MCH_Lib;
import mcheli.MCH_MOD;
import mcheli.aircraft.*;
import mcheli.chain.MCH_EntityChain;
import mcheli.flare.MCH_EntityChaff;
import mcheli.flare.MCH_EntityFlare;
import mcheli.particles.MCH_ParticleParam;
import mcheli.particles.MCH_ParticlesUtil;
import mcheli.network.packets.PacketConstructionControl;
import mcheli.weapon.MCH_EntityBaseBullet;
import mcheli.weapon.MCH_WeaponAgriculture;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponMower;
import mcheli.weapon.MCH_WeaponSet;
import mcheli.wrapper.W_Block;
import mcheli.wrapper.W_Entity;
import mcheli.wrapper.W_Lib;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.command.IEntitySelector;
import net.minecraft.crash.CrashReport;
import net.minecraft.crash.CrashReportCategory;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import mcheli.compat.MCH_GroundVehicleApi;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import io.netty.buffer.ByteBuf;

//the cursed extension
//refactoring would be a fucking nightmare
public class MCH_EntityTank extends MCH_EntityBaseVehicle {
   private static final int GROUND_HEADING_WATCHER_ID = 4;
   private static final double MIN_COLLISION_DAMAGE_SPEED = 0.18D;
   // Match the legacy 15 damage per block/tick at a 0.30 block/tick impact.
   private static final double CRASH_DAMAGE_SCALE = 15.0D / 0.30D;
   private final Map<Integer, Long> recentGroundImpacts = new HashMap<>();
   private MCH_SemiTrailer semiTrailer;

   public MCH_SemiTrailer getSemiTrailer() {
      if(this.tankInfo == null || this.tankInfo.semiTrailer.hitch == null) return null;
      if(this.semiTrailer == null) this.semiTrailer = new MCH_SemiTrailer(this);
      return this.semiTrailer;
   }

   void setTrailerParts(boolean legsRaised, boolean rampDown) {
      setTrailerParts(legsRaised, rampDown, true);
   }

   void setTrailerParts(boolean legsRaised, boolean rampDown, boolean changeRamp) {
      if(this.partCanopy != null) this.partCanopy.setStatusServer(legsRaised, false);
      if(changeRamp && this.partHatch != null) this.partHatch.setStatusServer(rampDown, false);
   }

   void setTrailerCargoPose(Vec3 origin, float yaw, float pitch, float roll) {
      super.setRotYaw(yaw); // The rack sets heading even when a construction attachment locks steering.
      this.setRotPitch(pitch);
      this.setRotRoll(roll);
      this.setPosition(origin.xCoord, origin.yCoord, origin.zCoord);
   }

   @Override
   public void setDead(boolean dropItems) {
      if(!this.worldObj.isRemote && this.semiTrailer != null && this.getSemiTrailer() != null) {
         this.semiTrailer.remove();
      }
      super.setDead(dropItems);
   }

   // Tank-only use of the shared vehicle status word.
   private static final int MOWER_ACTIVE = 15;

   private MCH_TankInfo tankInfo = null;
   private MCH_GroundPowertrain groundPowertrain;
   private static final DamageSource ENGINE_OVERHEAT = new DamageSource("mcheli.engineOverheat");
   private MCH_WeaponMower mower;
   private MCH_ConstructionEquipment constructionEquipment;
   private int cargoSizeDuringLoad;
   public float soundVolume;
   public float soundVolumeTarget;
   public float rotationRotor;
   public float prevRotationRotor;
   public float addkeyRotValue;
   public final MCH_WheelManager WheelMng;
   private MCH_BoundingBox carPrimaryBox;
   private double carPrimaryX, carPrimaryY, carPrimaryZ;
   private float carPrimaryYaw, carPrimaryPitch, carPrimaryRoll;
   public float partialTicks;
   private boolean carPhysicsYawInitialized;
   private float carPhysicsYaw;
   private float articulation;
   private final MCH_GroundSteering.ClientHeading clientHeading = new MCH_GroundSteering.ClientHeading();
   private boolean clientBrake;
   private double clientTrackForward = Double.NaN;
   private float clientTrackYawCorrection;
   private boolean carBodyPoseInitialized;
   private float carBodyYaw, carBodyPitch, carBodyRoll;
   double carSuspensionLoad;
   private double carDiagnosticDriveForce;
   private MCH_WheelManager.CarContact carDiagnosticDriveContact;
   int wheelDebugTick = -1;
   List<String> wheelDebugMovement;
   private MCH_CarGripDiagnostics.Snapshot carGripDiagnostic;
   public final MCH_CarDrivetrain carDrivetrain = new MCH_CarDrivetrain();
   private Entity carInputPilot;
   private boolean carHandbrakeInput;
   private float frontWheelRotation, prevFrontWheelRotation, rearWheelRotation, prevRearWheelRotation;
   public enum TrackSide {
      LEFT(MCH_VehicleComponent.LEFT_TRACK, "Left Track"),
      RIGHT(MCH_VehicleComponent.RIGHT_TRACK, "Right Track");

      final String componentId;
      public final String label;

      TrackSide(String componentId, String label) {
         this.componentId = componentId;
         this.label = label;
      }
   }
   public boolean turretPopStarted;
   public boolean turretPopLanded;
   public double turretPopX, turretPopY, turretPopZ;
   public double prevTurretPopX, prevTurretPopY, prevTurretPopZ;
   public double turretPopMotionX, turretPopMotionY, turretPopMotionZ;
   public float turretPopYaw, turretPopPitch, turretPopRoll;
   public float prevTurretPopYaw, prevTurretPopPitch, prevTurretPopRoll;
   public float turretPopAngularYaw, turretPopAngularPitch, turretPopAngularRoll;
   /** Frozen local pose of the canonical $turret assembly at destruction. */
   public float turretPopFrozenYaw, turretPopFrozenPitch;
   public int turretPopAge;
   private int lastTurretPopServerAge = -1;

   public MCH_EntityTank(World world) {
      super(world);
      super.currentSpeed = 0.07D;
      super.preventEntitySpawning = true;
      this.setSize(2.0F, 0.7F);
      super.yOffset = super.height / 2.0F;
      super.motionX = 0.0D;
      super.motionY = 0.0D;
      super.motionZ = 0.0D;
      super.weapons = this.createWeapon(0);
      this.soundVolume = 0.0F;
      super.stepHeight = 0.6F;
      this.rotationRotor = 0.0F;
      this.prevRotationRotor = 0.0F;
      this.WheelMng = new MCH_WheelManager(this);
      this.turretPopStarted = false;
      this.turretPopLanded = false;
   }

   public boolean hasTrackHealth() {
      return this.tankInfo != null && this.tankInfo.hasTrackHealth();
   }

   @Override
   protected boolean usesAuthoredDamageRegions() {
      return this.hasTrackHealth();
   }

   @Override
   public int getTrackMaxHP() {
      return this.getTrackMaxHP(TrackSide.LEFT);
   }

   public int getTrackMaxHP(TrackSide side) {
      MCH_VehicleComponent track = this.getTrackComponent(side);
      return track == null ? 0 : track.getMaxHP();
   }

   public int getTrackHP(TrackSide side) {
      MCH_VehicleComponent track = this.getTrackComponent(side);
      return track == null ? 0 : track.getHP();
   }

   private MCH_VehicleComponent getTrackComponent(TrackSide side) {
      MCH_VehicleComponent component = this.getComponent(side.componentId);
      return component != null && component.getType() == MCH_VehicleComponent.Type.TRACK ? component : null;
   }

   public boolean isTrackDestroyed(TrackSide side) {
      MCH_VehicleComponent track = this.getTrackComponent(side);
      return track != null && track.getState() == MCH_VehicleComponent.State.DESTROYED;
   }

   public boolean hasDestroyedTrack() {
      return this.isTrackDestroyed();
   }

   public TrackSide getTrackSide(MCH_BoundingBox region) {
      if(region == null) return null;
      for(TrackSide side : TrackSide.values()) {
         if(side.componentId.equals(region.componentId) && this.getTrackComponent(side) != null) return side;
      }
      return null;
   }
   public MCH_BoundingBox getExplosionTrack(Vec3 origin) {
      if(!this.hasTrackHealth()) return null;
      double hullDistance = Double.POSITIVE_INFINITY;
      MCH_BoundingBox nearestTrack = null;
      double trackDistance = Double.POSITIVE_INFINITY;
      for(MCH_BoundingBox box : this.getCalculatedDamageBoundingBoxes()) {
         if(!this.prepareDamageBox(box)) continue;
         if(box.componentId == null) {
            hullDistance = Math.min(hullDistance, box.distanceTo(origin));
         } else if(this.getTrackSide(box) != null) {
            double distance = box.distanceTo(origin);
            if(distance < trackDistance) {
               trackDistance = distance;
               nearestTrack = box;
            }
         }
      }
      if(hullDistance == Double.POSITIVE_INFINITY) {
         MCH_BoundingBox primary = this.getPrimaryBoundingBox();
         hullDistance = primary != null ? primary.distanceTo(origin) : Math.sqrt(origin.squareDistanceTo(
               MathHelper.clamp_double(origin.xCoord, this.boundingBox.minX, this.boundingBox.maxX),
               MathHelper.clamp_double(origin.yCoord, this.boundingBox.minY, this.boundingBox.maxY),
               MathHelper.clamp_double(origin.zCoord, this.boundingBox.minZ, this.boundingBox.maxZ)));
      }
      return trackDistance <= hullDistance + 1.0E-6D ? nearestTrack : null;
   }

   @Override
   protected double getTrackHalfWidth() {
      return this.tankInfo != null ? this.tankInfo.getSteeringGauge() * 0.5D : super.getTrackHalfWidth();
   }

   @Override
   protected double getCrawlerTravel(int side, double forward, double yaw) {
      if(this.isTrackDestroyed(side == 1 ? TrackSide.LEFT : TrackSide.RIGHT)) return 0.0D;
      // Invert the movement chord to get belt travel for both links and rollers.
      double angle = yaw / this.getTrackHalfWidth();
      return forward / MCH_GroundSteering.chord(1, angle) + (side == 1 ? yaw : -yaw);
   }

   @Override
   public float getCrawlerPhaseDelta(int side) {
      return super.getCrawlerPhaseDelta(side) / (this.tankInfo != null ? this.tankInfo.getCrawlerLinkSpacing(side) : 1);
   }

   public boolean repairTrack(TrackSide side, int amount) {
      MCH_VehicleComponent track = this.getTrackComponent(side);
      return track != null && this.repairComponent(track, amount);
   }

   @Override
   protected boolean isComponentAssemblyAttached(String assembly) {
      if(!this.turretPopStarted) return true;
      MCH_BaseVehicleInfo.PartWeapon root = this.getTurretPopRoot();
      if("turret".equals(assembly)) return false;
      MCH_BaseVehicleInfo.PartWeapon part = this.tankInfo == null ? null : this.tankInfo.getTurretBoxPart(assembly);
      return part == null || (part != root && !part.turret);
   }

   @Override
   protected long getComponentAssemblyRevision(String assembly) {
      if(!assembly.startsWith("joint:")) return super.getComponentAssemblyRevision(assembly);
      return this.getConstructionEquipment().poseRevision();
   }

   @Override
   protected Vec3 transformComponentPoint(String assembly, Vec3 point) {
      if(!assembly.startsWith("joint:")) return super.transformComponentPoint(assembly, point);
      return this.getConstructionEquipment().transform(((MCH_TankInfo)this.getAcInfo()).componentJointIndex(assembly), point);
   }
   public String getKindName() {
      return "tanks";
   }

   public String getEntityType() {
      return "Vehicle"; // Legacy display type for tanks.
   }

   public MCH_TankInfo getTankInfo() {
      return this.tankInfo;
   }

   public MCH_ConstructionEquipment getConstructionEquipment() {
      MCH_BaseVehicleInfo info = this.getAcInfo();
      MCH_ConstructionDefinition definition = info instanceof MCH_TankInfo ? ((MCH_TankInfo)info).construction : null;
      if (definition == null) this.constructionEquipment = null;
      else if (this.constructionEquipment == null || this.constructionEquipment.definition != definition) {
         this.constructionEquipment = new MCH_ConstructionEquipment(definition, this.constructionEquipment);
      }
      return this.constructionEquipment;
   }

   @Override
   public int getSizeInventory() {
      return this.cargoSizeDuringLoad > 0 ? this.cargoSizeDuringLoad : super.getSizeInventory();
   }

   @Override
   public Vec3 getTransformedPosition(double x, double y, double z, double px, double py, double pz, boolean rotSeat) {
      if (rotSeat) {
         MCH_ConstructionEquipment equipment = this.getConstructionEquipment();
         if (equipment != null && equipment.hasCab()) {
            Vec3 anchor = equipment.cabinPoint(x, y, z);
            return super.getTransformedPosition(anchor.xCoord, anchor.yCoord, anchor.zCoord, px, py, pz);
         }
      }
      return super.getTransformedPosition(x, y, z, px, py, pz, rotSeat);
   }

   @Override
   public MCH_BaseVehicleInfo.CameraPosition getCameraPosInfo(Entity player) {
      MCH_BaseVehicleInfo.CameraPosition camera = super.getCameraPosInfo(player);
      if (camera != null && player != null && player == this.getControlOperator()) {
         MCH_ConstructionEquipment equipment = this.getConstructionEquipment();
         if (equipment != null && equipment.hasCab()) {
            Vec3 anchor = equipment.cabinPoint(camera.pos.xCoord, camera.pos.yCoord, camera.pos.zCoord);
            return this.getAcInfo().new CameraPosition(anchor, camera.fixRot, camera.yaw + equipment.cabYaw(),
                  camera.pitch, camera.hullRelative);
         }
      }
      return camera;
   }

   @Override
   public MCH_BoundingBox getPrimaryBoundingBox() {
      if(this.tankInfo == null || !this.tankInfo.civilianCarGrip) return null;
      double centerY = (double)super.height * 0.5D - (double)super.yOffset + (double)super.ySize;
      boolean resized = this.carPrimaryBox == null || this.carPrimaryBox.width != super.width
            || this.carPrimaryBox.height != super.height || this.carPrimaryBox.offsetY != centerY;
      if(resized) {
         this.carPrimaryBox = new MCH_BoundingBox(0, centerY, 0, super.width, super.height, super.width, 1.0F);
      }
      float yaw = this.getRotYaw(), pitch = this.getRotPitch(), roll = this.getRotRoll();
      if(resized || this.carPrimaryX != super.posX || this.carPrimaryY != super.posY
            || this.carPrimaryZ != super.posZ || this.carPrimaryYaw != yaw
            || this.carPrimaryPitch != pitch || this.carPrimaryRoll != roll) {
         this.carPrimaryBox.updatePosition(super.posX, super.posY, super.posZ, yaw, pitch, roll);
         this.carPrimaryX = super.posX; this.carPrimaryY = super.posY; this.carPrimaryZ = super.posZ;
         this.carPrimaryYaw = yaw; this.carPrimaryPitch = pitch; this.carPrimaryRoll = roll;
      }
      return this.carPrimaryBox;
   }

   private void updateCarPrimaryBounds() {
      MCH_BoundingBox primary = this.getPrimaryBoundingBox();
      if(primary != null) {
         super.boundingBox.setBB(primary.boundingBox);
      } else if(this.carPrimaryBox != null) {
         // A definition reload can remove the opt-in while the vehicle is pitched.
         this.carPrimaryBox = null;
         super.setPosition(super.posX, super.posY, super.posZ);
      }
   }

   @Override
   public AxisAlignedBB getBoundingBox() {
      this.updateCarPrimaryBounds();
      return super.getBoundingBox();
   }

   @Override
   public void setPosition(double x, double y, double z) {
      super.setPosition(x, y, z);
      this.updateCarPrimaryBounds();
   }

   @Override
   public void setRotYaw(float yaw) {
      if (this.worldObj != null && !this.worldObj.isRemote && this.constructionLocksMovement()) return;
      super.setRotYaw(yaw);
      this.updateCarPrimaryBounds();
   }

   @Override
   public void setRotPitch(float pitch) {
      super.setRotPitch(pitch);
      this.updateCarPrimaryBounds();
   }

   @Override
   public void setRotRoll(float roll) {
      super.setRotRoll(roll);
      this.updateCarPrimaryBounds();
   }

   public void changeType(String type) {
      if(!type.isEmpty()) {
         this.tankInfo = MCH_TankInfoManager.get(type);
      }

      if(this.tankInfo == null) {
         MCH_Lib.Log((Entity)this, "##### MCH_EntityTank changeTankType() Tank info null %d, %s, %s", new Object[]{Integer.valueOf(W_Entity.getEntityId(this)), type, this.getEntityName()});
         this.setDead();
      } else {
         this.setAcInfo(this.tankInfo);
         this.newSeats(this.getAcInfo().getNumSeatAndRack());
         this.switchFreeLookModeClient(this.getAcInfo().defaultFreelook);
         super.weapons = this.createWeapon(1 + this.getSeatNum());
         this.initPartRotation(this.getRotYaw(), this.getRotPitch());
         this.WheelMng.createWheels(super.worldObj, this.getAcInfo().wheels, Vec3.createVectorHelper(0.0D, -0.35D, (double)this.getTankInfo().weightedCenterZ));
         this.carBodyPoseInitialized = false;
         this.updateCarPrimaryBounds();
      }

   }

   @Override
   public void setAcInfo(MCH_BaseVehicleInfo info) {
      super.setAcInfo(info);
      if(info instanceof MCH_TankInfo) {
         MCH_TankInfo tank = (MCH_TankInfo)info;
         this.updateTrackQueryRadius(tank);
         this.configureGroundPowertrain(tank);
      }
   }

   private void updateTrackQueryRadius(MCH_TankInfo info) {
      // Forge indexes entities in their origin chunk, even when a track extends beyond it.
      if(info.hasTrackHealth()) World.MAX_ENTITY_RADIUS = Math.max(World.MAX_ENTITY_RADIUS, info.trackQueryRadius);
   }

   @Override
   public MCH_WeaponSet[] createWeapon(int seatCount) {
      MCH_WeaponSet[] sets = super.createWeapon(seatCount);
      this.bindMower(sets);
      if (!this.worldObj.isRemote) this.setCommonStatus(MOWER_ACTIVE, false);
      return sets;
   }

   private void bindMower(MCH_WeaponSet[] sets) {
      this.mower = null;
      for (MCH_WeaponSet set : sets) {
         if (set != null && set.getFirstWeapon() instanceof MCH_WeaponMower) {
            this.mower = (MCH_WeaponMower)set.getFirstWeapon();
            break;
         }
      }
   }

   @Override
   protected void onVehicleInfoReloaded(MCH_BaseVehicleInfo previous) {
      this.bindMower(this.weapons);
      if(this.mower == null && !this.worldObj.isRemote) this.setCommonStatus(MOWER_ACTIVE, false);
      if(previous != this.getAcInfo()) {
         MCH_TankInfo old = (MCH_TankInfo)previous;
         this.tankInfo = (MCH_TankInfo)this.getAcInfo();
         this.updateTrackQueryRadius(this.tankInfo);
         this.configureGroundPowertrain(this.tankInfo);
         boolean wheelsChanged = old.weightedCenterZ != this.tankInfo.weightedCenterZ
               || old.wheels.size() != this.tankInfo.wheels.size();
         for(int i = 0; !wheelsChanged && i < old.wheels.size(); ++i) {
            MCH_BaseVehicleInfo.Wheel oldWheel = (MCH_BaseVehicleInfo.Wheel)old.wheels.get(i);
            MCH_BaseVehicleInfo.Wheel wheel = (MCH_BaseVehicleInfo.Wheel)this.tankInfo.wheels.get(i);
            wheelsChanged = oldWheel.pos.squareDistanceTo(wheel.pos) != 0.0D;
         }
         if(wheelsChanged) this.WheelMng.createWheels(this.worldObj, this.tankInfo.wheels,
               Vec3.createVectorHelper(0.0D, -0.35D, this.tankInfo.weightedCenterZ));
         this.getConstructionEquipment();
         this.updateCarPrimaryBounds();
      }
   }

   public MCH_WeaponAgriculture getAgriculturalImplement() {
      if (this.getWeaponNum() != 1) return null;
      MCH_WeaponBase weapon = this.getWeapon(0).getFirstWeapon();
      return weapon instanceof MCH_WeaponAgriculture && ((MCH_WeaponAgriculture)weapon).isTowedImplement()
            ? (MCH_WeaponAgriculture)weapon : null;
   }

   public boolean isUsingAgriculturalTowControl(EntityPlayer player) {
      MCH_WeaponBase weapon = this.getCurrentWeapon(player).getCurrentWeapon();
      return weapon instanceof MCH_WeaponAgriculture && ((MCH_WeaponAgriculture)weapon).isTowControl();
   }

   public MCH_EntityTank getTowedAgriculturalImplement() {
      MCH_EntityChain chain = this.getTowChainEntity();
      if (chain == null || !chain.isTowingEntity() || chain.towEntity != this
            || !(chain.towedEntity instanceof MCH_EntityTank)) return null;
      MCH_EntityTank implement = (MCH_EntityTank)chain.towedEntity;
      return implement.getTowedChainEntity() == chain && !implement.isDead && !implement.isDestroyed()
            && implement.getRiddenByEntity() == null && implement.getAgriculturalImplement() != null ? implement : null;
   }

   public MCH_EntityTank getConstructionControlTarget(EntityPlayer player) {
      if (this.isUsingAgriculturalTowControl(player)) {
         MCH_EntityTank towed = this.getTowedAgriculturalImplement();
         if (towed != null) return towed;
      }
      return this;
   }

   @Override
   public void setTowedChainEntity(MCH_EntityChain chain) {
      super.setTowedChainEntity(chain);
      if (chain != null && this.getAgriculturalImplement() != null) this.clearPlacementMotionLock();
   }

   public MCH_WeaponMower getMower() {
      return this.mower;
   }

   public boolean canPowerMower() {
      return this.canUseFuel() && !this.isEngineWaterboarded()
            && (this.groundPowertrain == null || this.groundPowertrain.mowerPower(this) > 0.0D);
   }

   public boolean isMowerActive() {
      return this.mower != null && this.getCommonStatus(MOWER_ACTIVE);
   }

   @Override
   protected double getAccessoryThrottle() {
      return this.isMowerActive() ? 0.72D : 0.0D;
   }

   private void configureGroundPowertrain(MCH_TankInfo info) {
      if(info.groundEngines.isEmpty()) {
         if(this.groundPowertrain != null && !this.worldObj.isRemote) {
            this.getDataWatcher().updateObject(MCH_GroundPowertrain.WATCHER_ID, "");
         }
         this.groundPowertrain = null;
         return;
      }
      MCH_GroundPowertrain next = new MCH_GroundPowertrain(info);
      if(this.groundPowertrain != null && !this.worldObj.isRemote) {
         NBTTagCompound previous = new NBTTagCompound();
         this.groundPowertrain.write(previous);
         next.read(previous);
      }
      this.groundPowertrain = next;
      if(!this.worldObj.isRemote) next.publish(this);
   }

   MCH_GroundPowertrain getGroundPowertrain() {
      if(this.groundPowertrain != null) this.groundPowertrain.sync(this);
      return this.groundPowertrain;
   }

   private boolean hasPropulsionEngines() {
      return this.groundPowertrain != null && this.groundPowertrain.driveWeight > 0.0D;
   }

   private boolean isLegacyEngineShutdown() {
      return !this.hasPropulsionEngines()
            && this.getHP() * 100 / Math.max(1, this.getMaxHP()) < this.getAcInfo().engineShutdownThreshold;
   }

   private double getPropulsionPower() {
      double mobility = this.getWorkshopMobility();
      if(this.getMilitaryAttachment() != null && this.tankInfo.weight > 0) mobility *= this.tankInfo.weight / this.getWorkshopWeight();
      if(!this.hasPropulsionEngines()) return mobility;
      if(this.isDestroyed() || !this.canUseFuel() || this.isEngineWaterboarded()) return 0.0D;
      return this.groundPowertrain.drivePower(this) * mobility;
   }

   private void tickGroundEngines(boolean operating, boolean poweredTurn) {
      if(this.groundPowertrain == null) return;
      double driveLoad = 0.0D;
      double mowerLoad = 0.0D;
      if(operating && !this.isDestroyed() && this.canUseFuel() && !this.isEngineWaterboarded()) {
         if(!this.constructionLocksMovement()) {
            driveLoad = Math.min(1.0D, Math.max(this.getCurrentThrottle(), this.throttleBack * 10.0D));
            if(poweredTurn) driveLoad = Math.max(driveLoad, 0.35D);
         }
         if(this.canPowerMower()) mowerLoad = this.getAccessoryThrottle();
      }
      this.groundPowertrain.tick(this, driveLoad, mowerLoad);
   }

   void damageOverheatedEngine(MCH_VehicleComponent component, int damage) {
      this.wearComponent(component, damage, ENGINE_OVERHEAT);
   }

   public Item getItem() {
      return this.getTankInfo() != null?this.getTankInfo().item:null;
   }

   public boolean canMountWithNearEmptyMinecart() {
      MCH_Config configuration = MCH_MOD.config;
      MCH_SemiTrailer hitch = this.getSemiTrailer();
      return MCH_Config.MountMinecartTank.prmBool && !this.constructionLocksMovement()
            && (hitch == null || !hitch.isTrailer() && !hitch.isCoupled());
   }

   protected void entityInit() {
      super.entityInit();
      this.getDataWatcher().addObject(GROUND_HEADING_WATCHER_ID, Float.NaN);
      this.getDataWatcher().addObject(MCH_GroundPowertrain.WATCHER_ID, "");
      this.getDataWatcher().addObject(MCH_SemiTrailer.HITCH_WATCHER_ID, Integer.valueOf(0));
      this.getDataWatcher().addObject(MCH_ConstructionEquipment.POSE_WATCHER_ID, Integer.valueOf(0));
      this.getDataWatcher().addObject(MCH_ConstructionEquipment.EXTENDED_POSE_WATCHER_ID, "");
      this.getDataWatcher().addObject(MCH_CombineHarvest.STATUS_WATCHER_ID, Integer.valueOf(0));
      this.getDataWatcher().addObject(MCH_ConstructionDrill.TARGETS_WATCHER_ID, "0");
      MCH_VehicleItemSupply.PAVING.register(this.getDataWatcher());
      this.getDataWatcher().addObject(17, Integer.valueOf(2 << 22));
      this.getDataWatcher().addObject(18, Integer.valueOf(0));
      this.getDataWatcher().addObject(30, Integer.valueOf(0));
   }

   public boolean hasCarDrivetrain() {
      return this.tankInfo != null && this.tankInfo.civilianCarDrivetrain;
   }

   public void setCarControlInput(Entity pilot, boolean up, boolean down, boolean handbrake) {
      this.carInputPilot = pilot;
      this.throttleUp = up;
      this.throttleDown = down;
      this.carHandbrakeInput = handbrake;
   }

   private int groundOperatorInputTick = Integer.MIN_VALUE;

   public String groundOperatorMovementStatus() {
      if (this.hasDestroyedTrack()) return "track destroyed";
      if (this.constructionLocksMovement()) return "construction";
      if (this.isGunnerMode || this.isRepelling() || !this.isCanopyClose()) return "vehicle mode";
      if (!this.canUseFuel() || this.isEngineWaterboarded()) return "fuel or flooded engine";
      if (this.isLegacyEngineShutdown() || this.getPropulsionPower() <= 0.0D) return "engine damaged";
      return "ready";
   }

   /** Short-lived inputs tied to the currently occupied native driver station. */
   public void setGroundOperatorInput(boolean forward, boolean reverse, boolean left, boolean right, boolean brake) {
      if (worldObj.isRemote || !mcheli.compat.MCH_GroundVehicleApi.externalOperator(this.riddenByEntity)) return;
      this.groundOperatorInputTick = this.getCountOnUpdate();
      if (this.hasCarDrivetrain()) this.setCarControlInput(this.riddenByEntity, forward, reverse, brake);
      this.throttleUp = forward;
      this.throttleDown = reverse;
      this.moveLeft = left;
      this.moveRight = right;
      this.setBrake(brake);
      if (brake && !this.hasCarDrivetrain()) {
         this.setCurrentThrottle(0);
         this.throttleBack = 0;
      }
   }

   private void clearCarControlInput() {
      this.carInputPilot = null;
      this.carHandbrakeInput = false;
      this.throttleUp = this.throttleDown = this.moveLeft = this.moveRight = false;
      this.throttleBack = 0;
      this.carDrivetrain.clearInputs();
      this.setCurrentThrottle(0);
      this.setThrottle(0);
      this.setBrake(false);
   }

   @Override
   public void unmountEntity() {
      super.unmountEntity();
      if(this.hasCarDrivetrain()) this.clearCarControlInput();
   }

   private void updateCarControl() {
      if(super.worldObj.isRemote) {
         this.carDrivetrain.readState(this.getDataWatcher().getWatchableObjectInt(17),
               this.getDataWatcher().getWatchableObjectInt(18), this.getDataWatcher().getWatchableObjectInt(30));
         this.setCurrentThrottle(this.carDrivetrain.throttle);
         this.throttleBack = this.carDrivetrain.gear < 0 && this.carDrivetrain.throttle > 0 ? 0.1F : 0;
         return;
      }
      Entity pilot = this.getControlOperator();
      if(pilot != this.carInputPilot) {
         this.clearCarControlInput();
         this.carInputPilot = pilot;
      }
      boolean active = pilot != null && !pilot.isDead && !this.constructionLocksMovement()
            && !this.isDestroyed() && !this.hasDestroyedTrack() && !this.isGunnerMode && !this.isRepelling()
            && this.isCanopyClose() && this.canUseFuel() && !this.isEngineWaterboarded() && !this.isLegacyEngineShutdown();
      if(!active) this.clearCarControlInput();
      double yaw = Math.toRadians(this.getRotYaw());
      double speed = -super.motionX * Math.sin(yaw) + super.motionZ * Math.cos(yaw);
      this.carDrivetrain.updateControls(this.tankInfo, this.throttleUp, this.throttleDown,
            this.carHandbrakeInput, active, this.getPropulsionPower() > 0.0D, speed,
            Math.hypot(super.motionX, super.motionZ), this.getWorkshopThrottle().rate(this.tankInfo.carThrottleResponse));
      if (active && this.carHandbrakeInput && mcheli.compat.MCH_GroundVehicleApi.externalOperator(pilot)) {
         this.carDrivetrain.serviceBrake = true;
      }
      this.setCurrentThrottle(this.carDrivetrain.throttle);
      this.setThrottle(this.carDrivetrain.throttle);
      this.throttleBack = active && this.carDrivetrain.gear < 0 && this.throttleDown && !this.throttleUp
            ? 0.1F * this.carDrivetrain.throttle : 0;
      this.setBrake(active && (this.throttleDown || this.carHandbrakeInput));
   }

   private void syncCarDrivetrain() {
      this.getDataWatcher().updateObject(17, Integer.valueOf(this.carDrivetrain.engineState()));
      this.getDataWatcher().updateObject(18, Integer.valueOf(this.carDrivetrain.axleState(true)));
      this.getDataWatcher().updateObject(30, Integer.valueOf(this.carDrivetrain.axleState(false)));
   }

   public float getCarWheelRotation(double z, float tickTime) {
      return this.WheelMng.isFrontAxle(z)
            ? this.prevFrontWheelRotation + (this.frontWheelRotation - this.prevFrontWheelRotation) * tickTime
            : this.prevRearWheelRotation + (this.rearWheelRotation - this.prevRearWheelRotation) * tickTime;
   }

   private void updateCarWheelAnimation() {
      this.prevFrontWheelRotation = this.frontWheelRotation;
      this.prevRearWheelRotation = this.rearWheelRotation;
      this.frontWheelRotation += this.carDrivetrain.frontWheelSpeed * this.tankInfo.partWheelRot;
      this.rearWheelRotation += this.carDrivetrain.rearWheelSpeed * this.tankInfo.partWheelRot;
      float frontWrap = (float)Math.floor(this.frontWheelRotation / 360.0F) * 360.0F;
      float rearWrap = (float)Math.floor(this.rearWheelRotation / 360.0F) * 360.0F;
      this.frontWheelRotation -= frontWrap; this.prevFrontWheelRotation -= frontWrap;
      this.rearWheelRotation -= rearWrap; this.prevRearWheelRotation -= rearWrap;
   }

   public float getGiveDamageRot() {
      return 91.0F;
   }

   protected void writeEntityToNBT(NBTTagCompound par1NBTTagCompound) {
      super.writeEntityToNBT(par1NBTTagCompound);
      if(this.groundPowertrain != null) this.groundPowertrain.write(par1NBTTagCompound);
      MCH_SemiTrailer linkage = this.getSemiTrailer();
      if(linkage != null) linkage.write(par1NBTTagCompound);
      MCH_ConstructionEquipment equipment = this.getConstructionEquipment();
      if (equipment != null) equipment.write(par1NBTTagCompound);
      par1NBTTagCompound.setBoolean("TurretPopStarted", this.turretPopStarted);
      if(this.turretPopStarted) {
         par1NBTTagCompound.setBoolean("TurretPopLanded", this.turretPopLanded);
         par1NBTTagCompound.setDouble("TurretPopX", this.turretPopX); par1NBTTagCompound.setDouble("TurretPopY", this.turretPopY); par1NBTTagCompound.setDouble("TurretPopZ", this.turretPopZ);
         par1NBTTagCompound.setDouble("TurretPopMX", this.turretPopMotionX); par1NBTTagCompound.setDouble("TurretPopMY", this.turretPopMotionY); par1NBTTagCompound.setDouble("TurretPopMZ", this.turretPopMotionZ);
         par1NBTTagCompound.setFloat("TurretPopYaw", this.turretPopYaw); par1NBTTagCompound.setFloat("TurretPopPitch", this.turretPopPitch); par1NBTTagCompound.setFloat("TurretPopRoll", this.turretPopRoll);
         par1NBTTagCompound.setFloat("TurretPopAY", this.turretPopAngularYaw); par1NBTTagCompound.setFloat("TurretPopAP", this.turretPopAngularPitch); par1NBTTagCompound.setFloat("TurretPopAR", this.turretPopAngularRoll);
         par1NBTTagCompound.setFloat("TurretPopFrozenYaw", this.turretPopFrozenYaw); par1NBTTagCompound.setFloat("TurretPopFrozenPitch", this.turretPopFrozenPitch);
         par1NBTTagCompound.setInteger("TurretPopAge", this.turretPopAge);
      }
   }

   protected void readEntityFromNBT(NBTTagCompound par1NBTTagCompound) {
      // Cargo is restored before the tank installs its vehicle definition.
      MCH_TankInfo savedInfo = MCH_TankInfoManager.get(par1NBTTagCompound.getString("TypeName"));
      if (savedInfo != null) this.cargoSizeDuringLoad = savedInfo.inventorySize;
      try {
         super.readEntityFromNBT(par1NBTTagCompound);
      } finally {
         this.cargoSizeDuringLoad = 0;
      }
      this.turretPopStarted = par1NBTTagCompound.getBoolean("TurretPopStarted");
      if(this.turretPopStarted) {
         this.turretPopLanded = par1NBTTagCompound.getBoolean("TurretPopLanded");
         this.turretPopX = this.prevTurretPopX = par1NBTTagCompound.getDouble("TurretPopX"); this.turretPopY = this.prevTurretPopY = par1NBTTagCompound.getDouble("TurretPopY"); this.turretPopZ = this.prevTurretPopZ = par1NBTTagCompound.getDouble("TurretPopZ");
         this.turretPopMotionX = par1NBTTagCompound.getDouble("TurretPopMX"); this.turretPopMotionY = par1NBTTagCompound.getDouble("TurretPopMY"); this.turretPopMotionZ = par1NBTTagCompound.getDouble("TurretPopMZ");
         this.turretPopYaw = this.prevTurretPopYaw = par1NBTTagCompound.getFloat("TurretPopYaw"); this.turretPopPitch = this.prevTurretPopPitch = par1NBTTagCompound.getFloat("TurretPopPitch"); this.turretPopRoll = this.prevTurretPopRoll = par1NBTTagCompound.getFloat("TurretPopRoll");
         this.turretPopAngularYaw = par1NBTTagCompound.getFloat("TurretPopAY"); this.turretPopAngularPitch = par1NBTTagCompound.getFloat("TurretPopAP"); this.turretPopAngularRoll = par1NBTTagCompound.getFloat("TurretPopAR"); this.turretPopAge = Math.max(0, par1NBTTagCompound.getInteger("TurretPopAge"));
         this.turretPopFrozenYaw = par1NBTTagCompound.getFloat("TurretPopFrozenYaw"); this.turretPopFrozenPitch = par1NBTTagCompound.getFloat("TurretPopFrozenPitch");
      }
      if(this.tankInfo == null) {
         this.tankInfo = MCH_TankInfoManager.get(this.getTypeName());
         if(this.tankInfo == null) {
            MCH_Lib.Log((Entity)this, "##### MCH_EntityTank readEntityFromNBT() Tank info null %d, %s", new Object[]{Integer.valueOf(W_Entity.getEntityId(this)), this.getEntityName()});
            this.setDead();
         } else {
            this.setAcInfo(this.tankInfo);
         }
      }
      if(this.groundPowertrain != null && !this.worldObj.isRemote) {
         this.groundPowertrain.read(par1NBTTagCompound);
         this.groundPowertrain.publish(this);
      }
      MCH_ConstructionEquipment equipment = this.getConstructionEquipment();
      if (equipment != null) {
         equipment.read(par1NBTTagCompound);
         if (!this.worldObj.isRemote) equipment.publishPose(this);
      }
      MCH_SemiTrailer linkage = this.getSemiTrailer();
      if(linkage != null && !this.worldObj.isRemote) linkage.read(par1NBTTagCompound);

   }

   public void setDead() {
      super.setDead();
   }

   public void onInteractFirst(EntityPlayer player) {
      this.addkeyRotValue = 0.0F;
      player.rotationYawHead = player.prevRotationYawHead = this.getLastRiderYaw();
      player.prevRotationYaw = player.rotationYaw = this.getLastRiderYaw();
      player.rotationPitch = this.getLastRiderPitch();
   }

   public boolean canSwitchGunnerMode() {
      return !super.canSwitchGunnerMode()?false:false;
   }

   @Override
   public void onUpdate() {
      super.onUpdate();
      if(!this.worldObj.isRemote) {
         // Publish the final accepted pose, including trailer and rack movement.
         // Vanilla look packets can omit several degrees of ground yaw.
         this.getDataWatcher().updateObject(GROUND_HEADING_WATCHER_ID,
               MathHelper.wrapAngleTo180_float(this.getRotYaw()));
      }
   }

   public void onUpdateAircraft() {
      this.clientTrackForward = Double.NaN;
      this.clientTrackYawCorrection = 0.0F;
      if (!this.worldObj.isRemote && this.groundOperatorInputTick != Integer.MIN_VALUE
            && (this.groundOperatorInputTick != this.getCountOnUpdate()
                || !mcheli.compat.MCH_GroundVehicleApi.externalOperator(this.riddenByEntity))) {
         this.groundOperatorInputTick = Integer.MIN_VALUE;
         if (!(this.riddenByEntity instanceof EntityPlayer)) {
            this.throttleUp = this.throttleDown = this.moveLeft = this.moveRight = false;
            this.throttleBack = 0;
            this.setCurrentThrottle(0);
            this.setBrake(true);
         }
      }

      if(this.tankInfo == null) {
         this.changeType(this.getTypeName());
         super.prevPosX = super.posX;
         super.prevPosY = super.posY;
         super.prevPosZ = super.posZ;
      } else {
         if(!super.worldObj.isRemote) {
            this.updateTurretPop();
         }
         else {
            this.clientHeading.initialize(this.getRotYaw(), this.ticksExisted);
            float heading = this.getDataWatcher().getWatchableObjectFloat(GROUND_HEADING_WATCHER_ID);
            if(Float.isFinite(heading)) this.clientHeading.authoritativeSample(heading);
            this.predictTurretPopClient();
            this.updateTurretPopSmoke();
         }
         if(!super.isRequestedSyncStatus) {
            super.isRequestedSyncStatus = true;
            if(super.worldObj.isRemote) {
               MCH_PacketStatusRequest.requestStatus(this);
            }
         }

         if(super.lastRiddenByEntity == null && this.getRiddenByEntity() != null) {
            this.initCurrentWeapon(this.getRiddenByEntity());
         }

         this.updateWeapons();
         this.onUpdate_Seats();
         MCH_SemiTrailer linkage = this.getSemiTrailer();
         if(this.isTrailerCargo()) {
            if(!this.worldObj.isRemote) this.tickGroundEngines(false, false);
            return;
         }
         if(linkage != null && linkage.isTrailer()) {
            if(this.worldObj.isRemote) {
               if(this.aircraftPosRotInc > 0) this.applyServerPositionAndRotation(false);
               else this.setRotRoll(this.getRotRoll() + MathHelper.wrapAngleTo180_float(this.getServerRoll() - this.getRotRoll()) * 0.28F);
               this.setRotYaw(this.clientHeading.advance(this.getRotYaw(), 0.0F, false));
               this.updateSeatsPosition(this.posX, this.posY, this.posZ, false);
            } else {
               linkage.tickTrailer();
            }
            return;
         }
         this.onUpdate_Control(partialTicks);
         this.prevRotationRotor = this.rotationRotor;
         this.rotationRotor = (float)((double)this.rotationRotor + this.getCurrentThrottle() * (double)this.getAcInfo().rotorSpeed);
         if(this.rotationRotor > 360.0F) {
            this.rotationRotor -= 360.0F;
            this.prevRotationRotor -= 360.0F;
         }

         if(this.rotationRotor < 0.0F) {
            this.rotationRotor += 360.0F;
            this.prevRotationRotor += 360.0F;
         }

         super.prevPosX = super.posX;
         super.prevPosY = super.posY;
         super.prevPosZ = super.posZ;
         if(this.isDestroyed() && this.getCurrentThrottle() > 0.0D) {
            if(MCH_Lib.getBlockIdY(this, 3, -2) > 0) {
               this.setCurrentThrottle(this.getCurrentThrottle() * 0.8D);
            }

            if(this.isExploded()) {
               this.setCurrentThrottle(this.getCurrentThrottle() * 0.98D);
            }
         }

         this.updateCameraViewers();
         MCH_ConstructionEquipment equipment = this.getConstructionEquipment();
         if(super.worldObj.isRemote) {
            if (equipment != null) equipment.tickClient(this);
            this.onUpdate_Client();
         } else {
            if (equipment != null) equipment.beforeVehicleMove(this);
            this.onUpdate_Server();
            if (equipment != null || this.getTowChainEntity() != null) PacketConstructionControl.poll(this);
            if (equipment != null) equipment.tickServer(this);
            if (this.mower != null) this.setCommonStatus(MOWER_ACTIVE, this.mower.tickMower(this));
         }

      }
   }

   @SideOnly(Side.CLIENT)
   public boolean canRenderOnFire() {
      return this.isDestroyed() || super.canRenderOnFire();
   }

   public void updateExtraBoundingBox() {
      if(super.worldObj.isRemote) {
         super.updateExtraBoundingBox();
      } else if(this.getCountOnUpdate() <= 1) {
         super.updateExtraBoundingBox();
         super.updateExtraBoundingBox();
      }

   }

   public double calculateXOffset(List list, AxisAlignedBB bb, double parX) {
      for(int i = 0; i < list.size(); ++i) {
         parX = ((AxisAlignedBB)list.get(i)).calculateXOffset(bb, parX);
      }

      bb.offset(parX, 0.0D, 0.0D);
      return parX;
   }

   public double calculateYOffset(List list, AxisAlignedBB bb, double parY) {
      for(int i = 0; i < list.size(); ++i) {
         parY = ((AxisAlignedBB)list.get(i)).calculateYOffset(bb, parY);
      }

      bb.offset(0.0D, parY, 0.0D);
      return parY;
   }

   public double calculateZOffset(List list, AxisAlignedBB bb, double parZ) {
      for(int i = 0; i < list.size(); ++i) {
         parZ = ((AxisAlignedBB)list.get(i)).calculateZOffset(bb, parZ);
      }

      bb.offset(0.0D, 0.0D, parZ);
      return parZ;
   }

   @Override
   public void moveEntity(double x, double y, double z) {
      this.moveGroundVehicle(x, y, z, null);
   }

   private double getGroundSurfaceScale() {
      Block block = MCH_Lib.getBlockY(this, 3, -2, false);
      return BlockUtils.isSlowingBlock(block, super.worldObj,
            (int)super.posX, (int)super.posY, (int)super.posZ, this) ? 0.8D : 1.0D;
   }

   private void moveGroundVehicle(double parX, double parY, double parZ, MCH_GroundSteering.Travel steering) {
      if (this.constructionLocksMovement()) {
         parX = parZ = super.motionX = super.motionZ = 0;
      }

      double impactMotionX = super.motionX, impactMotionZ = super.motionZ;
      double inputX = parX, inputZ = parZ;
      // Check for slowing blocks under the tank, and slow the tank
      double surfaceScale = this.getGroundSurfaceScale();
      parX *= surfaceScale;
      parZ *= surfaceScale;

      super.worldObj.theProfiler.startSection("move");
      super.ySize *= 0.4F;
      double nowPosX = super.posX;
      double nowPosY = super.posY;
      double nowPosZ = super.posZ;
      double mx = parX;
      double my = parY;
      double mz = parZ;
      double minX;
      double result;
      double result2;
      MCH_CarBodyMovement.Result civilianMovement = null;
      LegacyMove legacyMovement = null;
      MCH_GroundSteering.Arc acceptedArc = null;
      double heading = Math.toRadians(this.getRotYaw());
      double civilianPoseY = 0;
      MCH_CarBodyMovement.Trace civilianTrace = null;
      float poseYaw = this.getRotYaw(), posePitch = this.getRotPitch(), poseRoll = this.getRotRoll();
      if(this.getTankInfo() != null && this.getTankInfo().civilianCarGrip) {
         final boolean diagnostics = !super.worldObj.isRemote
               && (this.getTankInfo().carGripDiagnostics || MCH_WheelDiagnostics.hasViewer(this));
         final MCH_CarBodyMovement.Collisions collisions = new MCH_CarBodyMovement.Collisions() {
                  final java.util.Map<AxisAlignedBB, String> sources = diagnostics
                        ? new java.util.IdentityHashMap<AxisAlignedBB, String>() : null;
                  public List<AxisAlignedBB> query(AxisAlignedBB sweep) {
                     if(sources == null) return getBodyComponentCollisions(sweep);
                     sources.clear();
                     return getBodyComponentCollisions(sweep, sources);
                  }
                  public List<AxisAlignedBB> terrain(AxisAlignedBB sweep) {
                     if(sources != null) sources.clear();
                     return WheelMng.getCivilianTerrainBoxes(sweep);
                  }
                  public String describe(AxisAlignedBB obstacle) {
                     String source = sources != null ? sources.get(obstacle) : null;
                     return source == null ? "terrain" : source;
                  }
               };
         if(!super.worldObj.isRemote && (this.getTankInfo().carGripDiagnostics || MCH_WheelDiagnostics.hasViewer(this))) {
            civilianTrace = new MCH_CarBodyMovement.Trace();
            civilianTrace.inputX = inputX; civilianTrace.inputZ = inputZ;
            civilianTrace.preMotionX = super.motionX; civilianTrace.preMotionZ = super.motionZ;
            civilianTrace.desiredYaw = this.getRotYaw();
            civilianTrace.targetPitch = this.WheelMng.targetPitch;
            civilianTrace.targetRoll = this.WheelMng.targetRoll;
         }
         boolean tires = this.tankInfo.suspensionTireRadius > 0;
         double poseRise = 0;
         if(!super.worldObj.isRemote) {
            CivilianPose pose = this.resolveCivilianPose(collisions, civilianTrace);
            double lift = tires ? 0 : this.resolveLegacySuspensionLift(collisions, Math.max(0, super.stepHeight - pose.rise));
            civilianPoseY = pose.y + lift;
            poseRise = tires ? Math.max(0, pose.y) : pose.rise + lift;
         }
         final float startPitch = this.getRotPitch(), startRoll = this.getRotRoll();
         final MCH_CarBodyMovement.Trace rotationTrace = civilianTrace;
         // The raised retry may use only the unconsumed part of this tick's
         // original two-degree target, not another two degrees after pose solving.
         final float pitchDelta = this.carBodyPitch
               + MathHelper.clamp_float(this.WheelMng.targetPitch - this.carBodyPitch, -2, 2) - startPitch;
         final float rollDelta = this.carBodyRoll
               + MathHelper.clamp_float(this.WheelMng.targetRoll - this.carBodyRoll, -2, 2) - startRoll;
         MCH_CarBodyMovement.StepRotation rotation = super.worldObj.isRemote
               || pitchDelta == 0 && rollDelta == 0 ? null
               : (x, y, z, fraction) -> this.civilianStepRotation(collisions, x, y, z,
                     startPitch, startRoll, pitchDelta * fraction, rollDelta * fraction, rotationTrace);
         List<MCH_CarCollisionBox> body = this.carBodyAt(this.getRotYaw(), this.getRotPitch(), this.getRotRoll(), 0, 0);
         double step = super.ySize < 0.05F ? Math.max(0, super.stepHeight - poseRise) : 0;
         boolean supported = this.hasCivilianWheelSupportAt(0, 0, 0, startPitch, startRoll);
         MCH_CarBodyMovement.StepSupport support = !tires ? null
               : (x, y, z, fraction) -> this.hasCivilianWheelSupportAt(x, y, z,
                     startPitch + pitchDelta * fraction, startRoll + rollDelta * fraction);
         if(steering != null) {
            heading = Math.toRadians(this.getRotYaw());
            GroundTurnClearance clearance = new GroundTurnClearance();
            MCH_CarBodyMovement.Result trial = null;
            MCH_GroundSteering.Arc previous = null;
            for(double fraction : MCH_GroundSteering.ARC_FRACTIONS) {
               MCH_GroundSteering.Arc arc = steering.arc(heading, this.tankInfo.getSteeringGauge(), surfaceScale, fraction);
               if(previous == null || previous.x != arc.x || previous.z != arc.z) {
                  trial = MCH_CarBodyMovement.resolveBody(body, collisions, arc.x, my, arc.z,
                        step, supported, civilianTrace, rotation, support);
               }
               if(clearance.acceptsGroundArc(arc, trial.x, trial.y, trial.z)) {
                  acceptedArc = arc;
                  civilianMovement = trial;
                  mx = arc.x;
                  mz = arc.z;
                  break;
               }
               previous = arc;
            }
            if(civilianMovement == null && previous != null && previous.x == mx && previous.z == mz) civilianMovement = trial;
         }
         if(civilianMovement == null) civilianMovement = MCH_CarBodyMovement.resolveBody(body, collisions,
               mx, my, mz, step, supported, civilianTrace, rotation, support);
         if(civilianMovement.rotationFraction > 0) {
            this.setRotPitch(startPitch + pitchDelta * civilianMovement.rotationFraction);
            this.setRotRoll(startRoll + rollDelta * civilianMovement.rotationFraction);
            if(civilianTrace != null) {
               civilianTrace.pose = "accepted_step_rotation";
               civilianTrace.poseFraction += (1 - civilianTrace.poseFraction) * civilianMovement.rotationFraction;
            }
         }
         if(civilianTrace != null) civilianTrace.poseRise = poseRise;
         parX = civilianMovement.x;
         parY = civilianMovement.y;
         parZ = civilianMovement.z;
         super.boundingBox.offset(parX, parY, parZ);
      } else {
         this.updateLegacyMoveBoxes();
         LegacyMove accepted = null;
         if(steering != null) {
            accepted = this.resolveLegacySteering(steering, heading, my, surfaceScale, mx, mz);
            acceptedArc = accepted.arc;
            if(acceptedArc != null) {
               mx = acceptedArc.x;
               mz = acceptedArc.z;
            }
         }
         if(accepted == null) accepted = this.resolveLegacyMove(mx, my, mz);
         legacyMovement = accepted;
         parX = accepted.x;
         parY = accepted.y;
         parZ = accepted.z;
         super.boundingBox.setBB(accepted.box);
      }

      result = super.posX;
      result2 = super.posZ;
      super.worldObj.theProfiler.endSection();
      super.worldObj.theProfiler.startSection("rest");
      minX = super.boundingBox.minX;
      double positionX = super.boundingBox.minZ;
      double maxX = super.boundingBox.maxX;
      double maxZ = super.boundingBox.maxZ;
      // An oriented primary's enclosing minimum/center is not the vehicle origin.
      super.posX = civilianMovement != null ? nowPosX + parX : (minX + maxX) / 2.0D;
      super.posY = civilianMovement != null ? nowPosY + civilianPoseY + parY
            : super.boundingBox.minY + (double)super.yOffset - (double)super.ySize;
      super.posZ = civilianMovement != null ? nowPosZ + parZ : (positionX + maxZ) / 2.0D;
      if(acceptedArc != null) {
         double momentum = this.hasDestroyedTrack() ? 0
               : MCH_GroundSteering.longitudinal(super.motionX, super.motionZ, heading);
         // A clutch-brake turn can bleed speed. Steering-only creep never becomes momentum.
         momentum = Math.copySign(Math.min(Math.abs(momentum), Math.abs(acceptedArc.advance)), momentum);
         double nextHeading = heading + acceptedArc.yaw;
         super.motionX = -Math.sin(nextHeading) * momentum;
         super.motionZ = Math.cos(nextHeading) * momentum;
         this.setRotYaw((float)Math.toDegrees(nextHeading));
      }
      if(civilianMovement != null) {
         this.updateCarPrimaryBounds();
         if(!super.worldObj.isRemote) {
            this.carBodyYaw = this.getRotYaw(); this.carBodyPitch = this.getRotPitch(); this.carBodyRoll = this.getRotRoll();
            this.carBodyPoseInitialized = true;
            this.carPhysicsYaw = this.carBodyYaw;
            this.WheelMng.settleCivilianWheels();
         }
      } else {
         this.carBodyPoseInitialized = false;
      }
      boolean blockedX = civilianMovement != null ? civilianMovement.blockedX : mx != parX;
      boolean blockedZ = civilianMovement != null ? civilianMovement.blockedZ : mz != parZ;
      Map<MCH_EntityTank, Double> impacts = !this.worldObj.isRemote
            ? this.collectGroundImpacts(civilianMovement, legacyMovement, mx, mz, impactMotionX, impactMotionZ,
                  MCH_CarBodyMovement.changed(mx, parX), MCH_CarBodyMovement.changed(mz, parZ))
            : null;
      super.isCollidedHorizontally = blockedX || blockedZ;
      super.isCollidedVertically = civilianMovement != null ? MCH_CarBodyMovement.changed(my, parY + civilianPoseY) : my != parY;
      super.onGround = civilianMovement != null
            ? civilianMovement.grounded || this.tankInfo.suspensionTireRadius > 0
                  && !super.worldObj.isRemote && my <= 0 && this.WheelMng.hasSettledSuspensionSupport()
            : my != parY && my < 0.0D;
      super.isCollided = super.isCollidedHorizontally || super.isCollidedVertically;
      this.updateFallState(parY + civilianPoseY, super.onGround);
      if(blockedX) {
         super.motionX = 0.0D;
      }

      if(super.isCollidedVertically) {
         super.motionY = 0.0D;
      }

      if(blockedZ) {
         super.motionZ = 0.0D;
      }

      if(impacts != null) this.applyGroundImpacts(impacts);

      if(civilianTrace != null) {
         if(MCH_WheelDiagnostics.hasViewer(this)) {
            this.wheelDebugTick = this.ticksExisted;
            this.wheelDebugMovement = MCH_WheelDiagnostics.movement(this, civilianTrace, civilianMovement,
                  carDiagnosticDriveForce, carDiagnosticDriveContact, mx, my, mz, civilianPoseY);
         }
         if(this.getTankInfo().carGripDiagnostics) MCH_CarGripDiagnostics.recordMovement(this, civilianTrace, civilianMovement, carDiagnosticDriveContact,
               carDiagnosticDriveForce, nowPosX, nowPosY, nowPosZ, mx, my, mz, civilianPoseY, poseYaw, posePitch, poseRoll);
      }

      try {
         this.doBlockCollisions();
      } catch (Throwable throwable) {
         CrashReport crashreport = CrashReport.makeCrashReport(throwable, "Checking entity tile collision");
         CrashReportCategory crashreportcategory = crashreport.makeCategory("Entity being checked for collision");
         this.addEntityCrashInfo(crashreportcategory);
      }

      super.worldObj.theProfiler.endSection();
   }

   /** Build candidates without changing collider history or the vehicle origin. */
   private static final class LegacyMove {
      final AxisAlignedBB box;
      final double x, y, z, landingDrop;
      MCH_GroundSteering.Arc arc;

      LegacyMove(AxisAlignedBB box, double x, double y, double z, double landingDrop) {
         this.box = box;
         this.x = x;
         this.y = y;
         this.z = z;
         this.landingDrop = landingDrop;
      }
   }

   private void updateLegacyMoveBoxes() {
      for(MCH_BoundingBox box : super.extraBoundingBox) {
         box.updatePosition(this.posX, this.posY, this.posZ, this.getRotYaw(), this.getRotPitch(), this.getRotRoll());
      }
   }

   private LegacyMove resolveLegacySteering(MCH_GroundSteering.Travel steering, double heading,
         double vertical, double surfaceScale, double fallbackX, double fallbackZ) {
      GroundTurnClearance clearance = new GroundTurnClearance();
      LegacyMove trial = null;
      MCH_GroundSteering.Arc previous = null;
      for(double fraction : MCH_GroundSteering.ARC_FRACTIONS) {
         MCH_GroundSteering.Arc arc = steering.arc(heading, this.tankInfo.getSteeringGauge(), surfaceScale, fraction);
         if(previous == null || previous.x != arc.x || previous.z != arc.z) {
            trial = this.resolveLegacyMove(arc.x, vertical, arc.z);
         }
         if(clearance.acceptsGroundArc(arc, trial.x, trial.box.minY - super.boundingBox.minY, trial.z)) {
            trial.arc = arc;
            return trial;
         }
         previous = arc;
      }
      if(previous != null && previous.x == fallbackX && previous.z == fallbackZ) return trial;
      return this.resolveLegacyMove(fallbackX, vertical, fallbackZ);
   }

   private LegacyMove resolveLegacyMove(double x, double y, double z) {
      AxisAlignedBB straight = super.boundingBox.copy();
      List collisions = getCollidingBoundingBoxes(this, straight.addCoord(x, y, z));
      double ny = this.calculateYOffset(collisions, straight, y);
      boolean grounded = this.onGround || y != ny && y < 0;
      double nx = this.calculateXOffset(collisions, straight, x);
      double nz = this.calculateZOffset(collisions, straight, z);
      if(this.stepHeight > 0 && grounded && this.ySize < 0.05F && (nx != x || nz != z)) {
         AxisAlignedBB raised = super.boundingBox.copy();
         collisions = getCollidingBoundingBoxes(this, raised.addCoord(x, this.stepHeight, z));
         this.calculateYOffset(collisions, raised, this.stepHeight);
         double stepX = this.calculateXOffset(collisions, raised, x);
         double stepZ = this.calculateZOffset(collisions, raised, z);
         double stepY = this.calculateYOffset(collisions, raised, -this.stepHeight);
         if(stepX * stepX + stepZ * stepZ > nx * nx + nz * nz) return new LegacyMove(raised, stepX, stepY, stepZ, -stepY);
      }
      return new LegacyMove(straight, nx, ny, nz, 0);
   }

   private final class GroundTurnClearance {
      private final float yaw = getRotYaw(), pitch = getRotPitch(), roll = getRotRoll();
      private final double heading = Math.toRadians(this.yaw);
      private double baselineLift = Double.NaN;
      private List<MCH_CarCollisionBox> baseline;
      private double[] supportTop;

      boolean acceptsGroundArc(MCH_GroundSteering.Arc arc, double x, double height, double z) {
         return Math.abs(x - arc.x) < 1.0E-6D && Math.abs(z - arc.z) < 1.0E-6D
               && this.groundTurnClear(arc, Math.max(0, height));
      }

      private boolean groundTurnClear(MCH_GroundSteering.Arc arc, double lift) {
         // Native step resolution has checked the lift and headroom. Reuse its
         // baseline for all retries at this height.
         if(lift != this.baselineLift) {
            this.baselineLift = lift;
            this.baseline = carBodyAt(this.yaw, this.pitch, this.roll, lift, 0);
            this.supportTop = new double[this.baseline.size()];
            for(int i = 0; i < this.baseline.size(); ++i) {
               MCH_CarCollisionBox box = this.baseline.get(i);
               this.supportTop[i] = Double.NEGATIVE_INFINITY;
               // A hull that extends into the support layer can sweep over
               // adjacent blocks at that elevation. Higher steps remain obstacles.
               double bottom = box.bounds.minY;
               for(AxisAlignedBB terrain : WheelMng.getCivilianTerrainBoxes(box.bounds)) {
                  if(terrain.maxY <= bottom + 1.0D && box.intersects(terrain)) {
                     this.supportTop[i] = Math.max(this.supportTop[i], terrain.maxY);
                  }
               }
            }
         }
         float degrees = (float)Math.toDegrees(arc.yaw);
         int slices = Math.max(1, Math.min(12, (int)Math.ceil(Math.abs(degrees) / 2.0D)));
         for(int i = 1; i <= slices; ++i) {
            double fraction = (double)i / slices;
            double chord = MCH_GroundSteering.chord(arc.advance * fraction, arc.yaw * fraction);
            double mid = this.heading + arc.yaw * fraction * 0.5D;
            double x = -Math.sin(mid) * chord;
            double z = Math.cos(mid) * chord;
            List<MCH_CarCollisionBox> candidate = carBodyAt(this.yaw + degrees * (float)fraction, this.pitch, this.roll, lift, 0);
            for(int j = 0; j < candidate.size(); ++j) {
               MCH_CarCollisionBox box = candidate.get(j);
               box.offset(x, 0, z);
               if(introducesSteeringCollision(this.baseline.get(j), box, this.supportTop[j])) return false;
            }
         }
         return true;
      }
   }

   private boolean introducesSteeringCollision(MCH_CarCollisionBox from, MCH_CarCollisionBox to, double supportTop) {
      for(AxisAlignedBB obstacle : this.getBodyComponentCollisions(to.bounds)) {
         // Keep existing shallow contact traversable while preventing deeper overlap.
         if(obstacle.maxY <= supportTop) continue;
         double allowed = Math.max(MCH_CarCollisionBox.EPSILON, from.penetration(obstacle));
         if(to.penetration(obstacle) > allowed + 0.005D) return true;
      }
      return false;
   }

   private List<MCH_CarCollisionBox> carBodyAt(float yaw, float pitch, float roll, double lift,
         double pitchRollArc, double yawArc) {
      List<MCH_CarCollisionBox> body = new ArrayList<MCH_CarCollisionBox>(super.extraBoundingBox.length + 1);
      MCH_BoundingBox[] definitions = new MCH_BoundingBox[super.extraBoundingBox.length + 1];
      boolean tires = this.tankInfo.suspensionTireRadius > 0;
      boolean articulated = this.tankInfo.getSteeringType() == MCH_GroundSteering.Type.ARTICULATED;
      MCH_CarCollisionBox.Rotation orientation = tires || articulated
            ? new MCH_CarCollisionBox.Rotation(yaw, pitch, roll) : null;
      MCH_BoundingBox primary = this.getPrimaryBoundingBox();
      if(primary == null) {
         double centerY = (super.boundingBox.minY + super.boundingBox.maxY) * 0.5D - this.posY;
         primary = new MCH_BoundingBox(0, centerY, 0, super.width, super.height, super.width, 1.0F);
      }
      definitions[0] = primary;
      if(tires && !Float.isNaN(this.tankInfo.suspensionChassisFloor)) {
         double top = primary.offsetY + primary.height * 0.5D;
         double floor = MathHelper.clamp_double(this.tankInfo.suspensionChassisFloor,
               primary.offsetY - primary.height * 0.5D, top - 0.05D);
         definitions[0] = new MCH_BoundingBox(primary.offsetX, (floor + top) * 0.5D, primary.offsetZ,
               primary.width, (float)(top - floor), primary.depth, primary.damegeFactor);
      }
      System.arraycopy(super.extraBoundingBox, 0, definitions, 1, super.extraBoundingBox.length);
      for(MCH_BoundingBox definition : definitions) {
         MCH_BoundingBox current = definition.copy();
         if(pitchRollArc != 0 || yawArc != 0) {
            double rx = Math.abs(definition.offsetX) + definition.width * 0.5D;
            double ry = Math.abs(definition.offsetY) + definition.height * 0.5D;
            double rz = Math.abs(definition.offsetZ) + definition.depth * 0.5D;
            double radius = Math.sqrt(rx * rx + ry * ry + rz * rz);
            double[] margins = new double[3];
            for(int axis = 0; axis < 3; ++axis) {
               Vec3 basis = MCH_Lib.RotVec3(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0,
                     -yaw, -pitch, -roll);
               // Any intermediate corner lies inside the midpoint box expanded by
               // its maximum angular displacement. Pure yaw has no vertical arc.
               margins[axis] = radius * (pitchRollArc + yawArc * Math.hypot(basis.xCoord, basis.zCoord));
               if(margins[axis] > 0) margins[axis] += 0.001D * radius;
            }
            current = new MCH_BoundingBox(definition.offsetX, definition.offsetY, definition.offsetZ,
                  Math.nextUp((float)(definition.width + 2 * margins[0])),
                  Math.nextUp((float)(definition.height + 2 * margins[1])),
                  Math.nextUp((float)(definition.depth + 2 * margins[2])), definition.damegeFactor);
         }
         if(articulated && definition != primary && this.isArticulatedSection(definition.offsetZ)) {
            Vec3 pivot = this.getSteeringHingePivot();
            float angle = this.getSteeringHingeRotation(1);
            Vec3 origin = this.transformSteeringSection(Vec3.createVectorHelper(0, 0, 0), pivot, angle);
            origin = orientation.at(origin, this.posX, this.posY + lift, this.posZ);
            Vec3 x = orientation.at(MCH_Lib.RotVec3(1, 0, 0, angle, 0, 0), 0, 0, 0);
            Vec3 y = orientation.at(Vec3.createVectorHelper(0, 1, 0), 0, 0, 0);
            Vec3 z = orientation.at(MCH_Lib.RotVec3(0, 0, 1, angle, 0, 0), 0, 0, 0);
            current.updatePosition(origin.xCoord, origin.yCoord, origin.zCoord, x, y, z);
         } else if(orientation != null) orientation.position(current, super.posX, super.posY + lift, super.posZ);
         else current.updatePosition(super.posX, super.posY + lift, super.posZ, yaw, pitch, roll);
         body.add(new MCH_CarCollisionBox(current));
      }
      if(tires) {
         MCH_CarCollisionBox.Rotation heading = new MCH_CarCollisionBox.Rotation(yaw, 0, 0);
         for(MCH_EntityWheel wheel : this.WheelMng.wheels) {
            if(wheel != null && !wheel.isDead && wheel.pos != null) {
               wheel.addBumpStops(body, this.tankInfo, orientation, heading, lift, pitchRollArc, yawArc);
            }
         }
      }
      return body;
   }

   double getCivilianOverhang(double axleZ, boolean front) {
      MCH_BoundingBox primary = this.getPrimaryBoundingBox();
      double sign = front ? 1 : -1;
      double end = primary.offsetZ * sign + primary.depth * 0.5D;
      for(MCH_BoundingBox component : super.extraBoundingBox) {
         end = Math.max(end, component.offsetZ * sign + component.depth * 0.5D);
      }
      return Math.max(0, end - axleZ * sign);
   }

   private List<MCH_CarCollisionBox> carBodyAt(float yaw, float pitch, float roll, double lift, double arc) {
      return this.carBodyAt(yaw, pitch, roll, lift, arc, 0);
   }

   private static final class CivilianPose {
      final double y, rise;
      CivilianPose(double y, double rise) { this.y = y; this.rise = rise; }
   }

   /** Server pose changes use a swept angular envelope and a bounded supported lift/settle. */
   private CivilianPose resolveCivilianPose(MCH_CarBodyMovement.Collisions collisions, MCH_CarBodyMovement.Trace trace) {
      float desiredYaw = this.getRotYaw();
      float desiredPitch = this.WheelMng.targetPitch, desiredRoll = this.WheelMng.targetRoll;
      if(!this.carBodyPoseInitialized) {
         this.carBodyYaw = desiredYaw; this.carBodyPitch = this.getRotPitch(); this.carBodyRoll = this.getRotRoll();
      }
      this.setRotYaw(this.carBodyYaw); this.setRotPitch(this.carBodyPitch); this.setRotRoll(this.carBodyRoll);
      List<MCH_CarCollisionBox> initial = this.carBodyAt(this.carBodyYaw, this.carBodyPitch, this.carBodyRoll, 0, 0);
      if(!MCH_CarBodyMovement.clear(initial, collisions)) {
         if(trace != null) trace.decisions.add("S initial pose: " + MCH_CarBodyMovement.obstruction(initial, collisions));
         double up = MCH_CarBodyMovement.recoverUp(initial, collisions, 0.1D, super.stepHeight);
         if(trace != null) trace.pose = up > 0 ? "embedded_recovery" : "embedded_blocked";
         super.posY += up;
         this.updateCarPrimaryBounds();
         return new CivilianPose(up, up);
      }

      float yawDelta = MathHelper.wrapAngleTo180_float(desiredYaw - this.carBodyYaw);
      float pitchDelta = MathHelper.clamp_float(desiredPitch - this.carBodyPitch, -2, 2);
      float rollDelta = MathHelper.clamp_float(desiredRoll - this.carBodyRoll, -2, 2);
      if(yawDelta == 0 && pitchDelta == 0 && rollDelta == 0) {
         if(trace != null) trace.pose = "unchanged";
         return new CivilianPose(0, 0);
      }
      if(trace != null) trace.pose = "clearance_rejected";
      boolean supported = MCH_CarBodyMovement.supportedBody(initial, collisions)
            || this.hasCivilianWheelSupportAt(0, 0, 0, this.carBodyPitch, this.carBodyRoll);
      double rise = supported ? MCH_CarBodyMovement.move(initial, collisions, 1, Math.min(0.1D, super.stepHeight)) : 0;
      for(float fraction = 1; fraction >= 0.015625F; fraction *= 0.5F) {
         float yaw = this.carBodyYaw + yawDelta * fraction;
         float pitch = this.carBodyPitch + pitchDelta * fraction;
         float roll = this.carBodyRoll + rollDelta * fraction;
         double pitchRollArc = Math.toRadians((Math.abs(pitchDelta) + Math.abs(rollDelta)) * fraction) * 0.5D;
         double yawArc = Math.toRadians(Math.abs(yawDelta) * fraction) * 0.5D;
         double lift = 0;
         if(!this.civilianRotationClear(collisions, this.carBodyYaw, this.carBodyPitch, this.carBodyRoll,
               yaw, pitch, roll, 0, 0, 0, pitchRollArc, yawArc)) {
            if(rise <= 0 || !this.civilianRotationClear(collisions, this.carBodyYaw, this.carBodyPitch, this.carBodyRoll,
                  yaw, pitch, roll, 0, rise, 0, pitchRollArc, yawArc)) {
               if(trace != null) trace.decisions.add("S pose f=" + fraction + " angular clearance rejected");
               continue;
            }
            lift = rise;
         }
         List<MCH_CarCollisionBox> finalBody = this.carBodyAt(yaw, pitch, roll, lift, 0);
         if(!MCH_CarBodyMovement.clear(finalBody, collisions)) {
            if(trace != null) trace.decisions.add("S pose f=" + fraction + " final clearance rejected: "
                  + MCH_CarBodyMovement.obstruction(finalBody, collisions));
            continue;
         }
         double down = MCH_CarBodyMovement.move(finalBody, collisions, 1, -lift);
         if(trace != null) {
            trace.pose = lift > 0 ? "accepted_lift" : "accepted_unlifted";
            trace.poseFraction = fraction;
         }
         this.setRotYaw(yaw); this.setRotPitch(pitch); this.setRotRoll(roll);
         super.posY += lift + down;
         this.updateCarPrimaryBounds();
         return new CivilianPose(lift + down, lift);
      }
      return new CivilianPose(0, 0);
   }

   /** Saturated wheel support can request lift, but cannot teleport or ground the chassis. */
   private double resolveLegacySuspensionLift(MCH_CarBodyMovement.Collisions collisions, double riseBudget) {
      double requested = this.WheelMng.getLegacySuspensionLift();
      if(requested <= 0 || requested > super.stepHeight) return 0;
      List<MCH_CarCollisionBox> body = this.carBodyAt(this.getRotYaw(), this.getRotPitch(), this.getRotRoll(), 0, 0);
      if(!MCH_CarBodyMovement.clear(body, collisions)
            || !(MCH_CarBodyMovement.supportedBody(body, collisions)
                  || this.hasCivilianWheelSupportAt(0, 0, 0, this.getRotPitch(), this.getRotRoll()))) return 0;
      double rise = MCH_CarBodyMovement.move(body, collisions, 1,
            Math.min(requested, Math.min(0.1D, riseBudget)));
      super.posY += rise;
      this.updateCarPrimaryBounds();
      return rise;
   }

   /** Read-only raised pose candidate, at either end of the checked horizontal sweep. */
   private List<MCH_CarCollisionBox> civilianStepRotation(MCH_CarBodyMovement.Collisions collisions,
         double x, double y, double z, float pitch, float roll, float pitchDelta, float rollDelta,
         MCH_CarBodyMovement.Trace trace) {
      double arc = Math.toRadians(Math.abs(pitchDelta) + Math.abs(rollDelta)) * 0.5D;
      float yaw = this.getRotYaw();
      if(!this.civilianRotationClear(collisions, yaw, pitch, roll, yaw, pitch + pitchDelta,
            roll + rollDelta, x, y, z, arc, 0)) {
         if(trace != null) trace.decisions.add("S rotation at " + MCH_WheelDiagnostics.xyz(x, y, z)
               + " pitch=" + MCH_WheelDiagnostics.n(pitch + pitchDelta) + " angular clearance rejected");
         return null;
      }
      List<MCH_CarCollisionBox> body = this.carBodyAt(this.getRotYaw(), pitch + pitchDelta, roll + rollDelta, y, 0);
      for(MCH_CarCollisionBox component : body) component.offset(x, 0, z);
      if(MCH_CarBodyMovement.clear(body, collisions)) return body;
      if(trace != null) trace.decisions.add("S rotation final: " + MCH_CarBodyMovement.obstruction(body, collisions));
      return null;
   }

   private boolean civilianRotationClear(MCH_CarBodyMovement.Collisions collisions,
         float startYaw, float startPitch, float startRoll, float yaw, float pitch, float roll,
         double x, double lift, double z, double pitchRollArc, double yawArc) {
      List<MCH_CarCollisionBox> envelope = this.carBodyAt((startYaw + yaw) * 0.5F,
            (startPitch + pitch) * 0.5F, (startRoll + roll) * 0.5F, lift, pitchRollArc, yawArc);
      for(MCH_CarCollisionBox component : envelope) component.offset(x, 0, z);
      if(MCH_CarBodyMovement.clear(envelope, collisions)) return true;
      if(this.tankInfo.suspensionTireRadius == 0) return false;

      // A box sweeping away from a wall may still have a midpoint margin inside
      // it. Intersect that enclosure with a second conservative enclosure formed
      // from endpoint bounds and a bound on rotational acceleration.
      List<MCH_CarCollisionBox> start = this.carBodyAt(startYaw, startPitch, startRoll, lift, 0);
      List<MCH_CarCollisionBox> finish = this.carBodyAt(yaw, pitch, roll, lift, 0);
      double angle = 2 * (pitchRollArc + yawArc);
      for(int i = 0; i < envelope.size(); ++i) {
         AxisAlignedBB a = start.get(i).bounds, b = finish.get(i).bounds;
         AxisAlignedBB swept = envelope.get(i).bounds;
         double rx = Math.max(Math.abs(a.minX - super.posX), Math.abs(a.maxX - super.posX));
         double ry = Math.max(Math.abs(a.minY - super.posY - lift), Math.abs(a.maxY - super.posY - lift));
         double rz = Math.max(Math.abs(a.minZ - super.posZ), Math.abs(a.maxZ - super.posZ));
         // For tires the anchor and the tire itself rotate separately. The extra
         // radius bounds the sum of their distances from the two pivots.
         double radius = Math.sqrt(rx * rx + ry * ry + rz * rz);
         if(envelope.get(i).tire) radius += 4 * this.tankInfo.suspensionTireRadius + this.tankInfo.suspensionTireWidth;
         double curvature = radius * angle * angle;
         swept.maxX = Math.min(swept.maxX, sweptMaximum(a.maxX, b.maxX, curvature) + x);
         swept.maxY = Math.min(swept.maxY, sweptMaximum(a.maxY, b.maxY, curvature));
         swept.maxZ = Math.min(swept.maxZ, sweptMaximum(a.maxZ, b.maxZ, curvature) + z);
         swept.minX = Math.max(swept.minX, -sweptMaximum(-a.minX, -b.minX, curvature) + x);
         swept.minY = Math.max(swept.minY, -sweptMaximum(-a.minY, -b.minY, curvature));
         swept.minZ = Math.max(swept.minZ, -sweptMaximum(-a.minZ, -b.minZ, curvature) + z);
      }
      return MCH_CarBodyMovement.clear(envelope, collisions);
   }

   private static double sweptMaximum(double start, double end, double curvature) {
      // A corner differs from its endpoint chord by at most curvature*t*(1-t)/2.
      // If the chord falls faster than the correction, its highest end bounds it.
      return Math.max(start, end) + (Math.abs(start - end) >= curvature * 0.5D ? 0 : curvature * 0.125D);
   }

   /** Present body contacts supply a balance patch when no suspension wheel reaches ground. */
   MCH_WheelManager.SupportBounds getCivilianBodySupportBounds() {
      return this.getCivilianBodySupportBounds(false);
   }

   private MCH_WheelManager.SupportBounds getCivilianBodySupportBounds(boolean terrainOnly) {
      MCH_WheelManager.SupportBounds support = new MCH_WheelManager.SupportBounds();
      double yaw = Math.toRadians(this.getRotYaw());
      double rightX = Math.cos(yaw), rightZ = Math.sin(yaw);
      double forwardX = -rightZ, forwardZ = rightX;
      for(MCH_CarCollisionBox component : this.carBodyAt(this.getRotYaw(), this.getRotPitch(),
            this.getRotRoll(), 0, 0)) {
         if(component.tire) continue;
         AxisAlignedBB probe = component.bounds.addCoord(0, -0.02D, 0);
         List<AxisAlignedBB> obstacles = terrainOnly ? this.WheelMng.getCivilianTerrainBoxes(probe)
               : this.getBodyComponentCollisions(probe);
         for(AxisAlignedBB obstacle : obstacles) {
            if(!MCH_CarBodyMovement.changed(-0.02D, component.clip(obstacle, 1, -0.02D))) continue;
            double minX = Math.max(component.bounds.minX, obstacle.minX);
            double maxX = Math.min(component.bounds.maxX, obstacle.maxX);
            double minZ = Math.max(component.bounds.minZ, obstacle.minZ);
            double maxZ = Math.min(component.bounds.maxZ, obstacle.maxZ);
            if(minX >= maxX || minZ >= maxZ) continue;
            for(double wx : new double[]{minX, maxX}) {
               for(double wz : new double[]{minZ, maxZ}) {
                  double dx = wx - super.posX, dz = wz - super.posZ;
                  support.add(dx * rightX + dz * rightZ, dx * forwardX + dz * forwardZ);
               }
            }
         }
      }
      return support;
   }

   float suspensionYaw() { return this.carBodyPoseInitialized ? this.carBodyYaw : this.getRotYaw(); }
   float suspensionPitch() { return this.carBodyPoseInitialized ? this.carBodyPitch : this.getRotPitch(); }
   float suspensionRoll() { return this.carBodyPoseInitialized ? this.carBodyRoll : this.getRotRoll(); }

   /** Validate support at the actual candidate pose, including its accepted translation and rotation. */
   private boolean hasCivilianWheelSupportAt(double x, double y, double z, float pitch, float roll) {
      float yaw = this.getRotYaw();
      for(MCH_EntityWheel wheel : this.WheelMng.wheels) {
         if(wheel == null || wheel.isDead || wheel.pos == null) continue;
         if(this.tankInfo.suspensionTireRadius == 0) {
            if(wheel.hasCarGroundContact()) return true;
            continue;
         }
         Vec3 anchor = wheel.suspensionAnchor(yaw, pitch, roll).addVector(x, y, z);
         if(!Double.isNaN(wheel.suspensionSurface(anchor, this.tankInfo, yaw))) return true;
      }
      return false;
   }
//help
   private void rotationByKey(float partialTicks) {
      float rot = 0.2F;
      if(super.moveLeft && !super.moveRight) {
         this.addkeyRotValue -= rot * partialTicks;
      }

      if(super.moveRight && !super.moveLeft) {
         this.addkeyRotValue += rot * partialTicks;
      }

   }

   public void onUpdateAngles(float partialTicks) {
      this.updateRecoil(partialTicks);
   }

   private void updateGroundContactAngles() {
      this.setRotPitch(this.WheelMng.targetPitch);
      this.setRotRoll(this.WheelMng.targetRoll);
   }

   void setClientBrake(boolean brake) {
      this.clientBrake = brake;
   }

   private boolean groundBrakeActive() {
      return this.worldObj.isRemote && W_Lib.isClientPlayer(this.getControlOperator()) ? this.clientBrake : this.getBrake();
   }

   private boolean steeringPowered() {
      Entity operator = this.getControlOperator();
      return !this.isDestroyed() && !this.isGunnerMode && !this.isRepelling()
            && this.getRidingEntity() == null && !this.constructionLocksMovement()
            && this.isCanopyClose() && this.canUseFuel() && !this.isEngineWaterboarded()
            && !this.isLegacyEngineShutdown()
            && (operator != null ? !operator.isDead : this.isTargetDrone())
            && (!this.groundBrakeActive() || this.throttleDown);
   }

   private boolean hasSteeringSupport() {
      return this.onGround || this.WheelMng.hasWheelContact()
            || this.tankInfo.isFloat && this.getWaterDepth() > 0
            || MCH_Lib.getBlockIdY(this, 3, -2) > 0;
   }

   public boolean isArticulatedSection(double z) {
      return this.tankInfo != null && this.tankInfo.getSteeringType() == MCH_GroundSteering.Type.ARTICULATED
            && (this.tankInfo.steeringHingeRear ? z < this.tankInfo.steeringHingeZ : z > this.tankInfo.steeringHingeZ);
   }

   public Vec3 getSteeringHingePivot() {
      MCH_ConstructionEquipment equipment = this.getConstructionEquipment();
      int joint = equipment == null ? -1 : equipment.definition.steeringJoint;
      return joint < 0 ? Vec3.createVectorHelper(0, 0, this.tankInfo.steeringHingeZ)
            : equipment.definition.joints.get(joint).pivot;
   }

   public float getSteeringHingeRotation(float partial) {
      MCH_ConstructionEquipment equipment = this.getConstructionEquipment();
      int joint = equipment == null ? -1 : equipment.definition.steeringJoint;
      return joint < 0 ? this.articulation * (this.tankInfo.steeringHingeRear ? 1 : -1)
            : equipment.angle(joint, partial);
   }

   Vec3 getSteeringWheelAnchor(Vec3 position) {
      return this.isArticulatedSection(position.zCoord)
            ? this.transformSteeringSection(position, this.getSteeringHingePivot(), this.getSteeringHingeRotation(1))
            : position;
   }

   private Vec3 transformSteeringSection(Vec3 position, Vec3 pivot, float angle) {
      Vec3 relative = MCH_Lib.RotVec3(position.xCoord - pivot.xCoord, position.yCoord - pivot.yCoord,
            position.zCoord - pivot.zCoord, angle, 0, 0);
      return relative.addVector(pivot.xCoord, pivot.yCoord, pivot.zCoord);
   }

   private MCH_GroundSteering.Travel updateGroundSteering(boolean canMove, double enginePower) {
      MCH_GroundSteering.Type type = this.tankInfo.getSteeringType();
      if(this.hasDestroyedTrack()) {
         double damagedYaw = this.getDamagedTrackTurn() * enginePower;
         if(damagedYaw == 0) return null;
         double delta = Math.toRadians(damagedYaw) * this.tankInfo.getSteeringGauge();
         return this.isTrackDestroyed(TrackSide.LEFT)
               ? new MCH_GroundSteering.Travel(-delta, 0) : new MCH_GroundSteering.Travel(0, delta);
      }

      boolean powered = this.steeringPowered() && this.tankInfo.canRotOnGround
            && this.tankInfo.throttleUpDown > 0.0F;
      boolean legacyTurntable = this.tankInfo.usesLegacyTurntable();
      double steeringPower = this.usesPoweredServerHeading() ? enginePower : 1.0D;
      if(!powered || steeringPower <= 0.0D || (!canMove || !this.tankInfo.canMoveOnGround) && !legacyTurntable) {
         return null;
      }
      int input = this.moveLeft == this.moveRight ? 0 : this.moveLeft ? -1 : 1;
      if(input == 0 && type != MCH_GroundSteering.Type.ARTICULATED) return null;
      double yaw = Math.toRadians(this.getRotYaw());
      double speed = MCH_GroundSteering.longitudinal(this.motionX, this.motionZ, yaw);
      boolean supported = this.hasSteeringSupport();
      // A brief loss of suspension contact at an edge must not cancel a moving turn.
      if(!supported && Math.abs(speed) < 0.015D) input = 0;
      float maximum = 0.6F * Math.max(0, this.tankInfo.mobilityYawOnGround);
      if(!type.differential()) {
         if(type == MCH_GroundSteering.Type.ARTICULATED) {
            float target = input * this.tankInfo.steeringHingeAngle;
            MCH_ConstructionEquipment equipment = this.getConstructionEquipment();
            int joint = equipment == null ? -1 : equipment.definition.steeringJoint;
            float sign = this.tankInfo.steeringHingeRear ? 1 : -1;
            float current = joint < 0 ? this.articulation : equipment.angle(joint) * sign;
            float rate = joint < 0 ? 3.0F : Math.abs(equipment.definition.joints.get(joint).rate);
            float next = current + MathHelper.clamp_float(target - current, -rate, rate);
            if(next != current && this.tankInfo.civilianCarGrip) {
               List<MCH_CarCollisionBox> from = this.carBodyAt(this.getRotYaw(), this.getRotPitch(), this.getRotRoll(), 0, 0);
               this.articulation = next;
               if(joint >= 0) equipment.setJoint(joint, next * sign);
               List<MCH_CarCollisionBox> to = this.carBodyAt(this.getRotYaw(), this.getRotPitch(), this.getRotRoll(), 0, 0);
               for(int i = 0; i < from.size(); ++i) {
                  if(this.introducesSteeringCollision(from.get(i), to.get(i), Double.NEGATIVE_INFINITY)) {
                     next = current;
                     break;
                  }
               }
            }
            this.articulation = next;
            if(joint >= 0) equipment.setJoint(joint, next * sign);
            if(input != 0) {
               double curvature = Math.tan(Math.toRadians(this.articulation) * 0.5D)
                     / (this.tankInfo.getArticulatedTurnRadius()
                           * Math.tan(Math.toRadians(this.tankInfo.steeringHingeAngle) * 0.5D));
               this.setRotYaw(this.getRotYaw() + MathHelper.clamp_float((float)Math.toDegrees(speed * curvature), -maximum, maximum));
            }
         } else if(input != 0 && Math.abs(speed) > 1.0E-5D) {
            this.setRotYaw(this.getRotYaw() + input * maximum * (float)MathHelper.clamp_double(speed, -1, 1));
         }
         return null;
      }

      boolean stationary = (this.tankInfo.canSteerFromRest() || legacyTurntable) && supported;
      double reverse = stationary && !this.throttleDown
            ? MathHelper.clamp_double(1.0D + speed / 0.025D, -1, 1)
            : speed < -1.0E-5D || this.throttleDown && this.throttleBack > 0 && speed < 0.015D ? -1 : 1;
      double target = Math.toRadians(maximum) * input * reverse;
      if(stationary && !legacyTurntable) {
         double limit = 2.0D * this.tankInfo.speed / this.tankInfo.getSteeringGauge();
         target = MathHelper.clamp_double(target, -limit, limit);
      }
      if(!supported) target *= 0.65D;
      if(!stationary) target *= Math.min(1.0D, Math.abs(speed) / 0.16D);
      if(target == 0.0D) return null;

      // Keep the traction budget longitudinal. The temporary pivot displacement never
      // feeds back into throttle or chassis momentum.
      double travel = Math.abs(speed) < 1.0E-5D ? 0 : speed;
      return MCH_GroundSteering.differential(type, travel, target,
            this.tankInfo.getSteeringGauge(), stationary, steeringPower);
   }

   protected void onUpdate_Control(float partialTicks) {

      if(this.hasCarDrivetrain()) {
         this.updateCarControl();
         return;
      }
      if(this.carInputPilot != null) this.clearCarControlInput();

      if(this.constructionLocksMovement()) {
         this.setCurrentThrottle(0.0D);
         this.setThrottle(0.0D);
         super.throttleUp = false;
         super.throttleDown = false;
         super.throttleBack = 0.0F;
         return;
      }

      if(this.applyEngineWaterboardingThrottleCut()) {
         return;
      }

      if(this.isLegacyEngineShutdown()) {
         setCurrentThrottle(0);
         throttleUp = false;
         throttleBack = 0;
         return;
      }
      if(this.getPropulsionPower() <= 0.0D) {
         this.setCurrentThrottle(0.0D);
         this.setThrottle(0.0D);
         this.throttleBack = 0.0F;
         return;
      }

      if(super.isGunnerMode && !this.canUseFuel()) {
         this.switchGunnerMode(false);
      }

      super.throttleBack = (float)((double)super.throttleBack * 0.8D);
      if(this.groundBrakeActive()) {
         // S shares the brake-lamp status with Space. Once forward throttle is zero,
         // S requests reverse power; Space clears throttleDown in the input handler.
         // Preserve declared civilian controls, including cars without a reverse-speed opt-in.
         boolean legacyMilitaryReverse = this.getAcInfo().enableBack && super.throttleDown
                 && !super.throttleUp && this.getCurrentThrottle() <= 0.0D
                 && !this.getTankInfo().civilianCarGrip && !"C".equals(this.getAcInfo().category);
         if(!legacyMilitaryReverse && !MCH_CarReverseControl.isReverseInput(this.getTankInfo().civilianCarReverseSpeed,
                 super.throttleDown, this.getCurrentThrottle())) {
            super.throttleBack = (float)((double)super.throttleBack * 0.5D);
         }
         if(this.getCurrentThrottle() > 0.0D) {
            this.addCurrentThrottle(-0.02D * (double)this.getAcInfo().throttleUpDown);
         } else {
            this.setCurrentThrottle(0.0D);
         }
      }

      if(this.getControlOperator() != null && !this.getControlOperator().isDead && this.isCanopyClose() && this.canUseFuel() && !this.isDestroyed()) {
         this.onUpdate_ControlSub(partialTicks);
      } else if(this.isTargetDrone() && this.canUseFuel() && !this.isDestroyed()) {
         super.throttleUp = true;
         this.onUpdate_ControlSub(partialTicks);
      } else if(this.getCurrentThrottle() > 0.0D) {
         this.addCurrentThrottle(-0.0025D * (double)this.getAcInfo().throttleUpDown);
      } else {
         this.setCurrentThrottle(0.0D);
      }

      if(this.getCurrentThrottle() < 0.0D) {
         this.setCurrentThrottle(0.0D);
      }

      if(super.worldObj.isRemote) {
         if(!W_Lib.isClientPlayer(this.getControlOperator()) || this.getCountOnUpdate() % 200 == 0) {
            double ct = this.getThrottle();
            if(this.getCurrentThrottle() > ct) {
               this.addCurrentThrottle(-0.005D);
            }

            if(this.getCurrentThrottle() < ct) {
               this.addCurrentThrottle(0.005D);
            }
         }
      } else {
         this.setThrottle(this.getCurrentThrottle());
      }

   }

   boolean constructionLocksMovement() {
      return this.constructionEquipment != null && !this.isDestroyed() && this.constructionEquipment.locksVehicle();
   }

   protected void fall(float distance) {
      if(!super.worldObj.isRemote && distance > 3.0F && !this.isDestroyed()) {
         float damage = (distance - 3.0F) * 2.0F;
         this.attackEntityFrom(DamageSource.fall, damage);
      }

      if(this.getRiddenByEntity() != null) {
         this.getRiddenByEntity().fallDistance = 0.0F;
      }
   }

   @Override
   protected boolean usesServerHeading() {
      // The ground solver owns accepted differential travel and yaw for all tank types.
      return true;
   }

   private boolean usesPoweredServerHeading() {
      return this.hasPropulsionEngines() && this.tankInfo.getSteeringType().differential();
   }

   /** A surviving belt can drive the hull around the grounded, failed side. */
   private float getDamagedTrackTurn() {
      boolean left = this.isTrackDestroyed(TrackSide.LEFT);
      boolean right = this.isTrackDestroyed(TrackSide.RIGHT);
      if(!this.hasTrackHealth() || left == right || this.getDestroyedTrackCount() != 1
            || this.isDestroyed() || this.isGunnerMode || this.isRepelling()
            || this.getRidingEntity() != null || this.constructionLocksMovement()
            || !this.tankInfo.supportsDamagedTrackPivot() || this.hasCarDrivetrain()
            || this.tankInfo.driveType != null || this.tankInfo.partCrawlerTrack.size() > 2
            || !this.tankInfo.partWheel.isEmpty() || !this.tankInfo.partSteeringWheel.isEmpty()
            || !this.tankInfo.canMoveOnGround || !this.tankInfo.canRotOnGround
            || (!this.onGround && !this.WheelMng.hasWheelContact())
            || !this.isCanopyClose() || !this.canUseFuel() || this.isEngineWaterboarded()
            || this.isLegacyEngineShutdown()) return 0.0F;
      Entity operator = this.getControlOperator();
      if((operator == null && !this.isTargetDrone()) || (operator != null && operator.isDead)) return 0.0F;
      if(this.groundBrakeActive() && !this.throttleDown) return 0.0F;

      float direction = 0.0F;
      if(this.throttleUp != this.throttleDown) direction = this.throttleUp ? 1.0F : -1.0F;
      else if(!this.throttleUp && this.moveLeft != this.moveRight) direction = this.moveLeft == left ? 1.0F : -1.0F;
      if(direction < 0.0F && !this.tankInfo.enableBack) return 0.0F;
      return direction * (left ? -1.0F : 1.0F)
            * Math.min(0.6F, 0.25F * Math.max(0.0F, this.tankInfo.mobilityYawOnGround));
   }

   protected void onUpdate_ControlSub(float partialTicks) {

      if(!super.isGunnerMode) {
         float throttleUpDown = this.getAcInfo().throttleUpDown;
         if(super.throttleUp) {
            if(this.getTankInfo().civilianCarReverseSpeed > 0.0F) {
               // A bounded reverse demand must not delay the driver's forward input.
               super.throttleBack = 0.0F;
            }
            float f = throttleUpDown;
            if(this.getRidingEntity() != null) {
               double mx = this.getRidingEntity().motionX;
               double mz = this.getRidingEntity().motionZ;
               f = throttleUpDown * MathHelper.sqrt_double(mx * mx + mz * mz) * this.getAcInfo().throttleUpDownOnEntity;
            }

            if(this.getAcInfo().enableBack && super.throttleBack > 0.0F) {
               super.throttleBack = (float)((double)super.throttleBack - 0.01D * (double)f);
            } else {
               super.throttleBack = 0.0F;
               if(this.getCurrentThrottle() < 1.0D) {
                  this.addCurrentThrottle(0.01D * (double)f);
                  //here as well?
               } else {
                  this.setCurrentThrottle(1.0D);
                  //implement a new variable here to add throttle control for specific vehicles specifically 1.8D
               }
            }



         } else if(super.throttleDown) {



            if(this.getCurrentThrottle() > 0.0D) {
               this.addCurrentThrottle(-0.01D * (double)throttleUpDown);
            } else {
               this.setCurrentThrottle(0.0D);
               if(this.getAcInfo().enableBack) {
                  super.throttleBack = (float)((double)super.throttleBack + 0.0025D * (double)throttleUpDown * getAcInfo().throttleDownFactor);
                  if(this.getTankInfo().civilianCarReverseSpeed > 0.0F) {
                     super.throttleBack = MCH_CarReverseControl.boundThrottle(super.throttleBack);
                  }
               }
            }
         } else if(super.cs_tankAutoThrottleDown && this.getCurrentThrottle() > 0.0D) {
            this.addCurrentThrottle(-0.005D * (double)throttleUpDown);
            if(this.getCurrentThrottle() <= 0.0D) {
               this.setCurrentThrottle(0.0D);
            }
         }
      }

   }

   protected void onUpdate_Particle2() {
      if(super.worldObj.isRemote) {
         if((double)this.getHP() < (double)this.getMaxHP() * 0.5D) {
            if(this.getTankInfo() != null) {
               int bbNum = this.getTankInfo().extraBoundingBox.size();
               if(bbNum < 0) {
                  bbNum = 0;
               }

               if(super.isFirstDamageSmoke || super.prevDamageSmokePos.length != bbNum + 1) {
                  super.prevDamageSmokePos = new Vec3[bbNum + 1];
               }

               float yaw = this.getRotYaw();
               float pitch = this.getRotPitch();
               float roll = this.getRotRoll();

               int px;
               double py;
               double pz;
               for(int b = 0; b < bbNum; ++b) {
                  MCH_BoundingBox result = (MCH_BoundingBox)this.getTankInfo().extraBoundingBox.get(b);
                  if((double)this.getHP() >= (double)this.getMaxHP() * 0.2D && this.getMaxHP() > 0) {
                     px = (int)(((double)this.getHP() / (double)this.getMaxHP() - 0.2D) / 0.3D * 15.0D);
                     if(px > 0 && super.rand.nextInt(px) > 0) {
                        continue;
                     }
                  }

                  Vec3 pos = this.getTransformedPosition(result.offsetX, result.offsetY, result.offsetZ);
                  py = pos.xCoord;
                  pz = pos.yCoord;
                  double pos1 = pos.zCoord;
                  this.onUpdate_Particle2SpawnSmoke(b, py, pz, pos1, 1.0F);
               }

               boolean result2 = true;
               if((double)this.getHP() >= (double)this.getMaxHP() * 0.2D && this.getMaxHP() > 0) {
                  px = (int)(((double)this.getHP() / (double)this.getMaxHP() - 0.2D) / 0.3D * 15.0D);
                  if(px > 0 && super.rand.nextInt(px) > 0) {
                     result2 = false;
                  }
               }

               if(result2) {
                  double positionX = super.posX;
                  py = super.posY;
                  pz = super.posZ;
                  if(this.getSeatInfo(0) != null && this.getSeatInfo(0).pos != null) {
                     Vec3 position = MCH_Lib.RotVec3(0.0D, this.getSeatInfo(0).pos.yCoord, -2.0D, -yaw, -pitch, -roll);
                     positionX += position.xCoord;
                     py += position.yCoord;
                     pz += position.zCoord;
                  }

                  this.onUpdate_Particle2SpawnSmoke(bbNum, positionX, py, pz, bbNum == 0?2.0F:1.0F);
               }

               super.isFirstDamageSmoke = false;
            }
         }





      }
   }

   public void onUpdate_Particle2SpawnSmoke(int ri, double x, double y, double z, float size) {
      if(super.isFirstDamageSmoke || super.prevDamageSmokePos[ri] == null) {
         super.prevDamageSmokePos[ri] = Vec3.createVectorHelper(x, y, z);
      }

      Vec3 prev = super.prevDamageSmokePos[ri];
      double positionX = x - prev.xCoord;
      positionX = y - prev.yCoord;
      positionX = z - prev.zCoord;
      byte num = 1;

      for(int i = 0; i < num; ++i) {
         float c = 0.2F + super.rand.nextFloat() * 0.3F;
         MCH_ParticleParam prm = new MCH_ParticleParam(super.worldObj, "smoke", x, y, z);
         prm.motionX = (double)size * (super.rand.nextDouble() - 0.5D) * 0.3D;
         prm.motionY = (double)size * super.rand.nextDouble() * 0.1D;
         prm.motionZ = (double)size * (super.rand.nextDouble() - 0.5D) * 0.3D;
         prm.size = size * ((float)super.rand.nextInt(5) + 5.0F) * 1.0F;
         prm.setColor(0.7F + super.rand.nextFloat() * 0.1F, c, c, c);
         MCH_ParticlesUtil.spawnParticle(prm);
      }

      super.prevDamageSmokePos[ri].xCoord = x;
      super.prevDamageSmokePos[ri].yCoord = y;
      super.prevDamageSmokePos[ri].zCoord = z;
   }

   public void onUpdate_Particle2SpawnSmode(int ri, double x, double y, double z, float size) {
      if(super.isFirstDamageSmoke) {
         super.prevDamageSmokePos[ri] = Vec3.createVectorHelper(x, y, z);
      }

      Vec3 prev = super.prevDamageSmokePos[ri];
      double dx = x - prev.xCoord;
      double dy = y - prev.yCoord;
      double dz = z - prev.zCoord;
      int num = (int)((double)MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz) / 0.3D) + 1;

      for(int i = 0; i < num; ++i) {
         float c = 0.2F + super.rand.nextFloat() * 0.3F;
         MCH_ParticleParam prm = new MCH_ParticleParam(super.worldObj, "smoke", x, y, z);
         prm.motionX = (double)size * (super.rand.nextDouble() - 0.5D) * 0.3D;
         prm.motionY = (double)size * super.rand.nextDouble() * 0.1D;
         prm.motionZ = (double)size * (super.rand.nextDouble() - 0.5D) * 0.3D;
         prm.size = size * ((float)super.rand.nextInt(5) + 5.0F) * 1.0F;
         prm.setColor(0.7F + super.rand.nextFloat() * 0.1F, c, c, c);
         MCH_ParticlesUtil.spawnParticle(prm);
      }

      super.prevDamageSmokePos[ri].xCoord = x;
      super.prevDamageSmokePos[ri].yCoord = y;
      super.prevDamageSmokePos[ri].zCoord = z;
   }

   public void onUpdate_ParticleLandingGear() {
      this.WheelMng.particleLandingGear();
   }

   private void onUpdate_ParticleSplash() {
      if(this.getAcInfo() != null) {
         if(super.worldObj.isRemote) {
            double mx = super.posX - super.prevPosX;
            double mz = super.posZ - super.prevPosZ;
            double dist = mx * mx + mz * mz;
            if(dist > 1.0D) {
               dist = 1.0D;
            }

            Iterator iteratedValueIndex = this.getAcInfo().particleSplashs.iterator();

            while(iteratedValueIndex.hasNext()) {
               MCH_BaseVehicleInfo.ParticleSplash p = (MCH_BaseVehicleInfo.ParticleSplash)iteratedValueIndex.next();

               for(int i = 0; i < p.num; ++i) {
                  if(dist > 0.03D + (double)super.rand.nextFloat() * 0.1D) {
                     this.setParticleSplash(p.pos, -mx * (double)p.acceleration, (double)p.motionY, -mz * (double)p.acceleration, p.gravity, (double)p.size * (0.5D + dist * 0.5D), p.age);
                  }
               }
            }

         }
      }
   }

   private void setParticleSplash(Vec3 pos, double mx, double my, double mz, float gravity, double size, int age) {
      Vec3 v = this.getTransformedPosition(pos);
      v = v.addVector(super.rand.nextDouble() - 0.5D, (super.rand.nextDouble() - 0.5D) * 0.5D, super.rand.nextDouble() - 0.5D);
      int x = (int)(v.xCoord + 0.5D);
      int y = (int)(v.yCoord + 0.0D);
      int z = (int)(v.zCoord + 0.5D);
      if(W_WorldFunc.isBlockWater(super.worldObj, x, y, z)) {
         float c = super.rand.nextFloat() * 0.3F + 0.7F;
         MCH_ParticleParam prm = new MCH_ParticleParam(super.worldObj, "smoke", v.xCoord, v.yCoord, v.zCoord);
         prm.motionX = mx + ((double)super.rand.nextFloat() - 0.5D) * 0.7D;
         prm.motionY = my;
         prm.motionZ = mz + ((double)super.rand.nextFloat() - 0.5D) * 0.7D;
         prm.size = (float)size * (super.rand.nextFloat() * 0.2F + 0.8F);
         prm.setColor(0.9F, c, c, c);
         prm.age = age + (int)((double)super.rand.nextFloat() * 0.5D * (double)age);
         prm.gravity = gravity;
         MCH_ParticlesUtil.spawnParticle(prm);
      }

   }

   @Override
   public void destroyAircraft() {
      if(!this.worldObj.isRemote && !this.isDestroyed() && this.isCatastrophicallyDestroyed()) {
         this.startTurretPop();
      }
      super.destroyAircraft();
      super.rotDestroyedPitch = 0.0F;
      super.rotDestroyedRoll = 0.0F;
      super.rotDestroyedYaw = 0.0F;
   }

   /**
    * Resolves the canonical configured main cannon, never an arbitrary loaded part.
    */
   public MCH_BaseVehicleInfo.PartWeapon getTurretPopRoot() {
      return this.tankInfo == null ? null : this.tankInfo.getTurretPopRoot();
   }

   private void startTurretPop() {
      MCH_BaseVehicleInfo.PartWeapon root = this.getTurretPopRoot();
      if(this.turretPopStarted || root == null) return;

      Vec3 pivot = this.getTransformedPosition(this.tankInfo.turretPosition);
      this.turretPopStarted = true;
      this.turretPopLanded = false;
      this.turretPopAge = 0;
      this.turretPopX = this.prevTurretPopX = pivot.xCoord;
      this.turretPopY = this.prevTurretPopY = pivot.yCoord;
      this.turretPopZ = this.prevTurretPopZ = pivot.zCoord;
      double direction = this.rand.nextDouble() * Math.PI * 2.0D;
      double speed = 0.18D + this.rand.nextDouble() * 0.16D;
      this.turretPopMotionX = Math.cos(direction) * speed;
      this.turretPopMotionY = 1.05D + this.rand.nextDouble() * 0.35D;
      this.turretPopMotionZ = Math.sin(direction) * speed;
      this.turretPopYaw = this.prevTurretPopYaw = this.getRotYaw();
      this.turretPopPitch = this.prevTurretPopPitch = this.getRotPitch();
      this.turretPopRoll = this.prevTurretPopRoll = this.getRotRoll();

      MCH_WeaponSet weapon = this.getWeaponByName(root.name[0]);
      float riderYaw = MathHelper.wrapAngleTo180_float(this.getLastRiderYaw() - this.getRotYaw());
      float sharedYaw = root.turret ? (weapon == null ? riderYaw : weapon.rotationTurretYaw) : 0.0F;
      float rootYaw = root.yaw ? (weapon == null ? riderYaw : weapon.rotationYaw - weapon.defaultRotationYaw) : 0.0F;
      this.turretPopFrozenYaw = MathHelper.wrapAngleTo180_float(sharedYaw + rootYaw);
      this.turretPopFrozenPitch = weapon == null ? this.getLastRiderPitch() : weapon.rotationPitch;
      this.turretPopAngularYaw = 8.0F + this.rand.nextFloat() * 12.0F;
      this.turretPopAngularPitch = (this.rand.nextFloat() - 0.5F) * 24.0F;
      this.turretPopAngularRoll = (this.rand.nextFloat() - 0.5F) * 30.0F;
      MCH_PacketTurretPop.send(this);
   }

   private void updateTurretPop() {
      if(!this.turretPopStarted) return;
      if(this.turretPopLanded) {
         if(this.turretPopAge <= 620) ++this.turretPopAge;
         return;
      }
      this.prevTurretPopX = this.turretPopX; this.prevTurretPopY = this.turretPopY; this.prevTurretPopZ = this.turretPopZ;
      this.prevTurretPopYaw = this.turretPopYaw; this.prevTurretPopPitch = this.turretPopPitch; this.prevTurretPopRoll = this.turretPopRoll;
      this.turretPopMotionY = Math.max(-1.5D, this.turretPopMotionY - 0.055D);
      this.turretPopX += this.turretPopMotionX; this.turretPopY += this.turretPopMotionY; this.turretPopZ += this.turretPopMotionZ;
      this.turretPopYaw += this.turretPopAngularYaw; this.turretPopPitch += this.turretPopAngularPitch; this.turretPopRoll += this.turretPopAngularRoll;
      ++this.turretPopAge;
      int bx = MathHelper.floor_double(this.turretPopX), by = MathHelper.floor_double(this.turretPopY), bz = MathHelper.floor_double(this.turretPopZ);
      if(!super.worldObj.blockExists(bx, 0, bz)) {
         this.turretPopX = this.prevTurretPopX;
         this.turretPopZ = this.prevTurretPopZ;
         this.turretPopMotionX = this.turretPopMotionZ = 0.0D;
         bx = MathHelper.floor_double(this.turretPopX);
         bz = MathHelper.floor_double(this.turretPopZ);
         if(!super.worldObj.blockExists(bx, 0, bz)) return;
      }
      double groundTop = Double.NEGATIVE_INFINITY;
      if(this.turretPopMotionY <= 0.0D) for(int testY = MathHelper.floor_double(this.prevTurretPopY); testY >= by - 1; --testY) {
         Block block = super.worldObj.getBlock(bx, testY, bz);
         AxisAlignedBB box = block.getCollisionBoundingBoxFromPool(super.worldObj, bx, testY, bz);
         if(box != null && block.getMaterial().blocksMovement() && box.maxY <= this.prevTurretPopY && box.maxY >= this.turretPopY - 0.35D) { groundTop = box.maxY; break; }
      }
      boolean timedOut = this.turretPopAge >= 600;
      if(groundTop != Double.NEGATIVE_INFINITY || timedOut) {
         // Models expose no group bounds, so 0.35 is a conservative pivot-to-bottom clearance.
         this.turretPopY = (timedOut ? super.worldObj.getHeightValue(bx, bz) : groundTop) + 0.35D;
         this.turretPopMotionY = 0.0D; this.turretPopMotionX *= 0.15D; this.turretPopMotionZ *= 0.15D;
         this.turretPopAngularYaw *= 0.08F; this.turretPopAngularPitch *= 0.08F; this.turretPopAngularRoll *= 0.08F; this.turretPopLanded = true;
      }
      if((this.turretPopAge % 3) == 0 || this.turretPopLanded) MCH_PacketTurretPop.send(this);
   }

   public void applyTurretPopState(MCH_PacketTurretPop p) {
      if(p.age < this.lastTurretPopServerAge || (this.turretPopLanded && !p.landed)) return;
      this.lastTurretPopServerAge = p.age;
      this.prevTurretPopX = this.turretPopStarted?this.turretPopX:p.x; this.prevTurretPopY = this.turretPopStarted?this.turretPopY:p.y; this.prevTurretPopZ = this.turretPopStarted?this.turretPopZ:p.z;
      this.prevTurretPopYaw = this.turretPopStarted?this.turretPopYaw:p.yaw; this.prevTurretPopPitch = this.turretPopStarted?this.turretPopPitch:p.pitch; this.prevTurretPopRoll = this.turretPopStarted?this.turretPopRoll:p.roll;
      this.turretPopStarted = true; this.turretPopLanded = p.landed; this.turretPopX=p.x; this.turretPopY=p.y; this.turretPopZ=p.z; this.turretPopYaw=p.yaw; this.turretPopPitch=p.pitch; this.turretPopRoll=p.roll; this.turretPopAge=p.age;
      this.turretPopMotionX=p.mx; this.turretPopMotionY=p.my; this.turretPopMotionZ=p.mz; this.turretPopAngularYaw=p.ay; this.turretPopAngularPitch=p.ap; this.turretPopAngularRoll=p.ar;
      this.turretPopFrozenYaw=p.frozenYaw; this.turretPopFrozenPitch=p.frozenPitch;
   }

   /** Predicts between three-tick server snapshots; each snapshot remains corrective. */
   @SideOnly(Side.CLIENT)
   private void predictTurretPopClient() {
      if(!this.turretPopStarted) return;
      this.prevTurretPopX = this.turretPopX; this.prevTurretPopY = this.turretPopY; this.prevTurretPopZ = this.turretPopZ;
      this.prevTurretPopYaw = this.turretPopYaw; this.prevTurretPopPitch = this.turretPopPitch; this.prevTurretPopRoll = this.turretPopRoll;
      ++this.turretPopAge;
      if(this.turretPopLanded) return;
      this.turretPopMotionY = Math.max(-1.5D, this.turretPopMotionY - 0.055D);
      this.turretPopX += this.turretPopMotionX; this.turretPopY += this.turretPopMotionY; this.turretPopZ += this.turretPopMotionZ;
      this.turretPopYaw += this.turretPopAngularYaw; this.turretPopPitch += this.turretPopAngularPitch; this.turretPopRoll += this.turretPopAngularRoll;
   }

   private void updateTurretPopSmoke() {
      if(!this.turretPopStarted || (this.turretPopLanded && this.turretPopAge > 620)) return;
      if(!this.turretPopLanded || this.turretPopAge % 5 == 0) {
         MCH_ParticleParam prm = new MCH_ParticleParam(super.worldObj, "smoke", this.turretPopX, this.turretPopY, this.turretPopZ);
         prm.motionX = (super.rand.nextDouble() - 0.5D) * 0.06D;
         prm.motionY = 0.08D + super.rand.nextDouble() * 0.04D;
         prm.motionZ = (super.rand.nextDouble() - 0.5D) * 0.06D;
         prm.size = 3.0F + super.rand.nextFloat(); prm.age = 35; prm.setColor(0.85F, 0.12F, 0.12F, 0.12F);
         MCH_ParticlesUtil.spawnParticle(prm);
      }
   }

   public void writeSpawnData(ByteBuf buffer) { super.writeSpawnData(buffer); MCH_PacketTurretPop.writeState(buffer, this); }
   public void readSpawnData(ByteBuf buffer) { super.readSpawnData(buffer); if(buffer.readableBytes() > 0) MCH_PacketTurretPop.readState(buffer, this); }



   @Override
   public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int ticks) {
      this.applyTrackedMovement(x, y, z, yaw, pitch, ticks, true);
   }

   public void applyTrackedMovement(double x, double y, double z, float yaw, float pitch, int ticks, boolean hasLook) {
      if(hasLook) this.clientHeading.sample(yaw, this.ticksExisted, ticks);
      else if(this.aircraftPosRotInc > 0) pitch = (float)this.aircraftPitch;
      super.setPositionAndRotation2(x, y, z, yaw, pitch, ticks);
   }

   private boolean canPredictGroundHeading() {
      MCH_SemiTrailer hitch = this.getSemiTrailer();
      return !this.isDestroyed() && this.tankInfo.getSteeringType().differential() && !this.tankInfo.civilianCarGrip
            && this.getRidingEntity() == null && (hitch == null || !hitch.isCoupled())
            && W_Lib.isClientPlayer(this.getControlOperator());
   }

   private void updateClientGroundHeading() {
      boolean predict = this.canPredictGroundHeading();
      float yaw = this.getRotYaw();
      float turn = 0.0F;
      MCH_GroundSteering.Arc arc = null;
      if(predict) {
         MCH_GroundSteering.Travel steering = this.updateGroundSteering(this.canMoveOnCurrentTerrain(), this.getPropulsionPower());
         if(steering != null) {
            this.updateLegacyMoveBoxes();
            double scale = this.getGroundSurfaceScale();
            arc = this.resolveLegacySteering(steering, Math.toRadians(yaw), this.motionY, scale,
                  this.motionX * scale, this.motionZ * scale).arc;
            if(arc != null) turn = (float)Math.toDegrees(arc.yaw);
         }
      }
      float next = this.clientHeading.advance(yaw, turn, predict && turn != 0.0F);
      if(predict) {
         // Reconciliation moves the view without adding belt travel.
         float displayedTurn = MathHelper.wrapAngleTo180_float(next - yaw);
         float drivenTurn = turn > 0 ? MathHelper.clamp_float(displayedTurn, 0, turn)
               : MathHelper.clamp_float(displayedTurn, turn, 0);
         this.clientTrackYawCorrection = displayedTurn - drivenTurn;
         if(arc != null) {
            double advance = arc.advance;
            if(arc.pivot && turn != 0) advance *= drivenTurn / turn;
            this.clientTrackForward = MCH_GroundSteering.chord(advance, Math.toRadians(drivenTurn));
         }
      }
      this.setRotYaw(next % 360.0F);
   }

   @Override
   protected boolean updatesRunningGearAfterMove() {
      return true;
   }

   @Override
   protected void updateRunningGear() {
      this.updateRunningGear(this.clientTrackForward, this.clientTrackYawCorrection);
   }

   protected void onUpdate_Client() {
//      if(this.getRiddenByEntity() != null && W_Lib.isClientPlayer(this.getRiddenByEntity())) {
//         this.getRiddenByEntity().rotationPitch = this.getRiddenByEntity().prevRotationPitch;
//      }

      MCH_TankInfo info = this.getTankInfo();
      boolean useCarGrip = info != null && info.civilianCarGrip;
      boolean interpolating = super.aircraftPosRotInc > 0;
      if(useCarGrip) {
         // The server advances the wheels before it advances the vehicle body. Keep car
         // prediction in the same order so both sides probe the same suspension state.
         this.updateWheels(false);
      }
      this.updateClientGroundHeading();
      if(interpolating) {
         this.applyServerPositionAndRotation(false);
      } else {
         if(useCarGrip) {
            // Roll metadata can change while position/yaw/pitch tracking is idle.
            this.setRotRoll(this.getRotRoll() + MathHelper.wrapAngleTo180_float(
                  this.getServerRoll() - this.getRotRoll()) * 0.28F);
         }
         // Use the same reverse clamp for client extrapolation. Server interpolation
         // above continues to follow authoritative positions without locally clipping them.
         this.applyCivilianCarReverseSpeedLimit(this.getAcInfo().enableBack && super.throttleBack > 0.0F
               && this.getPropulsionPower() > 0.0D);
         if (this.constructionLocksMovement()) super.motionX = super.motionZ = 0;
         this.setPosition(super.posX + super.motionX, super.posY + super.motionY, super.posZ + super.motionZ);
         if(this.hasCarDrivetrain()) {
            double speed = Math.hypot(super.motionX, super.motionZ);
            if(speed > 0) {
               double drag = this.carDrivetrain.drag(info, speed,
                     this.carDrivetrain.frontContact || this.carDrivetrain.rearContact);
               double scale = Math.max(0, 1.0D - drag / speed);
               super.motionX *= scale;
               super.motionZ *= scale;
            }
         } else if(!this.isDestroyed() && (super.onGround || MCH_Lib.getBlockIdY(this, 1, -2) > 0)) {
            super.motionX *= 0.95D;
            super.motionZ *= 0.95D;
            this.applyOnGroundPitch(0.95F);
         }

         if(this.isInWater()) {
            super.motionX *= 0.99D;
            super.motionZ *= 0.99D;
         }
      }

      if(!useCarGrip) {
         this.updateWheels(!interpolating);
      } else {
         // Snapshot above belongs to the previous displayed body; this compression
         // belongs to the newly interpolated/extrapolated authoritative pose.
         this.WheelMng.settleCivilianWheels();
      }
      this.onUpdate_Particle2();
      if(this.hasCarDrivetrain()) {
         this.updateCarWheelAnimation();
         this.WheelMng.particleCarWheelSlip(this.carDrivetrain);
      }
      this.updateSound();
      if(super.worldObj.isRemote) {
         this.onUpdate_ParticleLandingGear();
         this.onUpdate_ParticleSplash();
         this.onUpdate_ParticleSandCloud(true);
      }

      this.updateCamera(super.posX, super.posY, super.posZ);
   }

   public void applyOnGroundPitch(float factor) {}

   @Override
   public boolean usesServerTerrainPose() {
      return this.tankInfo != null;
   }

   private boolean canMoveOnCurrentTerrain() {
      if(this.hasDestroyedTrack()) return false;
      if(this.tankInfo.canMoveOnGround) return true;
      Block block = MCH_Lib.getBlockY(this, 3, -2, false);
      return W_Block.isEqual(block, W_Block.getWater()) || W_Block.isEqual(block, Blocks.air);
   }


   private void onUpdate_Server() {

      final boolean DEBUG = false;
      this.carDiagnosticDriveForce = Double.NaN;
      this.carDiagnosticDriveContact = null;
      this.wheelDebugMovement = null;
      this.WheelMng.carDiagnosticTerrain = null;
      //gpt was right, drag coeff is nerfing my grabbed MPH logic.

      // --------------------------------------------------
      // A: previous horizontal speed
      // --------------------------------------------------
      double prevMotion = Math.sqrt(super.motionX * super.motionX + super.motionZ * super.motionZ);
      if (DEBUG) {
         System.out.println(String.format(
                 "DBG_A tick=%d prevMotion=%.5f motionX=%.5f motionZ=%.5f",
                 this.ticksExisted, prevMotion, super.motionX, super.motionZ
         ));
      }

      // --------------------------------------------------
      // ORIGINAL VERTICAL LOGIC (UNCHANGED)
      // --------------------------------------------------
      double dp = this.canFloatWater() ? this.getWaterDepth() : 0.0D;
      boolean trackLimited = this.hasDestroyedTrack();
      boolean levelOff = super.isGunnerMode && !trackLimited;
      double enginePower = this.getPropulsionPower();
      double poweredThrottle = trackLimited ? 0.0D : this.getCurrentThrottle() * enginePower;
      double poweredReverse = this.getAcInfo().enableBack ? super.throttleBack * enginePower : 0.0D;

      boolean wasOnGroundBeforeMove = super.onGround;
      double motionYBeforeGravity = super.motionY;

      if (dp == 0.0D) {
         if (!levelOff) {
            super.motionY += 0.04D + (!this.isInWater()
                    ? this.getAcInfo().gravity
                    : this.getAcInfo().gravityInWater);
            super.motionY += -0.047D * (1.0D - poweredThrottle);
         } else {
            super.motionY *= 0.8D;
         }
      } else {
         if (dp < 1.0D) {
            super.motionY -= 1.0E-4D;
            super.motionY += 0.007D * poweredThrottle;
         } else {
            if (super.motionY < 0.0D) super.motionY *= 0.5D;
            super.motionY += 0.007D;
         }
      }

      // --------------------------------------------------
      // THRUST (ACCEL ONLY, NOT SPEED)
      // --------------------------------------------------
      this.carSuspensionLoad = Math.max(0, motionYBeforeGravity - super.motionY);
      float throttle = (float)(poweredThrottle / 10.0D);
      Vec3 v = MCH_Lib.Rot2Vec3(this.getRotYaw(), this.getRotPitch() - 10.0F);
      double driveScale = 1.0D;
      if(!trackLimited && !this.hasCarDrivetrain() && this.tankInfo.driveType != null) {
         double demand = poweredReverse > 0.0D ? -poweredReverse : throttle;
         double requested = demand * Math.hypot(v.xCoord, v.zCoord);
         if(requested != 0.0D) {
            // Sample current collision support before engine force, not the paired
            // suspension flags or body onGround. The later wheel update stays in place.
            MCH_WheelManager.CarContact contact = this.WheelMng.getCarGroundContact(false);
            double yaw = Math.toRadians(this.getRotYaw());
            double sideways = super.motionX * Math.cos(yaw) + super.motionZ * Math.sin(yaw);
            driveScale = MCH_CarTireGrip.driveAcceleration(requested, sideways, this.tankInfo, contact) / requested;
         }
      }

      if (!levelOff && !this.hasCarDrivetrain()) {
         super.motionY += v.yCoord * throttle / 8.0D * driveScale;
      }

      boolean canMove = this.canMoveOnCurrentTerrain();

      if(this.hasCarDrivetrain()) {
         double yaw = Math.toRadians(this.getRotYaw());
         double forwardX = -Math.sin(yaw), forwardZ = Math.cos(yaw);
         double speed = super.motionX * forwardX + super.motionZ * forwardZ;
         double sideways = super.motionX * Math.cos(yaw) + super.motionZ * Math.sin(yaw);
         MCH_WheelManager.CarContact driveContact = this.WheelMng.getCarGroundContact(false);
         int workshop = this.getCivilianWorkshop();
         double grip = MCH_CivilianWorkshop.gripMultiplier(MCH_CivilianWorkshop.Slot.TIRES.value(workshop), driveContact.looseFraction);
         double force = this.carDrivetrain.acceleration(this.tankInfo, driveContact, speed, sideways, canMove,
               enginePower * MCH_CivilianWorkshop.engineMultiplier(workshop), grip);
         if(this.tankInfo.carGripDiagnostics || MCH_WheelDiagnostics.hasViewer(this)) {
            this.carDiagnosticDriveForce = force;
            this.carDiagnosticDriveContact = driveContact;
         }
         super.motionX += forwardX * force;
         super.motionZ += forwardZ * force;
         this.syncCarDrivetrain();
      } else if (canMove) {
         if (poweredReverse > 0.0D) {
            super.motionX -= v.xCoord * poweredReverse * driveScale;
            super.motionZ -= v.zCoord * poweredReverse * driveScale;
         } else {
            super.motionX += v.xCoord * throttle * driveScale;
            super.motionZ += v.zCoord * throttle * driveScale;
         }
      }

      // --------------------------------------------------
      // B: after acceleration
      // --------------------------------------------------
      double afterAccel = Math.sqrt(super.motionX * super.motionX + super.motionZ * super.motionZ);
      if (DEBUG) {
         System.out.println(String.format(
                 "DBG_B tick=%d afterAccel=%.5f motionX=%.5f motionZ=%.5f throttle=%.3f",
                 this.ticksExisted, afterAccel, super.motionX, super.motionZ, throttle
         ));
      }

      // --------------------------------------------------
      // HARD SPEED CLAMP (AUTHORITATIVE, NO CACHE)
      // --------------------------------------------------
      float maxSpeed = this.getTankInfo().speed * this.getWorkshopMobility();

      if (!this.hasCarDrivetrain() && afterAccel > maxSpeed) {
         double scale = maxSpeed / afterAccel;
         super.motionX *= scale;
         super.motionZ *= scale;
      }

      // --------------------------------------------------
      // FRICTION / DRAG
      // --------------------------------------------------
      if(this.hasCarDrivetrain()) {
         if(afterAccel > 0) {
            double drag = this.carDrivetrain.drag(this.tankInfo, afterAccel,
                  this.carDrivetrain.frontContact || this.carDrivetrain.rearContact);
            double scale = Math.max(0, 1.0D - drag / afterAccel);
            super.motionX *= scale;
            super.motionZ *= scale;
         }
      } else if (super.onGround || MCH_Lib.getBlockIdY(this, 1, -2) > 0) {
         super.motionX *= this.getAcInfo().motionFactor;
         super.motionZ *= this.getAcInfo().motionFactor;
      } else {
         super.motionX *= 0.9995D;
         super.motionZ *= 0.9995D;
      }

      if (!this.hasCarDrivetrain() && this.groundOperatorInputTick == this.getCountOnUpdate()
            && this.getBrake() && !this.throttleDown && (super.onGround || this.WheelMng.hasWheelContact())) {
         double speed = Math.hypot(super.motionX, super.motionZ);
         if (speed > 0) {
            // Legacy controls cut engine torque on brake input. Apply a bounded
            // service-brake reaction through ground contact before native collision resolution.
            double scale = Math.max(0, 1 - this.tankInfo.carServiceBrake / speed);
            super.motionX *= scale;
            super.motionZ *= scale;
         }
      }

      // --------------------------------------------------
      // MOVE
      // --------------------------------------------------
      float beforeYaw = this.getRotYaw(), beforePitch = this.getRotPitch(), beforeRoll = this.getRotRoll();
      this.updateWheels(!this.tankInfo.civilianCarGrip);
      if(!this.carPhysicsYawInitialized && this.tankInfo.civilianCarGrip) {
         this.carPhysicsYaw = this.getRotYaw();
         this.carPhysicsYawInitialized = true;
      }
      MCH_GroundSteering.Travel steering = this.updateGroundSteering(canMove, enginePower);
      boolean poweredTurn = steering != null && (this.onGround || this.WheelMng.hasWheelContact())
            && (trackLimited || this.usesPoweredServerHeading() && this.moveLeft != this.moveRight);
      this.applyCarLateralGrip();
      // For the force/drag car model, Speed is only the final safety boundary.
      if(this.hasCarDrivetrain()) {
         double speed = Math.hypot(super.motionX, super.motionZ);
         if(speed > maxSpeed) {
            double scale = maxSpeed / speed;
            super.motionX *= scale;
            super.motionZ *= scale;
         }
      }
      // Clamp after drag and the server's final steering/grip heading, before movement.
      this.applyCivilianCarReverseSpeedLimit(canMove && poweredReverse > 0.0D);
      if(this.hasCarDrivetrain() && (this.carDrivetrain.serviceBrake || this.carDrivetrain.handbrake)
            && (this.carDrivetrain.frontContact || this.carDrivetrain.rearContact)
            && Math.hypot(super.motionX, super.motionZ) < 1.0E-5D) {
         super.motionX = super.motionZ = 0;
      }
      double motionYBeforeMove = super.motionY;
      double beforeX = this.posX, beforeY = this.posY, beforeZ = this.posZ;
      MCH_SemiTrailer linkage = this.getSemiTrailer();
      boolean beforeGround = this.onGround;
      if(linkage != null) linkage.beforeTractorMove();
      double moveX = super.motionX, moveZ = super.motionZ;
      if(canMove && this.onGround && this.hasCarDrivetrain() && this.tankInfo.civilianCarGrip
            && this.tankInfo.suspensionTireRadius > 0) {
         double crawl = this.carDrivetrain.terrainCrawl(this.tankInfo) * enginePower;
         // A low-clearance hull can rest on a ledge with the driven axle off the
         // ground. Request a slow move only while the hull bears on real terrain
         // and there is a tread beneath a driven tire. The normal sweeps still
         // determine the accepted pose. This does not add tire grip or momentum.
         if(Math.abs(crawl) > Math.hypot(moveX, moveZ) && this.WheelMng.hasTerrainBelowDrivenTire(this.tankInfo)
               && this.getCivilianBodySupportBounds(true).exists()) {
            double yaw = Math.toRadians(this.getRotYaw());
            moveX = -Math.sin(yaw) * crawl;
            moveZ = Math.cos(yaw) * crawl;
         }
      }
      this.moveGroundVehicle(moveX, super.motionY, moveZ, steering);
      if(linkage != null && !linkage.afterTractorMove(beforeX, beforeY, beforeZ, beforeYaw, beforePitch, beforeRoll)) {
         this.onGround = beforeGround;
      }
      if(!this.tankInfo.partCrawlerTrack.isEmpty() || !this.tankInfo.partTrackRoller.isEmpty()) {
         this.updatePartAnimationTravel();
         this.advanceCrawlerTrackAnimation();
      }
      this.updateGroundVehicleFallDamage(wasOnGroundBeforeMove, motionYBeforeGravity, motionYBeforeMove);

      // --------------------------------------------------
      // C: after move
      // --------------------------------------------------
      double afterMove = Math.sqrt(super.motionX * super.motionX + super.motionZ * super.motionZ);
      if (DEBUG) {
         System.out.println(String.format(
                 "DBG_C tick=%d afterMove=%.5f motionX=%.5f motionZ=%.5f speedLimit=%.5f",
                 this.ticksExisted, afterMove, super.motionX, super.motionZ, maxSpeed
         ));
      }

      super.motionY *= 0.95D;

      this.setRotation(this.getRotYaw(), this.getRotPitch());
      this.onUpdate_updateBlock();
      this.updateCollisionBox();

      this.handleDeadPilot();
      // Steering and propulsion use the same power for this move. Thermal wear affects the next tick.
      this.tickGroundEngines(true, poweredTurn);
   }

   void restoreTractorPose(double x, double y, double z, float yaw, float pitch, float roll) {
      this.setRotYaw(yaw);
      this.setRotPitch(pitch);
      this.setRotRoll(roll);
      this.setPosition(x, y, z);
      this.motionX = this.motionY = this.motionZ = 0;
      this.isCollided = this.isCollidedHorizontally = true;
      if(this.tankInfo.civilianCarGrip) {
         this.carBodyYaw = this.carPhysicsYaw = yaw;
         this.carBodyPitch = pitch;
         this.carBodyRoll = roll;
         this.WheelMng.settleCivilianWheels();
      }
   }

   private void applyCivilianCarReverseSpeedLimit(boolean powered) {
      MCH_TankInfo info = this.getTankInfo();
      if(info == null || info.civilianCarReverseSpeed <= 0.0F) return;
      float limit = Math.min(info.speed, info.civilianCarReverseSpeed);
      double scale = MCH_CarReverseControl.speedScale(super.motionX, super.motionZ, this.getRotYaw(), limit, powered);
      super.motionX *= scale;
      super.motionZ *= scale;
   }

   void applyCarLateralGrip() {
      MCH_TankInfo info = this.getTankInfo();
      if(super.worldObj.isRemote || info == null) return;
      boolean active = info.civilianCarGrip && info.carLateralGrip > 0.0F;
      this.carGripDiagnostic = null;
      if(!active && !info.carGripDiagnostics) {
         this.carPhysicsYawInitialized = false;
         return;
      }
      MCH_WheelManager.CarContact contact = this.WheelMng.getCarGroundContact(info.carGripDiagnostics);
      double lateralGrip = info.carLateralGrip * MCH_CivilianWorkshop.gripMultiplier(
            MCH_CivilianWorkshop.Slot.TIRES.value(this.getCivilianWorkshop()), contact.looseFraction);
      float requestedYaw = 0.0F, appliedYaw = 0.0F;
      if(active) {
         if(!this.carPhysicsYawInitialized) {
            this.carPhysicsYaw = this.getRotYaw();
            this.carPhysicsYawInitialized = true;
         }
         // Rotation packets may arrive several times per tick; share one server physics budget.
         requestedYaw = MathHelper.wrapAngleTo180_float(this.getRotYaw() - this.carPhysicsYaw);
         appliedYaw = MCH_CarTireGrip.steeringDelta(requestedYaw, Math.hypot(super.motionX, super.motionZ),
                 lateralGrip, contact.fraction(), info.carMinimumSteering, 1.0F);
         this.setRotYaw(this.carPhysicsYaw + appliedYaw);
         this.carPhysicsYaw = this.getRotYaw();
      } else {
         this.carPhysicsYawInitialized = false;
      }
      double yaw = Math.toRadians(this.getRotYaw());
      double forwardX = -Math.sin(yaw), forwardZ = Math.cos(yaw);
      // Orthogonal horizontal basis: forward=(-sin(yaw),cos(yaw)), side=(cos(yaw),sin(yaw)).
      double sideways = super.motionX * forwardZ - super.motionZ * forwardX;
      MCH_CarTireGrip.Result result = MCH_CarTireGrip.calculate(sideways, lateralGrip,
              contact.fraction(), contact.response(info));
      String reason = !info.civilianCarGrip ? "not_opted_in" : info.carLateralGrip <= 0 ? "grip_disabled"
              : contact.total == 0 ? "no_wheels" : result.reason;
      double correction = active ? result.applied : 0.0D;
      if(correction != 0.0D) {
         super.motionX -= correction * forwardZ;
         super.motionZ += correction * forwardX;
      }
      if(info.carGripDiagnostics) {
         this.carGripDiagnostic = new MCH_CarGripDiagnostics.Snapshot(info.name, this.getEntityId(), this.ticksExisted,
                 contact, sideways, result.requested, correction, result.limit, reason, requestedYaw, appliedYaw);
         MCH_CarGripDiagnostics.record(this.carGripDiagnostic);
      }
   }

   public MCH_CarGripDiagnostics.Snapshot getCarGripDiagnostic() { return this.carGripDiagnostic; }




   private Map<MCH_EntityTank, Double> collectGroundImpacts(MCH_CarBodyMovement.Result civilian, LegacyMove legacy,
         double requestedX, double requestedZ, double velocityX, double velocityZ, boolean blockedX, boolean blockedZ) {
      long tick = this.worldObj.getTotalWorldTime();
      if(!this.recentGroundImpacts.isEmpty()) this.recentGroundImpacts.values().removeIf(last -> tick - last > 1);
      if(!(blockedX || blockedZ) || !(MCH_Config.Collision_EntityDamage.prmBool || MCH_Config.Collision_EntityTankDamage.prmBool)) {
         return null;
      }

      Map<MCH_EntityTank, Double> impacts = new HashMap<>();
      if(civilian != null) {
         // Only probe the accepted pose. Step and steering trials can touch obstacles the vehicle clears.
         for(MCH_CarCollisionBox component : civilian.body) {
            if(component.tire) continue; // The tire solver only collides with terrain.
            if(blockedX) this.collectGroundImpactAxis(impacts, component, component.bounds, null, 0, requestedX, velocityX);
            if(blockedZ) this.collectGroundImpactAxis(impacts, component, component.bounds, null, 2, requestedZ, velocityZ);
         }
      } else {
         // Legacy movement clips X before Z and may sweep horizontally above its landing pose.
         AxisAlignedBB sweep = legacy.box.addCoord(-legacy.x, legacy.landingDrop, -legacy.z).addCoord(requestedX, 0, requestedZ);
         if(blockedX) this.collectGroundImpactAxis(impacts, null,
               legacy.box.getOffsetBoundingBox(0, legacy.landingDrop, -legacy.z), sweep, 0, requestedX, velocityX);
         if(blockedZ) this.collectGroundImpactAxis(impacts, null,
               legacy.box.getOffsetBoundingBox(0, legacy.landingDrop, 0), sweep, 2, requestedZ, velocityZ);
      }
      return impacts;
   }

   private void collectGroundImpactAxis(Map<MCH_EntityTank, Double> impacts, MCH_CarCollisionBox component,
         AxisAlignedBB box, AxisAlignedBB sweep, int axis, double requested, double velocity) {
      boolean xAxis = axis == 0;
      double probe = Math.copySign(MCH_CarBodyMovement.CONTACT_EPSILON, requested);
      if(sweep == null) sweep = box.addCoord(xAxis ? probe : 0, 0, xAxis ? 0 : probe);
      List<MCH_EntityTank> nearby = this.worldObj.getEntitiesWithinAABB(MCH_EntityTank.class, sweep.expand(0.25D, 0.25D, 0.25D));
      for(MCH_EntityTank other : nearby) {
         if(other == this || other.isDead || other.getTankInfo() == null || other.ridingEntity == this || this.ridingEntity == other
               || !this.shouldCollisionDamage(other) || !other.shouldCollisionDamage(this)) continue;

         AxisAlignedBB obstacle = other.getBoundingBox();
         double allowed = component != null ? component.clip(other.boundingBox, axis, probe)
               : xAxis ? obstacle.calculateXOffset(box, probe) : obstacle.calculateZOffset(box, probe);
         if(!MCH_CarBodyMovement.changed(probe, allowed)) continue;

         double relativeVelocity = velocity - (xAxis ? other.motionX : other.motionZ);
         double closingSpeed = relativeVelocity * Math.signum(probe);
         impacts.merge(other, closingSpeed, Math::max);
      }
   }

   private void applyGroundImpacts(Map<MCH_EntityTank, Double> impacts) {
      if(impacts.isEmpty()) return;
      long tick = this.worldObj.getTotalWorldTime();
      List<Runnable> explosions = new ArrayList<>();
      for(Map.Entry<MCH_EntityTank, Double> impact : impacts.entrySet()) {
         MCH_EntityTank other = impact.getKey();
         int otherId = other.getEntityId();
         double speed = impact.getValue();
         Long last = this.recentGroundImpacts.get(otherId);
         if(speed <= MIN_COLLISION_DAMAGE_SPEED && last == null) continue;

         // Record on both vehicles before callbacks or the other vehicle's movement tick.
         this.recentGroundImpacts.put(otherId, tick);
         other.recentGroundImpacts.put(this.getEntityId(), tick);
         if(speed <= MIN_COLLISION_DAMAGE_SPEED || last != null && tick - last <= 1) continue;

         double mass = this.getWorkshopWeight(), otherMass = other.getWorkshopWeight();
         double otherMassShare = mass > 0 && otherMass > 0 ? otherMass / (mass + otherMass) : 0.5D;
         double selfSpeedLoss = speed * otherMassShare;
         double otherSpeedLoss = speed * (1.0D - otherMassShare);
         boolean incidental = MCH_GroundVehicleApi.isIncidentalGroundCollision(this, other);
         DamageSource selfSource = groundCollisionSource(other.getRiddenByEntity(), incidental);
         DamageSource otherSource = groundCollisionSource(this.getRiddenByEntity(), incidental);
         if(this.receivesGroundImpactDamage()) {
            this.attackGroundCrash(selfSource, (float)(CRASH_DAMAGE_SCALE * selfSpeedLoss * selfSpeedLoss), explosions::add);
         }
         if(other.receivesGroundImpactDamage()) {
            other.attackGroundCrash(otherSource, (float)(CRASH_DAMAGE_SCALE * otherSpeedLoss * otherSpeedLoss), explosions::add);
         }
      }
      // Resolve both hull hits before either crash blast can reach the other vehicle.
      explosions.forEach(Runnable::run);
   }

   private boolean receivesGroundImpactDamage() {
      return this.getTankInfo() != null && this.getTankInfo().weightType == 2 ? MCH_Config.Collision_EntityTankDamage.prmBool
            : MCH_Config.Collision_EntityDamage.prmBool;
   }

   private static DamageSource groundCollisionSource(Entity rider, boolean incidental) {
      return incidental ? MCH_GroundVehicleApi.INCIDENTAL_GROUND_COLLISION : rider instanceof EntityLivingBase
            ? DamageSource.causeMobDamage((EntityLivingBase) rider) : DamageSource.generic;
   }

   private void collisionEntity(AxisAlignedBB bb, Set<Entity> damaged) {
      //this is collision for this entity, not other entities
      if (bb != null) {
         // Calculate speed
         double speed = Math.sqrt(super.motionX * super.motionX + super.motionY * super.motionY + super.motionZ * super.motionZ);

         if (speed > MIN_COLLISION_DAMAGE_SPEED) {
            Entity rider = this.getRiddenByEntity();

            // Get the aircraft entity the tank is riding on, if applicable
            final MCH_EntityBaseVehicle rideAc = super.ridingEntity instanceof MCH_EntityBaseVehicle
                    ? (MCH_EntityBaseVehicle) super.ridingEntity
                    : (super.ridingEntity instanceof MCH_EntitySeat
                    ? ((MCH_EntitySeat) super.ridingEntity).getParent()
                    : null);

            // Get a list of entities within the bounding box
            List<Entity> list = super.worldObj.getEntitiesWithinAABBExcludingEntity(this, bb.expand(0.3D, 0.3D, 0.3D), new IEntitySelector() {
               @Override
               public boolean isEntityApplicable(Entity e) {
                  // Exclude certain entity types from being affected by collision
                  if (e != rideAc && !(e instanceof EntityItem) && !(e instanceof EntityXPOrb) && !(e instanceof MCH_EntityFlare || e instanceof MCH_EntityChaff)
                          && !(e instanceof MCH_EntityBaseBullet) && !(e instanceof MCH_EntityChain)
                          && !(e instanceof MCH_EntitySeat) && !(e instanceof MCH_EntityTank)
                          && !(e instanceof MCH_EntityHitBox && ((MCH_EntityHitBox)e).parent instanceof MCH_EntityTank)) {
                     // Default collision entity damage
                     return MCH_Config.Collision_EntityDamage.prmBool;
                  }
                  return false;
               }
            });

            // Process each entity within the bounding box
            for (Entity e : list) {
               if (this.shouldCollisionDamage(e) && damaged.add(e)) {
                  double dx = e.posX - super.posX;
                  double dz = e.posZ - super.posZ;
                  double dist = Math.sqrt(dx * dx + dz * dz);

                  if (dist > 5.0D) {
                     dist = 5.0D;
                  }

                  // Adjust damage based on distance
                  float damage = (float)(speed * 15.0D + 5.0D - dist);

                  // Determine the damage source
                  boolean incidental = MCH_GroundVehicleApi.isIncidentalGroundCollision(this, e);
                  DamageSource ds = incidental ? MCH_GroundVehicleApi.INCIDENTAL_GROUND_COLLISION : (rider instanceof EntityLivingBase)
                          ? DamageSource.causeMobDamage((EntityLivingBase) rider)
                          : DamageSource.generic;

                  // Apply damage and collision effects
                  MCH_Lib.applyEntityHurtResistantTimeConfig(e);
                  e.attackEntityFrom(ds, damage);

                  if (e instanceof MCH_EntityBaseVehicle) {
                     // Slight pushback for aircrafts
                     e.motionX += super.motionX * 0.05D;
                     e.motionZ += super.motionZ * 0.05D;
                  } else if (e instanceof EntityArrow) {
                     // Destroy arrows on impact
                     e.setDead();
                  } else {
                     // Apply strong pushback for other entities
                     e.motionX += super.motionX * 3.5D;
                     e.motionZ += super.motionZ * 3.5D;
                  }

                  // Damage self based on collision with large entities
                  if (this.getTankInfo().weightType != 2 && (e.width >= 1.0F || e.height >= 1.5D)) {
                     ds = incidental ? MCH_GroundVehicleApi.INCIDENTAL_GROUND_COLLISION : (e instanceof EntityLivingBase)
                             ? DamageSource.causeMobDamage((EntityLivingBase) e)
                             : DamageSource.generic;

                     this.attackEntityFrom(ds, damage / 10.0F);
                  }

                  // Log the collision
                  MCH_Lib.DbgLog(super.worldObj, "MCH_EntityTank.collisionEntity damage=%.1f %s", damage, e.toString());
               }
            }
         }
      }
   }

   private boolean shouldCollisionDamage(Entity e) {
      if(this.getSeatIdByEntity(e) >= 0) {
         return false;
      } else if(super.noCollisionEntities.containsKey(e)) {
         return false;
      } else {
         if(e instanceof MCH_EntityHitBox && ((MCH_EntityHitBox)e).parent != null) {
            MCH_EntityBaseVehicle ac = ((MCH_EntityHitBox)e).parent;
            if(super.noCollisionEntities.containsKey(ac)) {
               return false;
            }
         }

         return e.ridingEntity instanceof MCH_EntityBaseVehicle && super.noCollisionEntities.containsKey(e.ridingEntity)?false:!(e.ridingEntity instanceof MCH_EntitySeat) || ((MCH_EntitySeat)e.ridingEntity).getParent() == null || !super.noCollisionEntities.containsKey(((MCH_EntitySeat)e.ridingEntity).getParent());
      }
   }

   public void updateCollisionBox() {
      if(this.worldObj.isRemote) return;
      // Agricultural tools edit terrain through their protected work operations.
      if (this.mower != null || this.constructionEquipment != null && this.constructionEquipment.hasAgriculture()) return;
      if(this.getAcInfo() != null) {
         // Equipped vehicles modify terrain through their attachments, with operator checks.
         boolean ordinaryTank = this.getConstructionEquipment() == null;
         if (ordinaryTank) this.WheelMng.updateBlock();
         boolean breakOnCollision = ordinaryTank && MCH_Config.Collision_DestroyBlock.prmBool;
         MCH_BoundingBox[] iteratedValues = this.getCalculatedExtraBoundingBoxes();
         int iteratedValueCount = iteratedValues.length;
         Set<Entity> damaged = new HashSet<>();

         for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            MCH_BoundingBox bb = iteratedValues[iteratedValueIndex];
            if(super.rand.nextInt(3) == 0) {
               if(breakOnCollision) {
                  Vec3 v = this.getTransformedPosition(bb.offsetX, bb.offsetY, bb.offsetZ);
                  this.destoryBlockRange(v, (double)bb.width, (double)bb.height);
               }

               this.collisionEntity(bb.boundingBox, damaged);
            }
         }

         if(breakOnCollision) {
            this.destoryBlockRange(this.getTransformedPosition(0.0D, 0.0D, 0.0D), (double)super.width * 1.5D, (double)(super.height * 2.0F));
         }

         this.collisionEntity(this.getBoundingBox(), damaged);
      }
   }

   public void destoryBlockRange(Vec3 v, double w, double h) {
      if(this.getAcInfo() != null) {
         MCH_Config configuration = MCH_MOD.config;
         List destroyBlocks = MCH_Config.getBreakableBlockListFromType(this.getTankInfo().weightType);
         configuration = MCH_MOD.config;
         List noDestroyBlocks = MCH_Config.getNoBreakableBlockListFromType(this.getTankInfo().weightType);
         configuration = MCH_MOD.config;
         List destroyMaterials = MCH_Config.getBreakableMaterialListFromType(this.getTankInfo().weightType);
         int ws = (int)(w + 2.0D) / 2;
         int hs = (int)(h + 2.0D) / 2;

         for(int x = -ws; x <= ws; ++x) {
            int z = -ws;

            while(z <= ws) {
               int y = -hs;

               while(true) {
                  if(y <= hs + 1) {
                     label102: {
                        int bx = (int)(v.xCoord + (double)x - 0.5D);
                        int by = (int)(v.yCoord + (double)y - 1.0D);
                        int bz = (int)(v.zCoord + (double)z - 0.5D);
                        Block block = by >= 0 && by < 256?super.worldObj.getBlock(bx, by, bz):Blocks.air;
                        Material mat = block.getMaterial();
                        if(!Block.isEqualTo(block, Blocks.air)) {
                           Iterator iteratedValueIndex = noDestroyBlocks.iterator();

                           Block m;
                           while(iteratedValueIndex.hasNext()) {
                              m = (Block)iteratedValueIndex.next();
                              if(Block.isEqualTo(block, m)) {
                                 block = null;
                                 break;
                              }
                           }

                           if(block == null) {
                              break label102;
                           }

                           iteratedValueIndex = destroyBlocks.iterator();

                           while(iteratedValueIndex.hasNext()) {
                              m = (Block)iteratedValueIndex.next();
                              if(Block.isEqualTo(block, m)) {
                                 this.destroyBlock(bx, by, bz);
                                 mat = null;
                                 break;
                              }
                           }

                           if(mat == null) {
                              break label102;
                           }

                           iteratedValueIndex = destroyMaterials.iterator();

                           while(iteratedValueIndex.hasNext()) {
                              Material material = (Material)iteratedValueIndex.next();
                              if(block.getMaterial() == material) {
                                 this.destroyBlock(bx, by, bz);
                                 break;
                              }
                           }
                        }

                        ++y;
                        continue;
                     }
                  }

                  ++z;
                  break;
               }
            }
         }

      }
   }

   public void destroyBlock(int bx, int by, int bz) {
      if(super.rand.nextInt(8) == 0) {
         W_WorldFunc.destroyBlock(super.worldObj, bx, by, bz, true);
      } else {
         super.worldObj.setBlockToAir(bx, by, bz);
      }

   }

   private void updateWheels(boolean applyContactAngles) {
      this.WheelMng.move(super.motionX, super.motionY, super.motionZ);
      if(applyContactAngles) this.updateGroundContactAngles();
   }

   public float getMaxSpeed() {
      return this.getTankInfo().speed + 0.0F;
   }

   @SideOnly(Side.CLIENT)
   public void setupDriverRenderPosition(float partialTicks, EntityPlayer player) {
      float yaw = this.getRotYaw(), pitch = this.getRotPitch(), roll = this.getRotRoll();
      super.setRotYaw(this.calcRotYaw(partialTicks));
      super.setRotPitch(this.calcRotPitch(partialTicks));
      super.setRotRoll(this.calcRotRoll(partialTicks));
      try {
         this.setupAllRiderRenderPosition(partialTicks, player);
      } finally {
         super.setRotYaw(yaw);
         super.setRotPitch(pitch);
         super.setRotRoll(roll);
      }
   }

   //set angles is le turret (1.12.2)
   public void setAngles(Entity player, boolean fixRot, float fixYaw, float fixPitch, float deltaX, float deltaY, float x, float y, float partialTicks) {
      // Use elapsed tick time for opted-in mobility and civilian steering.
      if(this.useNewMobilitySystem() || (this.getTankInfo() != null && this.getTankInfo().civilianCarGrip && this.getTankInfo().carLateralGrip > 0)) {
         partialTicks = MCH_FlightModel.getBoundedTickDelta(partialTicks);
      } else {
         if(partialTicks < 0.03F) {
            partialTicks = 0.4F;
         }

         if(partialTicks > 0.9F) {
            partialTicks = 0.6F;
         }

         this.lowPassPartialTicks.put(partialTicks);
         partialTicks = this.lowPassPartialTicks.getAvg();
      }
      this.onUpdateAngles(partialTicks);
      if(this.getAcInfo().limitRotation) {
         this.setRotPitch(MCH_Lib.RNG(this.getRotPitch(), -90.0F, 90.0F));
         this.setRotRoll(MCH_Lib.RNG(this.getRotRoll(), -90.0F, 90.0F));
      }

      if(MathHelper.abs(this.getRotPitch()) > 90.0F) {
         MCH_Lib.DbgLog(true, "MCH_EntityBaseVehicle.setAngles Error:Pitch=%.1f", new Object[]{Float.valueOf(this.getRotPitch())});
         this.setRotPitch(0.0F);
      }

      if(this.getRotRoll() > 180.0F) {
         this.setRotRoll(this.getRotRoll() - 360.0F);
      }

      if(this.getRotRoll() < -180.0F) {
         this.setRotRoll(this.getRotRoll() + 360.0F);
      }

      float deltaLimit = this.getAcInfo().cameraRotationSpeed * partialTicks;
      MCH_WeaponSet ws = this.getCurrentWeapon(player);
      deltaLimit *= ws != null && ws.getInfo() != null?ws.getInfo().cameraRotationSpeedPitch:1.0F;
      if(deltaX > deltaLimit) {
         deltaX = deltaLimit;
      }

      if(deltaX < -deltaLimit) {
         deltaX = -deltaLimit;
      }

      if(deltaY > deltaLimit) {
         deltaY = deltaLimit;
      }

      if(deltaY < -deltaLimit) {
         deltaY = -deltaLimit;
      }

      if(!this.isOverridePlayerYaw() && !fixRot) {
         player.setAngles(deltaX, 0.0F);
      } else {
         player.rotationYaw = this.getRotYaw() + fixYaw;
         player.prevRotationYaw = player.rotationYaw
               + MathHelper.wrapAngleTo180_float(this.prevRotationYaw - this.getRotYaw());
      }

      if(!this.isOverridePlayerPitch() && !fixRot) {
         player.setAngles(0.0F, deltaY);
      } else {
         player.rotationPitch = this.getRotPitch() + fixPitch;
      }

      float playerPitch = this.groundAimReferencePitch(player.rotationYaw);
      if(MCH_MOD.proxy.isFirstPerson()) {
         player.rotationPitch = MCH_Lib.RNG(player.rotationPitch, playerPitch + this.getAcInfo().minRotationPitch, playerPitch + this.getAcInfo().maxRotationPitch);
         player.rotationPitch = MCH_Lib.RNG(player.rotationPitch, -90.0F, 90.0F);
      }

      player.prevRotationPitch = this.isOverridePlayerPitch() || fixRot
            ? player.rotationPitch + this.prevRotationPitch - this.getRotPitch() : player.rotationPitch;
   }

   public float getSoundVolume() {
      return this.getAcInfo() != null && this.getAcInfo().throttleUpDown <= 0.0F?0.0F:this.soundVolume * 0.7F;
   }

   public void updateSound() {
      float target = (float)this.getCurrentThrottle();
      if(this.hasCarDrivetrain()) {
         target = this.carDrivetrain.running ? 0.15F + 0.85F * this.carDrivetrain.throttle : 0;
         this.soundVolume += (target - this.soundVolume) * 0.15F;
         return;
      }
      if(this.getControlOperator() != null && (super.partCanopy == null || this.getCanopyRotation() < 1.0F)) {
         target += 0.1F;
      }

      if(!super.moveLeft && !super.moveRight && !super.throttleDown) {
         this.soundVolumeTarget *= 0.8F;
      } else {
         this.soundVolumeTarget += 0.1F;
         if(this.soundVolumeTarget > 0.75F) {
            this.soundVolumeTarget = 0.75F;
         }
      }

      if(target < this.soundVolumeTarget) {
         target = this.soundVolumeTarget;
      }

      if(this.soundVolume < target) {
         this.soundVolume += 0.02F;
         if(this.soundVolume >= target) {
            this.soundVolume = target;
         }
      } else if(this.soundVolume > target) {
         this.soundVolume -= 0.02F;
         if(this.soundVolume <= target) {
            this.soundVolume = target;
         }
      }

   }

   public float getSoundPitch() {
      if(this.hasCarDrivetrain()) {
         float rev = Math.max(0, Math.min(1, (this.carDrivetrain.rpm - this.tankInfo.carIdleRpm)
               / (this.tankInfo.carRedlineRpm - this.tankInfo.carIdleRpm)));
         return 0.65F + rev * 0.75F;
      }
      float target1 = (float)(0.5D + this.getCurrentThrottle() * 0.5D);
      float target2 = (float)(0.5D + (double)this.soundVolumeTarget * 0.5D);
      return target1 > target2?target1:target2;
   }

   public String getDefaultSoundName() {
      return "prop";
   }

   public boolean hasBrake() {
      return true;
   }

   public void updateParts(int stat) {
      super.updateParts(stat);
      if(!this.isDestroyed()) {
         MCH_Parts[] parts = new MCH_Parts[0];
         MCH_Parts[] iteratedValues = parts;
         int iteratedValueCount = parts.length;

         for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            MCH_Parts p = iteratedValues[iteratedValueIndex];
            if(p != null) {
               p.updateStatusClient(stat);
               p.update();
            }
         }

      }
   }

   public float getUnfoldLandingGearThrottle() {
      return 0.7F;
   }
}
