package mcheli.aircraft;

import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;

import java.nio.charset.StandardCharsets;
import java.util.*;

import mcheli.*;
import mcheli.chain.MCH_EntityChain;
import mcheli.command.MCH_Command;
import mcheli.flare.MCH_APS;
import mcheli.flare.MCH_Chaff;
import mcheli.flare.MCH_Flare;
import mcheli.flare.MCH_Maintenance;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.item.MCH_ItemInfo;
import mcheli.weapon.MCH_AmmoSupply;
import mcheli.item.MCH_ItemInfoManager;
import mcheli.lod.MCH_VehicleLODVisibility;
import mcheli.multiplay.MCH_Multiplay;
import mcheli.parachute.MCH_EntityParachute;
import mcheli.particles.MCH_ParticleParam;
import mcheli.particles.MCH_ParticlesUtil;
import mcheli.plane.MCP_EntityPlane;
import mcheli.plane.MCP_PlaneChaseCamera;
import mcheli.ship.MCH_EntityShip;
import mcheli.tank.MCH_EntityTank;
import mcheli.tank.MCH_SemiTrailer;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.uav.MCH_UavInventory;
import mcheli.uav.MCH_UavJsonStore;
import mcheli.uav.MCH_UavRegistry;
import mcheli.weapon.*;
import mcheli.wrapper.*;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.crash.CrashReport;
import net.minecraft.crash.CrashReportCategory;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityMinecartEmpty;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPickaxe;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S1BPacketEntityAttach;
import net.minecraft.network.play.server.S1CPacketEntityMetadata;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;

import mcheli.light.BlockLight;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.oredict.OreDictionary;

import static mcheli.hud.MCH_HudItem.player;
//import static net.minecraft.command.CommandBase.getCommandSenderAsPlayer;
//import static net.minecraft.command.CommandBase.getPlayer;

import net.minecraft.world.EnumSkyBlock;


import mcheli.mob.MCH_EntityGunner;
import org.lwjgl.Sys;


/** Shared controllable vehicle entity base used by aircraft, ground vehicles, ships, and turrets. */

public abstract class MCH_EntityBaseVehicle extends W_EntityContainer implements MCH_IEntityLockChecker, MCH_IEntityCanRideBaseVehicle, IEntityAdditionalSpawnData {
   private final MCH_VehicleBoxCache vehicleBoxCache = new MCH_VehicleBoxCache();
   private static MCH_EntityBaseVehicle aircraft;
    private ForgeChunkManager.Ticket chunkTicket;
   private ForgeChunkManager.Ticket newUavStationChunkTicket;
   private ChunkCoordIntPair newUavForcedStationChunk;
   //MCH_EntityBaseVehicle ac = null;
   // Inherited by all vehicles. Vanilla Entity uses 0–1 and seed supply uses 12–13.
   private static final int DEBUG_RACK_AMMO = 2;
   private static final int DEBUG_PROJECTILE_IMPACT = 3;
   private static final int DATAWT_ID_DAMAGE = 19;
   private static final int DATAWT_ID_TYPE = 20;
   private static final int DATAWT_ID_TEXTURE_NAME = 21;
   private static final int DATAWT_ID_UAV_STATION = 22;
   private static final int DATAWT_ID_STATUS = 23;
   private static final int CMN_ID_FLARE = 0;
   private static final int CMN_ID_FREE_LOOK = 1;
   private static final int CMN_ID_RELOADING = 2;
   private static final int CMN_ID_INGINITY_AMMO = 3;
   private static final int CMN_ID_INGINITY_FUEL = 4;
   private static final int CMN_ID_RAPELLING = 5;
   private static final int CMN_ID_SEARCHLIGHT = 6;
   private static final int CMN_ID_CNTRL_LEFT = 7;
   private static final int CMN_ID_CNTRL_RIGHT = 8;
   private static final int CMN_ID_CNTRL_UP = 9;
   private static final int CMN_ID_CNTRL_DOWN = 10;
   private static final int CMN_ID_CNTRL_BRAKE = 11;
   private static final int CMN_ID_GUNNER_STATUS = 12;
   private static final int CMN_ID_ACTIVE_RADAR = 13;
   private static final int CMN_ID_VEHICLE_ACCESS_LOCK = 14;
   private static final int CMN_ID_CATASTROPHIC_DESTRUCTION = 16;
   private static final int CMN_ID_PENDING_PROJECTILE_DESTRUCTION = 17;
   private static final int WORKSHOP_THROTTLE_SHIFT = 18;
   private static final int WORKSHOP_THROTTLE_MASK = 3 << WORKSHOP_THROTTLE_SHIFT;
   private static final int CIVILIAN_WORKSHOP_SHIFT = 20;
   private static final int MILITARY_WORKSHOP_SHIFT = 30;
   private static final String MILITARY_WORKSHOP_TAG = "MCH_WorkshopAttachment";
   private String pendingWorkshopAttachment;
   private int builtMilitaryAttachment;
   private static final int DATAWT_ID_USE_WEAPON = 24;
   private static final int DATAWT_ID_FUEL = 25;
   private static final int DATAWT_ID_ROT_ROLL = 26;
   private static final int DATAWT_ID_COMMAND = 27;
   private static final int DATAWT_ID_THROTTLE = 29;
   protected static final int DATAWT_ID_FOLD_STAT = 30;
   protected static final int DATAWT_ID_PART_STAT = 31;
   protected static final int PART_ID_CANOPY = 0;
   protected static final int PART_ID_NOZZLE = 1;
   protected static final int PART_ID_LANDINGGEAR = 2;
   protected static final int PART_ID_WING = 3;
   protected static final int PART_ID_HATCH = 4;
   public static final byte LIMIT_GROUND_PITCH = 40;
   private double groundVehicleFallStartY = Double.MAX_VALUE;
   private long pendingProjectileDestructionUntil;
   private double groundVehicleMaxFallSpeed = 0.0D;
   private double groundVehicleMaxDownwardAcceleration = 0.0D;
   public static final byte LIMIT_GROUND_ROLL = 40;
   public boolean isRequestedSyncStatus = false;
   private MCH_BaseVehicleInfo acInfo;
   private MCH_VehiclePaint.Design paintDesign;
   private int commonStatus;
   private Entity[] partEntities;
   private MCH_EntityHitBox pilotSeat;
   private MCH_EntitySeat[] seats;
   private MCH_SeatInfo[] seatsInfo;
   private String commonUniqueId;
   private int seatSearchCount;
   protected double velocityX;
   protected double velocityY;
   protected double velocityZ;
   public boolean keepOnRideRotation;
   protected int aircraftPosRotInc;
   protected double aircraftX;
   protected double aircraftY;
   protected double aircraftZ;
   protected double aircraftYaw;
   protected double aircraftPitch;
   public boolean aircraftRollRev;
   public boolean aircraftRotChanged;
   public float rotationRoll;
   public float prevRotationRoll;
   private double currentThrottle;
   private double prevCurrentThrottle;
   public double currentSpeed;
   public int currentFuel;
   /** Fuel held for finite gas-pump service, separate from propulsion fuel. */
   private long serviceFuel;
   public float throttleBack = 0.0F;
   public double beforeHoverThrottle;
   public int waitMountEntity = 0;
   public boolean throttleUp = false;
   public boolean throttleDown = false;
   public boolean moveLeft = false;
   public boolean moveRight = false;
   public MCH_LowPassFilterFloat lowPassPartialTicks;
   private MCH_Radar entityRadar;
   private int radarRotate;
   private Boolean pendingRadarActive;
   private MCH_Flare flareDv;
   private int currentFlareIndex;
   public MCH_WeaponSet[] weapons;
   protected int[] currentWeaponID;
   public float lastRiderYaw;
   public float prevLastRiderYaw;
   public float lastRiderPitch;
   public float prevLastRiderPitch;
   public boolean isRenderingLOD;
   protected MCH_WeaponSet dummyWeapon;
   protected int useWeaponStat;
   protected int hitStatus;
   protected final MCH_IEntitySoundUpdater soundUpdater;
   protected Entity lastRiddenByEntity;
   protected Entity lastRidingEntity;
   /**
    * @deprecated Retained for addon compatibility only. MC Heli no longer queues or replays
    * detached-entity positions.
    */
   @Deprecated
   public List listUnmountReserve = new ArrayList();
   private int countOnUpdate;
   private MCH_EntityChain towChainEntity;
   private MCH_EntityChain towedChainEntity;
   public MCH_Camera camera;
   private int cameraId;
   protected boolean isGunnerMode = false;
   protected boolean isGunnerModeOtherSeat = false;
   private boolean isHoveringMode = false;
   public static final int CAMERA_PITCH_MIN = -30;
   public static final int CAMERA_PITCH_MAX = 70;
   private MCH_EntityTvMissile TVmissile;
   protected boolean isGunnerFreeLookMode = false;
   public final MCH_MissileDetector missileDetector;
   public int serverNoMoveCount = 0;
   public int repairCount;
   public int beforeDamageTaken;
   public int timeSinceHit;
   private int despawnCount;
   public float rotDestroyedYaw;
   public float rotDestroyedPitch;
   public float rotDestroyedRoll;
   public int damageSinceDestroyed;
   private boolean leavesRecoverableWreck;
   public boolean isFirstDamageSmoke = true;
   public Vec3[] prevDamageSmokePos = new Vec3[0];
   private MCH_EntityUavStation uavStation;
   public boolean cs_dismountAll;
   public boolean cs_heliAutoThrottleDown;
   public boolean cs_planeAutoThrottleDown;
   public boolean cs_shipAutoThrottleDown;
   public boolean cs_tankAutoThrottleDown;
   public MCH_Parts partHatch;
   public MCH_Parts partCanopy;
   public MCH_Parts partLandingGear;
   public double prevRidingEntityPosX;
   public double prevRidingEntityPosY;
   public double prevRidingEntityPosZ;
   public boolean canRideRackStatus;
   private int modeSwitchCooldown;
   public Vec3 target = Vec3.createVectorHelper(0, 0, 0);
   public MCH_BoundingBox[] extraBoundingBox;
   //public wheelBoundingBox[] extrawheelboundingbox;
   private MCH_VehicleComponentHealth componentHealth;
   private MCH_BoundingBox[] damageBoundingBoxes;
   private Map<String, MCH_TurretBoxPose> turretBoxPoses;
   private Map<String, MCH_TurretBoxPose> eraTurretBoxPoses;
   private final MCH_BaseVehicleInventory inventory;
   private double fuelConsumption;
   private int fuelSuppliedCount;
   private int supplyAmmoWait;
   private boolean beforeSupplyAmmo;
   public MCH_EntityBaseVehicle.WeaponBay[] weaponBays;
   public float[] rotPartRotation;
   public float[] prevRotPartRotation;
   public float[] rotCrawlerTrack = new float[2];
   public float[] prevRotCrawlerTrack = new float[2];
   public float[] throttleCrawlerTrack = new float[2];
   public float[] rotTrackRoller = new float[2];
   public float[] prevRotTrackRoller = new float[2];
   public float rotWheel = 0.0F;
   public float prevRotWheel = 0.0F;
   public float rotYawWheel = 0.0F;
   public float prevRotYawWheel = 0.0F;
   private boolean partAnimationPositionInitialized;
   private double lastPartAnimationPosX;
   private double lastPartAnimationPosZ;
   private float lastPartAnimationYaw;
   private double partAnimationForwardTravel;
   private double partAnimationYawTravel;
   private boolean isParachuting;
   public float ropesLength = 0.0F;
   private MCH_Queue prevPosition;
   private int tickRepelling;
   private int lastUsedRopeIndex;
   private boolean dismountedUserCtrl;
   private boolean placementMotionLocked;
   public float lastSearchLightYaw;
   public float lastSearchLightPitch;
   public float rotLightHatch = 0.0F;
   public float prevRotLightHatch = 0.0F;
   public int recoilCount = 0;
   public float recoilYaw = 0.0F;
   public float recoilValue = 0.0F;
   public int brightnessHigh = 240;
   public int brightnessLow = 240;
   public final HashMap noCollisionEntities = new HashMap();
   private MCH_EntityBaseVehicle rackMountParent;
   private boolean rackThrottleInput;
   private String pendingRackParentUniqueId = "";
   private int pendingRackSeatId = -1;
   private double pendingRackPosX;
   private double pendingRackPosY;
   private double pendingRackPosZ;
   private int pendingRackRestoreTicks;
   private boolean trailerCargo;
   private int rackLaunchAssistTicks;
   private double rackLaunchVelocityX;
   private double rackLaunchVelocityZ;
   private int lastCalcLandInDistanceCount;
   private double lastLandInDistance = -1.0D;
   private MCH_WeaponBase lastRangeBarrel;
   private int lastRangeUserId;
   private int lastRangeMode;
   public float thirdPersonDist = 4.0F;
   public Entity lastAttackedEntity = null;
   private static final MCH_EntitySeat[] seatsDummy = new MCH_EntitySeat[0];
   private int delayedUavInventoryTicks;
   private UUID uavPersistentUUID;
   private UUID uavOwnerUUID;
   private UUID vehicleOwnerUUID;
   private boolean droneModule;
   private UUID linkedUavStationUUID;
   private int linkedUavStationDimension;
   private double linkedUavStationX;
   private double linkedUavStationY;
   private double linkedUavStationZ;
   //public static boolean isNewUAV = MCH_BaseVehicleInfo.isNewUAV;
   //public static Entity rider = lastRidingEntity;
   //MCH_EntityBaseVehicle MCH_EntityUavStation;

   private boolean switchSeat = false;
   //public EntityPlayerMP playerEntity = (EntityPlayerMP) getCommandSenderAsPlayer(player);\

   public MCH_Chaff chaff;
   public MCH_Maintenance maintenance;
   public MCH_APS aps;

   private boolean hasLinkedUavStationPosition;
   private int newUavMountSyncTicks;
   private boolean newUavShiftExitInProgress;

   private final Set<ChunkCoordinates> activeLights = new HashSet<>();



   public MCH_EntityBaseVehicle(World world) {
      super(world);
      this.commonStatus = 0;
      this.entityRadar = new MCH_Radar(world);
      this.radarRotate = 0;
      this.pendingRadarActive = null;
      this.setAcInfo(null);
      super.dropContentsWhenDead = false;
      super.ignoreFrustumCheck = true;
      // Normal vehicles must follow Forge's watched-chunk spawn lifecycle.
      super.forceSpawn = false;
      this.flareDv = new MCH_Flare(world, this);
      this.chaff = new MCH_Chaff(world, this);
      this.maintenance = new MCH_Maintenance(world, this);
      this.aps = new MCH_APS(world, this);
      this.currentFlareIndex = 0;
      this.currentWeaponID = new int[0];
      //this.aircraftPosRotInc = 0;
      this.aircraftX = 0.0D;
      this.aircraftY = 0.0D;
      this.aircraftZ = 0.0D;
      //this.aircraftYaw = 0.0D;
      this.aircraftPitch = 0.0D;
      this.currentSpeed = 0.0D;
      this.setCurrentThrottle(0.0D);
      this.currentFuel = 0;
      this.cs_dismountAll = false;
      this.cs_heliAutoThrottleDown = true;
      this.cs_planeAutoThrottleDown = false;
      this.cs_shipAutoThrottleDown = true;
      MCH_Config configuration = MCH_MOD.config;
      super.renderDistanceWeight = MCH_Config.RenderDistanceWeight.prmDouble;
      //todo test change this
      this.setCommonUniqueId("");
      this.seatSearchCount = 0;
      this.seatsInfo = null;
      this.seats = new MCH_EntitySeat[0];
      this.pilotSeat = new MCH_EntityHitBox(world, this, 1.0F, 1.0F);
      this.pilotSeat.parent = this;
      this.partEntities = new Entity[]{this.pilotSeat};
      this.setTextureName("");
      this.camera = new MCH_Camera(world, this, super.posX, super.posY, super.posZ);
      this.setCameraId(0);
      this.lastRiddenByEntity = null;
      this.lastRidingEntity = null;
      this.soundUpdater = MCH_MOD.proxy.CreateSoundUpdater(this);
      this.countOnUpdate = 0;
      this.setTowChainEntity((MCH_EntityChain)null);
      this.dummyWeapon = new MCH_WeaponSet(new MCH_WeaponDummy(super.worldObj, Vec3.createVectorHelper(0.0D, 0.0D, 0.0D), 0.0F, 0.0F, "", (MCH_WeaponInfo)null));
      this.useWeaponStat = 0;
      this.hitStatus = 0;
      this.repairCount = 0;
      this.beforeDamageTaken = 0;
      this.timeSinceHit = 0;
      this.setDespawnCount(0);
      this.missileDetector = new MCH_MissileDetector(this, world);
      this.uavStation = null;
      this.delayedUavInventoryTicks = 0;
      this.uavPersistentUUID = null;
      this.uavOwnerUUID = null;
      this.linkedUavStationUUID = null;
      this.linkedUavStationDimension = 0;
      this.linkedUavStationX = 0.0D;
      this.linkedUavStationY = 0.0D;
      this.linkedUavStationZ = 0.0D;
      this.hasLinkedUavStationPosition = false;
      this.newUavMountSyncTicks = 0;
      this.newUavShiftExitInProgress = false;
      this.modeSwitchCooldown = 0;
      this.partHatch = null;
      this.partCanopy = null;
      this.partLandingGear = null;
      this.weaponBays = new MCH_EntityBaseVehicle.WeaponBay[0];
      this.rotPartRotation = new float[0];
      this.prevRotPartRotation = new float[0];
      this.lastRiderYaw = 0.0F;
      this.prevLastRiderYaw = 0.0F;
      this.lastRiderPitch = 0.0F;
      this.prevLastRiderPitch = 0.0F;
      this.isRenderingLOD = false;
      this.rotationRoll = 0.0F;
      this.prevRotationRoll = 0.0F;
      this.lowPassPartialTicks = new MCH_LowPassFilterFloat(10);
      this.extraBoundingBox = new MCH_BoundingBox[0];
      //this.extrawheelboundingbox = new wheelBoundingBox[0];
      W_Reflection.setBoundingBox(this, new MCH_BaseVehicleBoundingBox(this));
      this.inventory = new MCH_BaseVehicleInventory(this);
      this.fuelConsumption = 0.0D;
      this.fuelSuppliedCount = 0;
      this.canRideRackStatus = false;
      this.isParachuting = false;
      this.placementMotionLocked = false;
      this.prevPosition = new MCH_Queue(10, Vec3.createVectorHelper(0.0D, 0.0D, 0.0D));
      this.lastSearchLightYaw = this.lastSearchLightPitch = 0.0F;
   }

   public boolean isInRangeToRenderDist(double distanceSq) {
      boolean lodEnabled = MCH_Config.EnableAircraftLODRender != null && MCH_Config.EnableAircraftLODRender.prmBool;
      double farDistance = MCH_Config.AircraftLODFarDistance != null
         ? MCH_Config.AircraftLODFarDistance.prmDouble : MCH_VehicleLODVisibility.MAX_LOD_DISTANCE;
      return MCH_VehicleLODVisibility.isTrackedEntityRenderEligible(
         lodEnabled, distanceSq, farDistance, super.isInRangeToRenderDist(distanceSq));
   }

   protected void entityInit() {
      super.entityInit();
      this.getDataWatcher().addObject(MCH_VehicleComponentHealth.WATCHER_ID, "");
      this.getDataWatcher().addObject(DEBUG_RACK_AMMO, "");
      this.getDataWatcher().addObject(DEBUG_PROJECTILE_IMPACT, "");
      MCH_VehicleItemSupply.SEEDS.register(this.getDataWatcher());
      this.getDataWatcher().addObject(20, "");
      this.getDataWatcher().addObject(19, new Integer(0));
      this.getDataWatcher().addObject(23, new Integer(0));
      this.getDataWatcher().addObject(24, new Integer(0));
      this.getDataWatcher().addObject(25, new Integer(0));
      this.getDataWatcher().addObject(21, "");
      this.getDataWatcher().addObject(22, new Integer(0));
      this.getDataWatcher().addObject(26, new Short((short)0));
      this.getDataWatcher().addObject(27, new String(""));
      this.getDataWatcher().addObject(28, Integer.valueOf(0));
      this.getDataWatcher().addObject(29, new Integer(0));
      this.getDataWatcher().addObject(31, new Integer(0));
      if(!super.worldObj.isRemote) {
         MCH_Config configuration = MCH_MOD.config;
         this.setCommonStatus(3, MCH_Config.InfinityAmmo.prmBool);
         configuration = MCH_MOD.config;
         this.setCommonStatus(4, MCH_Config.InfinityFuel.prmBool);
         setGunnerStatus(true);
         //if (isUAV());
      }

      this.getEntityData().setString("EntityType", this.getEntityType());
   }

   public float getServerRoll() {
      return (float)this.getDataWatcher().getWatchableObjectShort(26);
   }

   public float getRotYaw() {
      return super.rotationYaw;
   }

   public float getRotPitch() {
      return super.rotationPitch;
   }

   public float getRotRoll() {
      return this.rotationRoll;
   }

   public void setRotYaw(float f) {
      super.rotationYaw = f;
   }

   public void setRotPitch(float f) {
      super.rotationPitch = f;
   }

   public void setRotPitch(float f, String msg) {
      this.setRotPitch(f);
   }

   public void setRotRoll(float f) {
      this.rotationRoll = f;
   }

   public void applyOnGroundPitch(float factor) {
      if(this.getAcInfo() != null) {
         float ogp = this.getAcInfo().onGroundPitch;
         float pitch = this.getRotPitch();
         pitch -= ogp;
         pitch *= factor;
         pitch += ogp;
         this.setRotPitch(pitch, "applyOnGroundPitch");
      }

      this.setRotRoll(this.getRotRoll() * factor);
   }

   public float calcRotYaw(float partialTicks) {
      float prevYaw = super.prevRotationYaw;
      float currentYaw = this.getRotYaw();

      // Normalize the angles to avoid interpolation issues across the 360° boundary
      while (currentYaw - prevYaw < -180.0F) {
         currentYaw += 360.0F;
      }
      while (currentYaw - prevYaw >= 180.0F) {
         currentYaw -= 360.0F;
      }

      return prevYaw + (currentYaw - prevYaw) * partialTicks;
   }

   public float calcRotPitch(float partialTicks) {
      return super.prevRotationPitch + (this.getRotPitch() - super.prevRotationPitch) * partialTicks;
   }

   public float calcRotRoll(float partialTicks) {
      return this.prevRotationRoll + (this.getRotRoll() - this.prevRotationRoll) * partialTicks;
   }

   protected void setRotation(float y, float p) {
      this.setRotYaw(y % 360.0F);
      this.setRotPitch(p % 360.0F);
   }

   public boolean isInfinityAmmo(Entity player) {
      return this.isCreative(player) || this.getCommonStatus(3);
   }

   public boolean isInfinityFuel(Entity player, boolean checkOtherSeet) {
      if(!this.isCreative(player) && !this.getCommonStatus(4)) {
         if(checkOtherSeet) {
            MCH_EntitySeat[] iteratedValues = this.getSeats();
            int iteratedValueCount = iteratedValues.length;

            for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
               MCH_EntitySeat seat = iteratedValues[iteratedValueIndex];
               if(seat != null && this.isCreative(seat.riddenByEntity)) {
                  return true;
               }
            }
         }

         return false;
      } else {
         return true;
      }
   }

   public void setCommand(String s, EntityPlayer player) {
      if(!super.worldObj.isRemote && MCH_Command.canUseCommand(player)) {
         this.setCommandForce(s);
      }

   }

   public void setCommandForce(String s) {
      if(!super.worldObj.isRemote) {
         this.getDataWatcher().updateObject(27, s);
      }

   }

   public String getCommand() {
      return this.getDataWatcher().getWatchableObjectString(27);
   }

   public String getKindName() {
      return "";
   }

   public String getEntityType() {
      return "";
   }

   public void setTypeName(String s) {
      String beforeType = this.getTypeName();
      if(s != null && !s.isEmpty() && s.compareTo(beforeType) != 0) {
         this.getDataWatcher().updateObject(20, String.valueOf(s));
         this.changeType(s);
         this.initRotationYaw(this.getRotYaw());
      }

   }

   public String getTypeName() {
      return this.getDataWatcher().getWatchableObjectString(20);
   }

   public abstract void changeType(String result1);

   public boolean isTargetDrone() {
      return this.getAcInfo() != null && this.getAcInfo().isTargetDrone;
   }

   public boolean isUAV() {
      return this.getAcInfo() != null && this.getAcInfo().isUAV;
   }

   public boolean isNewUAV() {
      return this.getAcInfo() != null && this.getAcInfo().isNewUAV;
   }

   public boolean isSmallUAV() {
      return this.getAcInfo() != null && this.getAcInfo().isSmallUAV;
   }

   public boolean isAlwaysCameraView() {
      return this.getAcInfo() != null && this.getAcInfo().alwaysCameraView;
   }

   private void saveUavStationPosition(MCH_EntityUavStation station) {
      this.linkedUavStationUUID = station.getUniqueID();
      this.linkedUavStationDimension = station.dimension;
      this.linkedUavStationX = station.posX;
      this.linkedUavStationY = station.posY;
      this.linkedUavStationZ = station.posZ;
      this.hasLinkedUavStationPosition = true;
   }

   public void setUavStation(MCH_EntityUavStation uavSt) {
      this.uavStation = uavSt;
      if(uavSt != null) {
         saveUavStationPosition(uavSt);
         if(uavSt.getOwnerUUID() != null) {
            this.setOwnerUUID(uavSt.getOwnerUUID());
         }
      }
      if(!super.worldObj.isRemote) {
         if(uavSt != null) {
            this.getDataWatcher().updateObject(22, Integer.valueOf(W_Entity.getEntityId(uavSt)));
            MCH_UavRegistry.register(this);
         } else {
            this.getDataWatcher().updateObject(22, Integer.valueOf(0));
         }
      }

   }

   public void unlinkUavStation() {
      this.uavStation = null;
      this.linkedUavStationUUID = null;
      this.linkedUavStationDimension = 0;
      this.linkedUavStationX = 0.0D;
      this.linkedUavStationY = 0.0D;
      this.linkedUavStationZ = 0.0D;
      this.hasLinkedUavStationPosition = false;
      if(!super.worldObj.isRemote) {
         this.getDataWatcher().updateObject(22, Integer.valueOf(0));
      }
   }

   public UUID getUavPersistentUUID() {
      return getUavPersistentUUID(true);
   }

   public UUID getUavPersistentUUID(boolean createIfMissing) {
      if(this.uavPersistentUUID == null && createIfMissing && (this.isUAV() || this.isNewUAV())) {
         this.uavPersistentUUID = this.getUniqueID();
      }
      return this.uavPersistentUUID;
   }

   public UUID getOwnerUUID() {
      return this.uavOwnerUUID;
   }

   public void setOwnerUUID(UUID uuid) {
      if(!super.worldObj.isRemote && this.uavOwnerUUID != null && !this.uavOwnerUUID.equals(uuid)) {
         MCH_UavRegistry.unregister(this);
      }
      this.uavOwnerUUID = uuid;
      if(uuid != null && !super.worldObj.isRemote) {
         MCH_UavRegistry.register(this);
      }
   }

   public UUID getLinkedUavStationUUID() {
      return this.linkedUavStationUUID;
   }

   public boolean isLinkedToStation(MCH_EntityUavStation station) {
      return station != null && this.linkedUavStationUUID != null && this.linkedUavStationUUID.equals(station.getUniqueID());
   }

   public float getStealth() {
      return this.getAcInfo() != null?this.getAcInfo().stealth:0.0F;
   }

   public MCH_BaseVehicleInventory getGuiInventory() {
      return this.inventory;
   }

   public void openGui(EntityPlayer player) {
      if(!super.worldObj.isRemote && getVehicleForGui(player) == this) {
         player.openGui(MCH_MOD.instance, 1, super.worldObj, (int)super.posX, (int)super.posY, (int)super.posZ);
      }

   }

   public static MCH_EntityBaseVehicle getVehicleForGui(EntityPlayer player) {
      // Passenger seats use the cargo inventory. The equipment GUI is for pilots and UAV stations.
      return player.ridingEntity instanceof MCH_EntitySeat ? null : getVehicleForInventory(player);
   }

   public static MCH_EntityBaseVehicle getVehicleForInventory(EntityPlayer player) {
      Entity mount = player.ridingEntity;
      if(mount instanceof MCH_EntityUavStation && !mount.isDead && mount.riddenByEntity == player
            && mount.worldObj == player.worldObj) {
         MCH_EntityBaseVehicle vehicle = ((MCH_EntityUavStation)mount).getControlAircract();
         return vehicle != null && !vehicle.isDead && vehicle.worldObj == player.worldObj ? vehicle : null;
      }
      return getMountedVehicle(player);
   }

   static MCH_EntityBaseVehicle getMountedVehicle(EntityPlayer player) {
      Entity mount = player.ridingEntity;
      if(mount == null || mount.isDead || mount.riddenByEntity != player || mount.worldObj != player.worldObj) {
         return null;
      }
      if(mount instanceof MCH_EntityBaseVehicle) {
         return (MCH_EntityBaseVehicle)mount;
      }
      if(mount instanceof MCH_EntitySeat) {
         MCH_EntityBaseVehicle vehicle = ((MCH_EntitySeat)mount).getParent();
         return vehicle != null && !vehicle.isDead && vehicle.worldObj == player.worldObj ? vehicle : null;
      }
      return null;
   }

   public MCH_EntityUavStation getUavStation() {
      return (isUAV() || isNewUAV()) ? this.uavStation : null;
      //todone store uav pos, not here! in updatecontrol.
         }

   public static MCH_EntityBaseVehicle getAircraft_RiddenOrControl(Entity rider) {
      MCH_EntityBaseVehicle remote = mcheli.uav.MCH_RemoteControl.target(rider);
      if(remote != null) return remote;
      if(rider != null) {
         if(rider.ridingEntity instanceof MCH_EntityBaseVehicle) {
            return (MCH_EntityBaseVehicle)rider.ridingEntity;
         }

         if(rider.ridingEntity instanceof MCH_EntitySeat) {
            return ((MCH_EntitySeat)rider.ridingEntity).getParent();
         }

         if(rider.ridingEntity instanceof MCH_EntityUavStation) {
            MCH_EntityUavStation uavStation = (MCH_EntityUavStation)rider.ridingEntity;
            return uavStation.getControlAircract();
         }
      }

      return null;
   }

   public boolean isCreative(Entity entity) {
      if(entity instanceof EntityPlayer && ((EntityPlayer)entity).capabilities.isCreativeMode)
         return true;
      if(entity instanceof MCH_EntityGunner && ((MCH_EntityGunner)entity).isCreative)
         return true;
      return false;
   }

   public Entity getRiddenByEntity() {
      // NewUAVs are directly ridden. Many content definitions also retain the legacy UAV
      // flag, so NewUAV must take precedence or the direct rider is hidden as soon as the
      // player leaves the station and the normal update loop treats that as a dismount.
      if(this.isNewUAV()) {
         return super.riddenByEntity;
      }
      return this.isUAV() && this.uavStation != null ? this.uavStation.riddenByEntity : super.riddenByEntity;
   }

   /** Resolves pilot input independently of the physical mount graph. */
   public Entity getControlOperator() {
      Entity operator = mcheli.uav.MCH_RemoteControl.operator(this);
      return operator != null ? operator : this.getRiddenByEntity();
   }

   public boolean hasDroneModule() {
      return this.droneModule;
   }

   public void setDroneModule(boolean installed) {
      this.droneModule = installed;
   }

   public boolean hasRemoteControlOccupants() {
      if(this.riddenByEntity != null || this.getRiddenByEntity() != null || this.getTowedChainEntity() != null
            || this.ridingEntity != null || this.isVehicleAccessLocked()) return true;
      for(MCH_EntitySeat seat : this.getSeats()) {
         if(seat != null && seat.riddenByEntity != null && !(this.getSeatInfo(seat.seatID + 1) instanceof MCH_SeatRackInfo)) return true;
      }
      return false;
   }

   public void beginRemoteOperation() {
      this.clearPlacementMotionLock();
      this.closeCanopy();
      this.setCameraId(0);
      this.initPilotWeapon();
      this.initCurrentWeapon(this.getControlOperator());
   }

   public void endRemoteOperation(EntityPlayer operator) {
      this.moveLeft = this.moveRight = this.throttleUp = this.throttleDown = false;
      this.switchGunnerMode(false);
      this.switchHoveringMode(false);
      this.camera.initCamera(0, operator);
   }

   public boolean mountNewUavPilot(EntityPlayerMP player, MCH_EntityUavStation station) {
      if(super.worldObj.isRemote || player == null || station == null || !this.isNewUAV()
            || this.isDead || this.isDestroyed() || station.isDead
            || player.ridingEntity != station || !this.isLinkedToStation(station)
            || !this.canPlayerEnterVehicle(player)) {
         return false;
      }
      if(super.riddenByEntity != null && super.riddenByEntity != player) {
         return false;
      }

      this.setUavStation(station);
      this.lastRiddenByEntity = null;
      if(!station.detachRiderForNewUavControl(player)) {
         return false;
      }
      // Move the server-authoritative player into the pinned UAV chunk before applying
      // the direct mount. This prevents UAV controls from becoming active while the
      // player's physical position and chunk tracking are still at the station.
      player.setPositionAndUpdate(this.posX, this.posY + this.getMountedYOffset(), this.posZ);
      this.clearPlacementMotionLock();
      player.mountEntity(this);
      if(player.ridingEntity == this && super.riddenByEntity == player) {
         this.lastRiddenByEntity = player;
         this.newUavMountSyncTicks = 40;
         player.fallDistance = 0.0F;
         this.syncCompleteAircraftState(player);
         return true;
      }

      // A failed cross-chunk handoff must leave the operator at the station rather than
      // detached at the aircraft. The station can retry after entity synchronization.
      if(player.ridingEntity == null) {
         player.mountEntity(station);
      }
      return false;
   }

   public boolean getCommonStatus(int bit) {
      return (this.getSynchronizedCommonStatus() >> bit & 1) != 0;
   }

   /**
    * The server owns commonStatus. On clients the data watcher is the synchronized
    * value, while commonStatus is only a once-per-tick cache and can be stale while
    * a HUD is being rendered between entity updates.
    */
   private int getSynchronizedCommonStatus() {
      if(super.worldObj != null && super.worldObj.isRemote && this.getDataWatcher() != null) {
         return this.getDataWatcher().getWatchableObjectInt(DATAWT_ID_STATUS);
      }
      return this.commonStatus;
   }

   public UUID getVehicleOwnerUUID() {
      return this.vehicleOwnerUUID;
   }

   public void setVehicleOwnerUUID(UUID ownerUUID) {
      this.vehicleOwnerUUID = ownerUUID;
   }

   public boolean isVehicleAccessLocked() {
      return this.getCommonStatus(CMN_ID_VEHICLE_ACCESS_LOCK);
   }

   public void setVehicleAccessLocked(boolean locked) {
      this.setCommonStatus(CMN_ID_VEHICLE_ACCESS_LOCK, locked);
   }

   private boolean isVehicleAccessOperator(EntityPlayer player) {
      return player != null && (new net.minecraft.command.CommandGameMode()).canCommandSenderUseCommand(player);
   }

   public boolean canPlayerEnterVehicle(EntityPlayer player) {
      if(mcheli.uav.MCH_RemoteControl.operator(this) != null) return false;
      if(!super.worldObj.isRemote) {
         this.unlockIfNoRiders();
      }
      return player != null && !this.isVehicleAccessLocked();
   }

   private void unlockIfNoRiders() {
      if(!this.isVehicleAccessLocked()) {
         return;
      }
      Entity pilot = this.getRiddenByEntity();
      if(pilot != null && !pilot.isDead && (pilot.ridingEntity == this
            || this.isUAV() && this.uavStation != null && pilot.ridingEntity == this.uavStation)) {
         return;
      }
      if(this.seats != null) {
         for(MCH_EntitySeat seat : this.seats) {
            if(seat != null && seat.riddenByEntity != null && !seat.riddenByEntity.isDead
                  && seat.riddenByEntity.ridingEntity == seat) {
               return;
            }
         }
      }
      this.setVehicleAccessLocked(false);
   }

   void notifyVehicleAccessDenied(EntityPlayer player) {
      if(!super.worldObj.isRemote) {
         player.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "This vehicle is locked."));
         if(player instanceof EntityPlayerMP && player.ridingEntity == null) {
            MCH_PacketNotifyOnMountEntity.sendEntryDenied(this, (EntityPlayerMP)player);
         }
      }
   }

   public void requestVehicleAccessLockToggle(EntityPlayer player) {
      if(super.worldObj.isRemote || player == null || this.isDead || this.isDestroyed()
              || this.getRiddenByEntity() != player || player.ridingEntity != this) {
         return;
      }
      if(this.vehicleOwnerUUID == null) {
         this.vehicleOwnerUUID = player.getUniqueID();
      }
      if(!player.getUniqueID().equals(this.vehicleOwnerUUID) && !this.isVehicleAccessOperator(player)) {
         player.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "You do not own this vehicle."));
         return;
      }
      this.setVehicleAccessLocked(!this.isVehicleAccessLocked());
      player.addChatMessage(new ChatComponentText(this.isVehicleAccessLocked() ? "Vehicle locked." : "Vehicle unlocked."));
      W_WorldFunc.DEF_playSoundEffect(super.worldObj, super.posX, super.posY, super.posZ, "random.click", 1.0F, 1.0F);
   }

   public void setCommonStatus(int bit, boolean b) {
      this.setCommonStatus(bit, b, false);
   }

   public void setCommonStatus(int bit, boolean b, boolean writeClient) {
      if(!super.worldObj.isRemote || writeClient) {
         // Client-predicted bits (for example free look) must start from the latest
         // watched value. Starting from the tick cache can write an old radar bit
         // back into ID 23 after the server's radar update has arrived.
         int bofore = this.getSynchronizedCommonStatus();
         int updatedStatus = bofore;
         int mask = 1 << bit;
         if(b) {
            updatedStatus |= mask;
         } else {
            updatedStatus &= ~mask;
         }

         this.updateCommonStatus(bofore, updatedStatus);
      }

   }

   private void updateCommonStatus(int previous, int updated) {
      this.commonStatus = updated;
      if(previous != updated) {
         this.getDataWatcher().updateObject(DATAWT_ID_STATUS, Integer.valueOf(updated));
      }
   }

   public MCH_VehicleWorkshop.ThrottleResponse getWorkshopThrottle() {
      if(MCH_VehicleWorkshop.supportsThrottle(this.getAcInfo())) {
         int id = (this.getSynchronizedCommonStatus() & WORKSHOP_THROTTLE_MASK) >>> WORKSHOP_THROTTLE_SHIFT;
         MCH_VehicleWorkshop.ThrottleResponse response = MCH_VehicleWorkshop.ThrottleResponse.byId(id);
         if(response != null) return response;
      }
      return MCH_VehicleWorkshop.ThrottleResponse.STOCK;
   }

   private void setWorkshopThrottle(MCH_VehicleWorkshop.ThrottleResponse response) {
      if(!super.worldObj.isRemote) {
         int previous = this.getSynchronizedCommonStatus();
         this.updateCommonStatus(previous, (previous & ~WORKSHOP_THROTTLE_MASK) | (response.id << WORKSHOP_THROTTLE_SHIFT));
      }
   }

   public boolean canUseWorkshop(EntityPlayer player) {
      if(player == null || player.isDead || player.worldObj != this.worldObj || this.isDead || this.isDestroyed()
            || this.isTrailerCargo() || this.getAcInfo() == null
            || this.worldObj.getEntityByID(this.getEntityId()) != this
            || !MCH_VehicleWorkshop.isHoldingWrench(player)) return false;
      if(!this.worldObj.isRemote) {
         if(this.vehicleOwnerUUID != null && !this.vehicleOwnerUUID.equals(player.getUniqueID())
               && !this.isVehicleAccessOperator(player)) return false;
         if(!this.checkTeam(player) || mcheli.uav.MCH_RemoteControl.target(player) != null
               || !mcheli.tech.MCH_TechTierManager.isUnlocked(this.getAcInfo(), player, this.worldObj)) return false;
      }
      if(MCH_VehicleWorkshop.isWithinReach(player, this.boundingBox)) return true;
      for(MCH_BoundingBox box : this.getCalculatedExtraBoundingBoxes()) {
         if(this.isPhysicalBoundingBox(box) && MCH_VehicleWorkshop.isWithinReach(player, box.boundingBox)) return true;
      }
      return false;
   }

   public boolean applyWorkshopChanges(EntityPlayer player, String livery, int throttleId) {
      return this.applyWorkshopChanges(player, livery, throttleId, mcheli.tank.MCH_CivilianWorkshop.MASK);
   }

   public int getCivilianWorkshop() {
      return this.getSynchronizedCommonStatus() >>> CIVILIAN_WORKSHOP_SHIFT & mcheli.tank.MCH_CivilianWorkshop.MASK;
   }

   private void setCivilianWorkshop(int packed) {
      if(this.worldObj.isRemote) return;
      int previous = this.getSynchronizedCommonStatus();
      int mask = mcheli.tank.MCH_CivilianWorkshop.MASK << CIVILIAN_WORKSHOP_SHIFT;
      this.updateCommonStatus(previous, (previous & ~mask) | packed << CIVILIAN_WORKSHOP_SHIFT);
   }

   public boolean applyWorkshopChanges(EntityPlayer player, String livery, int throttleId, int edits) {
      return this.applyWorkshopChanges(player, livery, throttleId, edits, MCH_MilitaryAttachment.KEEP);
   }

   public int getMilitaryAttachmentIndex() {
      return this.getSynchronizedCommonStatus() >>> MILITARY_WORKSHOP_SHIFT;
   }

   public MCH_MilitaryAttachment getMilitaryAttachment() {
      return MCH_MilitaryAttachment.at(this.acInfo, this.getMilitaryAttachmentIndex());
   }

   public double getWorkshopWeight() {
      if(this.acInfo == null) return 0;
      MCH_MilitaryAttachment attachment = this.getMilitaryAttachment();
      return this.acInfo.weight + (attachment == null ? 0 : attachment.mass);
   }

   public float getWorkshopMobility() {
      MCH_MilitaryAttachment attachment = this.getMilitaryAttachment();
      return attachment == null ? 1.0F : attachment.mobility;
   }

   private void setMilitaryAttachmentIndex(int index) {
      if(this.worldObj.isRemote) return;
      int old = this.getSynchronizedCommonStatus();
      this.updateCommonStatus(old, (old & 0x3FFFFFFF) | (index << MILITARY_WORKSHOP_SHIFT));
   }

   private void loadMilitaryAttachment(NBTTagCompound tag) {
      this.pendingWorkshopAttachment = tag.hasKey(MILITARY_WORKSHOP_TAG, 8) ? tag.getString(MILITARY_WORKSHOP_TAG) : null;
   }

   private void writeMilitaryAttachment(NBTTagCompound tag) {
      if(this.acInfo == null || this.acInfo.workshopAttachments.isEmpty()) {
         tag.removeTag(MILITARY_WORKSHOP_TAG);
         return;
      }
      MCH_MilitaryAttachment attachment = this.getMilitaryAttachment();
      tag.setString(MILITARY_WORKSHOP_TAG, attachment == null ? MCH_MilitaryAttachment.BARE : attachment.id);
   }

   private void saveWorkshopEraToItem(NBTTagCompound tag) {
      NBTTagCompound banks = new NBTTagCompound();
      if(this.acInfo != null) for(MCH_ReactiveArmor bank : this.acInfo.reactiveArmor.values()) {
         if(!this.acInfo.isWorkshopEraBank(bank.id)) continue;
         MCH_VehicleComponent component = this.getComponent(bank.id);
         if(component != null) banks.setInteger(bank.id, component.getHP());
      }
      if(banks.hasNoTags()) tag.removeTag("MCH_WorkshopEraHP");
      else tag.setTag("MCH_WorkshopEraHP", banks);
   }

   private void restoreWorkshopEraFromItem(NBTTagCompound tag) {
      if(this.worldObj.isRemote || this.acInfo == null || this.componentHealth == null) return;
      NBTTagCompound banks = tag.getCompoundTag("MCH_WorkshopEraHP");
      for(MCH_ReactiveArmor bank : this.acInfo.reactiveArmor.values()) {
         if(!this.acInfo.isWorkshopEraBank(bank.id) || !banks.hasKey(bank.id, 99)) continue;
         MCH_VehicleComponent component = this.componentHealth.get(bank.id);
         if(component != null) this.componentHealth.setHP(this, component, banks.getInteger(bank.id));
      }
   }

   public boolean applyWorkshopChanges(EntityPlayer player, String livery, int throttleId, int edits, String attachmentId) {
      if(this.worldObj.isRemote || !this.canUseWorkshop(player)) return false;
      MCH_VehicleWorkshop.ThrottleResponse response = MCH_VehicleWorkshop.ThrottleResponse.byId(throttleId);
      MCH_BaseVehicleInfo info = this.getAcInfo();
      if(throttleId != MCH_VehicleWorkshop.KEEP_THROTTLE
            && (response == null || !MCH_VehicleWorkshop.supportsThrottle(info))) return false;
      if(!livery.isEmpty() && !MCH_VehicleWorkshop.isLiveryAvailable(info, livery)) return false;
      int attachmentIndex = this.getMilitaryAttachmentIndex();
      if(!MCH_MilitaryAttachment.KEEP.equals(attachmentId)) {
         if(info.workshopAttachments.isEmpty()) return false;
         attachmentIndex = MCH_MilitaryAttachment.index(info, attachmentId);
         if(attachmentIndex < 0 || attachmentIndex != this.getMilitaryAttachmentIndex()
               && !this.canFitMilitaryAttachment(MCH_MilitaryAttachment.at(info, attachmentIndex))) return false;
      }
      if((edits & ~mcheli.tank.MCH_CivilianWorkshop.MASK) != 0) return false;
      int packed = this.getCivilianWorkshop();
      for(mcheli.tank.MCH_CivilianWorkshop.Slot slot : mcheli.tank.MCH_CivilianWorkshop.SLOTS) {
         int value = slot.value(edits);
         if(value == 3) continue;
         if(value > slot.limit(info)) return false;
         packed = slot.with(packed, value);
      }
      if(!livery.isEmpty()) this.setTextureName(MCH_VehicleWorkshop.withLivery(this.getTextureName(), livery));
      if(response != null) this.setWorkshopThrottle(response);
      this.setCivilianWorkshop(packed);
      this.setMilitaryAttachmentIndex(attachmentIndex);
      this.refreshMilitaryBoxes();
      return true;
   }

   private boolean canFitMilitaryAttachment(MCH_MilitaryAttachment attachment) {
      if(this.hasRemoteControlOccupants() || this.getTowChainEntity() != null || this.getControlOperator() != null
            || this.motionX * this.motionX + this.motionY * this.motionY + this.motionZ * this.motionZ > 0.0025D) return false;
      if(attachment == null) return true;
      List<MCH_BoundingBox> boxes = new ArrayList<>(attachment.boxes);
      for(MCH_BoundingBox bank : this.acInfo.componentBoxes) if(attachment.hasBank(bank.componentId)) boxes.add(bank);
      for(MCH_BoundingBox definition : boxes) {
         MCH_BoundingBox box = definition.copy();
         box.updatePosition(this.posX, this.posY, this.posZ, this.getRotYaw(), this.getRotPitch(), this.getRotRoll());
         List<AxisAlignedBB> collisions = new ArrayList<>();
         this.addBlockCollisionsToList(box.boundingBox, collisions);
         for(AxisAlignedBB obstruction : collisions) if(box.intersectsWith(obstruction)) return false;
         if(!this.worldObj.checkNoEntityCollision(box.boundingBox, this)) return false;
      }
      return true;
   }

   public double getThrottle() {
      return 0.05D * (double)this.getDataWatcher().getWatchableObjectInt(29);
   }

   public void setThrottle(double t) {
      int n = (int)(t * 20.0D);
      if(n == 0 && t > 0.0D) {
         n = 1;
      }

      this.getDataWatcher().updateObject(29, Integer.valueOf(n));
   }

   public int getMaxHP() {
      return this.getAcInfo() != null?this.getAcInfo().maxHp:100;
   }

   public int getMaxWheelDamage() {
      return this.getAcInfo() != null?this.getAcInfo().maxWheelDMG:20;
   }


   public int getHP() {
      return Math.max(this.getMaxHP() - this.getDamageTaken(), 0);
   }

   public void setDamageTaken(int par1) {
      if(par1 < 0) {
         par1 = 0;
      }

      //if(this instanceof wheelBoundingBox) {
      //   causewheeldamage;
      //}

      //incompatible types

      if(par1 > this.getMaxHP()) {
         par1 = this.getMaxHP();
      }

      this.getDataWatcher().updateObject(19, Integer.valueOf(par1));
   }

   // TileEntitySearchlight.java
   public class TileEntitySearchlight extends TileEntity {
      private int ownerEntityId = -1;
      private long lastSeen = 0L;
      // small threshold (in ticks) - tune as needed (1-5)
      private static final long MAX_TICK_GAP = 5L;

      public void setOwner(int entityId) {
         this.ownerEntityId = entityId;
         this.lastSeen = worldObj.getTotalWorldTime();
         markDirty();
      }

      public void refreshLastSeen() {
         this.lastSeen = worldObj.getTotalWorldTime();
         markDirty();
      }

      @Override
      public void updateEntity() {
         if (worldObj.isRemote) return;

         long now = worldObj.getTotalWorldTime();

         // If owner exists and alive, keep the block
         if (ownerEntityId != -1) {
            Entity owner = worldObj.getEntityByID(ownerEntityId);
            if (owner != null && !owner.isDead) {
               // owner alive: nothing to do
               return;
            }
         }

         // If owner not present or dead, remove after grace period
         if (now - lastSeen > MAX_TICK_GAP) {
            worldObj.setBlockToAir(xCoord, yCoord, zCoord);
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
            worldObj.updateLightByType(EnumSkyBlock.Block, xCoord, yCoord, zCoord);
         }
      }

      @Override
      public void readFromNBT(NBTTagCompound nbt) {
         super.readFromNBT(nbt);
         ownerEntityId = nbt.getInteger("OwnerId");
         lastSeen = nbt.getLong("LastSeen");
      }

      @Override
      public void writeToNBT(NBTTagCompound nbt) {
         super.writeToNBT(nbt);
         nbt.setInteger("OwnerId", ownerEntityId);
         nbt.setLong("LastSeen", lastSeen);
      }
   }

   // BlockSearchlight.java
   public class BlockSearchlight extends BlockContainer {
      public BlockSearchlight() {
         super(Material.glass); // choose material you want
         setTickRandomly(true);
      }

      @Override
      public TileEntity createNewTileEntity(World world, int meta) {
         return new TileEntitySearchlight();
      }

      @Override
      public void breakBlock(World world, int x, int y, int z, Block oldBlock, int oldMeta) {
         // remove TE properly
         world.removeTileEntity(x, y, z);
         super.breakBlock(world, x, y, z, oldBlock, oldMeta);
      }
   }



   public int getDamageTaken() {
      return this.getDataWatcher().getWatchableObjectInt(19);
   }

   public int getWheelDamageTaken() {
      return this.getDataWatcher().getWatchableObjectInt(19);
   }

   public void destroyAircraft() {
      if(this.isDead || this.isDestroyed()) return;

      // Enter the wreck state before cleanup or drops can trigger another destruction.
      if (isTargetDrone()) {
         setDespawnCount(20 * MCH_Config.DespawnCount.prmInt / 10);
      } else {
         setDespawnCount(20 * MCH_Config.DespawnCount.prmInt);
      }

      if(!this.worldObj.isRemote) mcheli.uav.MCH_RemoteControl.release(this);
      //this.clearSearchlightBlocks();
      this.hardClearSearchlights();
      if(!this.leavesRecoverableWreck) this.spawndropitems();
      this.setSearchLight(false);
      this.switchHoveringMode(false);
      this.switchGunnerMode(false);

      for(int entity = 0; entity < this.getSeatNum() + 1; ++entity) {
         Entity e = this.getEntityBySeatId(entity);
         if(e instanceof EntityPlayer) {
            this.switchCameraMode((EntityPlayer)e, 0);
         }
      }

      if(!super.worldObj.isRemote && this.isNewUAV()) {
         notifyLinkedStationNewUavRemoved();
      }

      this.rotDestroyedPitch = super.rand.nextFloat() - 0.5F;
      this.rotDestroyedRoll = (super.rand.nextFloat() - 0.5F) * 0.5F;
      this.rotDestroyedYaw = 0.0F;



      Entity rider = this.getRiddenByEntity();
      if(rider != null) {
         // NewUAV may also carry the legacy UAV flag, so always handle it first.
         if(this.isNewUAV()) {
            if(!super.worldObj.isRemote) {
               this.returnNewUavPilotToStation(rider, "uav_destroyed");
            }
            if(rider instanceof EntityPlayer) {
               EntityPlayer player = (EntityPlayer)rider;
               player.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "Drone destroyed!"));
               player.addPotionEffect(new PotionEffect(11, 20, 50));
               player.addPotionEffect(new PotionEffect(12, 20, 0));
            }
         } else if(this.isUAV()) {
            rider.mountEntity((Entity)null);
         }
      }


      if(!super.worldObj.isRemote) {
         this.ejectSeat(this.getRiddenByEntity());
         Entity entity2 = this.getEntityBySeatId(1);
         if(entity2 != null) {
            this.ejectSeat(entity2);
         }


         //float dmg = MCH_Config.KillPassengersWhenDestroyed.prmBool ? 100000.0F : 0.001F;
         //DamageSource damageSource = DamageSource.generic; // Default damage source isgeneric
         //if (this.worldObj.difficultySetting.getDifficultyId() == 0) {
         //   // If the last attacker of this entity is a player, creates a player-based damage source
         //   if (this.lastAttackedEntity instanceof EntityPlayer) {
         //      damageSource = DamageSource.causePlayerDamage((EntityPlayer) this.lastAttackedEntity);
         //   }
         //} else {
         //   // If world difficulty is not Peaceful, creates an explosion-based damage source
         //   damageSource = DamageSource.setExplosionSource(new Explosion(this.worldObj, this.lastAttackedEntity,
         //           this.posX, this.posY, this.posZ, 1.0F));
         //}
         //// If the current entity exists, applies damage
         //if (this.riddenByEntity != null) {
         //   this.riddenByEntity.attackEntityFrom(damageSource, dmg);
         //}
         //// Iterates all seat entities and applies damage if a seat is occupied
         //for (MCH_EntitySeat seat : getSeats()) {
         //   if (seat != null && seat.riddenByEntity != null) {
         //      seat.riddenByEntity.attackEntityFrom(damageSource, dmg);
         //   }
         //}
         //nah
      }
   }

   public void spawndropitems() {
      if(this.worldObj.isRemote) return;

      //todo please just fucking kill me
      MCH_BaseVehicleInfo info = this.getAcInfo();

      if (info != null && info.recipe != null && !info.recipe.isEmpty()) {
         //TODO I think this is broken with oredicts
         // Unknown recipe object: net.minecraftforge.oredict.ShapedOreRecipe
         System.out.println("[MCH] Vehicle destroyed: attempting to drop recipe items...");

         Random rand = new Random();
         int maxTotalDrops = 3;
         int itemsDropped = 0;
         Set<Integer> usedIndexes = new HashSet<>();

         try {

            while (itemsDropped < maxTotalDrops && usedIndexes.size() < info.recipe.size()) {
               int index;
               do {
                  index = rand.nextInt(info.recipe.size());
               } while (usedIndexes.contains(index));
               usedIndexes.add(index);

               Object obj = info.recipe.get(index);
               ItemStack stack = null;

               if (obj instanceof Item) {
                  stack = new ItemStack((Item) obj, 1);
                  System.out.println("[MCH] Selected Item: " + ((Item) obj).getUnlocalizedName());
               } else if (obj instanceof Block) {
                  stack = new ItemStack((Block) obj, 1);
                  System.out.println("[MCH] Selected Block: " + ((Block) obj).getUnlocalizedName());
               } else if (obj instanceof ItemStack) {
                  stack = ((ItemStack) obj).copy();
                  stack.stackSize = 1;
                  System.out.println("[MCH] Selected ItemStack: " + stack.getUnlocalizedName());
               } else if (obj instanceof String) {
                  List<ItemStack> ores = OreDictionary.getOres((String) obj);
                  if (!ores.isEmpty()) {
                     stack = ores.get(rand.nextInt(ores.size())).copy();
                     stack.stackSize = 1;
                     System.out.println("[MCH] Selected OreDict: " + obj + " → " + stack.getUnlocalizedName());
                  } else {
                     System.out.println("[MCH] OreDict empty: " + obj);
                  }
               } else if (obj instanceof ShapedRecipes) {
                  ItemStack[] items = ((ShapedRecipes) obj).recipeItems;
                  List<ItemStack> valid = new ArrayList<ItemStack>();
                  for (ItemStack is : items) if (is != null) valid.add(is);
                  if (!valid.isEmpty()) {
                     stack = valid.get(rand.nextInt(valid.size())).copy();
                     stack.stackSize = 1;
                     System.out.println("[MCH] Selected from ShapedRecipes: " + stack.getDisplayName());
                  } else {
                     System.out.println("[MCH] ShapedRecipes had no valid items: " + obj);
                  }
               } else {
                  System.out.println("[MCH] Unknown recipe object: " + obj.getClass().getName());
               }

               if (stack != null && stack.getItem() != null) {
                  System.out.println("[MCH] Spawning drop: " + stack.getDisplayName());
                  this.worldObj.spawnEntityInWorld(new EntityItem(this.worldObj, this.posX, this.posY, this.posZ, stack));
                  itemsDropped++;
               } else {
                  System.out.println("[MCH] Failed to create ItemStack from: " + obj);
               }
            }
         } catch (Exception ex) {
            System.out.println("[MCH] Error while dropping recipe items: " + ex.getMessage());
            ex.printStackTrace();
         }

      } else {
         System.out.println("[MCH] No recipe found for this vehicle.");
      }
   }

   public boolean isDestroyed() {
      return this.getDespawnCount() > 0;
   }

   public int getDespawnCount() {
      return this.despawnCount;
   }

   public void setDespawnCount(int despawnCount) {
      this.despawnCount = despawnCount;
   }

   public boolean isEntityRadarMounted() {
      return this.hasRadar();
   }

   public boolean hasRadar() { return this.getAcInfo() != null && this.getAcInfo().hasRadar(); }

   public boolean isRadarActive() { return this.hasRadar() && this.getCommonStatus(CMN_ID_ACTIVE_RADAR); }

   public void setRadarActive(boolean active) {
      boolean enabled = active && this.hasRadar();
      boolean wasEnabled = this.getCommonStatus(CMN_ID_ACTIVE_RADAR);
      this.setCommonStatus(CMN_ID_ACTIVE_RADAR, enabled);
      if(wasEnabled && !enabled) this.initRadar();
   }

   public boolean toggleRadar(EntityPlayer player) {
      if(this.worldObj.isRemote || !this.hasRadar() || !this.isPilot(player)) return false;
      this.setRadarActive(!this.isRadarActive());
      player.addChatMessage(new ChatComponentTranslation(this.isRadarActive() ? "mcheli.radar.on" : "mcheli.radar.off"));
      return true;
   }

   public boolean canFloatWater() {
      return this.getAcInfo() != null && this.getAcInfo().isFloat && !this.isDestroyed();
   }

   @SideOnly(Side.CLIENT)
   public int getBrightnessForRender(float par1) {
      if(this.haveSearchLight() && this.isSearchLightON()) {
         return 15728880;
      } else {
         int i = MathHelper.floor_double(super.posX);
         int j = MathHelper.floor_double(super.posZ);
         if(super.worldObj.blockExists(i, 0, j)) {
            double d0 = (super.boundingBox.maxY - super.boundingBox.minY) * 0.66D;
            float fo = this.getAcInfo() != null?this.getAcInfo().submergedDamageHeight:0.0F;
            if(this.canFloatWater()) {
               fo = this.getAcInfo().floatOffset;
               if(fo < 0.0F) {
                  fo = -fo;
               }

               ++fo;
            }

            int k = MathHelper.floor_double(super.posY + (double)fo - (double)super.yOffset + d0);
            int val = super.worldObj.getLightBrightnessForSkyBlocks(i, k, j, 0);
            int low = val & '\uffff';
            int high = val >> 16 & '\uffff';
            if(high < this.brightnessHigh) {
               if(this.brightnessHigh > 0 && this.getCountOnUpdate() % 2 == 0) {
                  --this.brightnessHigh;
               }
            } else if(high > this.brightnessHigh) {
               this.brightnessHigh += 4;
               if(this.brightnessHigh > 240) {
                  this.brightnessHigh = 240;
               }
            }

            return this.brightnessHigh << 16 | low;
         } else {
            return 0;
         }
      }
   }

   public MCH_BaseVehicleInfo.CameraPosition getCameraPosInfo() {
      if(this.getAcInfo() == null) {
         return null;
      } else {
         return getCameraPosInfo(MCH_Lib.getClientPlayer());
      }
   }

   public MCH_BaseVehicleInfo.CameraPosition getCameraPosInfo(Entity player) {
      if(this.getAcInfo() == null || this.getAcInfo().cameraPosition.isEmpty()) return null;
      {
         int sid = this.getSeatIdByEntity(player);
         return sid == 0 && this.canSwitchCameraPos() && this.getCameraId() > 0 && this.getCameraId() < this.getAcInfo().cameraPosition.size()?(MCH_BaseVehicleInfo.CameraPosition)this.getAcInfo().cameraPosition.get(this.getCameraId()):(sid > 0 && sid < this.getSeatsInfo().length && this.getSeatsInfo()[sid].invCamPos?this.getSeatsInfo()[sid].getCamPos():(MCH_BaseVehicleInfo.CameraPosition)this.getAcInfo().cameraPosition.get(0));
      }
   }

   public int getCameraId() {
      return this.cameraId;
   }

   public boolean hasOpticViews() {
      return this.getAcInfo() != null && !this.getAcInfo().opticViews.isEmpty();
   }

   public MCH_VehicleComponent getActiveOptic(Entity viewer) {
      if(!this.hasOpticViews()) return null;
      int seat = this.getSeatIdByEntity(viewer);
      if(seat < 0) return null;
      MCH_EntityTvMissile missile = this.getTVMissile();
      if(missile != null && missile.shootingEntity == viewer
            && (this.isCameraView(viewer) || this.isAlwaysCameraView() || seat == 0 && this.getCameraId() > 0)) return null;
      int camera = seat == 0 && this.getCameraId() > 0 && this.getCameraId() < this.getCameraPosNum()
            ? this.getCameraId() : 0;
      MCH_BaseVehicleInfo.WeaponSet weapon = this.getAcInfo().getWeaponSetById(this.getCurrentWeaponID(viewer));
      String component = MCH_OpticView.resolve(this.getAcInfo().opticViews, seat, camera, weapon == null ? null : weapon.name);
      return component == null ? null : this.getComponent(component);
   }

   public boolean isOpticViewBlocked(Entity viewer) {
      MCH_VehicleComponent optic = this.getActiveOptic(viewer);
      return optic != null && optic.getState() == MCH_VehicleComponent.State.DESTROYED;
   }

   /** Apply the operator's selected view before validating a vision-mode request. */
   public void applyCameraControl(EntityPlayer player, MCH_PacketPlayerControlBase control) {
      int cameraId = control.opticCameraId;
      if(cameraId >= 0 && this.hasOpticViews() && this.isPilot(player) && cameraId < this.getCameraPosNum()) {
         this.setCameraId(cameraId);
      }
      if(control.switchCameraMode > 0) this.switchCameraMode(player, control.switchCameraMode - 1);
   }

   public void setCameraId(int cameraId) {
      MCH_Lib.DbgLog(true, "MCH_EntityBaseVehicle.setCameraId %d -> %d", new Object[]{Integer.valueOf(this.cameraId), Integer.valueOf(cameraId)});
      this.cameraId = cameraId;
   }

   public boolean canSwitchCameraPos() {
      return this.getCameraPosNum() >= 2;
   }

   public int getCameraPosNum() {
      return this.getAcInfo() != null?this.getAcInfo().cameraPosition.size():1;
   }

   public void onAcInfoReloaded() {
      if(this.getAcInfo() != null) {
         if(!this.hasRadar()) this.setRadarActive(false);
         this.setSize(this.getAcInfo().bodyWidth, this.getAcInfo().bodyHeight);
         this.aps.configure(this.getAcInfo().apsUseTime, this.getAcInfo().apsWaitTime,
                 this.getAcInfo().apsRange, this.getAcInfo().apsAmmo);
      }
   }

   public void writeSpawnData(ByteBuf buffer) {
      if(this.getAcInfo() != null) {
         buffer.writeFloat(this.getAcInfo().bodyHeight);
         buffer.writeFloat(this.getAcInfo().bodyWidth);
         buffer.writeFloat(this.getAcInfo().thirdPersonDist);
         byte[] name = getTypeName().getBytes(StandardCharsets.UTF_8);
         buffer.writeShort(name.length);
         buffer.writeBytes(name);
      } else {
         buffer.writeFloat(super.height);
         buffer.writeFloat(super.width);
         buffer.writeFloat(4.0F);
         buffer.writeShort(0);
      }

      byte[] commonId = this.getCommonUniqueId().getBytes(StandardCharsets.UTF_8);
      buffer.writeShort(commonId.length);
      buffer.writeBytes(commonId);
      buffer.writeByte(this.aps.getState().ordinal());
      buffer.writeBoolean(this.aps.isArmed());
      buffer.writeInt(this.aps.getAmmoRemaining());
      buffer.writeInt(this.aps.getArmingTimer());
      buffer.writeInt(this.aps.getReloadTimer());
      writePaintToBuffer(buffer, this.paintDesign);
   }

   public void readSpawnData(ByteBuf additionalData) {
      try {
         float e = additionalData.readFloat();
         float width = additionalData.readFloat();
         this.thirdPersonDist = additionalData.readFloat();
         this.setSize(width, e);
         int len = additionalData.readShort();
         if (len > 0) {
            byte[] dst = new byte[len];
            additionalData.readBytes(dst);
            changeType(new String(dst, StandardCharsets.UTF_8));
         }
         int commonIdLength = additionalData.readUnsignedShort();
         if(commonIdLength > 0) {
            byte[] commonId = new byte[commonIdLength];
            additionalData.readBytes(commonId);
            this.setCommonUniqueId(new String(commonId, StandardCharsets.UTF_8));
         }
         this.aps.applyClientState(additionalData.readByte(), additionalData.readBoolean(),
                 additionalData.readInt(), additionalData.readInt(), additionalData.readInt());
         this.paintDesign = readPaintFromBuffer(additionalData);
      } catch (Exception exception) {
         exception.printStackTrace();
      }

   }

   @Override
   public boolean writeToNBTOptional(NBTTagCompound nbt) {
      if(this.isTrailerCargo()) return super.writeMountToNBT(nbt);
      return mcheli.compat.MCH_GroundVehicleApi.hasIndependentRider(this) ? this.writeMountToNBT(nbt) : super.writeToNBTOptional(nbt);
   }

   @Override
   public boolean writeMountToNBT(NBTTagCompound nbt) {
      return !this.isTrailerCargo() && super.writeMountToNBT(nbt);
   }

   protected void readEntityFromNBT(NBTTagCompound nbt) {
      MCH_Lib.DbgLog(super.worldObj, "[MCH-STATE][NBT-READ-BEGIN] entity=%s nbtType=%s nbtCommonId=%s rackParent=%s rackSeat=%d",
              new Object[]{this.debugEntity(this), nbt.getString("TypeName"), nbt.getString("AircraftUniqueId"),
                      nbt.getString("MCH_RackParentUniqueId"), Integer.valueOf(nbt.hasKey("MCH_RackSeatId")?nbt.getInteger("MCH_RackSeatId"):-1)});
      this.setDespawnCount(nbt.getInteger("AcDespawnCount"));
      this.leavesRecoverableWreck = nbt.getBoolean("MCH_LeavesRecoverableWreck");
      this.damageSinceDestroyed = nbt.getInteger("MCH_DamageSinceDestroyed");
      this.setCommonStatus(CMN_ID_CATASTROPHIC_DESTRUCTION, nbt.getBoolean("MCH_CatastrophicDestruction"));
      this.setTextureName(nbt.getString("TextureName"));
      this.setWorkshopThrottle(MCH_VehicleWorkshop.readThrottle(nbt));
      this.setCivilianWorkshop(mcheli.tank.MCH_CivilianWorkshop.read(nbt));
      this.loadMilitaryAttachment(nbt);
      this.paintDesign = MCH_VehiclePaint.read(nbt.getCompoundTag(MCH_VehiclePaint.TAG_PAINT));
      this.setCommonUniqueId(nbt.getString("AircraftUniqueId"));
      this.setRotRoll(nbt.getFloat("AcRoll"));
      this.prevRotationRoll = this.getRotRoll();
      this.prevLastRiderYaw = this.lastRiderYaw = nbt.getFloat("AcLastRYaw");
      this.prevLastRiderPitch = this.lastRiderPitch = nbt.getFloat("AcLastRPitch");
      this.setPartStatus(nbt.getInteger("PartStatus"));
      this.setTypeName(nbt.getString("TypeName"));
      if(MCH_VehicleComponentHealth.hasSavedHealth(nbt)) {
         if(this.componentHealth == null) this.componentHealth = new MCH_VehicleComponentHealth();
         this.componentHealth.read(nbt);
         this.configureComponents(this.acInfo);
      }
      super.readEntityFromNBT(nbt);
      boolean savedRadarActive = nbt.hasKey("MCH_RadarActive") ? nbt.getBoolean("MCH_RadarActive") : true;
      if(this.getAcInfo() != null) {
         this.setRadarActive(savedRadarActive);
      } else {
         this.pendingRadarActive = Boolean.valueOf(savedRadarActive);
      }
      this.getGuiInventory().readEntityFromNBT(nbt);
      this.setCommandForce(nbt.getString("AcCommand"));
      this.setFuel(nbt.getInteger("AcFuel"));
      this.serviceFuel = Math.max(0L, nbt.getLong("MCH_ServiceFuel"));
      setGunnerStatus(nbt.getBoolean("AcGunnerStatus"));
      int[] wa_list = nbt.getIntArray("AcWeaponsAmmo");
      if(this.getAcInfo() != null) {
         this.aps.configure(this.getAcInfo().apsUseTime, this.getAcInfo().apsWaitTime,
                 this.getAcInfo().apsRange, this.getAcInfo().apsAmmo);
         this.aps.loadAmmo(nbt.hasKey("AcAPSAmmo") ? nbt.getInteger("AcAPSAmmo") : this.getAcInfo().apsAmmo);
      }

      for(int i = 0; i < wa_list.length; ++i) {
         this.getWeapon(i).setRestAllAmmoNum(wa_list[i]);
         this.getWeapon(i).reloadMag();
      }

      if(this.getDespawnCount() > 0) {
         this.setDamageTaken(this.getMaxHP());
      } else if(nbt.hasKey("AcDamage")) {
         this.setDamageTaken(nbt.getInteger("AcDamage"));
      }
      if(nbt.getBoolean("PendingProjectileDestruction") && this.getHP() == 0 && !this.isDestroyed()) {
         this.keepPendingProjectileDestruction();
      }

      if(this.haveSearchLight() && nbt.hasKey("SearchLight")) {
         this.setSearchLight(nbt.getBoolean("SearchLight"));
      }

      this.dismountedUserCtrl = nbt.getBoolean("AcDismounted");
      this.pendingRackParentUniqueId = nbt.getString("MCH_RackParentUniqueId");
      this.trailerCargo = nbt.getBoolean("MCH_TrailerCargo") && !this.pendingRackParentUniqueId.isEmpty();
      this.pendingRackSeatId = nbt.hasKey("MCH_RackSeatId")?nbt.getInteger("MCH_RackSeatId"):-1;
      this.pendingRackPosX = nbt.hasKey("MCH_RackPosX")?nbt.getDouble("MCH_RackPosX"):super.posX;
      this.pendingRackPosY = nbt.hasKey("MCH_RackPosY")?nbt.getDouble("MCH_RackPosY"):super.posY;
      this.pendingRackPosZ = nbt.hasKey("MCH_RackPosZ")?nbt.getDouble("MCH_RackPosZ"):super.posZ;
      this.pendingRackRestoreTicks = this.pendingRackParentUniqueId.isEmpty()?0:1200;
      this.uavPersistentUUID = parseUUID(nbt.getString("MCH_UavPersistentUUID"));
      if(this.uavPersistentUUID == null && (this.isUAV() || this.isNewUAV())) {
         this.uavPersistentUUID = this.getUniqueID();
      }
      this.uavOwnerUUID = parseUUID(nbt.getString("MCH_UavOwnerUUID"));
      this.vehicleOwnerUUID = parseUUID(nbt.getString("MCH_VehicleOwnerUUID"));
      this.droneModule = nbt.getBoolean("MCH_DroneModule");
      this.setVehicleAccessLocked(this.vehicleOwnerUUID != null && nbt.getBoolean("MCH_VehicleAccessLocked"));
      this.linkedUavStationUUID = parseUUID(nbt.getString("MCH_UavStationUUID"));
      this.linkedUavStationDimension = nbt.getInteger("MCH_UavStationDim");
      this.linkedUavStationX = nbt.getDouble("MCH_UavStationX");
      this.linkedUavStationY = nbt.getDouble("MCH_UavStationY");
      this.linkedUavStationZ = nbt.getDouble("MCH_UavStationZ");
      this.hasLinkedUavStationPosition = nbt.hasKey("MCH_HasUavStationPosition")
              ? nbt.getBoolean("MCH_HasUavStationPosition")
              : this.linkedUavStationUUID != null;
      if(!super.worldObj.isRemote && (this.isUAV() || this.isNewUAV())) {
         MCH_UavRegistry.register(this);
         if(this.uavStation != null && !this.uavStation.isDead) {
            this.uavStation.linkUav(this);
         }
      }
      this.debugVehicleState("NBT-READ-END", null);
      this.debugRackState("NBT-READ-END");
   }

   protected void writeEntityToNBT(NBTTagCompound nbt) {
      if(this.componentHealth != null) this.componentHealth.write(nbt);
      if(this.pendingProjectileDestructionUntil != 0) nbt.setBoolean("PendingProjectileDestruction", true);
      this.debugVehicleState("NBT-WRITE", null);
      this.debugRackState("NBT-WRITE");
      nbt.setString("TextureName", this.getTextureName());
      MCH_VehicleWorkshop.writeThrottle(nbt, this.getWorkshopThrottle());
      mcheli.tank.MCH_CivilianWorkshop.write(nbt, this.getCivilianWorkshop());
      this.writeMilitaryAttachment(nbt);
      if(this.paintDesign != null) nbt.setTag(MCH_VehiclePaint.TAG_PAINT, MCH_VehiclePaint.write(this.paintDesign));
      nbt.setString("AircraftUniqueId", this.getCommonUniqueId());
      nbt.setString("TypeName", this.getTypeName());
      nbt.setInteger("PartStatus", this.getPartStatus() & this.getLastPartStatusMask());
      nbt.setInteger("AcFuel", this.getFuel());
      nbt.setLong("MCH_ServiceFuel", this.serviceFuel);
      nbt.setInteger("AcDespawnCount", this.getDespawnCount());
      if(this.leavesRecoverableWreck) nbt.setBoolean("MCH_LeavesRecoverableWreck", true);
      if(this.damageSinceDestroyed > 0) nbt.setInteger("MCH_DamageSinceDestroyed", this.damageSinceDestroyed);
      if(this.isCatastrophicallyDestroyed()) nbt.setBoolean("MCH_CatastrophicDestruction", true);
      nbt.setFloat("AcRoll", this.getRotRoll());
      nbt.setBoolean("SearchLight", this.isSearchLightON());
      nbt.setBoolean("MCH_RadarActive", this.isRadarActive());
      nbt.setFloat("AcLastRYaw", this.getLastRiderYaw());
      nbt.setFloat("AcLastRPitch", this.getLastRiderPitch());
      nbt.setString("AcCommand", this.getCommand());
      if (!nbt.hasKey("AcGunnerStatus"))
         setGunnerStatus(true);
      nbt.setBoolean("AcGunnerStatus", getGunnerStatus());
      MCH_EntityBaseVehicle rackParent = this.getRackParent();
      if(this.trailerCargo) nbt.setBoolean("MCH_TrailerCargo", true);
      MCH_EntitySeat rackSeat = super.ridingEntity instanceof MCH_EntitySeat?(MCH_EntitySeat)super.ridingEntity:null;
      String rackParentUniqueId = rackParent != null?rackParent.getCommonUniqueId():(rackSeat != null?rackSeat.parentUniqueID:"");
      if(rackSeat != null && rackParentUniqueId != null && !rackParentUniqueId.isEmpty()) {
         nbt.setString("MCH_RackParentUniqueId", rackParentUniqueId);
         nbt.setInteger("MCH_RackSeatId", rackSeat.seatID);
         nbt.setDouble("MCH_RackPosX", super.posX);
         nbt.setDouble("MCH_RackPosY", super.posY);
         nbt.setDouble("MCH_RackPosZ", super.posZ);
      } else if(!this.pendingRackParentUniqueId.isEmpty() && this.pendingRackSeatId >= 0) {
         nbt.setString("MCH_RackParentUniqueId", this.pendingRackParentUniqueId);
         nbt.setInteger("MCH_RackSeatId", this.pendingRackSeatId);
         nbt.setDouble("MCH_RackPosX", this.trailerCargo ? super.posX : this.pendingRackPosX);
         nbt.setDouble("MCH_RackPosY", this.trailerCargo ? super.posY : this.pendingRackPosY);
         nbt.setDouble("MCH_RackPosZ", this.trailerCargo ? super.posZ : this.pendingRackPosZ);
      } else {
         nbt.setString("MCH_RackParentUniqueId", "");
         nbt.setInteger("MCH_RackSeatId", -1);
      }
      super.writeEntityToNBT(nbt);
      this.getGuiInventory().writeEntityToNBT(nbt);
      int[] wa_list = new int[this.getWeaponNum()];

      for(int i = 0; i < wa_list.length; ++i) {
         wa_list[i] = this.getWeapon(i).getRestAllAmmoNum() + this.getWeapon(i).getAmmoNum();
      }

      nbt.setTag("AcWeaponsAmmo", W_NBTTag.newTagIntArray("AcWeaponsAmmo", wa_list));
      nbt.setInteger("AcDamage", this.getDamageTaken());
      if(this.getAcInfo() != null && this.getAcInfo().apsAmmo >= 0) nbt.setInteger("AcAPSAmmo", this.aps.getAmmoRemaining());
      nbt.setBoolean("AcDismounted", this.dismountedUserCtrl);
      UUID persistentId = this.getUavPersistentUUID(false);
      if(persistentId == null && (this.isUAV() || this.isNewUAV())) {
         persistentId = this.getUniqueID();
         this.uavPersistentUUID = persistentId;
      }
      nbt.setString("MCH_UavPersistentUUID", persistentId == null ? "" : persistentId.toString());
      nbt.setString("MCH_UavOwnerUUID", this.uavOwnerUUID == null ? "" : this.uavOwnerUUID.toString());
      nbt.setString("MCH_VehicleOwnerUUID", this.vehicleOwnerUUID == null ? "" : this.vehicleOwnerUUID.toString());
      nbt.setBoolean("MCH_DroneModule", this.droneModule);
      nbt.setBoolean("MCH_VehicleAccessLocked", this.isVehicleAccessLocked());
      nbt.setString("MCH_UavStationUUID", this.linkedUavStationUUID == null ? "" : this.linkedUavStationUUID.toString());
      nbt.setInteger("MCH_UavStationDim", this.linkedUavStationDimension);
      nbt.setDouble("MCH_UavStationX", this.linkedUavStationX);
      nbt.setDouble("MCH_UavStationY", this.linkedUavStationY);
      nbt.setDouble("MCH_UavStationZ", this.linkedUavStationZ);
      nbt.setBoolean("MCH_HasUavStationPosition", this.hasLinkedUavStationPosition);
   }

   public boolean attackEntityFrom(DamageSource damageSource, float org_damage) {
      MovingObjectPosition impact = null;
      Entity projectile = damageSource.getSourceOfDamage();
      // The vanilla projectile callbacks discard their selected intersection before applying damage.
      if(!this.worldObj.isRemote && !damageSource.isExplosion() && (projectile instanceof net.minecraft.entity.projectile.EntityArrow
            || projectile instanceof net.minecraft.entity.projectile.EntityThrowable
            || projectile instanceof net.minecraft.entity.projectile.EntityFireball)) {
         Vec3 start = Vec3.createVectorHelper(projectile.posX, projectile.posY, projectile.posZ);
         Vec3 end = start.addVector(projectile.motionX, projectile.motionY, projectile.motionZ);
         MovingObjectPosition ray = this.boundingBox.expand(0.3F, 0.3F, 0.3F).calculateIntercept(start, end);
         if(ray != null) impact = MCH_BaseVehicleBoundingBox.entityHit(this, ray.hitVec, ray);
      }
      return this.attackEntityFromHit(damageSource, org_damage, impact);
   }

   public boolean attackEntityFromHit(DamageSource damageSource, float org_damage, MovingObjectPosition impact) {
      return this.attackProjectileHull(damageSource, org_damage, impact, null);
   }

   public boolean attackProjectileHull(DamageSource source, float damage, MovingObjectPosition impact,
         java.util.function.Consumer<Runnable> deferDestruction) {
      MCH_BoundingBox box = MCH_BaseVehicleBoundingBox.getHitBox(impact, this);
      return this.attackEntityFromRegion(source, damage, box, box == null ? -1 : impact.sideHit, deferDestruction, false);
   }

   public boolean attackEntityFromRegion(DamageSource damageSource, float org_damage, MCH_BoundingBox box) {
      return this.attackEntityFromRegion(damageSource, org_damage, box, -1, null, false);
   }

   protected void attackGroundCrash(DamageSource source, float damage, java.util.function.Consumer<Runnable> deferExplosion) {
      if(!this.worldObj.isRemote && !this.isDestroyed()) {
         this.attackEntityFromRegion(source, damage, null, -1, deferExplosion, true);
      }
   }

   private boolean attackEntityFromRegion(DamageSource damageSource, float org_damage, MCH_BoundingBox box, int sideHit,
         java.util.function.Consumer<Runnable> deferDestruction, boolean groundCrash) {
      this.clearPlacementMotionLock();
      Entity src = damageSource.getEntity();
      String srcName = (src == null ? "null" : src.getClass().getName());
      //System.out.println("[DBG] attackEntityFrom: dmgType=" + damageSource.getDamageType()
      //        + " src=" + srcName + " org=" + org_damage);


      //System.out.println("the damage source is " + damageSource.getDamageType());
      //System.out.println("org damage: " + org_damage);
      //System.out.println("damage taken: " + getDamageTaken());
      MCH_VehicleComponent component = box == null || box.componentId == null ? null : this.getComponent(box.componentId);
      boolean sidedTrack = component != null && component.getType() == MCH_VehicleComponent.Type.TRACK
            && MCH_VehicleComponent.isSidedTrackId(component.getId());
      float damageFactor = box == null || box.componentId != null ? 1.0F : box.getDamageFactor(sideHit);
      if(this.isEntityInvulnerable()) {
         return false;
      } else if(super.isDead) {
         return false;
      } else if(sidedTrack && (this.isDestroyed() || this.timeSinceHit > 0)) {
         return false;
      } else if(component != null && !this.isDestroyed()) {
         return this.damageComponent(damageSource, org_damage, box, component, sidedTrack, true, false, box.nowPos, null, null);
      } else if(this.timeSinceHit > 0) {
         return false;
      } else {
         String dmt = damageSource.getDamageType();
         if(dmt.equalsIgnoreCase("inFire") && !damageSource.isProjectile()) {
            return false;
         } else if(dmt.equalsIgnoreCase("cactus")) {
            return false;
         } else if(super.worldObj.isRemote) {
            return true;
         } else {

            // ===============================
            // HMG anti-tank explosion bypass
            // ===============================
            if (src != null) {
               String cls = src.getClass().getName();

               // HandmadeGuns projectile family (modular, no hard dep)
               if (cls.startsWith("handmadeguns.entity.bullets.")) {
                  if (org_damage > 0) mcheli.compat.MCH_GroundVehicleApi.reportGroundAttack(this, damageSource);
                  System.out.println("test hmg");
                  this.setDamageTaken(this.getDamageTaken() + (int)org_damage);
                  this.timeSinceHit = 1;
                  //maybe set this to 0?
                  return true;
               }
            }

            MCH_Config result = MCH_MOD.config;
            float damage = MCH_Config.applyDamageByExternal(this, damageSource, org_damage);
            if(!MCH_Multiplay.canAttackEntity(damageSource, this)) {
               return false;
            } else {
               if (damage > 0) mcheli.compat.MCH_GroundVehicleApi.reportGroundAttack(this, damageSource);
               if(dmt.equalsIgnoreCase("lava")) {
                  if (!damageSource.isProjectile()) { //attempt to check for hand made guns projectiles
                     //damage *= (float) (super.rand.nextInt(50) + 2);
                     this.setDamageTaken(this.getDamageTaken() + (int)damage);
                     //System.out.println("testing" + " damage taken:" + this.getDamageTaken());
                     //it does not work

                     //if (worldObj.getWorldTime() % 20 == 0) { // Apply damage every second (20 ticks)
                        //attackEntityFrom(DamageSource.lava, 5); //JUST WORK
                     //}
                  }
                  //damage = org_damage; that isn't a number
                  //this.setOnFireFromLava(); crashes game for some reason

                  this.timeSinceHit = 1;
               }

               if(dmt.startsWith("explosion")) {
                  this.timeSinceHit = 1;
                  this.setDamageTaken(this.getDamageTaken() + (int)damage);
                  System.out.println("testing" + " explosion damage taken:" + this.getDamageTaken());
               } else if(this.isMountedEntity(damageSource.getEntity())) {
                  return false;
               }

               //todo HMG compat
               //if(dmt.startsWith("projectile")) {
               //
               //}
               //idk what the proper thing is for just projectiles in general

               if(dmt.equalsIgnoreCase("onFire")) {
                  //fun TODO: maybe something here for HMG???
                  this.setDamageTaken(this.getDamageTaken() + (int)damage);
                  System.out.println("testing" + " fire damage taken:" + this.getDamageTaken());
                  this.timeSinceHit = 1;
               }

               boolean isCreative = false;
               boolean isSneaking = false;
               Entity entity = damageSource.getEntity();
               boolean isDamegeSourcePlayer = false;
               boolean playDamageSound = false;
               if(entity instanceof EntityPlayer) {
                  EntityPlayer cmd = (EntityPlayer)entity;
                  isCreative = cmd.capabilities.isCreativeMode;
                  isSneaking = cmd.isSneaking();
                  if(dmt.equalsIgnoreCase("player")) {
                     if(isCreative) {
                        isDamegeSourcePlayer = true;
                     } else {
                        result = MCH_MOD.config;
                        if(!MCH_Config.PreventingBroken.prmBool) {
                           result = MCH_MOD.config;
                           if(MCH_Config.BreakableOnlyPickaxe.prmBool) {
                              if(cmd.getCurrentEquippedItem() != null && cmd.getCurrentEquippedItem().getItem() instanceof ItemPickaxe) {
                                 isDamegeSourcePlayer = true;
                              }
                           } else {
                              isDamegeSourcePlayer = !this.isRidePlayer();
                           }
                        }
                     }
                  }

                  W_WorldFunc.MOD_playSoundAtEntity(this, "hit", 1.0F, 1.0F);
               } else {
                  playDamageSound = true;
               }

               if(!this.isDestroyed()) {



                  if(!isDamegeSourcePlayer) {

                     //add wheel damage

                     //if(this.getWheelDamageTaken() >= this.getMaxWheelDamage()) {
                     //   setCurrentThrottle(0);
                     //   throttleUp = false;
                     //   throttleBack = 0;
//
                     //   //this.getWheelDamageTaken() += (int)damage;
                     //   //todo add a slow repairing effect, togglable via config to be only after wrench repair
//
                     //   //&& this.attackedboundingbox is a wheel boundingbox
                     //   //todo get a way to detect if the wheel boundingbox was impacted, we go from there.
                     //}

                     MCH_BaseVehicleInfo cmd1 = this.getAcInfo();
                     if(cmd1 != null) {
                        //deranged statements below removed from above statement
                        //&& !dmt.equalsIgnoreCase("lava") && !dmt.equalsIgnoreCase("onFire")
                        damage = cmd1.applyHullArmor(damage, damageFactor, this.getReactiveArmorProtection(damageSource));
                        if(damage <= 0.0F) {
                           MCH_Lib.DbgLog(super.worldObj, "MCH_EntityBaseVehicle.attackEntityFrom:no damage=%.1f -> %.1f(factor=%.2f):%s", new Object[]{Float.valueOf(org_damage), Float.valueOf(damage), Float.valueOf(damageFactor), dmt});
                           return false;
                        }

                     }

                     MCH_Lib.DbgLog(super.worldObj, "MCH_EntityBaseVehicle.attackEntityFrom:damage=%.1f(factor=%.2f):%s", new Object[]{Float.valueOf(damage), Float.valueOf(damageFactor), dmt});
                     this.setDamageTaken(this.getDamageTaken() + (int)damage);
                  }

                  this.setBeenAttacked();
                  if(this.getDamageTaken() >= this.getMaxHP() || isDamegeSourcePlayer) {

                     //this entire block is dedicated to death

                     if(!isDamegeSourcePlayer) {
                        if(groundCrash) {
                           this.setCommonStatus(CMN_ID_CATASTROPHIC_DESTRUCTION, true);
                           this.beginDamageDestruction();
                           if(this.getAcInfo() != null && this.getAcInfo().explosionSizeByCrash > 0) {
                              deferDestruction.accept(() -> this.playCrashExplosion(0.0D));
                           }
                        } else if(deferDestruction != null) {
                           deferDestruction.accept(() -> this.finishOrdinaryDamageDestruction(damageSource));
                        } else if(this.pendingProjectileDestructionUntil == 0) {
                           this.finishOrdinaryDamageDestruction(damageSource);
                        }
                     } else {
                        if(this.getAcInfo() != null && this.getAcInfo().getItem() != null) {
                           if(isCreative) {
                              result = MCH_MOD.config;
                              if(MCH_Config.DropItemInCreativeMode.prmBool && !isSneaking) {
                                 //this.clearSearchlightBlocks();
                                 this.dropItemWithOffset(this.getAcInfo().getItem(), 1, 0.0F);
                              }

                              result = MCH_MOD.config;
                              if(!MCH_Config.DropItemInCreativeMode.prmBool && isSneaking) {
                                 //this.clearSearchlightBlocks();
                                 this.dropItemWithOffset(this.getAcInfo().getItem(), 1, 0.0F);
                              }
                           } else {
                              //this.clearSearchlightBlocks();
                              this.dropItemWithOffset(this.getAcInfo().getItem(), 1, 0.0F);
                           }
                        }

                        //no more ghost light blocks
                        if (this.haveSearchLight() && this.isSearchLightON()) {
                           //this.isSearchLightON() = false; bit flip, not boolean. can't do this!
                           //why is this a bit flip btw this mod is actual jank
                           this.clearSearchlightBlocks();
                        }
                        this.setDead(true);
                     }
                  }
               } else if(isDamegeSourcePlayer && isCreative) {
                  //this.clearSearchlightBlocks();
                  this.setDead(true);
               }

               if(playDamageSound) { //90% sure this is the logic that does:
                  // if the vehicle is occupied, we cannot pick it up
                  W_WorldFunc.MOD_playSoundAtEntity(this, "helidmg", 1.0F, 0.9F + super.rand.nextFloat() * 0.1F);
               }

               return true;
            }
         }
      }
   }

   public boolean isExploded() {
      return this.isCatastrophicallyDestroyed()
            || (this.isDestroyed() && this.damageSinceDestroyed > this.getMaxHP() / 10 + 1);
   }

   public boolean isCatastrophicallyDestroyed() {
      return this.getCommonStatus(CMN_ID_CATASTROPHIC_DESTRUCTION);
   }

   private void finishOrdinaryDamageDestruction(DamageSource source) {
      if(this.isDead || this.isDestroyed() || this.getHP() > 0) return;
      this.beginDamageDestruction();
      if("inWall".equalsIgnoreCase(source.getDamageType())) {
         this.explosionByCrash(0.0D);
         this.damageSinceDestroyed = this.getMaxHP();
      } else {
         MCH_Explosion.newExplosion(this.worldObj, null, source.getEntity(), this.posX, this.posY, this.posZ,
               2.0F, 2.0F, true, true, true, true, 5);
      }
   }

   private void beginDamageDestruction() {
      this.pendingProjectileDestructionUntil = 0;
      this.setCommonStatus(CMN_ID_PENDING_PROJECTILE_DESTRUCTION, false);
      this.clearSearchlightBlocks();
      this.setDamageTaken(this.getMaxHP());
      this.leavesRecoverableWreck = !this.isCatastrophicallyDestroyed() && !this.isTargetDrone() && this.getAcInfo() != null;
      this.destroyAircraft();
      this.timeSinceHit = 20;
      String command = this.getCommand().trim();
      if(command.startsWith("/")) command = command.substring(1);
      if(!command.isEmpty()) MCH_DummyCommandSender.execCommand(command);
   }

   private void detonateAmmoRack(DamageSource source, Vec3 position) {
      if(this.isDead || this.isDestroyed() || this.isCatastrophicallyDestroyed()) return;
      float size = this.getAcInfo().explosionSizeByCrash;
      // Mark the wreck before callbacks and blast damage can re-enter the destruction paths.
      this.setCommonStatus(CMN_ID_CATASTROPHIC_DESTRUCTION, true);
      this.beginDamageDestruction();
      if(size > 0.0F) {
         MCH_Explosion.newExplosion(this.worldObj, this, source.getEntity(), position.xCoord, position.yCoord,
               position.zCoord, size, size, true, true, true, true, 5);
      }
   }

   public void destruct() {
      Entity pilot = this.getRiddenByEntity();
      if(pilot != null) {
         if(this.isNewUAV() && !super.worldObj.isRemote) {
            this.returnNewUavPilotToStation(pilot, "uav_destructed");
         } else {
            pilot.mountEntity((Entity)null);
         }
      }
      this.setDead(true);
   }



   public EntityItem entityDropItem(ItemStack is, float par2) {
      if(is.stackSize == 0) {
         return null;
      } else {
         this.setAcDataToItem(is);
         return super.entityDropItem(is, par2);
      }
   }

   public void setAcDataToItem(ItemStack is) {
      if(!is.hasTagCompound()) {
         is.setTagCompound(new NBTTagCompound());
      }

      NBTTagCompound nbt = is.getTagCompound();
      nbt.setString("MCH_Command", this.getCommand());
      nbt.setLong("MCH_ServiceFuel", this.serviceFuel);
      MCH_Config configuration = MCH_MOD.config;
      if(MCH_Config.ItemFuel.prmBool) {
         nbt.setInteger("MCH_Fuel", this.getFuel());
      }

      configuration = MCH_MOD.config;
      if(MCH_Config.ItemDamage.prmBool) {
         is.setItemDamage(this.getDamageTaken());
      }

      nbt.setString("MCH_VehicleOwnerUUID", this.vehicleOwnerUUID == null ? "" : this.vehicleOwnerUUID.toString());
      nbt.setBoolean("MCH_VehicleAccessLocked", this.isVehicleAccessLocked());
      nbt.setBoolean("MCH_DroneModule", this.droneModule);
      MCH_VehiclePaint.write(is, this.paintDesign);
      MCH_VehicleWorkshop.writeThrottle(nbt, this.getWorkshopThrottle());
      mcheli.tank.MCH_CivilianWorkshop.write(nbt, this.getCivilianWorkshop());
      this.writeMilitaryAttachment(nbt);
      this.saveWorkshopEraToItem(nbt);
      String livery = MCH_VehicleWorkshop.baseLivery(this.getTextureName());
      if(this.getAcInfo() != null && this.getAcInfo().getConfiguredTextures().contains(livery)) {
         nbt.setString(MCH_VehicleWorkshop.ITEM_LIVERY_TAG, livery);
      } else {
         nbt.removeTag(MCH_VehicleWorkshop.ITEM_LIVERY_TAG);
      }

   }

   public void getAcDataFromItem(ItemStack is) {
      this.paintDesign = MCH_VehiclePaint.read(is);
      this.setWorkshopThrottle(MCH_VehicleWorkshop.ThrottleResponse.STOCK);
      this.setCivilianWorkshop(0);
      if(is.hasTagCompound()) {
         NBTTagCompound nbt = is.getTagCompound();
         this.loadMilitaryAttachment(nbt);
         if(this.pendingWorkshopAttachment != null && this.acInfo != null) {
            this.setMilitaryAttachmentIndex(Math.max(0, MCH_MilitaryAttachment.index(this.acInfo, this.pendingWorkshopAttachment)));
            this.pendingWorkshopAttachment = null;
            this.refreshMilitaryBoxes();
         }
         this.restoreWorkshopEraFromItem(nbt);
         this.setCivilianWorkshop(mcheli.tank.MCH_CivilianWorkshop.validated(this.getAcInfo(),
               mcheli.tank.MCH_CivilianWorkshop.read(nbt)));
         if(MCH_VehicleWorkshop.supportsThrottle(this.getAcInfo())) {
            this.setWorkshopThrottle(MCH_VehicleWorkshop.readThrottle(nbt));
         }
         String livery = nbt.getString(MCH_VehicleWorkshop.ITEM_LIVERY_TAG);
         if(this.getAcInfo() != null && MCH_VehicleWorkshop.isLiveryAvailable(this.getAcInfo(), livery)) {
            this.setTextureName(livery);
         }
         this.droneModule = nbt.getBoolean("MCH_DroneModule");
         this.setCommandForce(nbt.getString("MCH_Command"));
         this.serviceFuel = Math.max(0L, nbt.getLong("MCH_ServiceFuel"));
         MCH_Config configuration = MCH_MOD.config;
         if(MCH_Config.ItemFuel.prmBool) {
            this.setFuel(nbt.getInteger("MCH_Fuel"));
         }

         configuration = MCH_MOD.config;
         if(MCH_Config.ItemDamage.prmBool) {
            this.setDamageTaken(is.getItemDamage());
         }

      }
   }

   public MCH_VehiclePaint.Design getPaintDesign() {
      return this.paintDesign;
   }

   public void setPaintDesign(MCH_VehiclePaint.Design design) {
      this.paintDesign = design;
   }

   private static void writePaintToBuffer(ByteBuf buffer, MCH_VehiclePaint.Design design) {
      buffer.writeBoolean(design != null);
      if(design == null) return;
      buffer.writeInt(design.color);
      buffer.writeByte(design.opacity);
      writePaintString(buffer, design.camo);
      buffer.writeShort(design.parts.size());
      for(Object object : design.parts) {
         byte[] value = ((String)object).getBytes(StandardCharsets.UTF_8);
         buffer.writeByte(Math.min(64, value.length));
         buffer.writeBytes(value, 0, Math.min(64, value.length));
      }
   }

   private static MCH_VehiclePaint.Design readPaintFromBuffer(ByteBuf buffer) {
      if(!buffer.readBoolean()) return null;
      int color = buffer.readInt();
      int opacity = buffer.readUnsignedByte();
      String camo = readPaintString(buffer);
      int count = Math.min(256, buffer.readUnsignedShort());
      ArrayList parts = new ArrayList();
      for(int i = 0; i < count; ++i) {
         int length = buffer.readUnsignedByte();
         byte[] value = new byte[length];
         buffer.readBytes(value);
         parts.add(new String(value, StandardCharsets.UTF_8));
      }
      return new MCH_VehiclePaint.Design(color, opacity, parts, camo);
   }

   private static void writePaintString(ByteBuf buffer, String text) {
      byte[] value = text.getBytes(StandardCharsets.UTF_8);
      buffer.writeByte(Math.min(64, value.length));
      buffer.writeBytes(value, 0, Math.min(64, value.length));
   }

   private static String readPaintString(ByteBuf buffer) {
      int length = buffer.readUnsignedByte();
      byte[] value = new byte[length];
      buffer.readBytes(value);
      return new String(value, StandardCharsets.UTF_8);
   }

   public boolean isUseableByPlayer(EntityPlayer player) {
      return player.worldObj == this.worldObj
            && (getMountedVehicle(player) == this || super.isUseableByPlayer(player));
   }

   public void applyEntityCollision(Entity par1Entity) {
      this.clearPlacementMotionLock();
   }

   public void addVelocity(double par1, double par3, double par5) {
      this.clearPlacementMotionLock();
   }

   public void setVelocity(double par1, double par3, double par5) {
      if(this.placementMotionLocked) {
         this.clearPlacementMotionState();
         return;
      }
      this.velocityX = super.motionX = par1;
      this.velocityY = super.motionY = par3;
      this.velocityZ = super.motionZ = par5;
   }

   public void markFreshlyPlaced() {
      this.placementMotionLocked = true;
      this.clearPlacementMotionState();
   }

   public void clearPlacementMotionLock() {
      this.placementMotionLocked = false;
   }

   public boolean isPlacementMotionLocked() {
      return this.placementMotionLocked;
   }

   protected void clearPlacementMotionState() {
      super.motionX = super.motionY = super.motionZ = 0.0D;
      this.velocityX = this.velocityY = this.velocityZ = 0.0D;
      this.aircraftPosRotInc = 0;
      this.prevPosition.clear(Vec3.createVectorHelper(super.posX, super.posY, super.posZ));
   }

   public double getCachedVelocityX() {
      return this.velocityX;
   }

   public double getCachedVelocityY() {
      return this.velocityY;
   }

   public double getCachedVelocityZ() {
      return this.velocityZ;
   }

   public void onFirstUpdate() {
      if(!super.worldObj.isRemote) {
         MCH_Config configuration = MCH_MOD.config;
         this.setCommonStatus(3, MCH_Config.InfinityAmmo.prmBool);
         configuration = MCH_MOD.config;
         this.setCommonStatus(4, MCH_Config.InfinityFuel.prmBool);
      }

   }

   public void onRidePilotFirstUpdate() {
      MCH_Dismount.observeMount(this, this.getRiddenByEntity(), this, 0);
      if(!this.worldObj.isRemote && this.hasOpticViews()) this.setCameraId(0);
      if(super.worldObj.isRemote && W_Lib.isClientPlayer(this.getRiddenByEntity())) {
         this.updateClientSettings(0);
         this.setCameraId(0);
         this.initPilotWeapon();
         this.lowPassPartialTicks.clear();
         this.onInteractFirst((EntityPlayer)this.getRiddenByEntity());
      }

      Entity pilot = this.getRiddenByEntity();
      if(pilot != null) {
         pilot.rotationYaw = this.getLastRiderYaw();
         pilot.rotationPitch = this.getLastRiderPitch();
      }

      this.keepOnRideRotation = false;
      if(this.getAcInfo() != null) {
         this.switchFreeLookModeClient(this.getAcInfo().defaultFreelook);
      }

   }

   public double getCurrentThrottle() {
      return this.currentThrottle;
   }

   public void setCurrentThrottle(double throttle) {
      this.currentThrottle = throttle;
   }

   public void addCurrentThrottle(double throttle) {
      this.setCurrentThrottle(this.getCurrentThrottle() + throttle);
   }

   public double getPrevCurrentThrottle() {
      return this.prevCurrentThrottle;
   }

   public boolean canMouseRot() {
      return !super.isDead && this.getControlOperator() != null && !this.isDestroyed();
   }

   public boolean canUpdateYaw(Entity player) {
      return this.getRidingEntity() != null?false:(this.getCountOnUpdate() < 30?false:MCH_Lib.getBlockIdY(this, 3, -2) == 0);
   }

   public boolean canUpdatePitch(Entity player) {
      return this.getCountOnUpdate() < 30?false:MCH_Lib.getBlockIdY(this, 3, -2) == 0;
   }

   public boolean canUpdateRoll(Entity player) {
      return this.getRidingEntity() != null?false:(this.getCountOnUpdate() < 30?false:MCH_Lib.getBlockIdY(this, 3, -2) == 0);
   }

   public boolean isOverridePlayerYaw() {
      return !this.isFreeLookMode();
   }

   public boolean isOverridePlayerPitch() {
      return !this.isFreeLookMode();
   }

   public double getAddRotationYawLimit() {
      return this.getAcInfo() != null?40.0D * (double)this.getAcInfo().mobilityYaw:40.0D;
   }

   public double getAddRotationPitchLimit() {
      return this.getAcInfo() != null?40.0D * (double)this.getAcInfo().mobilityPitch:40.0D;
   }

   public double getAddRotationRollLimit() {
      return this.getAcInfo() != null?40.0D * (double)this.getAcInfo().mobilityRoll:40.0D;
   }

   public float getYawFactor() {
      return 1.0F;
   }

   public float getPitchFactor() {
      return 1.0F;
   }

   public float getRollFactor() {
      return 1.0F;
   }

   public abstract void onUpdateAngles(float result1);

   public float getControlRotYaw(float mouseX, float mouseY, float tick) {
      return 0.0F;
   }

   public float getControlRotPitch(float mouseX, float mouseY, float tick) {
      return 0.0F;
   }

   public float getControlRotRoll(float mouseX, float mouseY, float tick) {
      return 0.0F;
   }

   /** Vehicle families can override this to reduce pilot control authority. */
   protected float getControlAuthorityFactor() {
      return 1.0F;
   }

   /** Current simplified load factor. Generic vehicles do not run fixed-wing stress simulation. */
   public double getCurrentGForce() {
      return 1.0D;
   }

   public float getPitchAngularVelocity() {
      return 0.0F;
   }

   public float getRollAngularVelocity() {
      return 0.0F;
   }

   public float getYawAngularVelocity() {
      return 0.0F;
   }

   /** Current fixed-wing angle of attack in degrees. Non-fixed-wing vehicles report zero. */
   public double getAngleOfAttackDegrees() {
      return 0.0D;
   }

   /** Smoothed 0..1 stall severity used by debug output. Non-fixed-wing vehicles report zero. */
   public double getStallSeverity() {
      return 0.0D;
   }

   public double getSpeedStallSeverity() {
      return 0.0D;
   }

   public double getAoAStallSeverity() {
      return 0.0D;
   }

   public double getStallDemand() {
      return 0.0D;
   }

   public double getCriticalAoA() {
      return 0.0D;
   }

   public boolean isPitchBreakActive() {
      return false;
   }

   public double getLastStallPitchMoment() {
      return 0.0D;
   }

   public double getLastLiftCoefficient() {
      return 0.0D;
   }

   public boolean isStallRecovering() {
      return false;
   }

   public double getLastNoseUpPitchSuppression() {
      return 0.0D;
   }

   public double getLastUnsupportedClimbSeverity() {
      return 0.0D;
   }

   public boolean isUnsupportedClimb() {
      return false;
   }

   public boolean isLastIdleUnsupportedClimb() {
      return false;
   }

   public String getLastIdleThrottleWarning() {
      return "";
   }

   public double getLastHorizontalSpeed() {
      return 0.0D;
   }

   public String getLastLowHorizontalSpeedWarning() {
      return "";
   }

   public double getLastPitchAuthority() {
      return 1.0D;
   }

   public double getLastControlAuthority() {
      return this.getDebugControlAuthority();
   }

   /** Most recent fixed-wing drag fraction applied by the energy model. */
   public double getLastAerodynamicDrag() {
      return 0.0D;
   }

   /** Most recent fixed-wing lift-loss fraction from stall logic. */
   public double getLastLiftLoss() {
      return 0.0D;
   }

   public double getLastGravityAcceleration() {
      return 0.0D;
   }

   public double getLastLiftAcceleration() {
      return 0.0D;
   }

   public double getLastNetVerticalAcceleration() {
      return 0.0D;
   }

   public boolean isLastAirborne() {
      return !super.onGround;
   }

   public double getResolvedNewFlightGravity() {
      return 0.0D;
   }

   public boolean isUsingNewFlightGravityOverride() {
      return false;
   }

   /** Effective 0..1 control authority after stall and high-G penalties. */
   public float getDebugControlAuthority() {
      return this.getControlAuthorityFactor();
   }


   public int getFuelRemainingTicks() {
      if(this.getMaxFuel() <= 0 || this.getFuel() <= 0 || this.isInfinityFuel(this.getControlOperator(), true)) {
         return -1;
      }
      if(this.getAcInfo() == null || this.getAcInfo().fuelConsumption <= 0.0F) {
         return -1;
      }
      double throttle = MathHelper.clamp_double(Math.max(this.getNormalizedThrottle(), this.getAccessoryThrottle()), 0.0D, 1.0D);
      double burnPerSecond = Math.min(throttle * 1.4D, 1.0D) * (double)this.getAcInfo().fuelConsumption * (double)this.getFuelConsumptionFactor();
      if(burnPerSecond <= 0.01D || Double.isNaN(burnPerSecond) || Double.isInfinite(burnPerSecond)) {
         return -1;
      }
      return Math.max(0, (int)Math.round((double)this.getFuel() / burnPerSecond * 20.0D));
   }

   public int getFuelRemainingSeconds() {
      int ticks = this.getFuelRemainingTicks();
      return ticks < 0 ? -1 : Math.max(0, (int)Math.round((double)ticks / 20.0D));
   }

   /** Normalized pilot throttle for debug/HUD text. */
   public double getNormalizedThrottle() {
      return this.getCurrentThrottle();
   }

   /** New-flight combat flap state for debug/HUD text. */
   public boolean isCombatFlapsDeployed() {
      return false;
   }

   /** True when the vehicle is currently beyond its new-flight safe speed. */
   public boolean isOverspeeding() {
      return false;
   }

   /** Hook for vehicle-family-specific stress or aerodynamic updates. */
   protected void updateVehicleStress() {
   }

   protected void setAnglesLegacy(Entity player, boolean fixRot, float fixYaw, float fixPitch, float deltaX, float deltaY, float x, float y, float partialTicks) {
      //System.out.println("set angles");
      if(partialTicks < 0.03F) {
         partialTicks = 0.4F;
         //System.out.println("partial ticks = 0.4");
      }

      if(partialTicks > 0.9F) {
         partialTicks = 0.6F;
         //System.out.println("Partial ticks = 0.6");
      }

      this.lowPassPartialTicks.put(partialTicks);
      partialTicks = this.lowPassPartialTicks.getAvg();
      float ac_pitch = this.getRotPitch();
      float ac_yaw = this.getRotYaw();
      float ac_roll = this.getRotRoll();
      if(this.isFreeLookMode()) {
         y = 0.0F;
         x = 0.0F;
      }

      float yaw = 0.0F;
      float pitch = 0.0F;
      float roll = 0.0F;
      double m_add;
      if(this.canUpdateYaw(player)) {
         m_add = this.getAddRotationYawLimit();
         yaw = this.getControlRotYaw(x, y, partialTicks);
         if((double)yaw < -m_add) {
            yaw = (float)(-m_add);
         }

         if((double)yaw > m_add) {
            yaw = (float)m_add;
         }

         yaw = (float)((double)(yaw * this.getYawFactor()) * 0.06D * (double)partialTicks);
      }

      if(this.canUpdatePitch(player)) {
         m_add = this.getAddRotationPitchLimit();
         pitch = this.getControlRotPitch(x, y, partialTicks);
         if((double)pitch < -m_add) {
            pitch = (float)(-m_add);
         }

         if((double)pitch > m_add) {
            pitch = (float)m_add;
         }

         pitch = (float)((double)(-pitch * this.getPitchFactor()) * 0.06D * (double)partialTicks);
      }

      if(this.canUpdateRoll(player)) {
         m_add = this.getAddRotationRollLimit();
         roll = this.getControlRotRoll(x, y, partialTicks);
         if((double)roll < -m_add) {
            roll = (float)(-m_add);
         }

         if((double)roll > m_add) {
            roll = (float)m_add;
         }

         roll = roll * this.getRollFactor() * 0.06F * partialTicks;
      }

      MCH_Math.FMatrix m_add1 = MCH_Math.newMatrix();
      MCH_Math.MatTurnZ(m_add1, roll / 180.0F * 3.1415927F);
      MCH_Math.MatTurnX(m_add1, pitch / 180.0F * 3.1415927F);
      MCH_Math.MatTurnY(m_add1, yaw / 180.0F * 3.1415927F);
      MCH_Math.MatTurnZ(m_add1, (float)((double)(this.getRotRoll() / 180.0F) * 3.141592653589793D));
      MCH_Math.MatTurnX(m_add1, (float)((double)(this.getRotPitch() / 180.0F) * 3.141592653589793D));
      MCH_Math.MatTurnY(m_add1, (float)((double)(this.getRotYaw() / 180.0F) * 3.141592653589793D));
      MCH_Math.FVector3D v = MCH_Math.MatrixToEuler(m_add1);
      if(this.getAcInfo().limitRotation) {
         v.x = MCH_Lib.RNG(v.x, this.getAcInfo().minRotationPitch, this.getAcInfo().maxRotationPitch);
         v.z = MCH_Lib.RNG(v.z, this.getAcInfo().minRotationRoll, this.getAcInfo().maxRotationRoll);
      }

      if(v.z > 180.0F) {
         v.z -= 360.0F;
      }

      if(v.z < -180.0F) {
         v.z += 360.0F;
      }

      this.setRotYaw(v.y);
      this.setRotPitch(v.x);
      this.setRotRoll(v.z);
      this.onUpdateAngles(partialTicks);
      if(this.getAcInfo().limitRotation) {
         v.x = MCH_Lib.RNG(this.getRotPitch(), this.getAcInfo().minRotationPitch, this.getAcInfo().maxRotationPitch);
         v.z = MCH_Lib.RNG(this.getRotRoll(), this.getAcInfo().minRotationRoll, this.getAcInfo().maxRotationRoll);
         this.setRotPitch(v.x);
         this.setRotRoll(v.z);
      }

      float RV = 180.0F;
      if(MathHelper.abs(this.getRotPitch()) > 90.0F) {
         MCH_Lib.DbgLog(true, "MCH_EntityBaseVehicle.setAngles Error:Pitch=%.1f", new Object[]{Float.valueOf(this.getRotPitch())});
      }

      if(this.getRotRoll() > 180.0F) {
         this.setRotRoll(this.getRotRoll() - 360.0F);
      }

      if(this.getRotRoll() < -180.0F) {
         this.setRotRoll(this.getRotRoll() + 360.0F);
      }

      this.prevRotationRoll = this.getRotRoll();
      super.prevRotationPitch = this.getRotPitch();
      if(this.getRidingEntity() == null) {
         super.prevRotationYaw = this.getRotYaw();
      }

      if(!this.isOverridePlayerYaw() && !fixRot) {
         player.setAngles(deltaX, 0.0F);
      } else {
         if(this.getRidingEntity() == null) {
            player.prevRotationYaw = this.getRotYaw() + (fixRot?fixYaw:0.0F);
         } else {
            if(this.getRotYaw() - player.rotationYaw > 180.0F) {
               player.prevRotationYaw += 360.0F;
            }

            if(this.getRotYaw() - player.rotationYaw < -180.0F) {
               player.prevRotationYaw -= 360.0F;
            }
         }

         player.rotationYaw = this.getRotYaw() + (fixRot?fixYaw:0.0F);
      }

      if(!this.isOverridePlayerPitch() && !fixRot) {
         //System.out.println("this is when the helicopter is hovering");
         player.setAngles(0.0F, deltaY);
      } else {
         //System.out.println("God's unholy retribution");
         player.prevRotationPitch = this.getRotPitch() + (fixRot?fixPitch:0.0F);
         player.rotationPitch = this.getRotPitch() + (fixRot?fixPitch:0.0F);
      }

      if(this.getRidingEntity() == null && ac_yaw != this.getRotYaw() || ac_pitch != this.getRotPitch() || ac_roll != this.getRotRoll()) {
         this.aircraftRotChanged = true;
         //System.out.println("aircraft rot changed");
      }

   }

   protected boolean useNewMobilitySystem() {
      return this.getAcInfo() != null && this.getAcInfo().useNewMobilitySystem;
   }

   protected float decayMobilityValue(float value, float factor, float partialTicks) {
      return this.useNewMobilitySystem() ? MCH_FlightModel.decayPerTick(value, factor, partialTicks) : value * factor;
   }

   public void setAngles(Entity player, boolean fixRot, float fixYaw, float fixPitch, float deltaX, float deltaY, float x, float y, float partialTicks) {
      if(!this.useNewMobilitySystem()) {
         this.setAnglesLegacy(player, fixRot, fixYaw, fixPitch, deltaX, deltaY, x, y, partialTicks);
         return;
      }

      // Render tick callbacks pass a fraction of a Minecraft tick. Treat that
      // value only as elapsed simulation time; never clamp tiny high-FPS frames
      // to a large fixed value or smooth it with previous render frames.
      partialTicks = MCH_FlightModel.getBoundedTickDelta(partialTicks);
      float ac_pitch = this.getRotPitch();
      float ac_yaw = this.getRotYaw();
      float ac_roll = this.getRotRoll();
      if(this.isFreeLookMode()) {
         y = 0.0F;
         x = 0.0F;
      }

      float yaw = 0.0F;
      float pitch = 0.0F;
      float roll = 0.0F;
      double m_add;
      if(this.canUpdateYaw(player)) {
         m_add = this.getAddRotationYawLimit();
         yaw = this.getControlRotYaw(x, y, partialTicks);
         if((double)yaw < -m_add) {
            yaw = (float)(-m_add);
         }

         if((double)yaw > m_add) {
            yaw = (float)m_add;
         }

         yaw = (float)((double)(yaw * this.getYawFactor()) * 0.06D);
      }

      if(this.canUpdatePitch(player)) {
         m_add = this.getAddRotationPitchLimit();
         pitch = this.getControlRotPitch(x, y, partialTicks);
         if((double)pitch < -m_add) {
            pitch = (float)(-m_add);
         }

         if((double)pitch > m_add) {
            pitch = (float)m_add;
         }

         pitch = (float)((double)(-pitch * this.getPitchFactor()) * 0.06D);
      }

      if(this.canUpdateRoll(player)) {
         m_add = this.getAddRotationRollLimit();
         roll = this.getControlRotRoll(x, y, partialTicks);
         if((double)roll < -m_add) {
            roll = (float)(-m_add);
         }

         if((double)roll > m_add) {
            roll = (float)m_add;
         }

         roll = roll * this.getRollFactor() * 0.06F;
      }

      float controlAuthority = this.getControlAuthorityFactor();
      pitch *= controlAuthority;
      roll *= controlAuthority;
      yaw *= controlAuthority;

      MCH_Math.FMatrix m_add1 = MCH_Math.newMatrix();
      MCH_Math.MatTurnZ(m_add1, roll / 180.0F * 3.1415927F);
      MCH_Math.MatTurnX(m_add1, pitch / 180.0F * 3.1415927F);
      MCH_Math.MatTurnY(m_add1, yaw / 180.0F * 3.1415927F);
      MCH_Math.MatTurnZ(m_add1, (float)((double)(this.getRotRoll() / 180.0F) * 3.141592653589793D));
      MCH_Math.MatTurnX(m_add1, (float)((double)(this.getRotPitch() / 180.0F) * 3.141592653589793D));
      MCH_Math.MatTurnY(m_add1, (float)((double)(this.getRotYaw() / 180.0F) * 3.141592653589793D));
      MCH_Math.FVector3D v = MCH_Math.MatrixToEuler(m_add1);
      if(this.getAcInfo().limitRotation) {
         v.x = MCH_Lib.RNG(v.x, this.getAcInfo().minRotationPitch, this.getAcInfo().maxRotationPitch);
         v.z = MCH_Lib.RNG(v.z, this.getAcInfo().minRotationRoll, this.getAcInfo().maxRotationRoll);
      }

      if(v.z > 180.0F) {
         v.z -= 360.0F;
      }

      if(v.z < -180.0F) {
         v.z += 360.0F;
      }

      this.setRotYaw(v.y);
      this.setRotPitch(v.x);
      this.setRotRoll(v.z);
      this.onUpdateAngles(partialTicks);
      if(this.getAcInfo().limitRotation) {
         v.x = MCH_Lib.RNG(this.getRotPitch(), this.getAcInfo().minRotationPitch, this.getAcInfo().maxRotationPitch);
         v.z = MCH_Lib.RNG(this.getRotRoll(), this.getAcInfo().minRotationRoll, this.getAcInfo().maxRotationRoll);
         this.setRotPitch(v.x);
         this.setRotRoll(v.z);
      }

      float RV = 180.0F;
      if(MathHelper.abs(this.getRotPitch()) > 90.0F) {
         MCH_Lib.DbgLog(true, "MCH_EntityBaseVehicle.setAngles Error:Pitch=%.1f", new Object[]{Float.valueOf(this.getRotPitch())});
      }

      if(this.getRotRoll() > 180.0F) {
         this.setRotRoll(this.getRotRoll() - 360.0F);
      }

      if(this.getRotRoll() < -180.0F) {
         this.setRotRoll(this.getRotRoll() + 360.0F);
      }

      this.prevRotationRoll = this.getRotRoll();
      super.prevRotationPitch = this.getRotPitch();
      if(this.getRidingEntity() == null) {
         super.prevRotationYaw = this.getRotYaw();
      }

      if(!this.isOverridePlayerYaw() && !fixRot) {
         player.setAngles(deltaX, 0.0F);
      } else {
         if(this.getRidingEntity() == null) {
            player.prevRotationYaw = this.getRotYaw() + (fixRot?fixYaw:0.0F);
         } else {
            if(this.getRotYaw() - player.rotationYaw > 180.0F) {
               player.prevRotationYaw += 360.0F;
            }

            if(this.getRotYaw() - player.rotationYaw < -180.0F) {
               player.prevRotationYaw -= 360.0F;
            }
         }

         player.rotationYaw = this.getRotYaw() + (fixRot?fixYaw:0.0F);
      }

      if(!this.isOverridePlayerPitch() && !fixRot) {
         //System.out.println("this is when the helicopter is hovering");
         player.setAngles(0.0F, deltaY);
      } else {
         //System.out.println("God's unholy retribution");
         player.prevRotationPitch = this.getRotPitch() + (fixRot?fixPitch:0.0F);
         player.rotationPitch = this.getRotPitch() + (fixRot?fixPitch:0.0F);
      }

      if(this.getRidingEntity() == null && ac_yaw != this.getRotYaw() || ac_pitch != this.getRotPitch() || ac_roll != this.getRotRoll()) {
         this.aircraftRotChanged = true;
         //System.out.println("aircraft rot changed");
      }

   }

   public boolean canSwitchSearchLight(Entity entity) {
      return this.haveSearchLight() && this.getSeatIdByEntity(entity) <= 1;
   }

   public boolean isSearchLightON() {
      //todone fix lights
      return this.getCommonStatus(6);
   }

   public void setSearchLight(boolean onoff) {
      this.setCommonStatus(6, onoff);
   }

   public boolean haveSearchLight() {
      return this.getAcInfo() != null && this.getAcInfo().searchLights.size() > 0;
   }

   //private EntityMCH_Light searchLightEntity;

   //todo improve search light stuff here
   //@Override
   //we aren't overriding anything
   public float getSearchLightValue(Entity entity) {
      if(this.haveSearchLight() && this.isSearchLightON()) {




         Iterator iteratedValueIndex = this.getAcInfo().searchLights.iterator();

         while(iteratedValueIndex.hasNext()) {
            MCH_BaseVehicleInfo.SearchLight sl = (MCH_BaseVehicleInfo.SearchLight)iteratedValueIndex.next();
            Vec3 pos = this.getTransformedPosition(sl.pos);
            double dist = entity.getDistanceSq(pos.xCoord, pos.yCoord, pos.zCoord);
            if(dist > 2.0D && dist < (double)(sl.height * sl.height + 20.0F)) {
               double cx = entity.posX - pos.xCoord;
               double cy = entity.posY - pos.yCoord;
               double cz = entity.posZ - pos.zCoord;
               double h = 0.0D;
               double v = 0.0D;
               float angle1;
               if(!sl.fixDir) {
                  Vec3 angle = MCH_Lib.RotVec3(0.0D, 0.0D, 1.0D, -this.lastSearchLightYaw + sl.yaw, -this.lastSearchLightPitch + sl.pitch, -this.getRotRoll());
                  h = (double)MCH_Lib.getPosAngle(angle.xCoord, angle.zCoord, cx, cz);
                  v = Math.atan2(cy, Math.sqrt(cx * cx + cz * cz)) * 180.0D / 3.141592653589793D;
                  v = Math.abs(v + (double)this.lastSearchLightPitch + (double)sl.pitch);
               } else {
                  angle1 = 0.0F;
                  if(sl.steering) {
                     angle1 = this.rotYawWheel * sl.stRot;
                  }

                  Vec3 value = MCH_Lib.RotVec3(0.0D, 0.0D, 1.0D, -this.getRotYaw() + sl.yaw + angle1, -this.getRotPitch() + sl.pitch, -this.getRotRoll());
                  h = (double)MCH_Lib.getPosAngle(value.xCoord, value.zCoord, cx, cz);
                  v = Math.atan2(cy, Math.sqrt(cx * cx + cz * cz)) * 180.0D / 3.141592653589793D;
                  v = Math.abs(v + (double)this.getRotPitch() + (double)sl.pitch);
               }

               angle1 = sl.angle * 3.0F;
               if(h < (double)angle1 && v < (double)angle1) {
                  float value1 = 0.0F;
                  if(h + v < (double)angle1) {
                     value1 = (float)(1440.0D * (1.0D - (h + v) / (double)angle1));
                  }

                  return value1 <= 240.0F?value1:240.0F;
               }
            }
         }
      }

      return 0.0F;
   }

   public abstract void onUpdateAircraft();

   public void onUpdate() {
      this.refreshMilitaryBoxes();
      if(!this.worldObj.isRemote && this.pendingProjectileDestructionUntil != 0
            && this.worldObj.getTotalWorldTime() > this.pendingProjectileDestructionUntil) {
         this.pendingProjectileDestructionUntil = 0;
         this.setCommonStatus(CMN_ID_PENDING_PROJECTILE_DESTRUCTION, false);
         this.finishOrdinaryDamageDestruction(DamageSource.generic);
      }
      if(super.worldObj.isRemote && this.getAcInfo() == null) {
         String typeName = this.getTypeName();
         if(typeName != null && !typeName.isEmpty()) {
            this.changeType(typeName);
         }
      }
      if(this.getCountOnUpdate() < 2) {
         this.prevPosition.clear(Vec3.createVectorHelper(super.posX, super.posY, super.posZ));
      }
      if(this.placementMotionLocked && this.getControlOperator() != null) {
         this.clearPlacementMotionLock();
      }
      if(this.placementMotionLocked && !super.worldObj.isRemote) {
         this.clearPlacementMotionState();
      }



      //if (this.haveSearchLight() && this.isSearchLightON()) {
      //   for (MCH_BaseVehicleInfo.SearchLight sl : this.getAcInfo().searchLights) {
      //      Vec3 pos = this.getTransformedPosition(sl.pos);
//
      //      int bx = (int)Math.floor(pos.xCoord);
      //      int by = (int)Math.floor(pos.yCoord);
      //      int bz = (int)Math.floor(pos.zCoord);
//
      //      Block blockAt = worldObj.getBlock(bx, by, bz);
      //      if (!(blockAt instanceof BlockLight)) {
      //         worldObj.setBlock(bx, by, bz, MCH_LightBlock.INSTANCE, 0, 2); // your custom light block
      //      }
      //   }
      //} else {
      //   // Light OFF: remove previously placed light blocks
      //   for (MCH_BaseVehicleInfo.SearchLight sl : this.getAcInfo().searchLights) {
      //      Vec3 pos = this.getTransformedPosition(sl.pos);
//
      //      int bx = (int)Math.floor(pos.xCoord);
      //      int by = (int)Math.floor(pos.yCoord);
      //      int bz = (int)Math.floor(pos.zCoord);
//
      //      Block blockAt = worldObj.getBlock(bx, by, bz);
      //      if (blockAt instanceof BlockLight) {
      //         worldObj.setBlockToAir(bx, by, bz);
      //      }
      //   }
      //}

      this.prevCurrentThrottle = this.getCurrentThrottle();
      //this.updateVehicleStress();
      //no? only planes or helis right? unless we want to add like bridge collapse for maus or some shit/mud
      // but that's AFTER planes are fully fixed
      this.updateControl();
      this.checkServerNoMove();
      this.onUpdate_RidingEntity();

      //TODO: better damage calc?

      //if (isInLava()) {
      //   // Apply lava damage at regular intervals
      //   if (worldObj.getWorldTime() % 20 == 0) { // Apply damage every second (20 ticks)
      //      attackEntityFrom(DamageSource.LAVA, lavaDamageAmount);
      //   }
      //}

      Entity e;
      int index;
      if (isDestroyed() && getCountOnUpdate() % 20 == 0) {

         //todo wait about 15-20 seconds bc fire
                for (int i = 0; i < getSeatNum() + 1; i++) {
                     Entity entity = getEntityBySeatId(i);
                     if (entity != null && (i != 0 || !isUAV() || !isNewUAV())) {
                          MCH_Config configuration = MCH_MOD.config;
                          if (MCH_Config.applyDamageVsEntity(entity, DamageSource.inFire, 1.0F) > 0.0F) {
                             //todo get and summon a random few items used in the recipe for the vehicle here
                             //this is where vehicle dies; we want people killing things to at least return some profit
                             //MCH_BaseVehicleInfo.RotPart)this.getAcInfo()
                             //MCH_BaseVehicleInfo.
                             entity.setFire(5);
                             //this.getAcInfo().recipe.


                             //item drop logic

                             //MCH_BaseVehicleInfo info = this.getAcInfo();
                             //if (info != null && info.recipe != null && !info.recipe.isEmpty()) {
                             //   System.out.println("[MCH] Vehicle destroyed: attempting to drop recipe items...");
//
                             //   Random rand = new Random();
                             //   int maxTotalDrops = 3;
                             //   int itemsDropped = 0;
                             //   Set<Integer> usedIndexes = new HashSet<>();
//
                             //   try {
//
                             //      while (itemsDropped < maxTotalDrops && usedIndexes.size() < info.recipe.size()) {
                             //         int index;
                             //         do {
                             //            index = rand.nextInt(info.recipe.size());
                             //         } while (usedIndexes.contains(index));
                             //         usedIndexes.add(index);
//
                             //         Object obj = info.recipe.get(index);
                             //         ItemStack stack = null;
//
                             //         if (obj instanceof Item) {
                             //            stack = new ItemStack((Item) obj, 1);
                             //            System.out.println("[MCH] Selected Item: " + ((Item) obj).getUnlocalizedName());
                             //         } else if (obj instanceof Block) {
                             //            stack = new ItemStack((Block) obj, 1);
                             //            System.out.println("[MCH] Selected Block: " + ((Block) obj).getUnlocalizedName());
                             //         } else if (obj instanceof ItemStack) {
                             //            stack = ((ItemStack) obj).copy();
                             //            stack.stackSize = 1;
                             //            System.out.println("[MCH] Selected ItemStack: " + stack.getUnlocalizedName());
                             //         } else if (obj instanceof String) {
                             //            List<ItemStack> ores = OreDictionary.getOres((String) obj);
                             //            if (!ores.isEmpty()) {
                             //               stack = ores.get(rand.nextInt(ores.size())).copy();
                             //               stack.stackSize = 1;
                             //               System.out.println("[MCH] Selected OreDict: " + obj + " → " + stack.getUnlocalizedName());
                             //            } else {
                             //               System.out.println("[MCH] OreDict empty: " + obj);
                             //            }
                             //         } else if (obj instanceof ShapedRecipes) {
                             //            ItemStack[] items = ((ShapedRecipes) obj).recipeItems;
                             //            List<ItemStack> valid = new ArrayList<ItemStack>();
                             //            for (ItemStack is : items) if (is != null) valid.add(is);
                             //            if (!valid.isEmpty()) {
                             //               stack = valid.get(rand.nextInt(valid.size())).copy();
                             //               stack.stackSize = 1;
                             //               System.out.println("[MCH] Selected from ShapedRecipes: " + stack.getDisplayName());
                             //            } else {
                             //               System.out.println("[MCH] ShapedRecipes had no valid items: " + obj);
                             //            }
                             //         } else {
                             //            System.out.println("[MCH] Unknown recipe object: " + obj.getClass().getName());
                             //         }
//
                             //         if (stack != null && stack.getItem() != null) {
                             //            System.out.println("[MCH] Spawning drop: " + stack.getDisplayName());
                             //            entity.worldObj.spawnEntityInWorld(new EntityItem(entity.worldObj, entity.posX, entity.posY, entity.posZ, stack));
                             //            itemsDropped++;
                             //         } else {
                             //            System.out.println("[MCH] Failed to create ItemStack from: " + obj);
                             //         }
                             //      }
                             //   } catch (Exception ex) {
                             //      System.out.println("[MCH] Error while dropping recipe items: " + ex.getMessage());
                             //      ex.printStackTrace();
                             //   }
//
                             //} else {
                             //   System.out.println("[MCH] No recipe found for this vehicle.");
                             //}
                             //todo AHHHHHHHHHHHHHHHHHHHHHHH
                             //doesnt work
                             //no wait no it does wtf it just drops a LOT of items for some reason.
                             //no wait it drops a lot of items if the vehicle is destroyed and it's a ai gunner in the seat for some reason?
                             //this makes sense because of that one time I nuked an ai gunner and like 17 more vehicles appeared
                             //in the same position as the 1 vehicle and you could get like 16 more of the vehicle or something..
                             //might just be a creative mode thing idk tho
                             //we should probably move this to the smoked out dead vehicle logic instead of the explosion logic.


                             }
                        }
                   }
              }


      //if (this.isDestroyed) { //this.isExploded()
      //
      //   }


     // if (isDestroyed() && isNewUAV()) {
     //
     // }

      if((this.aircraftRotChanged || this.aircraftRollRev) && super.worldObj.isRemote && W_Lib.isClientPlayer(this.getControlOperator())) {
         MCH_PacketIndRotation.send(this);
         this.aircraftRotChanged = false;
         this.aircraftRollRev = false;
      }

      if(!super.worldObj.isRemote && (int)this.prevRotationRoll != (int)this.getRotRoll()) {
         float angle = MathHelper.wrapAngleTo180_float(this.getRotRoll());
         this.getDataWatcher().updateObject(26, new Short((short)((int)angle)));
      }

      this.prevRotationRoll = this.getRotRoll();
      if(!super.worldObj.isRemote && this.isTargetDrone() && !this.isDestroyed() && this.getCountOnUpdate() > 200 && !this.canUseFuel()) {
         System.out.println("target uav set dead for being idle");
         this.setDamageTaken(this.getMaxHP());
         this.destroyAircraft();
         MCH_Explosion.newExplosion(super.worldObj, (Entity)null, (Entity)null, super.posX, super.posY, super.posZ, 2.0F, 2.0F, true, true, true, true, 5);
      }

      if(super.worldObj.isRemote && this.getAcInfo() != null && this.getHP() <= 0 && this.getDespawnCount() <= 0
            && !this.getCommonStatus(CMN_ID_PENDING_PROJECTILE_DESTRUCTION)) {
         this.destroyAircraft();
      }

      if(!super.worldObj.isRemote && this.getDespawnCount() > 0) {
         if(this.getDespawnCount() <= 1) {
            if(this.leavesRecoverableWreck && !this.isCatastrophicallyDestroyed() && this.getAcInfo() != null) {
               this.leavesRecoverableWreck = false;
               this.worldObj.spawnEntityInWorld(new MCH_EntityVehicleWreck(this));
            }
            this.setDead(true);
            return;
         }
         this.setDespawnCount(this.getDespawnCount() - 1);
      }

      updateSearchlightBlocks();

      super.onUpdate();
      if(this.getParts() != null) {
         Entity[] entity2 = this.getParts();
         int index2 = entity2.length;

         for(int prevOnGround = 0; prevOnGround < index2; ++prevOnGround) {
            Entity prevMotionY = entity2[prevOnGround];
            if(prevMotionY != null) {
               prevMotionY.onUpdate();
            }
         }
      }

      this.updateNoCollisionEntities();
      this.updateUAV();
      this.supplyFuel();
      this.supplyAmmoToOtherAircraft();
      this.updateFuel();
      this.repairOtherAircraft();
      if(this.modeSwitchCooldown > 0) {
         --this.modeSwitchCooldown;
      }

      if(this.lastRiddenByEntity == null && this.getRiddenByEntity() != null) {
         this.onRidePilotFirstUpdate();
      }

      if(this.countOnUpdate == 0) {
         this.onFirstUpdate();
      }

      ++this.countOnUpdate;
      if(this.countOnUpdate >= 1000000) {
         this.countOnUpdate = 1;
      }

      if(super.worldObj.isRemote) {
         this.commonStatus = this.getDataWatcher().getWatchableObjectInt(23);
      }

      super.fallDistance = 0.0F;
      if(super.riddenByEntity != null) {
         super.riddenByEntity.fallDistance = 0.0F;
      }

      if(this.missileDetector != null) {
         this.missileDetector.update();
      }

      if(this.soundUpdater != null) {
         this.soundUpdater.update();
      }

      if(this.getTowChainEntity() != null && this.getTowChainEntity().isDead) {
         this.setTowChainEntity((MCH_EntityChain)null);
      }

      this.updateSupplyAmmo();

      //MCH_Config calculatedValue = MCH_MOD.config;


      this.autoRepair();

      index = this.getFlareTick();
      this.flareDv.update();
      if(this.getAcInfo() != null && this.chaff != null) {
         this.chaff.chaffUseTime = getAcInfo().chaffUseTime;
         this.chaff.chaffWaitTime = getAcInfo().chaffWaitTime;
         this.chaff.onUpdate();
      }
      if(this.getAcInfo() != null && this.maintenance != null) {
         this.maintenance.useTime = getAcInfo().maintenanceUseTime;
         this.maintenance.waitTime = getAcInfo().maintenanceWaitTime;
         this.maintenance.onUpdate();
      }
      if(this.aps != null) {
         if(this.getAcInfo() != null) {
            this.aps.configure(getAcInfo().apsUseTime, getAcInfo().apsWaitTime, getAcInfo().apsRange, getAcInfo().apsAmmo);
         }
         this.aps.onUpdate();
      }
      if(!super.worldObj.isRemote && this.getFlareTick() == 0 && index != 0) {
         this.setCommonStatus(0, false);
      }

      e = this.getRiddenByEntity();
      if(e != null && !e.isDead && !this.isDestroyed()) {
         int aim = mcheli.compat.MCH_GroundVehicleApi.operatorAim(e);
         if (aim != mcheli.compat.MCH_GroundVehicleApi.NO_AIM) {
            this.prevLastRiderYaw = this.lastRiderYaw;
            this.prevLastRiderPitch = this.lastRiderPitch;
            this.lastRiderYaw = mcheli.compat.MCH_GroundVehicleApi.aimYaw(aim);
            this.lastRiderPitch = mcheli.compat.MCH_GroundVehicleApi.aimPitch(aim);
         } else {
            this.lastRiderYaw = e.rotationYaw;
            this.prevLastRiderYaw = e.prevRotationYaw;
            this.lastRiderPitch = e.rotationPitch;
            this.prevLastRiderPitch = e.prevRotationPitch;
         }
      } else if(this.getTowedChainEntity() != null || super.ridingEntity != null) {
         this.lastRiderYaw = super.rotationYaw;
         this.prevLastRiderYaw = super.prevRotationYaw;
         this.lastRiderPitch = super.rotationPitch;
         this.prevLastRiderPitch = super.prevRotationPitch;
      }

      this.syncLastRiderAngles();
      this.updatePartCameraRotate();
      if(!this.updatesRunningGearAfterMove()) this.updateRunningGear();
      this.updatePartLightHatch();
      this.regenerationMob();
      if(this.getRiddenByEntity() == null && this.lastRiddenByEntity != null) {
         this.unmountEntity();
      }

      this.getCalculatedExtraBoundingBoxes();

      //this.updateExtraWheelBoundingBox();

      boolean isMounted = super.onGround;
      double motionY2 = super.motionY;
      double lockedPosX = super.posX;
      double lockedPosY = super.posY;
      double lockedPosZ = super.posZ;
      mcheli.compat.MCH_GroundVehicleApi.updateCrewController(this);
      this.onUpdateAircraft();
      if(this.placementMotionLocked && this.getControlOperator() != null) {
         this.clearPlacementMotionLock();
      }
      if(this.placementMotionLocked && !super.worldObj.isRemote) {
         this.setPosition(lockedPosX, lockedPosY, lockedPosZ);
         this.clearPlacementMotionState();
      }
      this.updateRackLaunchAssist();
      if(this.getAcInfo() != null) {
         this.updateParts(this.getPartStatus());
      }

      if(this.recoilCount > 0) {
         --this.recoilCount;
      }

      if(!W_Entity.isEqual(MCH_MOD.proxy.getClientPlayer(), this.getControlOperator())) {
         this.updateRecoil(1.0F);
      }

      if(!super.worldObj.isRemote && this.isDestroyed() && !this.isExploded() && !isMounted && super.onGround && motionY2 < -0.2D) {
         this.explosionByCrash(motionY2);
         this.damageSinceDestroyed = this.getMaxHP();
         //basic crash physic system
         //todo maybe mend? change?
      }

      this.onUpdate_PartRotation();
      this.onUpdate_ParticleSmoke();
      this.updateBlowoutPanels();
      if(!this.worldObj.isRemote && MCH_Config.TestMode.prmBool && this.ticksExisted % 5 == 0
            && this.acInfo != null && this.acInfo.hasAmmoRacks()) this.publishRackDiagnostics();
      this.updateSeatsPosition(super.posX, super.posY, super.posZ, false);
      this.updateHitBoxPosition();
      this.onUpdate_CollisionGroundDamage();
      this.onUpdate_UnmountCrew();
      this.onUpdate_Repelling();
      this.checkRideRack();
      if(this.lastRidingEntity == null && this.getRidingEntity() != null) {
         this.onRideEntity(this.getRidingEntity());
      }
      if(this.updatesRunningGearAfterMove()) this.updateRunningGear();

      this.lastRiddenByEntity = this.getRiddenByEntity();
      this.lastRidingEntity = this.getRidingEntity();
      if(!super.worldObj.isRemote) {
         this.unlockIfNoRiders();
      }
      this.prevPosition.put(Vec3.createVectorHelper(super.posX, super.posY, super.posZ));
   }

   private void updateSearchlightBlocks() {
      if (worldObj.isRemote) return;

      Set<ChunkCoordinates> newLights = new HashSet<ChunkCoordinates>();

      // Only place / refresh lights if the searchlight is actually on
      if (haveSearchLight() && isSearchLightON()) {
         for (Object o : this.getAcInfo().searchLights) {
            MCH_BaseVehicleInfo.SearchLight sl = (MCH_BaseVehicleInfo.SearchLight) o;
            Vec3 p = getTransformedPosition(sl.pos);

            int bx = MathHelper.floor_double(p.xCoord);
            int by = MathHelper.floor_double(p.yCoord);
            int bz = MathHelper.floor_double(p.zCoord);

            ChunkCoordinates coord = new ChunkCoordinates(bx, by, bz);
            newLights.add(coord);

            // Place the light block if needed
            if (worldObj.isAirBlock(bx, by, bz)) {
               worldObj.setBlock(bx, by, bz, MCH_MOD.lightBlock, 0, 2);
               worldObj.markBlockForUpdate(bx, by, bz);
               worldObj.updateLightByType(EnumSkyBlock.Block, bx, by, bz);
            }

            // Immediately track it (one-shot safe)
            activeLights.add(coord);

            // Assign / refresh tile entity ownership
            TileEntity te = worldObj.getTileEntity(bx, by, bz);
            if (te instanceof TileEntitySearchlight) {
               TileEntitySearchlight slte = (TileEntitySearchlight) te;
               slte.setOwner(this.getEntityId());
               slte.refreshLastSeen();
            }
         }
      }

      // Remove lights that are no longer part of this aircraft's searchlight set
      for (ChunkCoordinates oldCoord : activeLights) {
         if (!newLights.contains(oldCoord)) {
            int x = oldCoord.posX;
            int y = oldCoord.posY;
            int z = oldCoord.posZ;

            if (worldObj.getBlock(x, y, z) == MCH_MOD.lightBlock) {
               worldObj.setBlockToAir(x, y, z);
               worldObj.markBlockForUpdate(x, y, z);
               worldObj.updateLightByType(EnumSkyBlock.Block, x, y, z);
            }
         }
      }

      // Replace active set only AFTER cleanup
      activeLights.clear();
      activeLights.addAll(newLights);
   }


   private void clearSearchlightBlocks() {
      if (worldObj.isRemote) return;

      for (ChunkCoordinates coord : activeLights) {
         int x = coord.posX;
         int y = coord.posY;
         int z = coord.posZ;

         if (worldObj.getBlock(x, y, z) == MCH_MOD.lightBlock) {
            worldObj.setBlockToAir(x, y, z);
            worldObj.markBlockForUpdate(x, y, z);
            worldObj.updateLightByType(EnumSkyBlock.Block, x, y, z);
         }
      }

      activeLights.clear();
   }

   private void hardClearSearchlights() {
      if (worldObj.isRemote) return;

      int r = 12; // search radius, adjust if needed
      int cx = MathHelper.floor_double(posX);
      int cy = MathHelper.floor_double(posY);
      int cz = MathHelper.floor_double(posZ);

      for (int x = cx - r; x <= cx + r; x++) {
         for (int y = cy - r; y <= cy + r; y++) {
            for (int z = cz - r; z <= cz + r; z++) {
               if (worldObj.getBlock(x, y, z) == MCH_MOD.lightBlock) {
                  worldObj.setBlockToAir(x, y, z);
                  worldObj.markBlockForUpdate(x, y, z);
                  worldObj.updateLightByType(EnumSkyBlock.Block, x, y, z);
               }
            }
         }
      }
   }



   private void updateNoCollisionEntities() {
      if(!super.worldObj.isRemote) {
         if(this.getCountOnUpdate() % 10 == 0) {
            Entity key1;
            for(int key = 0; key < 1 + this.getSeatNum(); ++key) {
               key1 = this.getEntityBySeatId(key);
               if(key1 != null) {
                  this.noCollisionEntities.put(key1, Integer.valueOf(8));
               }
            }

            if(this.getTowChainEntity() != null && this.getTowChainEntity().towedEntity != null) {
               this.noCollisionEntities.put(this.getTowChainEntity().towedEntity, 60);
            }

            if(this.getTowedChainEntity() != null && this.getTowedChainEntity().towEntity != null) {
               this.noCollisionEntities.put(this.getTowedChainEntity().towEntity, 60);
            }

            if(super.ridingEntity instanceof MCH_EntitySeat) {
               MCH_EntityBaseVehicle baseVehicleEntity = ((MCH_EntitySeat)super.ridingEntity).getParent();
               if(baseVehicleEntity != null) {
                  this.noCollisionEntities.put(baseVehicleEntity, 60);
               }
            } else if(super.ridingEntity != null) {
               this.noCollisionEntities.put(super.ridingEntity, 60);
            }

            Iterator iterator2 = this.noCollisionEntities.keySet().iterator();

            while(iterator2.hasNext()) {
               key1 = (Entity)iterator2.next();
               this.noCollisionEntities.put(key1, (Integer) this.noCollisionEntities.get(key1) - 1);
            }

            iterator2 = this.noCollisionEntities.values().iterator();

            while(iterator2.hasNext()) {
               if(((Integer)iterator2.next()).intValue() <= 0) {
                  iterator2.remove();
               }
            }

         }
      }
   }


   private void updateDelayedUavInventoryStore() {
      if(super.worldObj.isRemote || !this.isNewUAV()) {
         return;
      }
      Entity rider = super.riddenByEntity;
      if(rider instanceof EntityPlayerMP) {
         EntityPlayerMP player = (EntityPlayerMP)rider;
         if(MCH_UavInventory.hasStoredPilotInventory(player)) {
            return;
         }
         updateNewUavReturnPositionFromStation();
         if(hasNewUavReturnPosition()) {
            double dx = player.posX - this.linkedUavStationX;
            double dy = player.posY - this.linkedUavStationY;
            double dz = player.posZ - this.linkedUavStationZ;
            if(dx * dx + dy * dy + dz * dz > 225.0D) {
               MCH_UavInventory.storeAndClearPilotInventory(player, this.getUniqueID().toString());
               player.addChatMessage(new ChatComponentText(EnumChatFormatting.YELLOW + "You moved more than 15 blocks from the UAV station. Your inventory has been stored until drone control ends."));
               return;
            }
         }
         ++this.delayedUavInventoryTicks;
         if(this.delayedUavInventoryTicks == 1) {
            player.addChatMessage(new ChatComponentText(EnumChatFormatting.YELLOW + "You have 10 seconds left to refuel or rearm the drone before your inventory is stored."));
         } else if(this.delayedUavInventoryTicks == 100) {
            player.addChatMessage(new ChatComponentText(EnumChatFormatting.YELLOW + "You have 5 seconds left to refuel or rearm the drone before your inventory is stored."));
         } else if(this.delayedUavInventoryTicks == 200) {
            MCH_UavInventory.storeAndClearPilotInventory(player, this.getUniqueID().toString());
            player.addChatMessage(new ChatComponentText(EnumChatFormatting.YELLOW + "You have no more time left to refuel or rearm the drone. Your inventory has been stored until drone control ends."));
         }
      } else {
         this.delayedUavInventoryTicks = 0;
      }
   }

   public void updateControl() {
      if(!super.worldObj.isRemote) {
         updateDelayedUavInventoryStore();
         updateNewUavMountSynchronization();

         if(this.uavStation != null && !this.uavStation.isDead) {
            this.saveUavStationPosition(this.uavStation);
            if(this.isNewUAV()) {
               this.uavStation.updateLinkedUavPosition(this);
            }
         }

         this.setCommonStatus(7, this.moveLeft);
         this.setCommonStatus(8, this.moveRight);
         this.setCommonStatus(9, this.throttleUp);
         this.setCommonStatus(10, this.throttleDown);
      } else if(MCH_MOD.proxy.getClientPlayer() != this.getControlOperator()) {
         this.moveLeft = this.getCommonStatus(7);
         this.moveRight = this.getCommonStatus(8);
         this.throttleUp = this.getCommonStatus(9);
         this.throttleDown = this.getCommonStatus(10);
      }

   }

   private void updateNewUavMountSynchronization() {
      if(!this.isNewUAV()) {
         return;
      }
      Entity rider = super.riddenByEntity;
      if(this.newUavMountSyncTicks <= 0 && rider instanceof EntityPlayerMP
            && rider.ridingEntity == this && this.lastRiddenByEntity != rider) {
         // Rider relationships are restored separately from entity NBT. Start the same
         // synchronization window when a relog/restart restores the direct NewUAV rider.
         this.newUavMountSyncTicks = 40;
      }
      if(this.newUavMountSyncTicks <= 0) {
         return;
      }
      if(!(rider instanceof EntityPlayerMP) || rider.ridingEntity != this) {
         this.newUavMountSyncTicks = 0;
         return;
      }
      if(this.newUavMountSyncTicks % 5 == 0) {
         // The player starts at a distant station, so the first attach packet can arrive
         // before the client has begun tracking this aircraft. Repeat the authoritative
         // state after tracking catches up instead of teleporting the player ahead of mount.
         this.syncCompleteAircraftState((EntityPlayerMP)rider);
      }
      --this.newUavMountSyncTicks;
   }

   public void updateRecoil(float partialTicks) {
      if(this.recoilCount > 0 && this.recoilCount >= 12) {
         float pitch = MathHelper.cos((float)((double)(this.recoilYaw - this.getRotRoll()) * 3.141592653589793D / 180.0D));
         float roll = MathHelper.sin((float)((double)(this.recoilYaw - this.getRotRoll()) * 3.141592653589793D / 180.0D));
         float recoil = MathHelper.cos((float)((double)(this.recoilCount * 6) * 3.141592653589793D / 180.0D)) * this.recoilValue;
         this.setRotPitch(this.getRotPitch() + recoil * pitch * partialTicks);
         this.setRotRoll(this.getRotRoll() + recoil * roll * partialTicks);
      }

   }

   private void updatePartLightHatch() {
      this.prevRotLightHatch = this.rotLightHatch;
      if(this.isSearchLightON()) {
         this.rotLightHatch = (float)((double)this.rotLightHatch + 0.5D);
      } else {
         this.rotLightHatch = (float)((double)this.rotLightHatch - 0.5D);
      }

      if(this.rotLightHatch > 1.0F) {
         this.rotLightHatch = 1.0F;
      }

      if(this.rotLightHatch < 0.0F) {
         this.rotLightHatch = 0.0F;
      }

   }


   protected void updateGroundVehicleFallDamage(boolean wasOnGroundBeforeMove, double motionYBeforeGravity, double motionYBeforeMove) {
      if(super.worldObj.isRemote || this.isDestroyed()) {
         return;
      }

      double downwardAcceleration = Math.max(0.0D, motionYBeforeGravity - motionYBeforeMove);
      double gravity = this.getAcInfo() != null?Math.abs((double)(!this.isInWater()?this.getAcInfo().gravity:this.getAcInfo().gravityInWater)):0.04D;
      if(gravity < 1.0E-4D) {
         gravity = 0.04D;
      }

      if(!super.onGround) {
         if(!wasOnGroundBeforeMove && this.groundVehicleFallStartY == Double.MAX_VALUE) {
            this.groundVehicleFallStartY = super.prevPosY;
         }

         if(this.groundVehicleFallStartY == Double.MAX_VALUE) {
            this.groundVehicleFallStartY = super.posY;
         }

         this.groundVehicleMaxFallSpeed = Math.max(this.groundVehicleMaxFallSpeed, Math.max(0.0D, -motionYBeforeMove));
         this.groundVehicleMaxDownwardAcceleration = Math.max(this.groundVehicleMaxDownwardAcceleration, downwardAcceleration);
         return;
      }

      if(!wasOnGroundBeforeMove && this.groundVehicleFallStartY != Double.MAX_VALUE) {
         double dropDistance = Math.max(0.0D, this.groundVehicleFallStartY - super.posY);
         double speedDistance = this.groundVehicleMaxFallSpeed * this.groundVehicleMaxFallSpeed / (2.0D * gravity);
         double effectiveDistance = Math.max(dropDistance, speedDistance);
         if(effectiveDistance > 3.0D) {
            double healthRatio = this.getMaxHP() > 0?(double)this.getHP() / (double)this.getMaxHP():1.0D;
            double healthFactor = 1.0D + (1.0D - MathHelper.clamp_double(healthRatio, 0.0D, 1.0D)) * 0.5D;
            double gravityFactor = MathHelper.clamp_double(gravity / 0.04D, 0.5D, 2.0D);
            double accelerationFactor = MathHelper.clamp_double(this.groundVehicleMaxDownwardAcceleration / gravity, 0.75D, 2.0D);
            float damage = (float)((effectiveDistance - 3.0D) * 2.0D * healthFactor * gravityFactor * accelerationFactor);
            if(damage > 0.0F) {
               this.attackEntityFrom(DamageSource.fall, damage);
            }
         }
      }

      this.groundVehicleFallStartY = Double.MAX_VALUE;
      this.groundVehicleMaxFallSpeed = 0.0D;
      this.groundVehicleMaxDownwardAcceleration = 0.0D;
   }

   public void updateExtraBoundingBox() {
      this.markVehicleBoxCacheDirty("legacy updateExtraBoundingBox request");
      this.getCalculatedExtraBoundingBoxes();
   }

   /**
    * Returns the current calculated extra collision / hit boxes for this vehicle.
    *
    * This method returns oriented MCH_BoundingBox instances with enclosing AxisAlignedBBs
    * for vanilla broad-phase compatibility. It centralizes transform calculation and caches
    * stationary vehicles so collision, damage, and debug-render callers share the same geometry.
    */
   public MCH_BoundingBox[] getCalculatedExtraBoundingBoxes() {
      MCH_BoundingBox[] calculated = this.vehicleBoxCache.getBoxes(this);
      return this.damageBoundingBoxes == null ? calculated : this.extraBoundingBox;
   }

   MCH_BoundingBox[] getDamageBoundingBoxes() {
      this.refreshMilitaryBoxes();
      return this.damageBoundingBoxes != null ? this.damageBoundingBoxes : this.extraBoundingBox;
   }

   protected MCH_BoundingBox[] getCalculatedDamageBoundingBoxes() {
      return this.vehicleBoxCache.getBoxes(this);
   }

   /** Refresh a damage-only volume when a hit query needs its current pose. */
   protected boolean prepareDamageBox(MCH_BoundingBox box) {
      long hullRevision = this.vehicleBoxCache.getHullPoseRevision();
      if("hull".equals(box.assembly)) {
         if(box.componentId != null && box.hullPoseRevision != hullRevision) {
            box.updatePosition(this.posX, this.posY, this.posZ, this.getRotYaw(), this.getRotPitch(), this.getRotRoll());
            box.hullPoseRevision = hullRevision;
         }
         return true;
      }
      if(!this.isComponentAssemblyAttached(box.assembly)) return false;
      if(box.assembly.startsWith("turret:")) {
         MCH_TurretBoxPose pose = this.isReactiveArmor(box.componentId)
               ? this.eraTurretBoxPoses.get(box.assembly) : this.turretBoxPoses.get(box.assembly);
         pose.updateBox(this, box, hullRevision);
         return true;
      }
      long assemblyRevision = this.getComponentAssemblyRevision(box.assembly);
      if(box.hullPoseRevision != hullRevision || box.assemblyPoseRevision != assemblyRevision) {
         Vec3 origin = this.getTransformedPosition(this.transformComponentPoint(box.assembly, Vec3.createVectorHelper(0, 0, 0)));
         Vec3 axisX = this.componentAxis(box.assembly, origin, 1, 0, 0);
         Vec3 axisY = this.componentAxis(box.assembly, origin, 0, 1, 0);
         Vec3 axisZ = this.componentAxis(box.assembly, origin, 0, 0, 1);
         box.updatePosition(origin.xCoord, origin.yCoord, origin.zCoord, axisX, axisY, axisZ);
         box.hullPoseRevision = hullRevision;
         box.assemblyPoseRevision = assemblyRevision;
      }
      return true;
   }

   private Vec3 componentAxis(String assembly, Vec3 origin, double x, double y, double z) {
      Vec3 end = this.getTransformedPosition(this.transformComponentPoint(assembly, Vec3.createVectorHelper(x, y, z)));
      return Vec3.createVectorHelper(end.xCoord - origin.xCoord, end.yCoord - origin.yCoord, end.zCoord - origin.zCoord).normalize();
   }

   protected boolean isComponentAssemblyAttached(String assembly) { return true; }

   protected long getComponentAssemblyRevision(String assembly) {
      return Float.floatToIntBits(this.getLastRiderYaw() - this.getRotYaw());
   }

   protected Vec3 transformComponentPoint(String assembly, Vec3 point) {
      Vec3 pivot = this.acInfo.turretPosition;
      Vec3 relative = MCH_Lib.RotVec3(point.xCoord - pivot.xCoord, point.yCoord - pivot.yCoord,
            point.zCoord - pivot.zCoord, this.getRotYaw() - this.getLastRiderYaw(), 0.0F, 0.0F);
      return relative.addVector(pivot.xCoord, pivot.yCoord, pivot.zCoord);
   }

   /** Optional oriented primary volume; null retains the legacy axis-aligned primary. */
   public MCH_BoundingBox getPrimaryBoundingBox() {
      return null;
   }

   protected boolean usesAuthoredDamageRegions() {
      return false;
   }

   boolean hasTurretDamageBoxes() {
      return this.acInfo != null && !this.acInfo.turretBoxes.isEmpty();
   }

   /** Level chassis reference, independent of an oriented box's enclosing AABB. */
   public double getUnrotatedBodyFloor() {
      return super.posY - (double)super.yOffset + (double)super.ySize;
   }

   public void markVehicleBoxCacheDirty(String reason) {
      this.vehicleBoxCache.markDirty(reason);
   }

   //public void updateExtraWheelBoundingBox() {
   //   //wheelBoundingBox[] arr2$ = this.extrawheelboundingbox;
   //   int len2$ = arr2$.length;
//
   //   for(int i2$ = 0; i2$ < len2$; ++i2$) {
   //      wheelBoundingBox bb2 = arr2$[i2$];
   //      bb2.updatePosition(super.posX, super.posY, super.posZ, this.getRotYaw(), this.getRotPitch(), this.getRotRoll());
   //   }
//
   //}

   protected boolean updatesRunningGearAfterMove() {
      return false;
   }

   protected void updateRunningGear() {
      this.updateRunningGear(Double.NaN, 0.0F);
   }

   protected final void updateRunningGear(double forward, float yawCorrection) {
      if(!super.worldObj.isRemote || this.getAcInfo() == null) return;
      this.updatePartAnimationTravel(forward, yawCorrection);
      this.updatePartWheel();
      this.updatePartCrawlerTrack();
   }

   public void updatePartWheel() {
      if(super.worldObj.isRemote) {
         if(this.getAcInfo() != null) {
            this.prevRotWheel = this.rotWheel;
            this.prevRotYawWheel = this.rotYawWheel;
            boolean localMoveLeft = this.moveLeft;
            boolean localMoveRight = this.moveRight;

            if(localMoveLeft && !localMoveRight) {
               this.rotYawWheel += 0.1F;
               if(this.rotYawWheel > 1.0F) {
                  this.rotYawWheel = 1.0F;
               }
            } else if(!localMoveLeft && localMoveRight) {
               this.rotYawWheel -= 0.1F;
               if(this.rotYawWheel < -1.0F) {
                  this.rotYawWheel = -1.0F;
               }
            } else {
               this.rotYawWheel *= 0.9F;
            }

            this.rotWheel += (float)(this.partAnimationForwardTravel * (double)this.getAcInfo().partWheelRot);
            this.wrapWheelAngle();

         }
      }
   }

   public void updatePartCrawlerTrack() {
      if(super.worldObj.isRemote) this.advanceCrawlerTrackAnimation();
   }

   protected final void advanceCrawlerTrackAnimation() {
      if(this.getAcInfo() == null) return;
      for(int side = 0; side < 2; ++side) {
         this.prevRotTrackRoller[side] = this.rotTrackRoller[side];
         this.prevRotCrawlerTrack[side] = this.rotCrawlerTrack[side];
         this.throttleCrawlerTrack[side] =
               (float)this.getCrawlerTravel(side, this.partAnimationForwardTravel, this.partAnimationYawTravel);
         this.rotTrackRoller[side] += this.throttleCrawlerTrack[side] * this.getAcInfo().trackRollerRot;
         while(this.rotTrackRoller[side] >= 360.0F) {
            this.rotTrackRoller[side] -= 360.0F;
            this.prevRotTrackRoller[side] -= 360.0F;
         }
         while(this.rotTrackRoller[side] < 0.0F) {
            this.rotTrackRoller[side] += 360.0F;
            this.prevRotTrackRoller[side] += 360.0F;
         }

         float phase = this.rotCrawlerTrack[side] + this.getCrawlerPhaseDelta(side);
         this.rotCrawlerTrack[side] = phase - MathHelper.floor_float(phase);
      }
   }

   protected double getCrawlerTravel(int side, double forward, double yaw) {
      return forward + (side == 0 ? yaw : -yaw);
   }

   public float getCrawlerPhaseDelta(int side) {
      return -this.throttleCrawlerTrack[side];
   }

   protected final void updatePartAnimationTravel() {
      this.updatePartAnimationTravel(Double.NaN, 0.0F);
   }

   protected final void updatePartAnimationTravel(double forward, float yawCorrection) {
      if(!this.partAnimationPositionInitialized) {
         this.partAnimationPositionInitialized = true;
         this.lastPartAnimationPosX = super.posX;
         this.lastPartAnimationPosZ = super.posZ;
         this.lastPartAnimationYaw = this.getRotYaw();
         this.partAnimationForwardTravel = 0.0D;
         this.partAnimationYawTravel = 0.0D;
         return;
      }

      double dx = super.posX - this.lastPartAnimationPosX;
      double dz = super.posZ - this.lastPartAnimationPosZ;
      float yawChange = MathHelper.wrapAngleTo180_float(this.getRotYaw() - this.lastPartAnimationYaw);
      float middleYaw = this.lastPartAnimationYaw + yawChange * 0.5F;
      double yawRadians = (double)middleYaw * Math.PI / 180.0D;
      double travel = dx * -Math.sin(yawRadians) + dz * Math.cos(yawRadians);
      if(dx * dx + dz * dz < 1.0E-12D) {
         travel = 0.0D;
      }

      this.partAnimationForwardTravel = Double.isNaN(forward) ? travel : forward;
      this.partAnimationYawTravel = Math.toRadians(yawChange - yawCorrection) * this.getTrackHalfWidth();
      this.lastPartAnimationPosX = super.posX;
      this.lastPartAnimationPosZ = super.posZ;
      this.lastPartAnimationYaw = this.getRotYaw();
   }

   protected double getTrackHalfWidth() {
      double halfWidth = 0.0D;
      Iterator iteratedValueIndex = this.getAcInfo().wheels.iterator();
      while(iteratedValueIndex.hasNext()) {
         MCH_BaseVehicleInfo.Wheel wheel = (MCH_BaseVehicleInfo.Wheel)iteratedValueIndex.next();
         halfWidth = Math.max(halfWidth, Math.abs(wheel.pos.xCoord));
      }
      return halfWidth > 0.01D?halfWidth:Math.max(0.5D, (double)this.getAcInfo().bodyWidth * 0.5D);
   }

   private void wrapWheelAngle() {
      while(this.rotWheel >= 360.0F) {
         this.rotWheel -= 360.0F;
         this.prevRotWheel -= 360.0F;
      }
      while(this.rotWheel < 0.0F) {
         this.rotWheel += 360.0F;
         this.prevRotWheel += 360.0F;
      }
   }

   public void checkServerNoMove() {
      if(!super.worldObj.isRemote) {
         double moti = super.motionX * super.motionX + super.motionY * super.motionY + super.motionZ * super.motionZ;
         if(moti < 1.0E-4D) {
            if(this.serverNoMoveCount < 20) {
               ++this.serverNoMoveCount;
               if(this.serverNoMoveCount >= 20) {
                  this.serverNoMoveCount = 0;
                  if(super.worldObj instanceof WorldServer) {
                     ((WorldServer)super.worldObj).getEntityTracker().func_151247_a(this, new S12PacketEntityVelocity(this.getEntityId(), 0.0D, 0.0D, 0.0D));
                  }
               }
            }
         } else {
            this.serverNoMoveCount = 0;
         }
      }

   }

   public boolean haveRotPart() {
      return super.worldObj.isRemote && this.getAcInfo() != null && this.rotPartRotation.length > 0 && this.rotPartRotation.length == this.getAcInfo().partRotPart.size();
   }

   public void onUpdate_PartRotation() {
      if(this.haveRotPart()) {
         for(int i = 0; i < this.rotPartRotation.length; ++i) {
            this.prevRotPartRotation[i] = this.rotPartRotation[i];
            if(!this.isDestroyed() && ((MCH_BaseVehicleInfo.RotPart)this.getAcInfo().partRotPart.get(i)).rotAlways || this.getRiddenByEntity() != null) {
               this.rotPartRotation[i] += ((MCH_BaseVehicleInfo.RotPart)this.getAcInfo().partRotPart.get(i)).rotSpeed;
               if(this.rotPartRotation[i] < 0.0F) {
                  this.rotPartRotation[i] += 360.0F;
               }

               if(this.rotPartRotation[i] >= 360.0F) {
                  this.rotPartRotation[i] -= 360.0F;
               }
            }
         }
      }

   }

   public void onRideEntity(Entity ridingEntity) {}

   public int getAlt(double px, double py, double pz) {
      int i;
      for(i = 0; i < 256 && py - (double)i > 0.0D && (py - (double)i >= 256.0D || 0 == W_WorldFunc.getBlockId(super.worldObj, (int)px, (int)py - i, (int)pz)); ++i) {
         ;
      }

      return i;
   }

   public boolean canRepelling(Entity entity) {
      return this.isRepelling() && this.tickRepelling > 50;
   }

   private void onUpdate_Repelling() {
      if(this.getAcInfo() != null && this.getAcInfo().haveRepellingHook()) {
         if(this.isRepelling()) {
            int alt = this.getAlt(super.posX, super.posY, super.posZ);
            if(this.ropesLength > -50.0F && this.ropesLength > (float)(-alt)) {
               this.ropesLength = (float)((double)this.ropesLength - (super.worldObj.isRemote?0.30000001192092896D:0.25D));
            }
         } else {
            this.ropesLength = 0.0F;
         }
      }

      this.onUpdate_UnmountCrewRepelling();
   }

   private void onUpdate_UnmountCrewRepelling() {
      if(this.getAcInfo() != null) {
         if(!this.isRepelling()) {
            this.tickRepelling = 0;
         } else if(this.tickRepelling < 60) {
            ++this.tickRepelling;
         } else if(!super.worldObj.isRemote) {
            for(int ropeIdx = 0; ropeIdx < this.getAcInfo().repellingHooks.size(); ++ropeIdx) {
               MCH_BaseVehicleInfo.RepellingHook hook = (MCH_BaseVehicleInfo.RepellingHook)this.getAcInfo().repellingHooks.get(ropeIdx);
               if(this.getCountOnUpdate() % hook.interval == 0) {
                  for(int i = 1; i < this.getSeatNum(); ++i) {
                     MCH_EntitySeat seat = this.getSeat(i);
                     if(seat != null && seat.riddenByEntity != null && !W_EntityPlayer.isPlayer(seat.riddenByEntity) && !(this.getSeatInfo(i + 1) instanceof MCH_SeatRackInfo) && !(seat.riddenByEntity instanceof MCH_EntityGunner)) {
                        //todo entity gunner hmg style ai
                        Entity entity = seat.riddenByEntity;
                        Vec3 dropPos = this.getTransformedPosition(hook.pos, (Vec3)this.prevPosition.oldest());
                        seat.posX = dropPos.xCoord;
                        seat.posY = dropPos.yCoord - 2.0D;
                        seat.posZ = dropPos.zCoord;
                        entity.mountEntity((Entity)null);
                        this.unmountEntityRepelling(entity, dropPos, ropeIdx);
                        this.lastUsedRopeIndex = ropeIdx;
                        break;
                     }
                  }
               }
            }

         }
      }
   }

   public void unmountEntityRepelling(Entity entity, Vec3 dropPos, int ropeIdx) {
      entity.posX = dropPos.xCoord;
      entity.posY = dropPos.yCoord - 2.0D;
      entity.posZ = dropPos.zCoord;
      MCH_EntityHide hideEntity = new MCH_EntityHide(super.worldObj, entity.posX, entity.posY, entity.posZ);
      hideEntity.setParent(this, entity, ropeIdx);
      hideEntity.motionX = entity.motionX = 0.0D;
      hideEntity.motionY = entity.motionY = 0.0D;
      hideEntity.motionZ = entity.motionZ = 0.0D;
      hideEntity.fallDistance = entity.fallDistance = 0.0F;
      super.worldObj.spawnEntityInWorld(hideEntity);
   }

   private void onUpdate_UnmountCrew() {
      if(this.getAcInfo() != null) {
         if(this.isParachuting) {
            if(MCH_Lib.getBlockIdY(this, 3, -10) != 0) {
               this.stopUnmountCrew();
            } else if((!this.haveHatch() || this.getHatchRotation() > 89.0F) && this.getCountOnUpdate() % this.getAcInfo().mobDropOption.interval == 0 && !this.unmountCrew(true)) {
               this.stopUnmountCrew();
            }
         }

      }
   }

   public void unmountAircraft() {
      //if this is a newUAV go back to the station pos.
      Vec3 v = Vec3.createVectorHelper(super.posX, super.posY, super.posZ);
      float yaw = this.getRotYaw();
      float pitch = this.getRotPitch();
      MCH_EntityBaseVehicle rackParent = null;
      MCH_SeatRackInfo rackInfo = null;
      if(super.ridingEntity instanceof MCH_EntitySeat) {
         MCH_EntityBaseVehicle ac = ((MCH_EntitySeat)super.ridingEntity).getParent();
         MCH_SeatInfo seatInfo = ac != null?ac.getSeatInfo(this):null;
         if(seatInfo instanceof MCH_SeatRackInfo) {
            rackParent = ac;
            rackInfo = (MCH_SeatRackInfo)seatInfo;
            Vec3 rackUnmountPosition = ac.getRackUnmountPosition(rackInfo);
            if(rackUnmountPosition != null) {
               v = rackUnmountPosition;
               yaw = ac.getRotYaw() + rackInfo.fixYaw;
               pitch = rackInfo.fixPitch;
            } else {
               v = ac.getTransformedPosition(rackInfo.getEntryPos());
            }
         }
      } else if(super.ridingEntity instanceof EntityMinecartEmpty) {
         this.dismountedUserCtrl = true;
      }

      if (this.isNewUAV()) {
         System.out.println("unmountaircraft method working");
         this.mountEntity((Entity) null);
         //TODO GET UAV STATION POSITION HERE
         //this.setLocationAndAngles(getUavStation().uav);
      } else {
         this.setLocationAndAngles(v.xCoord, v.yCoord, v.zCoord, yaw, pitch);
         this.mountEntity((Entity) null);
         this.setLocationAndAngles(v.xCoord, v.yCoord, v.zCoord, yaw, pitch);
         if(rackParent != null && rackInfo != null) {
            this.applyRackLaunch(rackParent, rackInfo);
         }
      }
   }

   public boolean canUnmount(Entity entity) {
      return this.getAcInfo() == null?false:(!this.getAcInfo().isEnableParachuting?false:(this.getSeatIdByEntity(entity) <= 1?false:!this.haveHatch() || this.getHatchRotation() >= 89.0F));
   }

   public void unmount(Entity entity) {
      //same here (maybe?) sir actually nvm this is parachuting unmount lololo
      if(this.getAcInfo() != null) {
         MCH_EntitySeat seat;
         Vec3 dropPos;
         if(this.canRepelling(entity) && this.getAcInfo().haveRepellingHook()) {
            seat = this.getSeatByEntity(entity);
            if(seat != null) {
               this.lastUsedRopeIndex = (this.lastUsedRopeIndex + 1) % this.getAcInfo().repellingHooks.size();
               dropPos = this.getTransformedPosition(((MCH_BaseVehicleInfo.RepellingHook)this.getAcInfo().repellingHooks.get(this.lastUsedRopeIndex)).pos, (Vec3)this.prevPosition.oldest());
               dropPos = dropPos.addVector(0.0D, -2.0D, 0.0D);
               seat.posX = dropPos.xCoord;
               seat.posY = dropPos.yCoord;
               seat.posZ = dropPos.zCoord;
               entity.mountEntity((Entity)null);
               entity.posX = dropPos.xCoord;
               entity.posY = dropPos.yCoord;
               entity.posZ = dropPos.zCoord;
               this.unmountEntityRepelling(entity, dropPos, this.lastUsedRopeIndex);
            } else {
               MCH_Lib.Log((Entity)this, "Error:MCH_EntityBaseVehicle.unmount seat=null : " + entity, new Object[0]);
            }
         } else if(this.canUnmount(entity)) {
            seat = this.getSeatByEntity(entity);
            if(seat != null) {
               dropPos = this.getTransformedPosition(this.getAcInfo().mobDropOption.pos, (Vec3)this.prevPosition.oldest());
               seat.posX = dropPos.xCoord;
               seat.posY = dropPos.yCoord;
               seat.posZ = dropPos.zCoord;
               entity.mountEntity((Entity)null);
               entity.posX = dropPos.xCoord;
               entity.posY = dropPos.yCoord;
               entity.posZ = dropPos.zCoord;
               this.dropEntityParachute(entity);
            } else {
               MCH_Lib.Log((Entity)this, "Error:MCH_EntityBaseVehicle.unmount seat=null : " + entity, new Object[0]);
            }
         }

      }
   }

   public boolean canParachuting(Entity entity) {
      return this.getAcInfo() != null && this.getAcInfo().isEnableParachuting && this.getSeatIdByEntity(entity) > 1 && MCH_Lib.getBlockIdY(this, 3, -13) == 0?(this.haveHatch() && this.getHatchRotation() > 89.0F?this.getSeatIdByEntity(entity) > 1:this.getSeatIdByEntity(entity) > 1):false;
   }

   public MCH_EntityBaseVehicle getRackParent() {
      if(super.ridingEntity instanceof MCH_EntitySeat) {
         MCH_EntitySeat seat = (MCH_EntitySeat)super.ridingEntity;
         MCH_EntityBaseVehicle parent = seat.getParent();
         if(parent != null && parent.getSeatInfo(seat.seatID + 1) instanceof MCH_SeatRackInfo) {
            return parent;
         }
      }
      return null;
   }

   public boolean isMountedOnRack() {
      return this.getRackParent() != null;
   }

   public boolean isTrailerCargo() {
      MCH_SemiTrailer parent = MCH_SemiTrailer.of(this.getRackParent());
      return this.trailerCargo || parent != null && parent.isTrailer();
   }

   public void beginTrailerCargo(MCH_EntityTank parent, MCH_EntitySeat seat) {
      this.trailerCargo = true;
      this.pendingRackParentUniqueId = parent.getCommonUniqueId();
      this.pendingRackSeatId = seat.seatID;
   }

   public void endTrailerCargo() {
      this.trailerCargo = false;
      this.pendingRackParentUniqueId = "";
      this.pendingRackSeatId = -1;
      this.pendingRackRestoreTicks = 0;
   }

   private void restoreTrailerCargo() {
      if(super.worldObj.isRemote || !(this instanceof MCH_EntityTank)) return;
      MCH_EntityBaseVehicle mounted = this.getRackParent();
      if(mounted != null && super.worldObj.getEntityByID(mounted.getEntityId()) == mounted) {
         MCH_SemiTrailer link = MCH_SemiTrailer.of(mounted);
         if(link != null && link.expectsCargo(this)) return;
         this.mountEntity(null);
         this.endTrailerCargo();
         return;
      }
      // A chunk unload removes the old entity from the tracker without killing it.
      if(super.ridingEntity instanceof MCH_EntitySeat) this.mountEntity(null);
      if(super.ticksExisted % 20 != 1) return;
      for(Object entry : super.worldObj.loadedEntityList) {
         if(!(entry instanceof MCH_EntityTank)) continue;
         MCH_EntityTank parent = (MCH_EntityTank)entry;
         if(!this.pendingRackParentUniqueId.equals(parent.getCommonUniqueId())) continue;
         MCH_SemiTrailer link = parent.getSemiTrailer();
         if(link == null || !link.expectsCargo(this)) {
            this.endTrailerCargo();
         } else {
            link.restoreCargo((MCH_EntityTank)this, parent.getSeat(this.pendingRackSeatId));
         }
         return;
      }
   }

   private void restoreRackMountAfterLoad() {
      if(this.isMountedOnRack()) {
         this.pendingRackParentUniqueId = "";
         this.pendingRackSeatId = -1;
         this.pendingRackRestoreTicks = 0;
         return;
      }
      if(super.worldObj.isRemote || this.pendingRackRestoreTicks <= 0 || this.pendingRackParentUniqueId.isEmpty()) {
         return;
      }
      --this.pendingRackRestoreTicks;
      this.setPosition(this.pendingRackPosX, this.pendingRackPosY, this.pendingRackPosZ);
      this.setVelocity(0.0D, 0.0D, 0.0D);
      for(Object object : super.worldObj.loadedEntityList) {
         if(object instanceof MCH_EntityBaseVehicle) {
            MCH_EntityBaseVehicle parent = (MCH_EntityBaseVehicle)object;
            if(this.pendingRackParentUniqueId.equals(parent.getCommonUniqueId())) {
               parent.repairInvalidOccupantsForInteraction("rack_restore");
               parent.searchSeat();
               this.noCollisionEntities.put(parent, Integer.valueOf(10));
               parent.noCollisionEntities.put(this, Integer.valueOf(10));
               MCH_EntitySeat seat = parent.getSeat(this.pendingRackSeatId);
               if(seat != null && (seat.riddenByEntity == null || seat.riddenByEntity == this)
                       && parent.getSeatInfo(this.pendingRackSeatId + 1) instanceof MCH_SeatRackInfo) {
                  this.mountEntity(seat);
                  this.pendingRackParentUniqueId = "";
                  this.pendingRackSeatId = -1;
                  this.pendingRackRestoreTicks = 0;
               }
               return;
            }
         }
      }
      if(this.pendingRackRestoreTicks == 0) {
         this.pendingRackParentUniqueId = "";
         this.pendingRackSeatId = -1;
      }
   }

   public void onUpdate_RidingEntity() {
      if(this.isTrailerCargo()) {
         this.restoreTrailerCargo();
         return;
      }
      this.restoreRackMountAfterLoad();
      if(!super.worldObj.isRemote && this.waitMountEntity == 0 && this.getCountOnUpdate() > 20 && this.canMountWithNearEmptyMinecart()) {
         this.mountWithNearEmptyMinecart();
      }

      if(this.waitMountEntity > 0) {
         --this.waitMountEntity;
      }

      if(!super.worldObj.isRemote && this.getRidingEntity() != null) {
         this.setRotRoll(this.getRotRoll() * 0.9F);
         this.setRotPitch(this.getRotPitch() * 0.95F);
         Entity re = this.getRidingEntity();
         float target = MathHelper.wrapAngleTo180_float(re.rotationYaw + 90.0F);
         if(target - super.rotationYaw > 180.0F) {
            target -= 360.0F;
         }

         if(target - super.rotationYaw < -180.0F) {
            target += 360.0F;
         }

         if(super.ticksExisted % 2 == 0) {
            ;
         }

         float dist = 50.0F * (float)re.getDistanceSq(re.prevPosX, re.prevPosY, re.prevPosZ);
         if((double)dist > 0.001D) {
            dist = MathHelper.sqrt_double((double)dist);
            float bkPosX = MCH_Lib.RNG(target - super.rotationYaw, -dist, dist);
            super.rotationYaw += bkPosX;
         }

         double result = super.posX;
         double bkPosY = super.posY;
         double bkPosZ = super.posZ;
         if(this.getRidingEntity().isDead) {
            this.mountEntity((Entity)null);
            this.waitMountEntity = 20;
         } else if(super.ridingEntity instanceof MCH_EntitySeat) {
            MCH_EntityBaseVehicle parent = ((MCH_EntitySeat)super.ridingEntity).getParent();
            if(parent != this.rackMountParent) {
               this.rackMountParent = parent;
               this.rackThrottleInput = false;
            }
            if(this.throttleUp || this.throttleDown) {
               this.rackThrottleInput = true;
            }
         }

         super.posX = result;
         super.posY = bkPosY;
         super.posZ = bkPosZ;
      }

   }

   private boolean isLaunchRack(MCH_EntityBaseVehicle parent, MCH_SeatRackInfo rackInfo) {
      return parent instanceof MCH_EntityShip || rackInfo.launchRack;
   }

   private void applyRackLaunch(MCH_EntityBaseVehicle parent, MCH_SeatRackInfo rackInfo) {
      if(this.throttleUp || this.throttleDown) {
         this.rackThrottleInput = true;
      }
      if(!this.isLaunchRack(parent, rackInfo)) {
         this.rackMountParent = null;
         this.rackThrottleInput = false;
         return;
      }

      if(!this.rackThrottleInput && this.getCurrentThrottle() < 0.9D) {
         this.setCurrentThrottle(0.9D);
      }

      // Values in noCollisionEntities are reduced once every ten ticks.
      // Ten gives this aircraft and only its launching parent a five-second grace period.
      this.noCollisionEntities.put(parent, Integer.valueOf(10));
      parent.noCollisionEntities.put(this, Integer.valueOf(10));

      double throttle = MathHelper.clamp_double(this.getCurrentThrottle(), 0.0D, 1.0D);
      double launchSpeed;
      double verticalAssist = 0.0D;
      if(this instanceof MCP_EntityPlane) {
         launchSpeed = 0.9D + throttle * 1.1D;
         verticalAssist = 0.08D + throttle * 0.04D;
      } else if(this instanceof MCH_EntityHeli) {
         launchSpeed = 0.35D + throttle * 0.45D;
         verticalAssist = 0.12D + throttle * 0.08D;
      } else {
         launchSpeed = 0.4D + throttle * 0.4D;
      }

      Vec3 forward = MCH_Lib.Rot2Vec3(parent.getRotYaw() + rackInfo.fixYaw, rackInfo.fixPitch);
      this.rackLaunchVelocityX = forward.xCoord * launchSpeed;
      this.rackLaunchVelocityZ = forward.zCoord * launchSpeed;
      this.rackLaunchAssistTicks = 20;
      this.currentSpeed = Math.max(this.currentSpeed, launchSpeed);
      this.setVelocity(parent.motionX + this.rackLaunchVelocityX,
              parent.motionY + verticalAssist, parent.motionZ + this.rackLaunchVelocityZ);
      this.fallDistance = 0.0F;
      this.rackMountParent = null;
      this.rackThrottleInput = false;
   }

   private void updateRackLaunchAssist() {
      if(this.rackLaunchAssistTicks <= 0 || this.isMountedOnRack()) {
         return;
      }
      --this.rackLaunchAssistTicks;
      double assistSpeed = Math.sqrt(this.rackLaunchVelocityX * this.rackLaunchVelocityX
              + this.rackLaunchVelocityZ * this.rackLaunchVelocityZ);
      if(assistSpeed > 0.0D) {
         double forwardX = this.rackLaunchVelocityX / assistSpeed;
         double forwardZ = this.rackLaunchVelocityZ / assistSpeed;
         double forwardSpeed = super.motionX * forwardX + super.motionZ * forwardZ;
         if(forwardSpeed < assistSpeed) {
            double missingSpeed = assistSpeed - forwardSpeed;
            super.motionX += forwardX * missingSpeed;
            super.motionZ += forwardZ * missingSpeed;
         }
      }
   }

   public void explosionByCrash(double prevMotionY) {
      if(this.isCatastrophicallyDestroyed()) return;
      this.playCrashExplosion(prevMotionY);
   }

   private void playCrashExplosion(double prevMotionY) {
      float exp = getAcInfo().explosionSizeByCrash;
      MCH_Lib.DbgLog(super.worldObj, "OnGroundAfterDestroyed:motionY=%.3f", new Object[]{Float.valueOf((float)prevMotionY)});
      MCH_Explosion.newExplosion(super.worldObj, (Entity)null, (Entity)null, super.posX, super.posY, super.posZ, exp, exp >= 2.0F?exp * 0.5F:1.0F, true, true, true, true, 5);
   }

   public void onUpdate_CollisionGroundDamage() {
      if(this.pendingRackRestoreTicks > 0) {
         return;
      }
      if(!this.isDestroyed()) {
         //this method for crash collision detection just fucking sucks but it works
         if(MCH_Lib.getBlockIdY(this, 3, -3) > 0 && !super.worldObj.isRemote) {
            float hp = MathHelper.abs(MathHelper.wrapAngleTo180_float(this.getRotRoll()));
            float pitch = MathHelper.abs(MathHelper.wrapAngleTo180_float(this.getRotPitch()));
            if(hp > this.getGiveDamageRot() || pitch > this.getGiveDamageRot()) {
               float dmg = MathHelper.abs(hp) + MathHelper.abs(pitch);
               if(dmg < 90.0F) {
                  dmg *= 0.4F * (float)this.getDistance(super.prevPosX, super.prevPosY, super.prevPosZ);
               } else {
                  dmg *= 0.4F;
               }

               if(dmg > 1.0F && super.rand.nextInt(4) == 0) {
                  this.attackEntityFrom(DamageSource.inWall, dmg);
               }
            }
         }

         if(this.getCountOnUpdate() % 30 == 0 && this.isSubmergedForDamage()) {
            int hp1 = this.getMaxHP() / 30;
            //int hp1 = this.ArmorMinDamage / 10;
            if(hp1 <= 0) {
               hp1 = 1;
            }

            if(this.isEngineWaterboarded()) {
               this.attackEntityFromWaterboarding(hp1);
            } else {
               this.attackEntityFrom(DamageSource.inWall, hp1);
            }

            if(this instanceof MCH_EntityTank) {
               MCH_BaseVehicleInfo cmd1 = this.getAcInfo();
               if(cmd1 != null) {
                  // Tanks keep their armor-minimum water pressure damage, but waterboarding
                  // still stops applying damage once the engine shutdown threshold is reached.
                  if(this.isEngineWaterboarded()) {
                     this.attackEntityFromWaterboarding((int) (hp1 + cmd1.armorMinDamage));
                  } else {
                     this.attackEntityFrom(DamageSource.inWall, hp1 + cmd1.armorMinDamage);
                  }
               }
            }

         }



      }
   }

   public float getGiveDamageRot() {
      return 40.0F;
   }

   /** Civilian chassis tilt is accepted by the server's body collision solver. */
   public boolean usesServerTerrainPose() { return false; }

   protected boolean usesServerHeading() {
      return false;
   }

   public void applyServerPositionAndRotation() {
      this.applyServerPositionAndRotation(true);
   }

   protected final void applyServerPositionAndRotation(boolean interpolateYaw) {
      double increment = (double) this.aircraftPosRotInc;

      // Accurate wrapping and double precision
      double yawDiff = MathHelper.wrapAngleTo180_double(this.aircraftYaw - this.getRotYaw());
      double rollDiff = MathHelper.wrapAngleTo180_double(this.getServerRoll() - this.getRotRoll());

      //System.out.println("applyServerPositionAndRotation called:");
      //System.out.println("  Current Yaw: " + this.getRotYaw() + ", Target Yaw: " + this.aircraftYaw + ", Yaw Difference: " + yawDiff);
      //System.out.println("  Current Roll: " + this.getRotRoll() + ", Target Roll: " + this.getServerRoll() + ", Roll Difference: " + rollDiff);

      if (!this.isDestroyed() && (!W_Lib.isClientPlayer(this.getControlOperator()) || this.getRidingEntity() != null)) {
         // Smooth interpolation
         float newRotYaw = (float) (this.getRotYaw() + yawDiff / increment);
         float newRotPitch = (float) (this.getRotPitch() + (this.aircraftPitch - this.getRotPitch()) / increment);
         float newRotRoll = (float) (this.getRotRoll() + rollDiff / increment);

         // Apply the new rotations
         if(interpolateYaw) this.setRotYaw(newRotYaw);
         this.setRotPitch(newRotPitch);
         this.setRotRoll(newRotRoll);

         //System.out.println("  New Rotations: Yaw=" + newRotYaw + ", Pitch=" + newRotPitch + ", Roll=" + newRotRoll);
      } else if(this.usesServerTerrainPose() || this.usesServerHeading()) {
         if(interpolateYaw && this.usesServerHeading()) this.setRotYaw((float)(this.getRotYaw() + yawDiff / increment));
         // Keep local steering responsive, while reconciling collision-rejected tilt.
         this.setRotPitch((float)(this.getRotPitch() + (this.aircraftPitch - this.getRotPitch()) / increment));
         this.setRotRoll((float)(this.getRotRoll() + rollDiff / increment));
      }

      // Smooth position interpolation
      this.setPosition(
              super.posX + (this.aircraftX - super.posX) / increment,
              super.posY + (this.aircraftY - super.posY) / increment,
              super.posZ + (this.aircraftZ - super.posZ) / increment
      );
      this.setRotation(this.getRotYaw(), this.getRotPitch());

      //possible culprit of the bullshit??????
      //commenting this out makes vehicles behave like leap frogger but it might also cause the vehicle shake bug so I'm like actually lost as to what to do here
      --this.aircraftPosRotInc;

      //System.out.println("  New Position: X=" + super.posX + ", Y=" + super.posY + ", Z=" + super.posZ);
      //System.out.println("  Remaining Increment: " + this.aircraftPosRotInc);
   }
   protected void autoRepair() {

         if (this.timeSinceHit > 0) {
            --this.timeSinceHit;
         }
         //this keeps missile damage working somehow, this fucking mod I swear

      if (MCH_Config.AutoRepairEnabled.prmBool) {
         if (this.getMaxHP() > 0) {
            if (!this.isDestroyed()) {
               if (this.getDamageTaken() > this.beforeDamageTaken) {
                  this.repairCount = 600;
               } else if (this.repairCount > 0) {
                  --this.repairCount;
               } else {
                  this.repairCount = 40;
                  double hpp = (double) this.getHP() / (double) this.getMaxHP();
                  MCH_Config configuration = MCH_MOD.config;
                  if (hpp >= MCH_Config.AutoRepairHP.prmDouble) {
                     this.repair(this.getMaxHP() / 100);
                  }
               }
            }

            this.beforeDamageTaken = this.getDamageTaken();
         }
      }
   }

   private void configureComponents(MCH_BaseVehicleInfo info) {
      if(info == null) return;
      if(this.componentHealth == null) {
         if(info.componentDefinitions.isEmpty()) return;
         this.componentHealth = new MCH_VehicleComponentHealth();
      }
      this.componentHealth.configure(this, info.componentDefinitions);
      if(this.componentHealth.isEmpty()) this.componentHealth = null;
   }

   private MCH_VehicleComponentHealth getComponentHealth() {
      if(this.componentHealth != null && this.worldObj.isRemote) this.componentHealth.syncFromServer(this);
      return this.componentHealth;
   }

   public MCH_VehicleComponent getComponent(String id) {
      MCH_VehicleComponentHealth health = this.getComponentHealth();
      return health != null && id != null ? health.get(id) : null;
   }

   public MCH_VehicleComponent getComponentAtHit(MovingObjectPosition impact) {
      MCH_BoundingBox box = MCH_BaseVehicleBoundingBox.getHitBox(impact, this);
      return box != null && box.componentId != null ? this.getComponent(box.componentId) : null;
   }

   /** Available capacity of one station after excluding destroyed rack slots. */
   public int getAmmoStorageCapacity(String station, int nominal) {
      List<MCH_BaseVehicleInfo.AmmoRackSlot> slots = this.acInfo.ammoRackStorage.get(station);
      if(slots == null) return nominal;
      int capacity = nominal;
      int unassigned = nominal;
      for(MCH_BaseVehicleInfo.AmmoRackSlot slot : slots) {
         int allocated = Math.min(unassigned, slot.capacity);
         unassigned -= allocated;
         if(!this.isAmmoRackUsable(slot.rackId)) capacity -= allocated;
      }
      return capacity;
   }

   private boolean isAmmoRackUsable(String rackId) {
      MCH_VehicleComponent rack = this.getComponent(rackId);
      if(rack == null || rack.getHP() <= 0) return false;
      MCH_ProtectedAmmoCompartments.Compartment compartment = this.acInfo.protectedAmmoCompartments.byRack.get(rackId);
      return compartment == null || !this.isCompartmentVented(compartment.id);
   }


   private void publishRackDiagnostics() {
      StringBuilder value = new StringBuilder();
      for(MCH_VehicleComponent.Definition definition : this.acInfo.componentDefinitions.values()) {
         if(definition.type != MCH_VehicleComponent.Type.AMMO_RACK) continue;
         value.append(definition.id).append('=').append(this.getAmmoRackOccupancy(definition.id))
               .append('/').append(this.getNominalRackCapacity(definition.id)).append(',');
      }
      this.getDataWatcher().updateObject(DEBUG_RACK_AMMO, value.toString());
   }

   private int getNominalRackCapacity(String rackId) {
      int capacity = 0;
      for(Map.Entry<String, List<MCH_BaseVehicleInfo.AmmoRackSlot>> entry : this.acInfo.ammoRackStorage.entrySet()) {
         int remaining = this.getWeapon(this.acInfo.getWeaponIdByName(entry.getKey())).getAllAmmoNum();
         for(MCH_BaseVehicleInfo.AmmoRackSlot slot : entry.getValue()) {
            int allocated = Math.min(remaining, slot.capacity);
            remaining -= allocated;
            if(rackId.equals(slot.rackId)) capacity += allocated;
         }
      }
      return capacity;
   }

   public String getDebugRackAmmo() { return this.getDataWatcher().getWatchableObjectString(DEBUG_RACK_AMMO); }

   public String getDebugRackCompartment(String rackId) {
      MCH_ProtectedAmmoCompartments.Compartment compartment = this.acInfo.protectedAmmoCompartments.byRack.get(rackId);
      return compartment == null ? "unprotected" : compartment.id + (this.isCompartmentVented(compartment.id) ? " (vented)" : "");
   }

   public String getDebugProjectileImpact() { return this.getDataWatcher().getWatchableObjectString(DEBUG_PROJECTILE_IMPACT); }

   public String getDebugTargetName() {
      return "Vehicle #" + this.getEntityId() + " " + (this.acInfo == null ? "unknown" : this.acInfo.name);
   }

   public void recordProjectileDestruction(MCH_EntityBaseBullet projectile) {
      boolean ejected = this instanceof mcheli.tank.MCH_EntityTank && ((mcheli.tank.MCH_EntityTank)this).turretPopStarted;
      String result = this.getDebugTargetName() + " | wreck=" + this.isDestroyed()
            + " | catastrophic=" + this.isCatastrophicallyDestroyed() + " | turret ejected=" + ejected;
      String previous = this.getDebugProjectileImpact();
      int priorResult = previous.indexOf("\nVehicle #");
      if(priorResult >= 0) previous = previous.substring(0, priorResult);
      this.getDataWatcher().updateObject(DEBUG_PROJECTILE_IMPACT, previous + "\n" + result);
      projectile.traceDamage(result);
   }

   public void rejectProjectileComponent(DamageSource source, String id, String reason) {
      if(!MCH_Config.TestMode.prmBool || this.worldObj.isRemote) return;
      MCH_VehicleComponent component = this.getComponent(id);
      if(component != null) this.recordComponentImpact(source, component, 0, component.getHP(),
            component.getType() == MCH_VehicleComponent.Type.AMMO_RACK ? this.getAmmoRackOccupancy(id) : -1,
            false, false, false, reason);
   }

   private void recordComponentImpact(DamageSource source, MCH_VehicleComponent component, float damage, int before,
         int occupied, boolean penetrating, boolean detonated, boolean vented, String rejection) {
      if(!MCH_Config.TestMode.prmBool || this.worldObj.isRemote || source.isExplosion()
            || !(source.getSourceOfDamage() instanceof MCH_EntityBaseBullet)) return;
      MCH_EntityBaseBullet projectile = (MCH_EntityBaseBullet)source.getSourceOfDamage();
      boolean ejected = this instanceof mcheli.tank.MCH_EntityTank && ((mcheli.tank.MCH_EntityTank)this).turretPopStarted;
      String report = String.format(Locale.ROOT,
            "%s | Projectile %s #%d  |  %s  |  damage %.1f  |  HP %d > %d\n"
            + "Piercing %d  |  Penetrated %s  |  Rounds before %s  |  Detonated %s\n"
            + "Vented %s  |  Catastrophic %s  |  Ejected %s  |  Rejection %s",
            this.getDebugTargetName(), projectile.getName(), projectile.getEntityId(), component.getId(), damage, before, component.getHP(),
            projectile.piercing, penetrating, occupied < 0 ? "-" : Integer.toString(occupied), detonated, vented,
            this.isCatastrophicallyDestroyed(), ejected, rejection.isEmpty() ? "-" : rejection);
      this.getDataWatcher().updateObject(DEBUG_PROJECTILE_IMPACT, report);
      projectile.traceDamage(report.replace('\n', ' '));
   }

   /** Number of existing weapon rounds assigned to this rack. The server owns those counts. */
   public int getAmmoRackOccupancy(String rackId) {
      return this.getAmmoRackContents(Collections.singleton(rackId), false);
   }

   private int getAmmoRackContents(Set<String> rackIds, boolean discard) {
      if(this.acInfo == null) return 0;
      int total = 0;
      for(Map.Entry<String, List<MCH_BaseVehicleInfo.AmmoRackSlot>> entry : this.acInfo.ammoRackStorage.entrySet()) {
         int weaponId = this.acInfo.getWeaponIdByName(entry.getKey());
         MCH_WeaponSet weapon = this.getWeapon(weaponId);
         int unassigned = weapon.getAllAmmoNum();
         int rounds = Math.min(unassigned, Math.max(0, weapon.getAmmoNum()) + Math.max(0, weapon.getRestAllAmmoNum()));
         int affected = 0;
         // Fill live racks in declaration order. Unassigned storage follows the configured racks.
         for(MCH_BaseVehicleInfo.AmmoRackSlot slot : entry.getValue()) {
            int allocated = Math.min(unassigned, slot.capacity);
            unassigned -= allocated;
            if(!this.isAmmoRackUsable(slot.rackId)) continue;
            int occupied = Math.min(allocated, rounds);
            rounds -= occupied;
            if(rackIds.contains(slot.rackId)) affected += occupied;
         }
         total += affected;
         if(discard && affected > 0) {
            weapon.discardAmmo(affected);
            MCH_PacketNotifyAmmoNum.sendAmmoNum(this, null, weaponId);
         }
      }
      return total;
   }

   public int getTrackMaxHP() {
      MCH_VehicleComponentHealth health = this.getComponentHealth();
      return health == null || health.getTrackMaxHP() == 0 ? this.getUnconfiguredTrackHP() : health.getTrackMaxHP();
   }

   public int getTrackHP() {
      MCH_VehicleComponentHealth health = this.getComponentHealth();
      return health == null || health.getTrackMaxHP() == 0 ? this.getUnconfiguredTrackHP() : health.getTrackHP();
   }

   public boolean isTrackDestroyed() {
      return this.getDestroyedTrackCount() > 0;
   }

   protected int getDestroyedTrackCount() {
      MCH_VehicleComponentHealth health = this.getComponentHealth();
      return health == null ? 0 : health.getDestroyedTrackCount();
   }

   protected int getUnconfiguredTrackHP() { return 1; }

   private boolean damageComponent(DamageSource source, float incoming, MCH_BoundingBox box,
         MCH_VehicleComponent component, boolean sidedTrack, boolean applyHitCooldown, boolean penetrating,
         Vec3 impact, java.util.function.Consumer<Runnable> deferDestruction,
         java.util.function.Consumer<Runnable> deferCatastrophe) {
      if(this.worldObj.isRemote) return true;
      if(!MCH_Multiplay.canAttackEntity(source, this)
            || ((!sidedTrack || !source.isExplosion()) && this.isMountedEntity(source.getEntity()))) {
         this.recordComponentImpact(source, component, 0, component.getHP(), -1, penetrating, false, false, "damage rules");
         return false;
      }
      int before = component.getHP();
      if(before <= 0) return !sidedTrack;
      Entity projectileEntity = source.getSourceOfDamage();
      if(!source.isExplosion() && projectileEntity instanceof MCH_EntityBaseBullet
            && ((MCH_EntityBaseBullet)projectileEntity).hasDebugTrace()) {
         ((MCH_EntityBaseBullet)projectileEntity).traceDamage(String.format(Locale.ROOT,
               "Component %s | %s box %.2f,%.2f,%.2f | incoming damage %.1f",
               component.getId(), box.assembly, box.offsetX, box.offsetY, box.offsetZ, incoming));
      }
      float damage = MCH_Config.applyDamageByExternal(this, source, incoming) * component.definition.damageFactor * box.damegeFactor;
      damage -= this.getReactiveArmorProtection(source);
      damage = this.modifyComponentDamage(component, source, damage);
      if(!Float.isFinite(damage) || damage <= 0.0F) {
         this.recordComponentImpact(source, component, damage, before, -1, penetrating, false, false, "no effective damage");
         return false;
      }

      int loss = Math.min(before, Math.max(1, (int)damage));
      boolean rack = component.getType() == MCH_VehicleComponent.Type.AMMO_RACK;
      int occupied = rack ? this.getAmmoRackOccupancy(component.getId()) : -1;
      // The projectile path already resolved structural armor. A valid direct rack hit needs no second penetration gate.
      boolean directProjectile = !source.isExplosion() && (projectileEntity instanceof MCH_EntityBaseBullet || source.isProjectile());
      boolean detonation = occupied > 0 && (directProjectile || loss == before);
      MCH_ProtectedAmmoCompartments.Compartment compartment =
            detonation ? this.acInfo.protectedAmmoCompartments.byRack.get(component.getId()) : null;
      if(compartment != null) {
         // Account for all affected racks against the same pre-damage inventory.
         this.getAmmoRackContents(compartment.racks, true);
         this.componentHealth.ventCompartment(this, compartment.id, compartment.burnTicks);
         for(String rackId : compartment.racks) {
            MCH_VehicleComponent affected = this.getComponent(rackId);
            if(affected.getHP() > 0) this.changeComponentHP(affected, 0, source);
         }
      } else {
         if(detonation) this.getAmmoRackContents(Collections.singleton(component.getId()), true);
         this.changeComponentHP(component, detonation ? 0 : before - loss, source);
      }

      mcheli.compat.MCH_GroundVehicleApi.reportGroundAttack(this, source);
      this.setBeenAttacked();
      if(applyHitCooldown) this.timeSinceHit = 1;
      if(compartment != null) {
         this.applyCompartmentResidualDamage(compartment, source, deferDestruction);
      } else if(detonation) {
         if(deferCatastrophe != null) deferCatastrophe.accept(() -> this.detonateAmmoRack(source, impact));
         else this.detonateAmmoRack(source, impact);
      }
      this.recordComponentImpact(source, component, damage, before, occupied, penetrating, detonation && compartment == null,
            compartment != null, "");
      return true;
   }

   private void applyCompartmentResidualDamage(MCH_ProtectedAmmoCompartments.Compartment compartment, DamageSource source,
         java.util.function.Consumer<Runnable> deferDestruction) {
      for(Map.Entry<String, Integer> entry : compartment.residualDamage.entrySet()) {
         MCH_VehicleComponent component = this.getComponent(entry.getKey());
         if(component.getHP() > 0) this.changeComponentHP(component, component.getHP() - entry.getValue(), source);
      }
      if(this.isDestroyed()) return;
      this.setDamageTaken(this.getDamageTaken() + compartment.hullDamage);
      if(this.getHP() > 0) return;
      if(deferDestruction != null) {
         deferDestruction.accept(() -> {
            if(!this.isDead && !this.isDestroyed() && this.getHP() == 0) this.beginDamageDestruction();
         });
      } else if(this.pendingProjectileDestructionUntil == 0) {
         this.beginDamageDestruction();
      }
   }

   private boolean isCompartmentVented(String id) {
      MCH_VehicleComponentHealth health = this.getComponentHealth();
      return health != null && health.isCompartmentVented(id);
   }

   public long getOpenBlowoutPanelMask() {
      MCH_VehicleComponentHealth health = this.getComponentHealth();
      if(health == null || !health.hasVentedCompartments() || this.acInfo == null) return 0L;
      long mask = 0L;
      for(MCH_ProtectedAmmoCompartments.Compartment compartment : this.acInfo.protectedAmmoCompartments.definitions.values()) {
         if(health.isCompartmentVented(compartment.id)) mask |= compartment.panelMask;
      }
      return mask;
   }

   public long getHiddenDamageModelMask() {
      long mask = this.getOpenBlowoutPanelMask();
      if(this.acInfo == null || !this.acInfo.hasReactiveArmor()) return mask;
      MCH_VehicleComponentHealth health = this.getComponentHealth();
      if(health != null) for(MCH_ReactiveArmor region : this.acInfo.reactiveArmor.values()) {
         MCH_VehicleComponent component = health.get(region.id);
         if(!this.isWorkshopEraInstalled(region.id) || component != null && component.getHP() == 0) mask |= region.mask;
      }
      return mask;
   }

   public boolean isReactiveArmor(String id) {
      return this.acInfo != null && this.acInfo.reactiveArmor.containsKey(id);
   }

   private boolean isWorkshopEraInstalled(String id) {
      if(this.acInfo == null || !this.acInfo.isWorkshopEraBank(id)) return true;
      MCH_MilitaryAttachment attachment = this.getMilitaryAttachment();
      return attachment != null && attachment.hasBank(id);
   }

   public long getSpentWorkshopEraMask() {
      long mask = 0;
      if(this.acInfo != null && !this.acInfo.workshopAttachments.isEmpty()) {
         for(MCH_ReactiveArmor region : this.acInfo.reactiveArmor.values()) {
            MCH_VehicleComponent component = this.getComponent(region.id);
            if(component != null && component.getHP() == 0) mask |= region.mask;
         }
      }
      return mask;
   }

   /** Resolve one direct projectile contact before it reaches the underlying damage regions. */
   public float activateReactiveArmor(MCH_EntityBaseBullet projectile, DamageSource source, String id, Vec3 impact, float incoming) {
      if(this.worldObj.isRemote || !this.isWorkshopEraInstalled(id)) return 0.0F;
      MCH_VehicleComponent component = this.getComponent(id);
      int before = component == null ? 0 : component.getHP();
      float damage = MCH_Config.applyDamageByExternal(this, source, incoming);
      MCH_ReactiveArmor region = this.acInfo.reactiveArmor.get(id);
      float protection = region == null ? 0.0F : region.protectionFor(MCH_ProjectileDamage.fromSource(source));
      String rejection = "";
      if(this.isDead || this.isDestroyed() || this.isEntityInvulnerable() || !MCH_Multiplay.canAttackEntity(source, this)
            || this.isMountedEntity(source.getEntity())) {
         rejection = "damage rules";
      } else if(component == null || region == null) {
         rejection = "bank unavailable";
      } else if(before == 0) {
         rejection = "bank spent";
      } else if(!Float.isFinite(damage) || damage <= 0.0F) {
         rejection = "no effective damage";
      } else if(protection <= 0.0F) {
         rejection = "no protection for projectile category";
      }
      if(rejection.isEmpty()) this.consumeReactiveArmor(source, component, impact);
      else protection = 0.0F;
      this.recordReactiveArmorImpact(projectile, id, projectile.getDamageCategory(), before,
            component == null ? 0 : component.getHP(), damage, protection, rejection, false);
      return protection;
   }

   public void rejectReactiveArmor(MCH_EntityBaseBullet projectile, String id, String reason) {
      if(!MCH_Config.TestMode.prmBool) return;
      MCH_VehicleComponent component = this.getComponent(id);
      int hp = component == null ? 0 : component.getHP();
      this.recordReactiveArmorImpact(projectile, id, projectile.getDamageCategory(), hp, hp, Float.NaN, 0.0F, reason, false);
   }

   private String reactiveArmorReportPrefix(MCH_EntityBaseBullet projectile) {
      return this.getDebugTargetName() + (projectile == null ? " | Blast" : " | Projectile #" + projectile.getEntityId());
   }

   private void recordReactiveArmorImpact(MCH_EntityBaseBullet projectile, String id, MCH_ProjectileDamage.Category category,
         int before, int after, float damage, float protection, String rejection, boolean blast) {
      if(!MCH_Config.TestMode.prmBool || this.worldObj.isRemote) return;
      String report = String.format(Locale.ROOT,
            "%s | %s ERA %s | %s | HP %d > %d | activation=%s | protection=%.1f | incoming damage=%s | rejection=%s",
            this.reactiveArmorReportPrefix(projectile), blast ? "Blast" : "Direct", id, category, before, after,
            rejection.isEmpty() ? "spent" : "rejected", protection,
            Float.isFinite(damage) ? String.format(Locale.ROOT, "%.1f", damage) : "-", rejection.isEmpty() ? "-" : rejection);
      this.getDataWatcher().updateObject(DEBUG_PROJECTILE_IMPACT, report);
      if(projectile != null) projectile.traceDamage(report);
   }

   public boolean hasDebugReactiveArmorContact(MCH_EntityBaseBullet projectile) {
      return this.getDebugProjectileImpact().startsWith(this.reactiveArmorReportPrefix(projectile) + " | Direct ERA ");
   }

   public void recordReactiveArmorBacking(MCH_EntityBaseBullet projectile, String report, float remaining, boolean penetrated) {
      if(report.startsWith(this.reactiveArmorReportPrefix(projectile) + " | Direct ERA ")) {
         this.getDataWatcher().updateObject(DEBUG_PROJECTILE_IMPACT, report + String.format(Locale.ROOT,
               "\nRemaining damage after armor %.1f | underlying armor penetration=%s", remaining, penetrated));
      }
   }

   private void consumeReactiveArmor(DamageSource source, MCH_VehicleComponent component, Vec3 impact) {
      this.changeComponentHP(component, 0, source);
      this.worldObj.playSoundEffect(impact.xCoord, impact.yCoord, impact.zCoord, "random.explode", 0.8F, 1.5F);
      if(this.worldObj instanceof WorldServer) {
         WorldServer world = (WorldServer)this.worldObj;
         world.func_147487_a("explode", impact.xCoord, impact.yCoord, impact.zCoord, 5, 0.18D, 0.18D, 0.18D, 0.06D);
         world.func_147487_a("largesmoke", impact.xCoord, impact.yCoord, impact.zCoord, 8, 0.24D, 0.2D, 0.24D, 0.04D);
      }
   }

   /** Blast damage is evaluated at an exposed point on each bank using the normal blast falloff. */
   public void damageExposedReactiveArmor(DamageSource source, Vec3 center, float radius,
         java.util.function.DoubleUnaryOperator damageAtDistance) {
      if(this.worldObj.isRemote || this.isDead || this.isDestroyed() || this.isEntityInvulnerable()
            || this.acInfo == null || !this.acInfo.hasReactiveArmor()
            || !MCH_Multiplay.canAttackEntity(source, this) || this.isMountedEntity(source.getEntity())) return;
      MCH_BoundingBox[] boxes = this.getCalculatedDamageBoundingBoxes();
      for(MCH_BoundingBox bank : boxes) {
         MCH_ReactiveArmor era = this.acInfo.reactiveArmor.get(bank.componentId);
         if(era == null || !this.isProjectileComponentActive(era.id) || !this.prepareDamageBox(bank)) continue;
         MovingObjectPosition contact = bank.calculateIntercept(center, bank.nowPos);
         if(contact == null) continue;
         Vec3 point = contact.hitVec;
         double distance = center.distanceTo(point);
         if(distance >= radius) continue;
         float damage = MCH_Config.applyDamageByExternal(this, source, (float)damageAtDistance.applyAsDouble(distance));
         boolean exposed = damage >= era.blastThreshold && this.isReactiveArmorExposed(boxes, center, point, bank);
         MCH_VehicleComponent component = this.getComponent(era.id);
         int before = component.getHP();
         if(exposed) this.consumeReactiveArmor(source, component, point);
         Entity sourceEntity = source.getSourceOfDamage();
         MCH_EntityBaseBullet projectile = sourceEntity instanceof MCH_EntityBaseBullet ? (MCH_EntityBaseBullet)sourceEntity : null;
         String rejection = exposed ? "" : damage < era.blastThreshold ? "below blast threshold" : "covered";
         this.recordReactiveArmorImpact(projectile, era.id, MCH_ProjectileDamage.Category.EXPLOSIVE,
               before, component.getHP(), damage, 0.0F, rejection, true);
      }
   }

   private boolean isReactiveArmorExposed(MCH_BoundingBox[] boxes, Vec3 center, Vec3 point, MCH_BoundingBox bank) {
      if(center.squareDistanceTo(point) < 1.0E-8D) return true;
      if(this.worldObj.rayTraceBlocks(center, point) != null) return false;
      double distance = center.squareDistanceTo(point);
      for(MCH_BoundingBox box : boxes) {
         if(box.componentId != null || !this.prepareDamageBox(box)) continue;
         if(box.assembly.equals(bank.assembly) && box.contains(point) && box.isOnIncomingHalf(center, point)) continue;
         MovingObjectPosition cover = box.calculateIntercept(center, point);
         if(cover != null && center.squareDistanceTo(cover.hitVec) < distance - 1.0E-6D) return false;
      }
      return true;
   }

   private float getReactiveArmorProtection(DamageSource source) {
      if(source.isExplosion()) return 0.0F;
      Entity attacker = source.getSourceOfDamage();
      return attacker instanceof MCH_EntityBaseBullet
            ? ((MCH_EntityBaseBullet)attacker).getReactiveArmorProtection(this) : 0.0F;
   }

   private void updateBlowoutPanels() {
      MCH_VehicleComponentHealth health = this.getComponentHealth();
      if(health == null || !health.hasVentedCompartments() || this.acInfo == null) return;
      if(!this.worldObj.isRemote) {
         health.tickCompartmentFires(this);
         return;
      }
      for(MCH_ProtectedAmmoCompartments.Compartment compartment : this.acInfo.protectedAmmoCompartments.definitions.values()) {
         if(!health.isCompartmentBurning(compartment.id)) continue;
         for(MCH_ProtectedAmmoCompartments.Panel panel : compartment.panels) {
            if(this.isComponentAssemblyAttached(panel.assembly)) this.spawnBlowoutParticles(panel);
         }
      }
   }

   @SideOnly(Side.CLIENT)
   private void spawnBlowoutParticles(MCH_ProtectedAmmoCompartments.Panel panel) {
      Vec3 point = panel.position;
      Vec3 end = point.addVector(panel.direction.xCoord, panel.direction.yCoord, panel.direction.zCoord);
      if(!"hull".equals(panel.assembly)) {
         MCH_TurretBoxPose pose = this.turretBoxPoses.get(panel.assembly);
         pose.updatePose(this, this.vehicleBoxCache.getHullPoseRevision());
         point = pose.transformYawOnly(point, this.acInfo.turretPosition);
         end = pose.transformYawOnly(end, this.acInfo.turretPosition);
      }
      point = this.getTransformedPosition(point);
      end = this.getTransformedPosition(end);
      double dx = end.xCoord - point.xCoord;
      double dy = end.yCoord - point.yCoord;
      double dz = end.zCoord - point.zCoord;
      for(int i = 0; i < 3; ++i) {
         double speed = 0.18D + this.rand.nextDouble() * 0.34D;
         this.worldObj.spawnParticle("flame", point.xCoord, point.yCoord, point.zCoord,
               dx * speed + this.rand.nextGaussian() * 0.04D, dy * speed + this.rand.nextGaussian() * 0.04D,
               dz * speed + this.rand.nextGaussian() * 0.04D);
      }
      MCH_ParticleParam smoke = new MCH_ParticleParam(this.worldObj, "smoke",
            point.xCoord, point.yCoord, point.zCoord, dx * 0.22D, dy * 0.22D + 0.05D, dz * 0.22D, 2.0F);
      smoke.setColor(0.9F, 0.19F, 0.17F, 0.16F);
      smoke.age = 24 + this.rand.nextInt(16);
      smoke.diffusible = true;
      MCH_ParticlesUtil.spawnParticle(smoke);
   }

   protected float modifyComponentDamage(MCH_VehicleComponent component, DamageSource source, float damage) {
      return damage;
   }

   /** Runs on the server after a hit or wrench use. Source is null for repairs. */
   protected void onComponentHealthChanged(MCH_VehicleComponent component, int previousHP, DamageSource source) {}

   /** Internal wear uses the same health pool and observer updates as a hit. */
   protected void wearComponent(MCH_VehicleComponent component, int amount, DamageSource source) {
      if(!this.worldObj.isRemote && !this.isDead && !this.isDestroyed() && !this.isEntityInvulnerable()
            && amount > 0 && component.getHP() > 0) {
         this.changeComponentHP(component, component.getHP() - amount, source);
      }
   }

   private void changeComponentHP(MCH_VehicleComponent component, int hp, DamageSource source) {
      int previousHP = component.getHP();
      this.componentHealth.setHP(this, component, hp);
      this.onComponentHealthChanged(component, previousHP, source);
   }

   public boolean repairWithWrench(MovingObjectPosition impact, int hullHP) {
      return this.repairWithWrench(impact, hullHP, null);
   }

   public boolean repairWithWrench(MovingObjectPosition impact, int hullHP, EntityPlayer player) {
      MCH_VehicleComponent component = this.getComponentAtHit(impact);
      if(component != null && component.getType() == MCH_VehicleComponent.Type.ERA) {
         return this.replaceReactiveArmor(component, player);
      }
      return component == null ? this.canRepairWithWrench() && this.repair(hullHP)
            : this.repairComponent(component, component.getWrenchHP());
   }

   private boolean replaceReactiveArmor(MCH_VehicleComponent component, EntityPlayer player) {
      if(!this.canRepairWithWrench() || component.getHP() != 0) return false;
      MCH_ReactiveArmor region = this.acInfo.reactiveArmor.get(component.getId());
      if(region == null) return false;
      if(region.replacementCount > 0 && (player == null || !player.capabilities.isCreativeMode)) {
         Item item = region.replacementItem();
         if(player == null || item == null) return false;
         ItemStack[] stacks = player.inventory.mainInventory;
         int available = 0;
         for(ItemStack stack : stacks) {
            if(stack != null && stack.getItem() == item) available += stack.stackSize;
         }
         if(available < region.replacementCount) return false;
         int remaining = region.replacementCount;
         for(int i = 0; i < stacks.length && remaining > 0; ++i) {
            ItemStack stack = stacks[i];
            if(stack == null || stack.getItem() != item) continue;
            int take = Math.min(remaining, stack.stackSize);
            player.inventory.decrStackSize(i, take);
            remaining -= take;
         }
         player.inventory.markDirty();
      }
      this.changeComponentHP(component, component.getMaxHP(), null);
      return true;
   }

   public String getEraInspectionLabel(MCH_VehicleComponent component) {
      MCH_ReactiveArmor region = this.acInfo.reactiveArmor.get(component.getId());
      String id = component.getId();
      String label = "ERA " + (id.startsWith("era_") ? id.substring(4) : id).replace('_', ' ');
      if(component.getHP() > 0) return label + " - Ready";
      if(region == null || region.replacementCount == 0) return label + " - Spent (wrench)";
      Item item = region.replacementItem();
      String material = item == null ? region.replacementId : new ItemStack(item).getDisplayName();
      return label + " - Spent (" + region.replacementCount + "x " + material + ")";
   }

   private boolean canRepairWithWrench() {
      return !this.worldObj.isRemote && !this.isDead && !this.isDestroyed() && this.getHP() > 0;
   }

   protected boolean repairComponent(MCH_VehicleComponent component, int amount) {
      if(!this.canRepairWithWrench() || amount <= 0 || component.getHP() == component.getMaxHP()
            || component.getType() == MCH_VehicleComponent.Type.ERA) return false;
      MCH_ProtectedAmmoCompartments.Compartment compartment = this.acInfo.protectedAmmoCompartments.byRack.get(component.getId());
      if(compartment != null && this.componentHealth.isCompartmentBurning(compartment.id)) return false;
      this.changeComponentHP(component, component.getHP() + Math.min(amount, component.getMaxHP() - component.getHP()), null);
      if(compartment != null && this.componentHealth.isCompartmentVented(compartment.id)) {
         for(String rackId : compartment.racks) {
            MCH_VehicleComponent rack = this.getComponent(rackId);
            if(rack.getHP() < rack.getMaxHP()) return true;
         }
         this.componentHealth.restoreCompartment(this, compartment.id);
      }
      return true;
   }

   public boolean repair(int tpd) {
      if(tpd < 1) {
         tpd = 1;
      }

      int damage = this.getDamageTaken();
      if(damage > 0) {
         if(!super.worldObj.isRemote) {
            this.setDamageTaken(damage - tpd);
         }

         return true;
      } else {
         return false;
      }
   }

   public void repairOtherAircraft() {
      float range = this.getAcInfo() != null?this.getAcInfo().repairOtherVehiclesRange:0.0F;
      if(range > 0.0F) {
         if(!super.worldObj.isRemote && this.getCountOnUpdate() % 20 == 0) {
            List list = super.worldObj.getEntitiesWithinAABB(MCH_EntityBaseVehicle.class, this.getBoundingBox().expand((double)range, (double)range, (double)range));

            for(int i = 0; i < list.size(); ++i) {
               MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle)list.get(i);
               if(!W_Entity.isEqual(this, ac) && ac.getHP() < ac.getMaxHP()) {
                  ac.setDamageTaken(ac.getDamageTaken() - this.getAcInfo().repairOtherVehiclesValue);
               }
            }
         }

      }
   }

   protected void regenerationMob() {
      if(!this.isDestroyed()) {
         if(!super.worldObj.isRemote) {
            if(this.getAcInfo() != null && this.getAcInfo().regeneration && this.getRiddenByEntity() != null) {
               MCH_EntitySeat[] st = this.getSeats();
               MCH_EntitySeat[] iteratedValues = st;
               int iteratedValueCount = st.length;

               for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
                  MCH_EntitySeat s = iteratedValues[iteratedValueIndex];
                  if(s != null && !s.isDead) {
                     Entity e = s.riddenByEntity;
                     if(W_Lib.isEntityLivingBase(e) && !e.isDead) {
                        PotionEffect pe = W_Entity.getActivePotionEffect(e, Potion.regeneration);
                        if(pe == null || pe != null && pe.getDuration() < 500) {
                           W_Entity.addPotionEffect(e, new PotionEffect(Potion.regeneration.id, 250, 0, true));
                        }
                     }
                  }
               }
            }

         }
      }
   }

   public double getWaterDepth() {
      byte b0 = 5;
      double d0 = 0.0D;

      for(int i = 0; i < b0; ++i) {
         double d1 = super.boundingBox.minY + (super.boundingBox.maxY - super.boundingBox.minY) * (double)(i + 0) / (double)b0 - 0.125D;
         double d2 = super.boundingBox.minY + (super.boundingBox.maxY - super.boundingBox.minY) * (double)(i + 1) / (double)b0 - 0.125D;
         d1 += (double)this.getAcInfo().floatOffset;
         d2 += (double)this.getAcInfo().floatOffset;
         AxisAlignedBB axisalignedbb = W_AxisAlignedBB.getAABB(super.boundingBox.minX, d1, super.boundingBox.minZ, super.boundingBox.maxX, d2, super.boundingBox.maxZ);
         if(super.worldObj.isAABBInMaterial(axisalignedbb, Material.water)) {
            d0 += 1.0D / (double)b0;
         }
      }

      return d0;
   }

   public int getCountOnUpdate() {
      return this.countOnUpdate;
   }

   public boolean canSupply() {
      return this.canFloatWater()?MCH_Lib.getBlockIdY(this, 1, -3) != 0:MCH_Lib.getBlockIdY(this, 1, -3) != 0 && !this.isInWater();
   }

   public void setFuel(int fuel) {
      if(!super.worldObj.isRemote) {
         if(fuel < 0) {
            fuel = 0;
         }

         if(fuel > this.getMaxFuel()) {
            fuel = this.getMaxFuel();
         }

         if(fuel != this.getFuel()) {
            this.getDataWatcher().updateObject(25, Integer.valueOf(fuel));
         }
      }

   }

   public int getFuel() {
      return this.getDataWatcher().getWatchableObjectInt(25);
   }

   public float getFuelP() {
      int m = this.getMaxFuel();
      return m == 0?0.0F:(float)this.getFuel() / (float)m;
   }

   public boolean canUseFuel(boolean checkOtherSeet) {
      return this.getMaxFuel() <= 0 || this.getFuel() > 1 || this.isInfinityFuel(this.getControlOperator(), checkOtherSeet);
   }

   public boolean canUseFuel() {
      return this.canUseFuel(false);
   }

   public int getMaxFuel() {
      return this.getAcInfo() != null?this.getAcInfo().maxFuel:0;
   }

   public long getServiceFuel() {
      return this.serviceFuel;
   }

   /** Server-authoritative, saturating addition to the service reserve. */
   public void addServiceFuel(long amount) {
      if(!super.worldObj.isRemote && amount > 0L) {
         this.serviceFuel = Long.MAX_VALUE - this.serviceFuel < amount ? Long.MAX_VALUE : this.serviceFuel + amount;
      }
   }

   /** Server-authoritative deduction; returns the amount actually removed. */
   public long removeServiceFuel(long amount) {
      if(super.worldObj.isRemote || amount <= 0L) {
         return 0L;
      }
      long removed = Math.min(amount, this.serviceFuel);
      this.serviceFuel -= removed;
      return removed;
   }

   public void supplyFuel() {
      float range = this.getAcInfo() != null?this.getAcInfo().fuelSupplyRange:0.0F;
      if(range > 0.0F) {
         if(!super.worldObj.isRemote && this.getCountOnUpdate() % 10 == 0) {
            List list = super.worldObj.getEntitiesWithinAABB(MCH_EntityBaseVehicle.class, this.getBoundingBox().expand((double)range, (double)range, (double)range));

            if(this.getAcInfo().gasPump) {
               if(this.isDestroyed() || this.getSizeInventory() <= 0) {
                  return;
               }
               this.convertSolidServiceFuel();
               this.sortServiceTargets(list);
               for(int i = 0; i < list.size(); ++i) {
                  MCH_EntityBaseVehicle target = (MCH_EntityBaseVehicle)list.get(i);
                  if(this.isFiniteServiceTarget(target) && (!super.onGround || target.canSupply())
                          && target.getMaxFuel() > 0 && target.getFuel() < target.getMaxFuel()) {
                     int wanted = Math.min(30, target.getMaxFuel() - target.getFuel());
                     int moved = this.takeServiceFuel(wanted);
                     if(moved > 0) {
                        target.setFuel(target.getFuel() + moved);
                        target.fuelSuppliedCount = 40;
                     }
                  }
               }
               return;
            }

            for(int i = 0; i < list.size(); ++i) {
               MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle)list.get(i);
               if(!W_Entity.isEqual(this, ac)) {
                  if((!super.onGround || ac.canSupply()) && ac.getFuel() < ac.getMaxFuel()) {
                     int fc = ac.getMaxFuel() - ac.getFuel();
                     if(fc > 30) {
                        fc = 30;
                     }

                     ac.setFuel(ac.getFuel() + fc);
                  }

                  ac.fuelSuppliedCount = 40;
               }
            }
         }

      }
   }

   private boolean isFiniteServiceTarget(MCH_EntityBaseVehicle target) {
      return target != null && !W_Entity.isEqual(this, target) && !target.isDestroyed()
              && (!this.getAcInfo().forceY || MathHelper.floor_double(super.posY) == MathHelper.floor_double(target.posY));
   }

   private void sortServiceTargets(List targets) {
      Collections.sort(targets, new Comparator() {
         public int compare(Object left, Object right) {
            Entity a = (Entity)left;
            Entity b = (Entity)right;
            int distance = Double.compare(MCH_EntityBaseVehicle.this.getDistanceSqToEntity(a), MCH_EntityBaseVehicle.this.getDistanceSqToEntity(b));
            return distance != 0 ? distance : Integer.compare(W_Entity.getEntityId(a), W_Entity.getEntityId(b));
         }
      });
   }

   private void convertSolidServiceFuel() {
      for(int slot = 0; slot < this.getSizeInventory(); ++slot) {
         ItemStack stack = this.getStackInSlot(slot);
         long value = 0L;
         ItemStack empty = null;
         if(stack != null && stack.stackSize > 0) {
            if(stack.getItem() == Items.coal && stack.getItemDamage() == 0) value = 100L;
            else if(stack.getItem() == Items.coal && stack.getItemDamage() == 1) value = 75L;
            else if(stack.getItem() == Item.getItemFromBlock(Blocks.coal_block)) value = 900L;
            else if(stack.getItem() instanceof MCH_ItemFuel) {
               value = mcheli.compat.MCH_FuelCompat.getFuel(stack);
               empty = new ItemStack(stack.getItem(), 1, stack.getMaxDamage());
            } else {
               mcheli.compat.MCH_FuelCompat.FuelContainer input = mcheli.compat.MCH_FuelCompat.getInput(stack);
               if(input != null) {
                  value = input.units;
                  empty = input.getEmpty();
               }
            }
         }
         if(value > 0L) {
            int count = 0;
            while(count < stack.stackSize && this.serviceFuel <= Long.MAX_VALUE - value) {
               this.addServiceFuel(value);
               ++count;
            }
            if(count > 0) this.decrStackSize(slot, count);
            if(this.getStackInSlot(slot) != null && this.getStackInSlot(slot).stackSize <= 0) this.setInventorySlotContents(slot, (ItemStack)null);
            if(empty != null && count > 0) this.returnFuelContainers(slot, empty, count);
         }
      }
   }

   private void returnFuelContainers(int sourceSlot, ItemStack empty, int count) {
      // Use the consumed slot and cargo space before dropping any overflow on the owning server thread.
      if(this.getStackInSlot(sourceSlot) == null) {
         ItemStack returned = empty.copy();
         returned.stackSize = Math.min(count, returned.getMaxStackSize());
         this.setInventorySlotContents(sourceSlot, returned);
         count -= returned.stackSize;
      }
      for(int slot = 0; count > 0 && slot < this.getSizeInventory(); ++slot) {
         ItemStack present = this.getStackInSlot(slot);
         if(present != null && (!present.isItemEqual(empty) || !ItemStack.areItemStackTagsEqual(present, empty))) continue;
         int space = empty.getMaxStackSize() - (present == null ? 0 : present.stackSize);
         int moved = Math.min(space, count);
         if(moved <= 0) continue;
         if(present == null) {
            present = empty.copy();
            present.stackSize = moved;
         } else present.stackSize += moved;
         this.setInventorySlotContents(slot, present);
         count -= moved;
      }
      while(count > 0) {
         ItemStack overflow = empty.copy();
         overflow.stackSize = Math.min(count, overflow.getMaxStackSize());
         this.worldObj.spawnEntityInWorld(new EntityItem(this.worldObj, this.posX, this.posY, this.posZ, overflow));
         count -= overflow.stackSize;
      }
   }

   private int takeServiceFuel(int wanted) {
      int moved = (int)this.removeServiceFuel(wanted);
      for(int slot = 0; moved < wanted && slot < this.getSizeInventory(); ++slot) {
         ItemStack stack = this.getStackInSlot(slot);
         if(stack != null && stack.getItem() instanceof MCH_ItemFuel) {
            int amount = mcheli.compat.MCH_FuelCompat.drain(stack, wanted - moved);
            if(amount > 0) {
               this.setInventorySlotContents(slot, stack);
               moved += amount;
            }
         }
      }
      return moved;
   }

   public void updateFuel() {
      if(this.getMaxFuel() != 0) {
         if(this.fuelSuppliedCount > 0) {
            --this.fuelSuppliedCount;
         }

         if(!this.isDestroyed() && !super.worldObj.isRemote) {
            double effectiveThrottle = Math.max(this.getThrottle(), this.getAccessoryThrottle());
            if(this.getCountOnUpdate() % 20 == 0 && this.getFuel() > 1 && effectiveThrottle > 0.0D && this.fuelSuppliedCount <= 0) {
               double curFuel = effectiveThrottle * 1.4D;
               if(curFuel > 1.0D) {
                  curFuel = 1.0D;
               }

               this.fuelConsumption += curFuel * (double)this.getAcInfo().fuelConsumption * (double)this.getFuelConsumptionFactor();
               if(this.fuelConsumption > 1.0D) {
                  int fuel = (int)this.fuelConsumption;
                  this.fuelConsumption -= (double)fuel;
                  this.setFuel(this.getFuel() - fuel);
               }
            }

            int result = this.getFuel();
            if(this.canSupply() && this.getCountOnUpdate() % 10 == 0 && result < this.getMaxFuel()) {
               for(int i = 0; i < 3; ++i) {
                  if(result < this.getMaxFuel()) {
                     ItemStack itemStack = this.getGuiInventory().getFuelSlotItemStack(i);
                     if(itemStack != null && itemStack.getItem() instanceof MCH_ItemFuel) {
                        int fc = mcheli.compat.MCH_FuelCompat.drain(itemStack, Math.min(100, this.getMaxFuel() - result));
                        result += fc;
                     }
                  }
               }

               if(this.getFuel() != result) {
                  MCH_Achievement.addStat(super.riddenByEntity, MCH_Achievement.supplyFuel, 1);
               }

               this.setFuel(result);
            }
         }

      }
   }

   protected double getAccessoryThrottle() {
      return 0.0D;
   }

   public float getFuelConsumptionFactor() {
      return 1.0F;
   }

   public void updateSupplyAmmo() {
      if(!super.worldObj.isRemote) {
         boolean isReloading = false;
         if(this.getRiddenByEntity() instanceof EntityPlayer && !this.getRiddenByEntity().isDead && ((EntityPlayer)this.getRiddenByEntity()).openContainer instanceof MCH_BaseVehicleGuiContainer) {
            isReloading = true;
         }

         this.setCommonStatus(2, isReloading);
         if(!this.isDestroyed() && this.beforeSupplyAmmo && !isReloading) {
            this.reloadAllWeapon();
            MCH_PacketNotifyAmmoNum.sendAllAmmoNum(this, (EntityPlayer)null);
         }

         this.beforeSupplyAmmo = isReloading;
      }

      if(this.getCommonStatus(2)) {
         this.supplyAmmoWait = 20;
      }

      if(this.supplyAmmoWait > 0) {
         --this.supplyAmmoWait;
      }

   }


   public boolean canAcceptAmmo(ItemStack stack) {
      return this.getAmmoSpaceRemaining(stack) > 0;
   }

   public int getAmmoSpaceRemaining(ItemStack stack) {
      if(stack == null || stack.stackSize <= 0 || this.getWeaponNum() <= 0) {
         return 0;
      }
      int space = 0;
      for(int wid = 0; wid < this.getWeaponNum(); ++wid) {
         MCH_WeaponSet ws = this.getWeapon(wid);
         ItemStack required = getSingleAmmoInput(ws);
         if(MCH_AmmoSupply.matches(stack, required)) {
            space += ws.getSupplySpace();
         }
      }
      return space;
   }

   public int trySupplyAmmoFromStack(ItemStack stack, EntityPlayer player) {
      if(super.worldObj.isRemote || stack == null || stack.stackSize <= 0 || this.isDestroyed()) {
         return 0;
      }

      int consumed = 0;
      for(int wid = 0; wid < this.getWeaponNum() && stack.stackSize > 0; ++wid) {
         MCH_WeaponSet ws = this.getWeapon(wid);
         int used = trySupplyAmmoToWeapon(ws, stack);
         if(used > 0) {
            consumed += used;
            if(ws.getAmmoNum() <= 0) {
               ws.reloadMag();
            }
            MCH_PacketNotifyAmmoNum.sendAmmoNum(this, player, wid);
         }
      }

      if(consumed > 0) {
         MCH_PacketNotifyAmmoNum.sendAllAmmoNum(this, player);
      }
      return consumed;
   }

   private int trySupplyAmmoToWeapon(MCH_WeaponSet ws, ItemStack stack) {
      int space = ws.getSupplySpace();
      if(space <= 0) return 0;
      ItemStack required = getSingleAmmoInput(ws);
      if(!MCH_AmmoSupply.matches(stack, required)) return 0;
      int packages = Math.min(ws.getSupplyPackagesNeeded(), stack.stackSize / required.stackSize);
      if(packages <= 0) return 0;
      int consumed = packages * required.stackSize;
      stack.stackSize -= consumed;
      ws.supplyRestAllAmmo(packages);
      return consumed;
   }

   private static ItemStack getSingleAmmoInput(MCH_WeaponSet ws) {
      List<ItemStack> required = MCH_AmmoSupply.getRequiredItems(ws.getInfo());
      return required.size() == 1 ? required.get(0) : null;
   }

   public void supplyAmmo(int weaponID) {
      if(super.worldObj.isRemote) {
         this.getWeapon(weaponID).supplyRestAllAmmo();
      } else if(this.getRiddenByEntity() instanceof EntityPlayer) {
         this.supplyAmmo((EntityPlayer)this.getRiddenByEntity(), weaponID);
      }
   }

   public void supplyAmmo(EntityPlayer player, int weaponId) {
      if(super.worldObj.isRemote || !this.canReplenishWeapon(weaponId)) return;
      MCH_WeaponSet ws = this.getWeapon(weaponId);
      List<ItemStack> required = MCH_AmmoSupply.getRequiredItems(ws.getInfo());
      int packages = MCH_AmmoSupply.consumePackages(required, player.inventory,
            player.inventory.mainInventory.length, 1, true);
      if(packages > 0) {
         ws.supplyRestAllAmmo(packages);
         MCH_Achievement.addStat(player, MCH_Achievement.supplyAmmo, 1);
      }
      MCH_PacketNotifyAmmoNum.sendAmmoNum(this, player, weaponId);
   }

   public void supplyAmmoToOtherAircraft() {
      float range = this.getAcInfo() != null?this.getAcInfo().ammoSupplyRange:0.0F;
      if(range > 0.0F) {
         if(!super.worldObj.isRemote && this.getCountOnUpdate() % 40 == 0) {
            List list = super.worldObj.getEntitiesWithinAABB(MCH_EntityBaseVehicle.class, this.getBoundingBox().expand((double)range, (double)range, (double)range));

            if(this.getAcInfo().ammoLoader) {
               if(this.isDestroyed() || this.getSizeInventory() <= 0) {
                  return;
               }
               this.sortServiceTargets(list);
               for(int i = 0; i < list.size(); ++i) {
                  MCH_EntityBaseVehicle target = (MCH_EntityBaseVehicle)list.get(i);
                  if(!this.isFiniteServiceTarget(target) || !target.canSupply()) continue;
                  for(int wid = 0; wid < target.getWeaponNum(); ++wid) {
                     if(this.supplyCargoAmmoPackage(target, wid)) {
                        MCH_WeaponSet ws = target.getWeapon(wid);
                        if(ws.getAmmoNum() <= 0) ws.reloadMag();
                        MCH_PacketNotifyAmmoNum.sendAmmoNum(target, target.getEntityByWeaponId(wid) instanceof EntityPlayer
                                ? (EntityPlayer)target.getEntityByWeaponId(wid) : null, wid);
                        MCH_PacketNotifyAmmoNum.sendAllAmmoNum(target, (EntityPlayer)null);
                     }
                  }
               }
               return;
            }

            for(int i = 0; i < list.size(); ++i) {
               MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle)list.get(i);
               if(!W_Entity.isEqual(this, ac) && ac.canSupply()) {
                  for(int wid = 0; wid < ac.getWeaponNum(); ++wid) {
                     MCH_WeaponSet ws = ac.getWeapon(wid);
                     int num = ws.getRestAllAmmoNum() + ws.getAmmoNum();
                     if(ws.getSupplySpace() > 0) {
                        int ammo = ws.getAllAmmoNum() / 10;
                        if(ammo < 1) {
                           ammo = 1;
                        }

                        ws.setRestAllAmmoNum(ws.getRestAllAmmoNum() + ammo);
                        EntityPlayer player = ac.getEntityByWeaponId(wid);
                        if(num != ws.getRestAllAmmoNum() + ws.getAmmoNum()) {
                           if(ws.getAmmoNum() <= 0) {
                              ws.reloadMag();
                           }

                           MCH_PacketNotifyAmmoNum.sendAmmoNum(ac, player, wid);
                        }
                     }
                  }
               }
            }
         }

      }
   }

   private boolean supplyCargoAmmoPackage(MCH_EntityBaseVehicle target, int weaponId) {
      MCH_WeaponSet ws = target.getWeapon(weaponId);
      int needed = ws.getSupplyPackagesNeeded();
      if(needed <= 0) return false;
      int cycleLimit = Math.max(1, ws.getAllAmmoNum() / 10);
      int limit = Math.min(needed, Math.max(1, cycleLimit / ws.getInfo().suppliedNum));
      List<ItemStack> required = MCH_AmmoSupply.getRequiredItems(ws.getInfo());
      int packages = MCH_AmmoSupply.consumePackages(required, this, this.getSizeInventory(), limit, false);
      if(packages <= 0) return false;
      ws.supplyRestAllAmmo(packages);
      return true;
   }

   private boolean canReplenishWeapon(int weaponId) {
      return weaponId >= 0 && weaponId < this.getWeaponNum() && !this.isDestroyed()
            && this.getWeapon(weaponId).getSupplySpace() > 0
            && MCH_Lib.getBlockIdY(this, 1, -3) != 0 && this.canSupply();
   }

   public boolean canPlayerSupplyAmmo(EntityPlayer player, int weaponId) {
      if(!this.canReplenishWeapon(weaponId)) return false;
      List<ItemStack> required = MCH_AmmoSupply.getRequiredItems(this.getWeapon(weaponId).getInfo());
      return MCH_AmmoSupply.availablePackages(required, player.inventory,
            player.inventory.mainInventory.length, 1, true) == 1;
   }

   public static String getSkinOverlayTextureName(String baseName, String overlayName) {
      String overlay = overlayName != null && overlayName.startsWith("skinoverlays/") ? overlayName : "skinoverlays/" + overlayName;
      String base = baseName;
      int overlaySeparator = base != null ? base.indexOf("|skinoverlays/") : -1;
      if(overlaySeparator >= 0) {
         base = base.substring(0, overlaySeparator);
      }
      return (base != null && !base.isEmpty() && !base.startsWith("skinoverlays/") ? base : "") + "|" + overlay;
   }

   public static String getTexturePath(String directory, String textureName) {
      if(textureName != null && textureName.startsWith("skinoverlays/")) {
         return "textures/" + textureName + ".png";
      }
      return "textures/" + directory + "/" + textureName + ".png";
   }

   public MCH_EntityBaseVehicle setTextureName(String name) {
      if(name != null && !name.isEmpty()) {
         this.getDataWatcher().updateObject(21, String.valueOf(name));
      }

      return this;
   }

   public String getTextureName() {
      return this.getDataWatcher().getWatchableObjectString(21);
   }

   public void switchNextTextureName() {
      if(this.getAcInfo() != null) {
         String currentTexture = this.getTextureName();
         int overlaySeparator = currentTexture != null ? currentTexture.indexOf("|skinoverlays/") : -1;
         if(overlaySeparator >= 0) {
            currentTexture = currentTexture.substring(0, overlaySeparator);
         }
         this.setTextureName(this.getAcInfo().getNextTextureName(currentTexture));
      }

   }

   public void zoomCamera() {
      if(this.canZoom()) {
         float z = this.camera.getCameraZoom();
         if((double)z >= (double)this.getZoomMax() - 0.01D) {
            z = 1.0F;
         } else {
            z *= 2.0F;
            if(z >= (float)this.getZoomMax()) {
               z = (float)this.getZoomMax();
            }
         }

         this.camera.setCameraZoom((double)z <= (double)this.getZoomMax() + 0.01D?z:1.0F);
      }

   }

   public int getZoomMax() {
      return this.getZoomMax(this.worldObj.isRemote && this.hasOpticViews() ? MCH_Lib.getClientPlayer() : null);
   }

   public int getZoomMax(Entity viewer) {
      int zoom = this.getAcInfo() != null ? this.getAcInfo().cameraZoom : 1;
      MCH_VehicleComponent optic = viewer == null ? null : this.getActiveOptic(viewer);
      if(optic != null) {
         switch(optic.getState()) {
         case DESTROYED: return 1;
         case DAMAGED: return Math.max(1, zoom / 2);
         default: break;
         }
      }
      return zoom;
   }

   public boolean canZoom() {
      return this.getZoomMax() > 1;
   }

   public boolean canSwitchCameraMode() {
      return this.isDestroyed()?false:this.getAcInfo() != null && this.getAcInfo().isEnableNightVision;
   }

   public boolean canSwitchCameraMode(int seatID) {
      return this.canSwitchCameraMode() && this.camera.isValidUid(seatID)
            && !this.isOpticViewBlocked(this.getWeaponOperator(seatID));
   }

   public int getCameraMode(EntityPlayer player) {
      return this.isOpticViewBlocked(player) ? MCH_Camera.MODE_NORMAL : this.camera.getMode(this.getSeatIdByEntity(player));
   }

   public String getCameraModeName(EntityPlayer player) {
      return this.isOpticViewBlocked(player) ? "" : this.camera.getModeName(this.getSeatIdByEntity(player));
   }

   public void switchCameraMode(EntityPlayer player) {
      this.switchCameraMode(player, this.camera.getMode(this.getSeatIdByEntity(player)) + 1);
   }

   public void switchCameraMode(EntityPlayer player, int mode) {
      int seat = this.getSeatIdByEntity(player);
      if(this.hasOpticViews() && mode != MCH_Camera.MODE_NORMAL && !this.canSwitchCameraMode(seat)) {
         mode = MCH_Camera.MODE_NORMAL;
      }
      this.camera.setMode(seat, mode);
   }

   public void updateCameraViewers() {
      boolean enforceOptics = !this.worldObj.isRemote && this.hasOpticViews();
      for(int i = 0; i < this.getSeatNum() + 1; ++i) {
         Entity viewer = this.getWeaponOperator(i);
         if(enforceOptics) this.clearBlockedOpticMode(i, viewer);
         this.camera.updateViewer(i, viewer);
      }

   }

   private boolean clearBlockedOpticMode(int seat, Entity viewer) {
      if(this.camera.getMode(seat) != MCH_Camera.MODE_NORMAL && this.isOpticViewBlocked(viewer)) {
         this.camera.setMode(seat, MCH_Camera.MODE_NORMAL);
         return true;
      }
      return false;
   }

   public void updateLocalOpticCamera(Entity viewer) {
      if(!this.worldObj.isRemote || !this.hasOpticViews()) return;
      int maxZoom = this.getZoomMax(viewer);
      if(this.camera.getCameraZoom() > maxZoom) this.camera.setCameraZoom(maxZoom);
      int seat = this.getSeatIdByEntity(viewer);
      if(this.clearBlockedOpticMode(seat, viewer)) this.camera.updateViewer(seat, viewer);
   }

   public void updateRadar(int radarSpeed) {
      if(this.entityRadar != null && this.isRadarActive()) {
         this.radarRotate += radarSpeed;
         if(this.radarRotate >= 360) {
            this.radarRotate = 0;
         }

         if(this.radarRotate == 0) {
            this.entityRadar.updateXZ(this, 64);
         }
      }

   }

   public int getRadarRotate() {
      return this.radarRotate;
   }

   public void initRadar() {
      if(this.entityRadar != null) {
         this.entityRadar.clear();
      }
      this.radarRotate = 0;
   }

   public ArrayList getRadarEntityList() {
      return this.entityRadar != null ? this.entityRadar.getEntityList() : new ArrayList();
   }

   public ArrayList getRadarEnemyList() {
      return this.entityRadar != null ? this.entityRadar.getEnemyList() : new ArrayList();
   }

  // @Override
  // public void moveEntity(double parX, double parY, double parZ) {
  //    // Check the block under the tank
  //    Block blockUnder = MCH_Lib.getBlockY(this, 3, -2, false);
//
  //    // If the block is soul sand, reduce movement speed
  //    if (blockUnder == Blocks.soul_sand) {
  //       parX *= 0.8; // Reduce X movement by 20%
  //       parZ *= 0.8; // Reduce Z movement by 20%
  //    }
//
  //    // Proceed with original movement logic
  //    super.moveEntity(parX, parY, parZ);
  // }

   @Override
   public void moveEntity(double par1, double par3, double par5) {
      if(this.getAcInfo() != null) {
         super.worldObj.theProfiler.startSection("move");
         super.ySize *= 0.4F;
         double d3 = super.posX;
         double d4 = super.posY;
         double d5 = super.posZ;
         double d6 = par1;
         double d7 = par3;
         double d8 = par5;
         AxisAlignedBB axisalignedbb = super.boundingBox.copy();
         List list = getCollidingBoundingBoxes(this, super.boundingBox.addCoord(par1, par3, par5));

         for(int flag1 = 0; flag1 < list.size(); ++flag1) {
            par3 = ((AxisAlignedBB)list.get(flag1)).calculateYOffset(super.boundingBox, par3);
         }

         super.boundingBox.offset(0.0D, par3, 0.0D);
         if(!super.field_70135_K && d7 != par3) {
            par5 = 0.0D;
            par3 = 0.0D;
            par1 = 0.0D;
         }

         boolean result = super.onGround || d7 != par3 && d7 < 0.0D;

         int j;
         for(j = 0; j < list.size(); ++j) {
            par1 = ((AxisAlignedBB)list.get(j)).calculateXOffset(super.boundingBox, par1);
         }

         super.boundingBox.offset(par1, 0.0D, 0.0D);
         if(!super.field_70135_K && d6 != par1) {
            par5 = 0.0D;
            par3 = 0.0D;
            par1 = 0.0D;
         }

         for(j = 0; j < list.size(); ++j) {
            par5 = ((AxisAlignedBB)list.get(j)).calculateZOffset(super.boundingBox, par5);
         }

         super.boundingBox.offset(0.0D, 0.0D, par5);
         if(!super.field_70135_K && d8 != par5) {
            par5 = 0.0D;
            par3 = 0.0D;
            par1 = 0.0D;
         }

         if(super.stepHeight > 0.0F && result && super.ySize < 0.05F && (d6 != par1 || d8 != par5)) {
            double d12 = par1;
            double d10 = par3;
            double d11 = par5;
            par1 = d6;
            par3 = (double)super.stepHeight;
            par5 = d8;
            AxisAlignedBB throwable = super.boundingBox.copy();
            super.boundingBox.setBB(axisalignedbb);
            list = getCollidingBoundingBoxes(this, super.boundingBox.addCoord(d6, par3, d8));

            int k;
            for(k = 0; k < list.size(); ++k) {
               par3 = ((AxisAlignedBB)list.get(k)).calculateYOffset(super.boundingBox, par3);
            }

            super.boundingBox.offset(0.0D, par3, 0.0D);
            if(!super.field_70135_K && d7 != par3) {
               par5 = 0.0D;
               par3 = 0.0D;
               par1 = 0.0D;
            }

            for(k = 0; k < list.size(); ++k) {
               par1 = ((AxisAlignedBB)list.get(k)).calculateXOffset(super.boundingBox, par1);
            }

            super.boundingBox.offset(par1, 0.0D, 0.0D);
            if(!super.field_70135_K && d6 != par1) {
               par5 = 0.0D;
               par3 = 0.0D;
               par1 = 0.0D;
            }

            for(k = 0; k < list.size(); ++k) {
               par5 = ((AxisAlignedBB)list.get(k)).calculateZOffset(super.boundingBox, par5);
            }

            super.boundingBox.offset(0.0D, 0.0D, par5);
            if(!super.field_70135_K && d8 != par5) {
               par5 = 0.0D;
               par3 = 0.0D;
               par1 = 0.0D;
            }

            if(!super.field_70135_K && d7 != par3) {
               par5 = 0.0D;
               par3 = 0.0D;
               par1 = 0.0D;
            } else {
               par3 = (double)(-super.stepHeight);

               for(k = 0; k < list.size(); ++k) {
                  par3 = ((AxisAlignedBB)list.get(k)).calculateYOffset(super.boundingBox, par3);
               }

               super.boundingBox.offset(0.0D, par3, 0.0D);
            }

            if(d12 * d12 + d11 * d11 >= par1 * par1 + par5 * par5) {
               par1 = d12;
               par3 = d10;
               par5 = d11;
               super.boundingBox.setBB(throwable);
            }
         }

         super.worldObj.theProfiler.endSection();
         super.worldObj.theProfiler.startSection("rest");
         super.posX = (super.boundingBox.minX + super.boundingBox.maxX) / 2.0D;
         super.posY = super.boundingBox.minY + (double)super.yOffset - (double)super.ySize;
         super.posZ = (super.boundingBox.minZ + super.boundingBox.maxZ) / 2.0D;
         super.isCollidedHorizontally = d6 != par1 || d8 != par5;
         super.isCollidedVertically = d7 != par3;
         super.onGround = d7 != par3 && d7 < 0.0D;
         super.isCollided = super.isCollidedHorizontally || super.isCollidedVertically;
         this.updateFallState(par3, super.onGround);
         if(d6 != par1) {
            super.motionX = 0.0D;
         }

         if(d7 != par3) {
            super.motionY = 0.0D;
         }

         if(d8 != par5) {
            super.motionZ = 0.0D;
         }

         double result2 = super.posX - d3;
         result2 = super.posY - d4;
         result2 = super.posZ - d5;

         try {
            this.doBlockCollisions();
         } catch (Throwable throwable2) {
            CrashReport crashreport = CrashReport.makeCrashReport(throwable2, "Checking entity tile collision");
            CrashReportCategory crashreportcategory = crashreport.makeCategory("Entity being checked for collision");
            this.addEntityCrashInfo(crashreportcategory);
            throw new ReportedException(crashreport);
         }

         super.worldObj.theProfiler.endSection();
      }
   }

   private void handleStepHeightMovement(double par1, double par3, double par5, double deltaX, double deltaY, double deltaZ, AxisAlignedBB initialBoundingBox, List<AxisAlignedBB> collisionBoxes) {
      // Store initial deltas
      double initialDeltaX = par1;
      double initialDeltaY = par3;
      double initialDeltaZ = par5;

      // Attempt step height movement
      par1 = deltaX;
      par3 = (double) super.stepHeight;
      par5 = deltaZ;

      // Create a copy of the bounding box
      AxisAlignedBB stepBoundingBox = super.boundingBox.copy();
      super.boundingBox.setBB(initialBoundingBox);

      // Get colliding bounding boxes
      List<AxisAlignedBB> stepCollisionBoxes = getCollidingBoundingBoxes(this, super.boundingBox.addCoord(deltaX, par3, deltaZ));

      // Calculate Y offset based on collisions
      for (AxisAlignedBB box : stepCollisionBoxes) {
         par3 = box.calculateYOffset(super.boundingBox, par3);
      }

      // Offset bounding box by calculated Y offset
      super.boundingBox.offset(0.0D, par3, 0.0D);

      // Check if movement is obstructed
      if (!super.field_70135_K && deltaY != par3) {
         deltaX = deltaY = deltaZ = 0.0D;
      }

      // Calculate X offset based on collisions
      for (AxisAlignedBB box : stepCollisionBoxes) {
         par1 = box.calculateXOffset(super.boundingBox, par1);
      }

      // Offset bounding box by calculated X offset
      super.boundingBox.offset(par1, 0.0D, 0.0D);

      // Check if movement is obstructed
      if (!super.field_70135_K && deltaX != par1) {
         deltaX = deltaY = deltaZ = 0.0D;
      }

      // Calculate Z offset based on collisions
      for (AxisAlignedBB box : stepCollisionBoxes) {
         par5 = box.calculateZOffset(super.boundingBox, par5);
      }

      // Offset bounding box by calculated Z offset
      super.boundingBox.offset(0.0D, 0.0D, par5);

      // Check if movement is obstructed
      if (!super.field_70135_K && deltaZ != par5) {
         deltaX = deltaY = deltaZ = 0.0D;
      }

      // Revert to initial deltas if step movement was less efficient
      if (initialDeltaX * initialDeltaX + initialDeltaZ * initialDeltaZ >= par1 * par1 + par5 * par5) {
         par1 = initialDeltaX;
         par3 = initialDeltaY;
         par5 = initialDeltaZ;
         super.boundingBox.setBB(stepBoundingBox);
      }
   }

   private void updateEntityPosition() {
      super.posX = (super.boundingBox.minX + super.boundingBox.maxX) / 2.0D;
      super.posY = super.boundingBox.minY + (double) super.yOffset - (double) super.ySize;
      super.posZ = (super.boundingBox.minZ + super.boundingBox.maxZ) / 2.0D;
   }

   private void handleBlockCollisions() {
      try {
         this.doBlockCollisions();
      } catch (Throwable throwable) {
         CrashReport crashReport = CrashReport.makeCrashReport(throwable, "Checking entity tile collision");
         CrashReportCategory crashReportCategory = crashReport.makeCategory("Entity being checked for collision");
         this.addEntityCrashInfo(crashReportCategory);
         throw new ReportedException(crashReport);
      }
   }

   private void addExtraBoundingBoxBlockCollisions(AxisAlignedBB baseSweepBox, List collidingBoundingBoxes) {
      if(this.extraBoundingBox == null || this.extraBoundingBox.length <= 0) {
         return;
      }

      MCH_BoundingBox[] boxes = this.getCalculatedExtraBoundingBoxes();
      if(boxes == null || boxes.length <= 0) {
         return;
      }

      double motionX = this.getSweptMotionX(baseSweepBox);
      double motionY = this.getSweptMotionY(baseSweepBox);
      double motionZ = this.getSweptMotionZ(baseSweepBox);
      double baseCenterX = (super.boundingBox.minX + super.boundingBox.maxX) / 2.0D;
      double baseCenterY = (super.boundingBox.minY + super.boundingBox.maxY) / 2.0D;
      double baseCenterZ = (super.boundingBox.minZ + super.boundingBox.maxZ) / 2.0D;

      for(int boxIndex = 0; boxIndex < boxes.length; ++boxIndex) {
         if(this.acInfo.isWorkshopEraBank(boxes[boxIndex].componentId)
               && !this.isProjectileComponentActive(boxes[boxIndex].componentId)) continue;
         AxisAlignedBB extraBox = boxes[boxIndex].boundingBox;
         AxisAlignedBB extraSweepBox = extraBox.addCoord(motionX, motionY, motionZ);
         ArrayList extraCollisions = new ArrayList();
         this.addBlockCollisionsToList(extraSweepBox, extraCollisions);
         double extraCenterX = (extraBox.minX + extraBox.maxX) / 2.0D;
         double extraCenterY = (extraBox.minY + extraBox.maxY) / 2.0D;
         double extraCenterZ = (extraBox.minZ + extraBox.maxZ) / 2.0D;
         double offsetX = baseCenterX - extraCenterX;
         double offsetY = baseCenterY - extraCenterY;
         double offsetZ = baseCenterZ - extraCenterZ;

         for(int collisionIndex = 0; collisionIndex < extraCollisions.size(); ++collisionIndex) {
            AxisAlignedBB collisionBox = (AxisAlignedBB)extraCollisions.get(collisionIndex);
            collidingBoundingBoxes.add(collisionBox.getOffsetBoundingBox(offsetX, offsetY, offsetZ));
         }
      }
   }

   private double getSweptMotionX(AxisAlignedBB sweepBox) {
      if(sweepBox.minX < super.boundingBox.minX) {
         return sweepBox.minX - super.boundingBox.minX;
      }
      if(sweepBox.maxX > super.boundingBox.maxX) {
         return sweepBox.maxX - super.boundingBox.maxX;
      }
      return 0.0D;
   }

   private double getSweptMotionY(AxisAlignedBB sweepBox) {
      if(sweepBox.minY < super.boundingBox.minY) {
         return sweepBox.minY - super.boundingBox.minY;
      }
      if(sweepBox.maxY > super.boundingBox.maxY) {
         return sweepBox.maxY - super.boundingBox.maxY;
      }
      return 0.0D;
   }

   private double getSweptMotionZ(AxisAlignedBB sweepBox) {
      if(sweepBox.minZ < super.boundingBox.minZ) {
         return sweepBox.minZ - super.boundingBox.minZ;
      }
      if(sweepBox.maxZ > super.boundingBox.maxZ) {
         return sweepBox.maxZ - super.boundingBox.maxZ;
      }
      return 0.0D;
   }

   private void addBlockCollisionsToList(AxisAlignedBB targetBox, List collidingBoundingBoxes) {
      int minX = MathHelper.floor_double(targetBox.minX);
      int maxX = MathHelper.floor_double(targetBox.maxX + 1.0D);
      int minY = MathHelper.floor_double(targetBox.minY);
      int maxY = MathHelper.floor_double(targetBox.maxY + 1.0D);
      int minZ = MathHelper.floor_double(targetBox.minZ);
      int maxZ = MathHelper.floor_double(targetBox.maxZ + 1.0D);

      for(int x = minX; x < maxX; ++x) {
         for(int z = minZ; z < maxZ; ++z) {
            if(super.worldObj.blockExists(x, 64, z)) {
               for(int y = minY - 1; y < maxY; ++y) {
                  Block block = W_WorldFunc.getBlock(super.worldObj, x, y, z);
                  if(block != null) {
                     block.addCollisionBoxesToList(super.worldObj, x, y, z, targetBox, collidingBoundingBoxes, this);
                  }
               }
            }
         }
      }
   }

   public static List getCollidingBoundingBoxes(Entity par1Entity, AxisAlignedBB par2AxisAlignedBB) {
      return getCollidingBoundingBoxes(par1Entity, par2AxisAlignedBB, true);
   }

   /** World-space obstacles for a single civilian body component, without legacy remapping. */
   protected List<AxisAlignedBB> getBodyComponentCollisions(AxisAlignedBB sweep) {
      return getCollidingBoundingBoxes(this, sweep, false);
   }

   protected List<AxisAlignedBB> getBodyComponentCollisions(AxisAlignedBB sweep, java.util.Map<AxisAlignedBB, String> sources) {
      return getCollidingBoundingBoxes(this, sweep, false, sources);
   }

   private static List getCollidingBoundingBoxes(Entity par1Entity, AxisAlignedBB par2AxisAlignedBB, boolean includeExtraBoxes) {
      return getCollidingBoundingBoxes(par1Entity, par2AxisAlignedBB, includeExtraBoxes, null);
   }

   private static List getCollidingBoundingBoxes(Entity par1Entity, AxisAlignedBB par2AxisAlignedBB,
         boolean includeExtraBoxes, java.util.Map<AxisAlignedBB, String> sources) {
      //todo: make creative players/non survival mode players not collide with aircraft collisions
      ArrayList collidingBoundingBoxes = new ArrayList();
      collidingBoundingBoxes.clear();
      int i = MathHelper.floor_double(par2AxisAlignedBB.minX);
      int j = MathHelper.floor_double(par2AxisAlignedBB.maxX + 1.0D);
      int k = MathHelper.floor_double(par2AxisAlignedBB.minY);
      int l = MathHelper.floor_double(par2AxisAlignedBB.maxY + 1.0D);
      int i1 = MathHelper.floor_double(par2AxisAlignedBB.minZ);
      int j1 = MathHelper.floor_double(par2AxisAlignedBB.maxZ + 1.0D);

      for(int d0 = i; d0 < j; ++d0) {
         for(int l1 = i1; l1 < j1; ++l1) {
            if(par1Entity.worldObj.blockExists(d0, 64, l1)) {
               for(int list = k - 1; list < l; ++list) {
                  Block j2 = W_WorldFunc.getBlock(par1Entity.worldObj, d0, list, l1);
                  if(j2 != null) {
                     int first = collidingBoundingBoxes.size();
                     j2.addCollisionBoxesToList(par1Entity.worldObj, d0, list, l1, par2AxisAlignedBB, collidingBoundingBoxes, par1Entity);
                     if(sources != null) for(int index = first; index < collidingBoundingBoxes.size(); ++index)
                        sources.put((AxisAlignedBB)collidingBoundingBoxes.get(index), "block=" + d0 + "," + list + "," + l1);
                  }
               }
            }
         }
      }

      if(includeExtraBoxes && par1Entity instanceof MCH_EntityBaseVehicle) {
         MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle)par1Entity;
         vehicle.addExtraBoundingBoxBlockCollisions(par2AxisAlignedBB, collidingBoundingBoxes);
      }

      double result = 0.25D;
      List entities = par1Entity.worldObj.getEntitiesWithinAABBExcludingEntity(par1Entity, par2AxisAlignedBB.expand(result, result, result));

      for(int index = 0; index < entities.size(); ++index) {
         Entity entity = (Entity)entities.get(index);
         if(par1Entity instanceof MCH_EntityBaseVehicle
                 && ((MCH_EntityBaseVehicle)par1Entity).noCollisionEntities.containsKey(entity)) {
            continue;
         }
         if(!W_Lib.isEntityLivingBase(entity) && !(entity instanceof MCH_EntitySeat) && !(entity instanceof MCH_EntityHitBox)) {
            AxisAlignedBB axisalignedbb1 = entity.getBoundingBox();
            if(axisalignedbb1 != null && axisalignedbb1.intersectsWith(par2AxisAlignedBB)) {
               collidingBoundingBoxes.add(axisalignedbb1);
               if(sources != null) sources.put(axisalignedbb1, "entity=" + entity.getEntityId());
            }

            axisalignedbb1 = par1Entity.getCollisionBox(entity);
            if(axisalignedbb1 != null && axisalignedbb1.intersectsWith(par2AxisAlignedBB)) {
               collidingBoundingBoxes.add(axisalignedbb1);
               if(sources != null) sources.put(axisalignedbb1, "entity=" + entity.getEntityId());
            }
         }
      }

      return collidingBoundingBoxes;
   }


   private boolean isSubmergedForDamage() {
      MCH_BaseVehicleInfo info = this.getAcInfo();
      return info != null
         && !info.isFloat
         && MCH_Lib.isBlockInWater(super.worldObj, (int)(super.posX + 0.5D), (int)(super.posY + 1.5D + (double)info.submergedDamageHeight), (int)(super.posZ + 0.5D));
   }

   protected boolean isEngineWaterboarded() {
      return this.isSubmergedForDamage()
         && (this instanceof MCH_EntityTank || this instanceof MCP_EntityPlane || this instanceof MCH_EntityHeli);
   }

   protected boolean applyEngineWaterboardingThrottleCut() {
      if(this.isEngineWaterboarded()) {
         this.setCurrentThrottle(0.0D);
         this.setThrottle(0.0D);
         this.throttleUp = false;
         this.throttleDown = false;
         this.throttleBack = 0.0F;
         return true;
      }

      return false;
   }

   private void attackEntityFromWaterboarding(int damage) {
      MCH_BaseVehicleInfo info = this.getAcInfo();
      int shutdownHp = 0;
      if(info != null && info.engineShutdownThreshold > 0) {
         shutdownHp = (int)Math.ceil((double)this.getMaxHP() * (double)info.engineShutdownThreshold / 100.0D);
      }

      int cappedDamage = Math.min(Math.max(damage, 0), this.getHP() - shutdownHp);
      if(cappedDamage > 0) {
         this.attackEntityFrom(DamageSource.inWall, cappedDamage);
      }
   }

   protected void onUpdate_updateBlock() {
      MCH_Config configuration = MCH_MOD.config;
      if(MCH_Config.Collision_DestroyBlock.prmBool) {
         for(int l = 0; l < 4; ++l) {
            int i1 = MathHelper.floor_double(super.posX + ((double)(l % 2) - 0.5D) * 0.8D);
            int j1 = MathHelper.floor_double(super.posZ + ((double)(l / 2) - 0.5D) * 0.8D);

            for(int k1 = 0; k1 < 2; ++k1) {
               int l1 = MathHelper.floor_double(super.posY) + k1;
               Block block = W_WorldFunc.getBlock(super.worldObj, i1, l1, j1);
               if(!W_Block.isNull(block)) {
                  if(block == W_Block.getSnowLayer()) {
                     super.worldObj.setBlockToAir(i1, l1, j1);
                  }

                  if(block == Blocks.waterlily || block == Blocks.cake) {
                     W_WorldFunc.destroyBlock(super.worldObj, i1, l1, j1, false);
                  }
               }
            }
         }

      }
   }

   public void onUpdate_ParticleSmoke() {
      if(super.worldObj.isRemote) {
         if(this.getCurrentThrottle() > 0.10000000149011612D) {
            float yaw = this.getRotYaw();
            float pitch = this.getRotPitch();
            float roll = this.getRotRoll();
            MCH_WeaponSet ws = this.getCurrentWeapon(this.getControlOperator());
            if(ws.getFirstWeapon() instanceof MCH_WeaponSmoke) {
               for(int i = 0; i < ws.getWeaponNum(); ++i) {
                  MCH_WeaponBase wb = ws.getWeapon(i);
                  if(wb != null) {
                     MCH_WeaponInfo wi = wb.getInfo();
                     if(wi != null) {
                        Vec3 rot = MCH_Lib.RotVec3(0.0D, 0.0D, 1.0D, -yaw - 180.0F + wb.fixRotationYaw, pitch - wb.fixRotationPitch, roll);
                        if((double)super.rand.nextFloat() <= this.getCurrentThrottle() * 1.5D) {
                           Vec3 pos = MCH_Lib.RotVec3(wb.position, -yaw, -pitch, -roll);
                           double x = super.posX + pos.xCoord + rot.xCoord;
                           double y = super.posY + pos.yCoord + rot.yCoord;
                           double z = super.posZ + pos.zCoord + rot.zCoord;

                           for(int smk = 0; smk < wi.smokeNum; ++smk) {
                              float c = super.rand.nextFloat() * 0.05F;
                              int maxAge = (int)(super.rand.nextDouble() * (double)wi.smokeMaxAge);
                              MCH_ParticleParam prm = new MCH_ParticleParam(super.worldObj, "smoke", x, y, z);
                              prm.setMotion(rot.xCoord * (double)wi.acceleration + (super.rand.nextDouble() - 0.5D) * 0.2D, rot.yCoord * (double)wi.acceleration + (super.rand.nextDouble() - 0.5D) * 0.2D, rot.zCoord * (double)wi.acceleration + (super.rand.nextDouble() - 0.5D) * 0.2D);
                              prm.size = ((float)super.rand.nextInt(5) + 5.0F) * wi.smokeSize;
                              prm.setColor(wi.color.a + super.rand.nextFloat() * 0.05F, wi.color.r + c, wi.color.g + c, wi.color.b + c);
                              prm.age = maxAge;
                              prm.toWhite = true;
                              prm.diffusible = true;
                              prm.visibleInThermal = true;
                              MCH_ParticlesUtil.spawnParticle(prm);
                           }
                        }
                     }
                  }
               }

            }
         }
      }
   }

   protected void onUpdate_ParticleSandCloud(boolean seaOnly) {
      if(!seaOnly || this.getAcInfo().enableSeaSurfaceParticle) {
         double particlePosY = (double)((int)super.posY);
         boolean b = false;
         float scale = this.getAcInfo().particlesScale * 3.0F;
         if(seaOnly) {
            scale *= 2.0F;
         }

         double throttle = this.getCurrentThrottle();
         throttle *= 2.0D;
         if(throttle > 1.0D) {
            throttle = 1.0D;
         }

         int count = seaOnly?(int)(scale * 7.0F):0;
         int rangeY = (int)(scale * 10.0F) + 1;

         int y;
         for(y = 0; y < rangeY && !b; ++y) {
            int pn = -1;

            while(pn <= 1) {
               int z = -1;

               while(true) {
                  if(z <= 1) {
                     label99: {
                        Block k = W_WorldFunc.getBlock(super.worldObj, (int)(super.posX + 0.5D) + pn, (int)(super.posY + 0.5D) - y, (int)(super.posZ + 0.5D) + z);
                        if(!b && k != null && !Block.isEqualTo(k, Blocks.air)) {
                           if(seaOnly && W_Block.isEqual(k, W_Block.getWater())) {
                              --count;
                           }

                           if(count <= 0) {
                              particlePosY = super.posY + 1.0D + (double)(scale / 5.0F) - (double)y;
                              b = true;
                              pn += 100;
                              break label99;
                           }
                        }

                        ++z;
                        continue;
                     }
                  }

                  ++pn;
                  break;
               }
            }
         }

         double result = (double)(rangeY - y + 1) / (5.0D * (double)scale) / 2.0D;
         if(b && this.getAcInfo().particlesScale > 0.01F) {
            for(int index = 0; index < (int)(throttle * 6.0D * result); ++index) {
               float r = (float)(super.rand.nextDouble() * 3.141592653589793D * 2.0D);
               double dx = (double)MathHelper.cos(r);
               double dz = (double)MathHelper.sin(r);
               MCH_ParticleParam prm = new MCH_ParticleParam(super.worldObj, "smoke", super.posX + dx * (double)scale * 3.0D, particlePosY + (super.rand.nextDouble() - 0.5D) * (double)scale, super.posZ + dz * (double)scale * 3.0D, (double)scale * dx * 0.3D, (double)scale * -0.4D * 0.05D, (double)scale * dz * 0.3D, scale * 5.0F);
               prm.setColor(prm.a * 0.6F, prm.r, prm.g, prm.b);
               prm.age = (int)(10.0F * scale);
               prm.motionYUpAge = seaOnly?0.2F:0.1F;
               MCH_ParticlesUtil.spawnParticle(prm);
            }
         }

      }
   }

   protected boolean canTriggerWalking() {
      return false;
   }

   public AxisAlignedBB getCollisionBox(Entity par1Entity) {
      return par1Entity.boundingBox;
   }

   public AxisAlignedBB getBoundingBox() {
      return new MCH_BaseVehicleBoundingBox(this, true);
   }

   /** Configured hulls are physical; typed component damage zones are not hulls.
    * Ships retain their existing walkable component/deck collision. */
   public boolean isPhysicalBoundingBox(MCH_BoundingBox box) {
      if(this.acInfo != null && this.acInfo.isWorkshopEraBank(box.componentId)) {
         return this.isWorkshopEraInstalled(box.componentId) && this.isProjectileComponentActive(box.componentId);
      }
      return box.componentId == null && "hull".equals(box.assembly) && (this instanceof mcheli.ship.MCH_EntityShip
            || box.boundingBoxType == EnumBoundingBoxType.DEFAULT);
   }

   public boolean isProjectileComponentActive(String componentId) {
      MCH_VehicleComponent component = this.getComponent(componentId);
      return !this.isDead && !this.isDestroyed() && component != null && component.getHP() > 0;
   }

   public boolean hasProjectileComponents() {
      return this.acInfo != null && !this.acInfo.componentBoxes.isEmpty();
   }

   public boolean hasLiveProjectileModules() {
      MCH_VehicleComponentHealth health = this.getComponentHealth();
      return !this.isDead && !this.isDestroyed() && health != null && health.hasLiveModules();
   }

   /** A terminal penetrator can cross a compartment over more than one movement tick. */
   public boolean containsProjectile(Vec3 point) {
      for(MCH_BoundingBox box : this.getCalculatedDamageBoundingBoxes()) {
         if(box.componentId == null && this.prepareDamageBox(box) && box.calculateIntercept(point, point) != null) return true;
      }
      if(this.usesAuthoredDamageRegions() || this.hasTurretDamageBoxes()) return false;
      MCH_BoundingBox primary = this.getPrimaryBoundingBox();
      return primary == null ? this.boundingBox.isVecInside(point) : primary.calculateIntercept(point, point) != null;
   }

   public void keepPendingProjectileDestruction() {
      // Finish the wreck if its projectile is unloaded or otherwise disappears before finalizing.
      this.pendingProjectileDestructionUntil = this.worldObj.getTotalWorldTime() + 2;
      this.setCommonStatus(CMN_ID_PENDING_PROJECTILE_DESTRUCTION, true);
   }

   /** Check the hull armor and attack restrictions independently of the hull hit cooldown. */
   public boolean permitsProjectilePenetration(DamageSource source, float incoming, MovingObjectPosition impact) {
      if(this.isDead || this.isDestroyed() || this.isEntityInvulnerable() || !MCH_Multiplay.canAttackEntity(source, this)
            || this.isMountedEntity(source.getEntity())) return false;
      float damage = this.getProjectileHullDamage(source, incoming, impact);
      return Float.isFinite(damage) && damage > 0.0F;
   }

   public float getProjectileHullDamage(DamageSource source, float incoming, MovingObjectPosition impact) {
      MCH_BoundingBox box = MCH_BaseVehicleBoundingBox.getHitBox(impact, this);
      float damage = MCH_Config.applyDamageByExternal(this, source, incoming);
      return this.acInfo == null ? damage : this.acInfo.applyHullArmor(
            damage, box == null ? 1.0F : box.getDamageFactor(impact.sideHit), this.getReactiveArmorProtection(source));
   }

   /** A swept module hit leaves the hull cooldown available for a later hit on the same segment. */
   public boolean attackProjectileComponent(DamageSource source, float damage, MCH_BoundingBox box, Vec3 impact,
         boolean penetrating, java.util.function.Consumer<Runnable> deferDestruction,
         java.util.function.Consumer<Runnable> deferCatastrophe) {
      if(this.worldObj.isRemote) return false;
      MCH_VehicleComponent component = this.getComponent(box.componentId);
      if(component == null) return false;
      if(this.isEntityInvulnerable() || this.isDead || this.isDestroyed() || component.getHP() <= 0) {
         this.rejectProjectileComponent(source, box.componentId, this.isEntityInvulnerable()
               ? "vehicle invulnerable" : "vehicle or component destroyed");
         return false;
      }
      this.clearPlacementMotionLock();
      return this.damageComponent(source, damage, box, component, false, false, penetrating, impact,
            deferDestruction, deferCatastrophe);
   }

   public boolean canBePushed() {
      return false;
   }

   public double getMountedYOffset() {
      return 0.0D;
   }

   public float getShadowSize() {
      return 2.0F;
   }

   public boolean canBeCollidedWith() {
      return !super.isDead;
   }

   public boolean useFlare(int type) {
      if(this.getAcInfo() != null && this.getAcInfo().haveFlare()) {
         int[] iteratedValues = this.getAcInfo().flare.types;
         int iteratedValueCount = iteratedValues.length;

         for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            int i = iteratedValues[iteratedValueIndex];
            if(i == type) {
               this.setCommonStatus(0, true);
               if(this.flareDv.use(type)) {
                  return true;
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public boolean useChaff() {
      if(this.getAcInfo() != null && this.getAcInfo().haveChaff()) {
         if(this.chaff.onUse()) {
            return true;
         }
         return false;
      } else {
         return false;
      }
   }

   public boolean useMaintenance() {
      if(this.getAcInfo() != null && this.getAcInfo().haveMaintenance()) {
         if(this.maintenance.onUse()) {
            return true;
         }
         return false;
      } else {
         return false;
      }
   }

   public boolean useAPS(Entity e) {
      if(this.getAcInfo() != null && this.getAcInfo().haveAPS()) {
         if(this.aps.requestToggle(e)) {
            return true;
         }
         return false;
      } else {
         return false;
      }
   }

   public int getCurrentFlareType() {
      return !this.haveFlare()?0:this.getAcInfo().flare.types[this.currentFlareIndex];
   }

   public void nextFlareType() {
      if(this.haveFlare()) {
         this.currentFlareIndex = (this.currentFlareIndex + 1) % this.getAcInfo().flare.types.length;
      }

   }

   public boolean canUseFlare() {
      return this.getAcInfo() != null && this.getAcInfo().haveFlare() && (!this.getCommonStatus(0) && this.flareDv.tick == 0);
   }

   public boolean isFlarePreparation() {
      return this.flareDv.isInPreparation();
   }

   public boolean isFlareUsing() {
      return this.flareDv.isUsing();
   }

   public int getFlareTick() {
      return this.flareDv.tick;
   }

   public boolean haveFlare() {
      return this.getAcInfo() != null && this.getAcInfo().haveFlare();
   }

   public boolean haveFlare(int seatID) {
      return this.haveFlare() && seatID >= 0 && seatID <= 1;
   }

   public boolean canUseChaff() {
      return this.getAcInfo() != null && this.getAcInfo().haveChaff() && this.chaff.tick == 0;
   }

   public boolean canUseMaintenance() {
      return this.getAcInfo() != null && this.getAcInfo().haveMaintenance() && this.maintenance.tick == 0;
   }

   public boolean canUseAPS() {
      return this.getAcInfo() != null && this.getAcInfo().haveAPS() && !this.isDead && !this.isDestroyed()
              && !this.isCatastrophicallyDestroyed() && this.getHP() > 0 && this.aps != null;
   }

   public boolean haveChaff() {
      return this.getAcInfo() != null && this.getAcInfo().haveChaff();
   }

   public boolean haveMaintenance() {
      return this.getAcInfo() != null && this.getAcInfo().haveMaintenance();
   }

   public boolean haveAPS() {
      return this.getAcInfo() != null && this.getAcInfo().haveAPS();
   }

   public MCH_EntitySeat[] getSeats() {
      return this.seats != null?this.seats:seatsDummy;
   }

   public int getSeatIdByEntity(Entity entity) {
      if(entity == null) {
         return -1;
      } else if(isEqual(this.getControlOperator(), entity)) {
         return 0;
      } else {
         for(int i = 0; i < this.getSeats().length; ++i) {
            MCH_EntitySeat seat = this.getSeats()[i];
            if(seat != null && isEqual(seat.riddenByEntity, entity)) {
               return i + 1;
            }
         }

         return -1;
      }
   }

   public MCH_EntitySeat getSeatByEntity(Entity entity) {
      int idx = this.getSeatIdByEntity(entity);
      return idx > 0?this.getSeat(idx - 1):null;
   }

   public Entity getEntityBySeatId(int id) {
      if(id == 0) {
         return this.getRiddenByEntity();
      } else {
         --id;
         return id >= 0 && id < this.getSeats().length?(this.seats[id] != null?this.seats[id].riddenByEntity:null):null;
      }
   }

   private Entity getWeaponOperator(int seatId) {
      return seatId == 0 ? this.getControlOperator() : this.getEntityBySeatId(seatId);
   }

   private float getWeaponOperatorYaw(Entity operator) {
      return mcheli.uav.MCH_RemoteControl.operator(this) == operator ? this.lastRiderYaw : operator.rotationYaw;
   }

   private float getWeaponOperatorPitch(Entity operator) {
      return mcheli.uav.MCH_RemoteControl.operator(this) == operator ? this.lastRiderPitch : operator.rotationPitch;
   }

   public EntityPlayer getEntityByWeaponId(int id) {
      if(id >= 0 && id < this.getWeaponNum()) {
         for(int i = 0; i < this.currentWeaponID.length; ++i) {
            if(this.currentWeaponID[i] == id) {
               Entity e = this.getEntityBySeatId(i);
               if(e instanceof EntityPlayer) {
                  return (EntityPlayer)e;
               }
            }
         }
      }

      return null;
   }

   public Entity getWeaponUserByWeaponName(String name) {
      if(this.getAcInfo() == null) {
         return null;
      } else {
         MCH_BaseVehicleInfo.Weapon weapon = this.getAcInfo().getWeaponByName(name);
         Entity entity = null;
         if(weapon != null) {
            entity = this.getEntityBySeatId(this.getWeaponSeatID((MCH_WeaponInfo)null, weapon));
            if(entity == null && weapon.canUsePilot) {
               entity = this.getRiddenByEntity();
            }
         }

         return entity;
      }
   }

   protected void newSeats(int seatsNum) {
      if(seatsNum >= 2) {
         if(this.seats != null) {
            for(int i = 0; i < this.seats.length; ++i) {
               if(this.seats[i] != null) {
                  this.seats[i].setDead();
                  this.seats[i] = null;
               }
            }
         }

         this.seats = new MCH_EntitySeat[seatsNum - 1];
      }

   }

   public MCH_EntitySeat getSeat(int idx) {
      return idx < this.seats.length?this.seats[idx]:null;
   }

   public void setSeat(int idx, MCH_EntitySeat seat) {
      if(idx < this.seats.length) {
         MCH_Lib.DbgLog(super.worldObj, "MCH_EntityBaseVehicle.setSeat SeatID=" + idx + " / seat[]" + (this.seats[idx] != null) + " / " + (seat != null && seat.riddenByEntity != null), new Object[0]);
         if(this.seats[idx] != null && this.seats[idx].riddenByEntity != null) {
            ;
         }

         this.seats[idx] = seat;
      }

   }

   public boolean isValidSeatID(int seatID) {
      return seatID >= 0 && seatID < this.getSeatNum() + 1;
   }

   public void updateHitBoxPosition() {}

   public void updateSeatsPosition(double px, double py, double pz, boolean setPrevPos) {
      MCH_SeatInfo[] info = this.getSeatsInfo();
      if(this.pilotSeat != null && !this.pilotSeat.isDead) {
         this.pilotSeat.prevPosX = this.pilotSeat.posX;
         this.pilotSeat.prevPosY = this.pilotSeat.posY;
         this.pilotSeat.prevPosZ = this.pilotSeat.posZ;
         this.pilotSeat.setPosition(px, py, pz);
         if(info != null && info.length > 0 && info[0] != null) {
            Vec3 i = this.getTransformedPosition(info[0].pos.xCoord, info[0].pos.yCoord, info[0].pos.zCoord, px, py, pz, info[0].rotSeat);
            this.pilotSeat.setPosition(i.xCoord, i.yCoord, i.zCoord);
         }

         this.pilotSeat.rotationPitch = this.getRotPitch();
         this.pilotSeat.rotationYaw = this.getRotYaw();
         if(setPrevPos) {
            this.pilotSeat.prevPosX = this.pilotSeat.posX;
            this.pilotSeat.prevPosY = this.pilotSeat.posY;
            this.pilotSeat.prevPosZ = this.pilotSeat.posZ;
         }
      }

      int result = 0;
      MCH_EntitySeat[] iteratedValues = this.seats;
      int iteratedValueCount = iteratedValues.length;

      for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
         MCH_EntitySeat seat = iteratedValues[iteratedValueIndex];
         ++result;
         if(seat != null && !seat.isDead) {
            boolean trailerRack = seat.isTrailerRack();
            float offsetY = 0.0F;
            if(seat.riddenByEntity != null && !trailerRack) {
               if(W_Lib.isClientPlayer(seat.riddenByEntity)) {
                  offsetY = 1.0F;
               } else if(seat.riddenByEntity.height >= 1.0F) {
                  offsetY = -seat.riddenByEntity.height + 1.0F;
               }
            }

            seat.prevPosX = seat.posX;
            seat.prevPosY = seat.posY;
            seat.prevPosZ = seat.posZ;
            MCH_SeatInfo si = result < info.length?info[result]:info[0];
            Vec3 v = this.getTransformedPosition(si.pos.xCoord, si.pos.yCoord + (double)offsetY, si.pos.zCoord, px, py, pz, si.rotSeat && !trailerRack);
            seat.setPosition(v.xCoord, v.yCoord, v.zCoord);
            seat.rotationPitch = this.getRotPitch();
            seat.rotationYaw = this.getRotYaw();
            if(setPrevPos) {
               seat.prevPosX = seat.posX;
               seat.prevPosY = seat.posY;
               seat.prevPosZ = seat.posZ;
            }

            if(!trailerRack && si instanceof MCH_SeatRackInfo) {
               seat.updateRotation(((MCH_SeatRackInfo)si).fixYaw + this.getRotYaw(), ((MCH_SeatRackInfo)si).fixPitch);
            }

            seat.updatePosition();
         }
      }

   }

   public int getClientPositionDelayCorrection() {
      return 0;
   }

   public void setPositionAndRotation2(double par1, double par3, double par5, float par7, float par8, int par9) {
      this.aircraftPosRotInc = Math.max(1, par9 + this.getClientPositionDelayCorrection());
      this.aircraftX = par1;
      this.aircraftY = par3;
      this.aircraftZ = par5;
      this.aircraftYaw = (double)this.getRotYaw() + MathHelper.wrapAngleTo180_double((double)par7 - (double)this.getRotYaw());
      this.aircraftPitch = (double) par8;

      // Apply current velocities
      super.motionX = this.velocityX;
      super.motionY = this.velocityY;
      super.motionZ = this.velocityZ;

      // Log debug information for monitoring

      //this was the last debug stuff I had not commented out
      //System.out.println("setPositionAndRotation2 called:");
      //System.out.println("  Position set to: X=" + par1 + ", Y=" + par3 + ", Z=" + par5);
      //System.out.println("  Rotation set to: Yaw=" + par7 + ", Pitch=" + par8);
      //System.out.println("  Increment: " + par9);
      //System.out.println("  Motion set to: motionX=" + super.motionX + ", motionY=" + super.motionY + ", motionZ=" + super.motionZ);
   }

   public void updateRiderPosition(double px, double py, double pz) {
      MCH_SeatInfo[] info = this.getSeatsInfo();
      if(super.riddenByEntity != null && !super.riddenByEntity.isDead && super.riddenByEntity.ridingEntity == this) {
         MCH_Dismount.observeMount(this, super.riddenByEntity, this, 0);
         float riddenEntityYOffset = super.riddenByEntity.yOffset;
         double configuredSeatY;
         Vec3 transformedSeatPosition;
         if(info != null && info.length > 0) {
            configuredSeatY = info[0].pos.yCoord;
            double riderAnchorY = configuredSeatY + (double)riddenEntityYOffset - 0.5D;
            transformedSeatPosition = this.getTransformedPosition(info[0].pos.xCoord, riderAnchorY, info[0].pos.zCoord, px, py, pz, info[0].rotSeat);
         } else {
            configuredSeatY = 0.0D;
            double riderAnchorY = (double)(riddenEntityYOffset - 1.0F);
            transformedSeatPosition = this.getTransformedPosition(0.0D, riderAnchorY, 0.0D);
         }

         // The transformed position already contains yOffset. Entity.setPosition then uses the
         // unchanged yOffset to keep boundingBox.minY = posY - yOffset + ySize.
         super.riddenByEntity.setPosition(transformedSeatPosition.xCoord, transformedSeatPosition.yCoord, transformedSeatPosition.zCoord);
         this.debugMountedRiderPosition(super.riddenByEntity, 0, configuredSeatY, transformedSeatPosition.yCoord);
      }

   }

   void debugMountedRiderPosition(Entity rider, int seatId, double configuredSeatY, double transformedSeatY) {
      if(rider == null || MCH_Config.EnableMCHLibDebugLog == null || !MCH_Config.EnableMCHLibDebugLog.prmBool) {
         return;
      }

      MCH_Lib.DbgLog(super.worldObj,
              "[MCH-RIDER-POS] configuredY=%.4f transformedY=%.4f posY=%.4f boundingMinY=%.4f yOffset=%.4f ySize=%.4f rider=%s side=%s seat=%s",
              new Object[]{Double.valueOf(configuredSeatY), Double.valueOf(transformedSeatY), Double.valueOf(rider.posY),
                      Double.valueOf(rider.boundingBox.minY), Float.valueOf(rider.yOffset), Float.valueOf(rider.ySize),
                      rider.getClass().getName(), super.worldObj.isRemote?"CLIENT":"SERVER", seatId == 0?"pilot":"passenger:" + seatId});
   }

   public void updateRiderPosition() {
      this.updateRiderPosition(super.posX, super.posY, super.posZ);
   }

   public Vec3 calcOnTurretPos(Vec3 pos) {
      return this.calcOnTurretPos(pos, this.groundTurretYaw(), this.getRotYaw(), this.getRotPitch(), this.getRotRoll());
   }

   public Vec3 calcOnTurretPos(Vec3 pos, float turretYaw, float yaw, float pitch, float roll) {
      Vec3 tpos = this.getAcInfo().turretPosition.addVector(0.0D, pos.yCoord, 0.0D);
      Vec3 v = pos.addVector(-tpos.xCoord, -tpos.yCoord, -tpos.zCoord);
      v = MCH_Lib.RotVec3(v, -turretYaw, 0.0F, 0.0F);
      Vec3 vv = MCH_Lib.RotVec3(tpos, -yaw, -pitch, -roll);
      v.xCoord += vv.xCoord;
      v.yCoord += vv.yCoord;
      v.zCoord += vv.zCoord;
      return v;
   }

   public float groundTurretYaw() {
      return this.getControlOperator() == null ? this.getLastRiderYaw() : this.turretOperatorYaw();
   }

   /** The shell carrying turret-mounted equipment can lag behind the operator's view. */
   public float getSharedTurretYaw(boolean previous) {
      MCH_BaseVehicleInfo.PartWeapon root = this.getAcInfo().getSharedTurretRoot();
      if(root != null) {
         MCH_WeaponSet gun = this.getWeaponByName(root.name[0]);
         if(gun != null) return (previous ? gun.prevRotationYaw : gun.rotationYaw) - gun.defaultRotationYaw;
      }
      return previous ? this.prevLastRiderYaw - this.prevRotationYaw : this.getLastRiderYaw() - this.getRotYaw();
   }

   private float turretOperatorYaw() {
      if(mcheli.uav.MCH_RemoteControl.operator(this) != null) return this.lastRiderYaw;
      Entity rider = this.getRiddenByEntity();
      int aim = mcheli.compat.MCH_GroundVehicleApi.operatorAim(rider);
      return aim == mcheli.compat.MCH_GroundVehicleApi.NO_AIM ? rider.rotationYaw
            : mcheli.compat.MCH_GroundVehicleApi.aimYaw(aim);
   }

   public float getLastRiderYaw() {
      return this.lastRiderYaw;
   }

   public float getLastRiderPitch() {
      return this.lastRiderPitch;
   }

   private static int packLastRiderAngles(float yaw, float pitch) {
      int packedYaw = (short)((int)(MathHelper.wrapAngleTo180_float(yaw) * 10.0F));
      int packedPitch = (short)((int)(MathHelper.wrapAngleTo180_float(pitch) * 10.0F));
      return packedYaw << 16 | packedPitch & 65535;
   }

   private static float unpackLastRiderYaw(int packedAngles) {
      return (float)((short)(packedAngles >> 16)) * 0.1F;
   }

   private static float unpackLastRiderPitch(int packedAngles) {
      return (float)((short)(packedAngles & 65535)) * 0.1F;
   }

   protected void syncLastRiderAngles() {
      if(super.worldObj.isRemote) {
         if(!W_Lib.isClientPlayer(this.getControlOperator())) {
            int packedAngles = this.getDataWatcher().getWatchableObjectInt(28);
            this.prevLastRiderYaw = this.lastRiderYaw;
            this.prevLastRiderPitch = this.lastRiderPitch;
            this.lastRiderYaw = unpackLastRiderYaw(packedAngles);
            this.lastRiderPitch = unpackLastRiderPitch(packedAngles);
         }
      } else {
         int packedAngles = packLastRiderAngles(this.lastRiderYaw, this.lastRiderPitch);
         if(this.getDataWatcher().getWatchableObjectInt(28) != packedAngles) {
            this.getDataWatcher().updateObject(28, Integer.valueOf(packedAngles));
         }
      }

   }

   @SideOnly(Side.CLIENT)
   public void setupAllRiderRenderPosition(float tick, EntityPlayer player) {
      double x = super.lastTickPosX + (super.posX - super.lastTickPosX) * (double)tick;
      double y = super.lastTickPosY + (super.posY - super.lastTickPosY) * (double)tick;
      double z = super.lastTickPosZ + (super.posZ - super.lastTickPosZ) * (double)tick;
      this.updateRiderPosition(x, y, z);
      this.updateSeatsPosition(x, y, z, true);

      for(int cpi = 0; cpi < this.getSeatNum() + 1; ++cpi) {
         Entity seatInfo = this.getEntityBySeatId(cpi);
         if(seatInfo != null) {
            seatInfo.lastTickPosX = seatInfo.posX;
            seatInfo.lastTickPosY = seatInfo.posY;
            seatInfo.lastTickPosZ = seatInfo.posZ;
         }
      }

      if(this instanceof MCP_EntityPlane && MCP_PlaneChaseCamera.isRenderCameraActiveFor((MCP_EntityPlane)this, player)) {
         return;
      }

      if(this.getTVMissile() != null && W_Lib.isClientPlayer(this.getTVMissile().shootingEntity)) {
         MCH_EntityTvMissile tvMissileEntity = this.getTVMissile();
         x = tvMissileEntity.prevPosX + (tvMissileEntity.posX - tvMissileEntity.prevPosX) * (double)tick;
         y = tvMissileEntity.prevPosY + (tvMissileEntity.posY - tvMissileEntity.prevPosY) * (double)tick;
         z = tvMissileEntity.prevPosZ + (tvMissileEntity.posZ - tvMissileEntity.prevPosZ) * (double)tick;
         MCH_ViewEntityDummy.setCameraPosition(x, y, z);
      } else {
         MCH_BaseVehicleInfo.CameraPosition cameraPosition = this.getCameraPosInfo();
         if(cameraPosition != null && cameraPosition.pos != null) {
            MCH_SeatInfo seatInfo2 = this.getSeatInfo(player);
            Vec3 v;
            if(!cameraPosition.hullRelative && seatInfo2 != null && seatInfo2.rotSeat) {
               v = this.calcOnTurretPos(cameraPosition.pos);
            } else {
               v = MCH_Lib.RotVec3(cameraPosition.pos, -this.getRotYaw(), -this.getRotPitch(), -this.getRotRoll());
            }

            MCH_ViewEntityDummy.setCameraPosition(x + v.xCoord, y + v.yCoord, z + v.zCoord);
            if(cameraPosition.fixRot) {
               ;
            }
         }
      }

   }

   public Vec3 getTurretPos(Vec3 pos, boolean turret) {
      if(turret) {
         float ry = this.getLastRiderYaw();
         if(this.getControlOperator() != null) {
            ry = this.turretOperatorYaw();
         }

         Vec3 tpos = this.getAcInfo().turretPosition.addVector(0.0D, pos.yCoord, 0.0D);
         Vec3 v = pos.addVector(-tpos.xCoord, -tpos.yCoord, -tpos.zCoord);
         v = MCH_Lib.RotVec3(v, -ry, 0.0F, 0.0F);
         Vec3 vv = MCH_Lib.RotVec3(tpos, -this.getRotYaw(), -this.getRotPitch(), -this.getRotRoll());
         v.xCoord += vv.xCoord;
         v.yCoord += vv.yCoord;
         v.zCoord += vv.zCoord;
         return v;
      } else {
         return Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
      }
   }

   public Vec3 getTransformedPosition(Vec3 v) {
      return this.getTransformedPosition(v.xCoord, v.yCoord, v.zCoord);
   }

   public Vec3 getTransformedPosition(double x, double y, double z) {
      return this.getTransformedPosition(x, y, z, super.posX, super.posY, super.posZ);
   }

   public Vec3 getTransformedPosition(Vec3 v, Vec3 pos) {
      return this.getTransformedPosition(v.xCoord, v.yCoord, v.zCoord, pos.xCoord, pos.yCoord, pos.zCoord);
   }

   public Vec3 getTransformedPosition(Vec3 v, double px, double py, double pz) {
      return this.getTransformedPosition(v.xCoord, v.yCoord, v.zCoord, super.posX, super.posY, super.posZ);
   }

   public Vec3 getTransformedPosition(double x, double y, double z, double px, double py, double pz) {
      Vec3 v = MCH_Lib.RotVec3(x, y, z, -this.getRotYaw(), -this.getRotPitch(), -this.getRotRoll());
      return v.addVector(px, py, pz);
   }

   public Vec3 getTransformedPosition(double x, double y, double z, double px, double py, double pz, boolean rotSeat) {
      if(rotSeat && this.getAcInfo() != null) {
         MCH_BaseVehicleInfo v = this.getAcInfo();
         Vec3 tv = MCH_Lib.RotVec3(x - v.turretPosition.xCoord, y - v.turretPosition.yCoord, z - v.turretPosition.zCoord, -this.getLastRiderYaw() + this.getRotYaw(), 0.0F, 0.0F);
         x = tv.xCoord + v.turretPosition.xCoord;
         y = tv.yCoord + v.turretPosition.yCoord;
         z = tv.zCoord + v.turretPosition.zCoord;
      }

      Vec3 v1 = MCH_Lib.RotVec3(x, y, z, -this.getRotYaw(), -this.getRotPitch(), -this.getRotRoll());
      return v1.addVector(px, py, pz);
   }

   protected MCH_SeatInfo[] getSeatsInfo() {
      if(this.seatsInfo != null) {
         return this.seatsInfo;
      } else {
         this.newSeatsPos();
         return this.seatsInfo;
      }
   }

   public MCH_SeatInfo getSeatInfo(int index) {
      MCH_SeatInfo[] seats = this.getSeatsInfo();
      return index >= 0 && seats != null && index < seats.length?seats[index]:null;
   }

   public MCH_SeatInfo getSeatInfo(Entity entity) {
      return this.getSeatInfo(this.getSeatIdByEntity(entity));
   }

   protected void setSeatsInfo(MCH_SeatInfo[] v) {
      this.seatsInfo = v;
   }

   public int getSeatNum() {
      if(this.getAcInfo() == null) {
         return 0;
      } else {
         int s = this.getAcInfo().getNumSeatAndRack();
         return s >= 1?s - 1:1;
      }
   }

   protected void newSeatsPos() {
      if(this.getAcInfo() != null) {
         MCH_SeatInfo[] v = new MCH_SeatInfo[this.getAcInfo().getNumSeatAndRack()];

         for(int i = 0; i < v.length; ++i) {
            v[i] = (MCH_SeatInfo)this.getAcInfo().seatList.get(i);
         }

         this.setSeatsInfo(v);
      }

   }

   public void createSeats(String uuid) {
      if(!super.worldObj.isRemote) {
         if(!uuid.isEmpty()) {
            this.setCommonUniqueId(uuid);
            this.seats = new MCH_EntitySeat[this.getSeatNum()];

            for(int i = 0; i < this.seats.length; ++i) {
               this.seats[i] = new MCH_EntitySeat(super.worldObj, super.posX, super.posY, super.posZ);
               this.seats[i].parentUniqueID = this.getCommonUniqueId();
               this.seats[i].seatID = i;
               this.seats[i].setParent(this);
               super.worldObj.spawnEntityInWorld(this.seats[i]);
            }

         }
      }
   }

   public boolean interactFirstSeat(EntityPlayer player) {
      if(this.isTrailerCargo()) return false;
      if(!mcheli.tech.MCH_TechTierManager.isUnlocked(this.getAcInfo(), player, super.worldObj)) {
         mcheli.tech.MCH_TechTierManager.notifyLocked(player, this.getAcInfo());
         return false;
      }
      if(!super.worldObj.isRemote && !this.canPlayerEnterVehicle(player)) {
         this.notifyVehicleAccessDenied(player);
         return false;
      }
      if(!super.worldObj.isRemote) {
         this.searchSeat();
      }
      MCH_EntitySeat[] seatArray = this.getSeats();
      if(seatArray == null || seatArray.length == 0) {
         MCH_Lib.DbgLog(super.worldObj, "[MCH-INTERACT][SEAT-SEARCH-REJECT] reason=no_seat_array vehicle=%s player=%s",
                 new Object[]{this.debugEntity(this), this.debugEntity(player)});
         return false;
      }
      for(int i = 0; i < seatArray.length; ++i) {
         int seatId = i + 1;
         MCH_EntitySeat seat = this.resolveSeatReferenceForInteraction(i, "vehicle_interact");
         if(seat == null) {
            MCH_Lib.DbgLog(super.worldObj, "[MCH-INTERACT][SEAT-SKIP] reason=seat_reference_null vehicle=%s seat=%d",
                    new Object[]{this.debugEntity(this), Integer.valueOf(i)});
         } else {
            if(this.clearInvalidSeatOccupant(seat, i, "vehicle_interact_search")) {
               MCH_Lib.DbgLog(super.worldObj, "[MCH-INTERACT][SEAT-REPAIRED] vehicle=%s seat=%d",
                       new Object[]{this.debugEntity(this), Integer.valueOf(i)});
            }
            if(seat.riddenByEntity != null) {
               MCH_Lib.DbgLog(super.worldObj, "[MCH-INTERACT][SEAT-SKIP] reason=occupied vehicle=%s seat=%d occupant=%s",
                       new Object[]{this.debugEntity(this), Integer.valueOf(i), this.debugEntity(seat.riddenByEntity)});
            } else if(this.isMountedEntity(player)) {
               MCH_Lib.DbgLog(super.worldObj, "[MCH-INTERACT][SEAT-SKIP] reason=player_already_mounted vehicle=%s seat=%d",
                       new Object[]{this.debugEntity(this), Integer.valueOf(i)});
            } else if(!this.canRideSeatOrRack(seatId, player)) {
               MCH_Lib.DbgLog(super.worldObj, "[MCH-INTERACT][SEAT-SKIP] reason=seat_exclusion vehicle=%s seat=%d",
                       new Object[]{this.debugEntity(this), Integer.valueOf(i)});
            } else {
               if(!super.worldObj.isRemote) {
                  this.clearPlacementMotionLock();
                  player.mountEntity(seat);
               }
               MCH_Lib.DbgLog(super.worldObj, "[MCH-INTERACT][SEAT-ACCEPT] vehicle=%s seat=%d player=%s",
                       new Object[]{this.debugEntity(this), Integer.valueOf(i), this.debugEntity(player)});
               return true;
            }
         }
      }
      MCH_Lib.DbgLog(super.worldObj, "[MCH-INTERACT][SEAT-SEARCH-REJECT] reason=no_available_seat vehicle=%s player=%s",
              new Object[]{this.debugEntity(this), this.debugEntity(player)});
      return false;
   }

   public void onMountPlayerSeat(MCH_EntitySeat seat, Entity entity) {
      if(seat != null) MCH_Dismount.observeMount(this, entity, seat, seat.seatID + 1);
      if (seat == null || !isWeaponOperator(entity))
         return;
      if(this.worldObj.isRemote && MCH_Lib.getClientPlayer() == entity) {
         this.switchGunnerFreeLookMode(false);
      }

      this.clearPlacementMotionLock();
      this.initCurrentWeapon(entity);
      MCH_Lib.DbgLog(super.worldObj, "onMountEntitySeat:%d", new Object[]{Integer.valueOf(W_Entity.getEntityId(entity))});
      Entity pilot = this.getRiddenByEntity();
      int sid = this.getSeatIdByEntity(entity);
      if(sid == 1 && (this.getAcInfo() == null || !this.getAcInfo().isEnableConcurrentGunnerMode)) {
         this.switchGunnerMode(false);
      }

      if(sid > 0) {
         this.isGunnerModeOtherSeat = true;
      }

      if(pilot != null && this.getAcInfo() != null) {
         int cwid = this.getCurrentWeaponID(pilot);
         MCH_BaseVehicleInfo.Weapon w = this.getAcInfo().getWeaponById(cwid);
         if(w != null && this.getWeaponSeatID(this.getWeaponInfoById(cwid), w) == sid) {
            int next = this.getNextWeaponID(pilot, 1);
            MCH_Lib.DbgLog(super.worldObj, "onMountEntitySeat:%d:->%d", new Object[]{Integer.valueOf(W_Entity.getEntityId(pilot)), Integer.valueOf(next)});
            if(next >= 0) {
               this.switchWeapon(pilot, next);
            }
         }
      }

      if(super.worldObj.isRemote) {
         this.updateClientSettings(sid);
      }

   }

   void finishRejectedClientMount(EntityPlayer player, Entity mount) {
      if(mount == this && this.lastRiddenByEntity == player) {
         this.lastRiddenByEntity = null;
      } else if(mount instanceof MCH_EntitySeat) {
         ((MCH_EntitySeat)mount).finishDismount(player);
      }
      this.camera.initCamera(0, player);
   }

   public MCH_WeaponInfo getWeaponInfoById(int id) {
      if(id >= 0) {
         MCH_WeaponSet ws = this.getWeapon(id);
         if(ws != null) {
            return ws.getInfo();
         }
      }

      return null;
   }

   public abstract boolean canMountWithNearEmptyMinecart();

   protected void mountWithNearEmptyMinecart() {
      if(this.getRidingEntity() == null) {
         byte d = 2;
         if(this.dismountedUserCtrl) {
            d = 6;
         }

         List list = super.worldObj.getEntitiesWithinAABBExcludingEntity(this, super.boundingBox.expand((double)d, (double)d, (double)d));
         if(list != null && !list.isEmpty()) {
            for(int i = 0; i < list.size(); ++i) {
               Entity entity = (Entity)list.get(i);
               if(entity instanceof EntityMinecartEmpty) {
                  if(this.dismountedUserCtrl) {
                     return;
                  }

                  if(entity.riddenByEntity == null && entity.canBePushed()) {
                     this.waitMountEntity = 20;
                     MCH_Lib.DbgLog(super.worldObj.isRemote, "MCH_EntityBaseVehicle.mountWithNearEmptyMinecart:" + entity, new Object[0]);
                     this.mountEntity(entity);
                     return;
                  }
               }
            }
         }

         this.dismountedUserCtrl = false;
      }
   }

   public boolean isRidePlayer() {
      if(this.getRiddenByEntity() instanceof EntityPlayer) {
         return true;
      } else {
         MCH_EntitySeat[] iteratedValues = this.getSeats();
         int iteratedValueCount = iteratedValues.length;

         for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            MCH_EntitySeat seat = iteratedValues[iteratedValueIndex];
            if(seat != null && seat.riddenByEntity instanceof EntityPlayer) {
               return true;
            }
         }

         return false;
      }
   }

   public void onUnmountPlayerSeat(MCH_EntitySeat seat, Entity entity) {

      if(!MCH_Dismount.canComplete(this, entity, seat)) return;
      seat.finishDismount(entity);

      if(this.isNewUAV() && !super.worldObj.isRemote) {
         this.returnNewUavPilotToStation(entity, "uav_seat_exit");
         return;
      }

      MCH_Lib.DbgLog(super.worldObj, "onUnmountPlayerSeat:%d", new Object[]{Integer.valueOf(W_Entity.getEntityId(entity))});
      if(!super.worldObj.isRemote && !this.isUAV() && !this.isNewUAV() && entity instanceof EntityPlayer) {
         MCH_PacketNotifyOnMountEntity.sendDismount(this, (EntityPlayer)entity);
      }
      int sid = this.getSeatIdByEntity(entity);
      this.camera.initCamera(sid, entity);
      MCH_SeatInfo seatInfo = this.getSeatInfo(seat.seatID + 1);
      if(seatInfo instanceof MCH_SeatRackInfo) {
         Vec3 rackUnmountPosition = this.getRackUnmountPosition((MCH_SeatRackInfo)seatInfo);
         if(rackUnmountPosition != null) {
            this.applyUnmountLocation(entity, rackUnmountPosition.xCoord, rackUnmountPosition.yCoord,
                  rackUnmountPosition.zCoord, this.getRotYaw() + seatInfo.fixYaw, seatInfo.fixPitch);
         } else {
            this.setUnmountPosition(entity, Vec3.createVectorHelper(seatInfo.pos.xCoord, 0.0D, seatInfo.pos.zCoord));
         }
      } else if(seatInfo != null) {
         this.setUnmountPosition(entity, Vec3.createVectorHelper(seatInfo.pos.xCoord, 0.0D, seatInfo.pos.zCoord));
      }

      if(!this.isRidePlayer()) {
         this.switchGunnerMode(false);
         this.switchHoveringMode(false);
      }

   }

   protected Vec3 getRackUnmountPosition(MCH_SeatRackInfo rackInfo) {
      return null;
   }

   public boolean isCreatedSeats() {
      return !this.getCommonUniqueId().isEmpty();
   }

   public void onUpdate_Seats() {
      boolean missingSeat = this.repairSeatReferences();

      if(missingSeat) {
         if(this.seatSearchCount == 0 || this.seatSearchCount > 40) {
            this.debugVehicleState("SEAT-RESYNC-NEEDED", null);
            if(super.worldObj.isRemote) {
               MCH_PacketSeatListRequest.requestSeatList(this);
            } else {
               boolean waitedForEntityLoad = this.seatSearchCount > 40;
               this.searchSeat();
               if(waitedForEntityLoad) {
                  this.recreateMissingSeatsInLoadedChunks();
               }
            }
            this.seatSearchCount = 0;
         }
         ++this.seatSearchCount;
      } else {
         this.seatSearchCount = 0;
      }
   }

   private boolean repairSeatReferences() {
      boolean missingSeat = false;
      for(int i = 0; i < this.seats.length; ++i) {
         MCH_EntitySeat seat = this.seats[i];
         if(seat == null) {
            missingSeat = true;
         } else if(seat.isDead || seat.worldObj != super.worldObj || seat.seatID != i) {
            missingSeat = true;
            if(this.seatSearchCount == 0 || this.seatSearchCount > 40) {
               MCH_Lib.DbgLog(super.worldObj,
                       "[MCH-SYNC][SEAT-INVALID] aircraft=%s index=%d seat=%s seatId=%d parent=%s sameWorld=%s",
                       new Object[]{this.debugEntity(this), Integer.valueOf(i), this.debugEntity(seat), Integer.valueOf(seat.seatID),
                               this.debugEntity(seat.getParent()), Boolean.valueOf(seat.worldObj == super.worldObj)});
            }
            this.seats[i] = null;
         } else if(seat.getParent() != this) {
            if(this.getCommonUniqueId().equals(seat.parentUniqueID)) {
               seat.setParent(this);
            } else {
               missingSeat = true;
               this.seats[i] = null;
            }
         } else {
            seat.fallDistance = 0.0F;
         }
      }
      return missingSeat;
   }

   public void repairSeatStateAfterLoad() {
      if(super.worldObj.isRemote) {
         return;
      }
      this.repairInvalidOccupantsForInteraction("tracking_or_chunk_load");
      this.searchSeat();
   }

   public void syncCompleteAircraftState(EntityPlayerMP player) {
      if(player == null || super.worldObj.isRemote || player.worldObj != super.worldObj) {
         return;
      }
      this.repairSeatStateAfterLoad();
      player.playerNetServerHandler.sendPacket(new S1CPacketEntityMetadata(this.getEntityId(), this.getDataWatcher(), true));
      MCH_PacketStatusResponse.sendStatus(this, player);
      MCH_PacketSeatListResponse.sendSeatList(this, player);

      if(super.ridingEntity != null) {
         player.playerNetServerHandler.sendPacket(new S1BPacketEntityAttach(0, this, super.ridingEntity));
      }
      if(super.riddenByEntity != null && super.riddenByEntity.ridingEntity == this) {
         player.playerNetServerHandler.sendPacket(new S1BPacketEntityAttach(0, super.riddenByEntity, this));
      }
      for(int i = 0; i < this.seats.length; ++i) {
         MCH_EntitySeat seat = this.seats[i];
         if(seat != null && seat.riddenByEntity != null && seat.riddenByEntity.ridingEntity == seat) {
            player.playerNetServerHandler.sendPacket(new S1BPacketEntityAttach(0, seat.riddenByEntity, seat));
         }
      }
      // Vanilla attach packets are discarded when their target has not spawned on
      // the client yet.  Give the affected normal-vehicle rider a bounded, ID-only
      // correction which can wait for aircraft/seat spawn ordering to settle.
      if(!this.isUAV() && !this.isNewUAV()) {
         int riderSeat = this.getSeatIdByEntity(player);
         if(riderSeat >= 0) {
            MCH_PacketNotifyOnMountEntity.sendToRider(this, player, riderSeat);
         }
      }
   }

   private void recreateMissingSeatsInLoadedChunks() {
      if(super.worldObj.isRemote || this.getAcInfo() == null || this.getCommonUniqueId().isEmpty()) {
         return;
      }

      for(int i = 0; i < this.seats.length; ++i) {
         if(this.seats[i] != null) {
            continue;
         }

         MCH_SeatInfo seatInfo = this.getSeatInfo(i + 1);
         if(seatInfo == null) {
            continue;
         }
         Vec3 position = this.getTransformedPosition(seatInfo.pos);
         if(!super.worldObj.blockExists(MathHelper.floor_double(position.xCoord),
                 MathHelper.floor_double(position.yCoord), MathHelper.floor_double(position.zCoord))) {
            continue;
         }

         MCH_EntitySeat seat = new MCH_EntitySeat(super.worldObj);
         seat.parentUniqueID = this.getCommonUniqueId();
         seat.seatID = i;
         seat.setParent(this);
         seat.setPosition(position.xCoord, position.yCoord, position.zCoord);
         seat.prevPosX = position.xCoord;
         seat.prevPosY = position.yCoord;
         seat.prevPosZ = position.zCoord;
         if(super.worldObj.spawnEntityInWorld(seat)) {
            this.seats[i] = seat;
         }
      }
   }

   public void searchSeat() {
      this.repairSeatReferences();
      if(this.seats == null || this.getCommonUniqueId().isEmpty()) {
         return;
      }

      // Do not use an AABB around the aircraft here. Rack seats on large ships
      // can be more than 60 blocks from the carrier entity's origin.
      List list = super.worldObj.loadedEntityList;
      for(int i = 0; i < list.size(); ++i) {
         Object entity = list.get(i);
         if(entity instanceof MCH_EntitySeat) {
            MCH_EntitySeat seat = (MCH_EntitySeat)entity;
            if(!seat.isDead && this.getCommonUniqueId().equals(seat.parentUniqueID)
                    && seat.seatID >= 0 && seat.seatID < this.seats.length
                    && (this.seats[seat.seatID] == null || this.seats[seat.seatID] == seat)) {
               this.seats[seat.seatID] = seat;
               seat.setParent(this);
            }
         }
      }

   }

   public String getCommonUniqueId() {
      return this.commonUniqueId;
   }

   public void setCommonUniqueId(String uniqId) {
      if(!super.worldObj.isRemote && this.commonUniqueId != null && !this.commonUniqueId.equals(uniqId)) {
         MCH_UavRegistry.unregister(this);
      }
      this.commonUniqueId = uniqId;
      if(!super.worldObj.isRemote && (this.isUAV() || this.isNewUAV())) {
         MCH_UavRegistry.register(this);
         if(this.uavStation != null && !this.uavStation.isDead) {
            this.uavStation.linkUav(this);
         }
      }
   }


   private static UUID parseUUID(String value) {
      if(value == null || value.isEmpty()) {
         return null;
      }
      try {
         return UUID.fromString(value);
      } catch (IllegalArgumentException e) {
         return null;
      }
   }

   private void restoreStoredPilot(String reason) {
      Entity rider = super.riddenByEntity;
      if(!(rider instanceof EntityPlayerMP) && this.lastRiddenByEntity instanceof EntityPlayerMP) {
         rider = this.lastRiddenByEntity;
      }
      if(rider instanceof EntityPlayerMP) {
         MCH_UavInventory.restorePilotInventory((EntityPlayerMP)rider, reason);
      }
   }

   public void setDead() {
      this.setDead(false);
      for (ChunkCoordinates coord : activeLights) {
         int x = coord.posX, y = coord.posY, z = coord.posZ;
         if (worldObj.getBlock(x, y, z) == MCH_MOD.lightBlock) {
            worldObj.setBlockToAir(x, y, z);
            worldObj.markBlockForUpdate(x, y, z);
            worldObj.updateLightByType(EnumSkyBlock.Block, x, y, z);
         }
      }
      activeLights.clear();
   }

   public void setDead(boolean dropItems) {
      if(!this.worldObj.isRemote) mcheli.uav.MCH_RemoteControl.release(this);
      if(this.aps != null) {
         this.aps.reset();
      }
      releaseNewUavStationChunk("vehicle-dead");
      if(!super.worldObj.isRemote && this.isNewUAV() && this.isDestroyed() && !this.newUavShiftExitInProgress) {
         notifyLinkedStationNewUavRemoved();
         Entity pilot = super.riddenByEntity != null ? super.riddenByEntity : this.lastRiddenByEntity;
         if(pilot != null) {
            this.returnNewUavPilotToStation(pilot, "uav_destroyed");
         } else {
            restoreStoredPilot("uav_destroyed");
         }
      }
      MCH_UavRegistry.unregister(this);
      super.dropContentsWhenDead = dropItems;
      super.setDead();
      if(this.getRiddenByEntity() != null) {
         this.getRiddenByEntity().mountEntity((Entity)null);
      }

      this.getGuiInventory().setDead();
      MCH_EntitySeat[] iteratedValues = this.seats;
      int iteratedValueCount = iteratedValues.length;

      int iteratedValueIndex;
      for(iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
         MCH_EntitySeat e = iteratedValues[iteratedValueIndex];
         if(e != null) {
            e.setDead();
         }
      }

      if(this.soundUpdater != null) {
         this.soundUpdater.update();
      }

      if(this.getTowChainEntity() != null) {
         this.getTowChainEntity().setDead();
         this.setTowChainEntity((MCH_EntityChain)null);
      }

      Entity[] result = this.getParts();
      iteratedValueCount = result.length;

      for(iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
         Entity entity = result[iteratedValueIndex];
         if(entity != null) {
            entity.setDead();
         }
      }

      MCH_Lib.DbgLog(super.worldObj, "setDead:" + (this.getAcInfo() != null?this.getAcInfo().name:"null"), new Object[0]);
   }

   private void notifyLinkedStationNewUavRemoved() {
      if(this.linkedUavStationUUID != null) {
         MCH_UavJsonStore.signalDestroyed(super.worldObj, this.linkedUavStationDimension, this.linkedUavStationX, this.linkedUavStationY, this.linkedUavStationZ);
      }
      MCH_EntityUavStation station = resolveLinkedUavStation();
      if(station != null) {
         station.markLinkedNewUavDestroyed(this);
      } else if(this.linkedUavStationUUID != null) {
         MCH_Lib.Log((Entity)this, "Removed New UAV could not resolve station %s at %.2f, %.2f, %.2f; queued station destruction state", new Object[] { this.linkedUavStationUUID.toString(), Double.valueOf(this.linkedUavStationX), Double.valueOf(this.linkedUavStationY), Double.valueOf(this.linkedUavStationZ) });
      }
   }

   public void discardDuplicateUav() {
      if(super.worldObj.isRemote || this.isDead) {
         return;
      }
      this.newUavShiftExitInProgress = true;
      try {
         this.setDead(false);
      } finally {
         this.newUavShiftExitInProgress = false;
      }
   }


   private MCH_EntityUavStation resolveLinkedUavStation() {
      if(this.uavStation != null && !this.uavStation.isDead) {
         return this.uavStation;
      }
      if(this.linkedUavStationUUID == null || this.linkedUavStationDimension != this.dimension) {
         return null;
      }

      // Integrated runClient usually retains the direct object reference. A dedicated server
      // may unload that station reference while preserving its UUID and coordinates in NBT.
      int stationX = MathHelper.floor_double(this.linkedUavStationX);
      int stationY = MathHelper.floor_double(this.linkedUavStationY);
      int stationZ = MathHelper.floor_double(this.linkedUavStationZ);
      super.worldObj.getChunkFromBlockCoords(stationX, stationZ);
      MCH_EntityUavStation coordinateMatch = null;
      for(Object obj : super.worldObj.loadedEntityList) {
         if(obj instanceof MCH_EntityUavStation) {
            MCH_EntityUavStation station = (MCH_EntityUavStation)obj;
            if(!station.isDead && this.linkedUavStationUUID.equals(station.getUniqueID())) {
               this.setUavStation(station);
               return station;
            }
            if(!station.isDead && MathHelper.floor_double(station.posX) == stationX &&
               MathHelper.floor_double(station.posY) == stationY && MathHelper.floor_double(station.posZ) == stationZ) {
               coordinateMatch = station;
            }
         }
      }
      if(coordinateMatch != null) {
         MCH_Lib.Log((Entity)this, "Recovered New UAV station by stored coordinates after UUID lookup failed", new Object[0]);
         this.setUavStation(coordinateMatch);
         return coordinateMatch;
      }
      return null;
   }

   private boolean hasNewUavReturnPosition() {
      return this.linkedUavStationUUID != null && this.hasLinkedUavStationPosition
            && this.linkedUavStationDimension == this.dimension
            && !Double.isNaN(this.linkedUavStationX) && !Double.isInfinite(this.linkedUavStationX)
            && !Double.isNaN(this.linkedUavStationY) && !Double.isInfinite(this.linkedUavStationY)
            && !Double.isNaN(this.linkedUavStationZ) && !Double.isInfinite(this.linkedUavStationZ);
   }

   private void updateNewUavReturnPositionFromStation() {
      MCH_EntityUavStation station = resolveLinkedUavStation();
      if(station != null) {
         this.setUavStation(station);
      }
   }

   /**
    * Detaches a NewUAV pilot before moving them. Vanilla's unmount placement runs during
    * mountEntity(null), so teleporting first can be overwritten with the aircraft position.
    */
   public boolean returnNewUavPilotToStation(Entity pilot, String inventoryReason) {
      if(pilot == null || pilot instanceof MCH_EntitySeat || super.worldObj.isRemote || !this.isNewUAV()) {
         return false;
      }

      Entity mount = pilot.ridingEntity;
      if(mount != null && mount != this && !(mount instanceof MCH_EntitySeat && ((MCH_EntitySeat)mount).getParent() == this)) return false;
      if(mount != null) MCH_Dismount.observeMount(this, pilot, mount,
            mount instanceof MCH_EntitySeat ? ((MCH_EntitySeat)mount).seatID + 1 : 0);

      updateNewUavReturnPositionFromStation();
      if(!hasNewUavReturnPosition()) {
         MCH_Lib.Log((Entity)this, "Unable to return New UAV pilot: station link is missing or still restoring; preserving UAV control", new Object[0]);
         return false;
      }

      // Load the destination before releasing ownership; never pin the player with repeated teleports.
      this.worldObj.getChunkFromBlockCoords(MathHelper.floor_double(this.linkedUavStationX), MathHelper.floor_double(this.linkedUavStationZ));
      if(pilot.ridingEntity != null) {
         pilot.mountEntity((Entity)null);
      }
      if(mount instanceof MCH_EntitySeat) ((MCH_EntitySeat)mount).finishDismount(pilot);
      this.moveLeft = false;
      this.moveRight = false;
      this.throttleDown = false;
      this.throttleUp = false;
      this.switchGunnerMode(false);
      this.setCommonStatus(CMN_ID_FREE_LOOK, false);
      this.setCameraId(0);
      this.camera.initCamera(0, pilot);
      super.riddenByEntity = null;
      this.lastRiddenByEntity = null;
      this.lastRidingEntity = null;
      pilot.motionX = 0.0D;
      pilot.motionY = 0.0D;
      pilot.motionZ = 0.0D;
      pilot.fallDistance = 0.0F;
      double safeY = this.linkedUavStationY + 2.0D;
      MCH_Dismount.commit(this, pilot, this.linkedUavStationX, safeY, this.linkedUavStationZ,
            pilot.rotationYaw, pilot.rotationPitch, "uav-station-return");
      if(pilot instanceof EntityPlayerMP) {
         EntityPlayerMP player = (EntityPlayerMP)pilot;
         MCH_EntityUavStation station = resolveLinkedUavStation();
         if(station != null) {
            station.clearNewUavReturnState(player);
         }
         MCH_UavInventory.restorePilotInventory(player, inventoryReason);
      }
      return true;
   }

   /** Called by every concrete vehicle subclass when its pilot entity dies. */
   protected void handleDeadPilot() {
      Entity pilot = this.getRiddenByEntity();
      if(pilot == null || !pilot.isDead) {
         return;
      }
      if(this.isNewUAV() && !super.worldObj.isRemote) {
         this.returnNewUavPilotToStation(pilot, "uav_pilot_death");
      } else {
         this.unmountEntity();
      }
      super.riddenByEntity = null;
   }

   public void unmountEntity() {
      if(!this.isRidePlayer()) {
         this.switchHoveringMode(false);
      }

      this.moveLeft = this.moveRight = this.throttleDown = this.throttleUp = false;
      Entity rByEntity = null;
      if(super.riddenByEntity != null) {
         rByEntity = super.riddenByEntity;
         if(!this.isUAV() && !this.isNewUAV() && rByEntity.ridingEntity != this) {
            super.riddenByEntity = null;
            this.lastRiddenByEntity = null;
            return;
         }
         MCH_Dismount.observeMount(this, rByEntity, this, 0);
         this.camera.initCamera(0, rByEntity);
         if(!super.worldObj.isRemote && this.isNewUAV()) {
            if(!this.returnNewUavPilotToStation(rByEntity, "uav_exit")) {
               return;
            }
         } else if(!super.worldObj.isRemote) {
            super.riddenByEntity.mountEntity((Entity)null);
         }
      } else if(this.lastRiddenByEntity != null) {
         rByEntity = this.lastRiddenByEntity;
         if(!this.isUAV() && !this.isNewUAV() && !MCH_Dismount.canComplete(this, rByEntity, this)) {
            this.lastRiddenByEntity = null;
            return;
         }
         if(rByEntity instanceof EntityPlayer) {
            this.camera.initCamera(0, rByEntity);
         }
         if(!super.worldObj.isRemote && this.isNewUAV()
               && !this.returnNewUavPilotToStation(rByEntity, "uav_exit")) {
            return;
         }
      }

      MCH_Lib.DbgLog(super.worldObj, "unmountEntity:" + rByEntity, new Object[0]);
      if(!this.isRidePlayer()) {
         this.switchGunnerMode(false);
      }

      setCommonStatus(1, false);
      if(rByEntity != null) {
         // NewUAV takes precedence over the legacy UAV flag used by some content packs.
         if(this.isNewUAV()) {
            // The server already detached and returned the pilot above. Keep the live UAV
            // linked so Continue/relog can deterministically reacquire the same entity.
         } else if(this.isUAV()) {
            if(rByEntity.ridingEntity instanceof MCH_EntityUavStation) {
               rByEntity.mountEntity((Entity)null);
            }
         } else {
            if(!this.worldObj.isRemote && rByEntity instanceof EntityPlayer) {
               MCH_PacketNotifyOnMountEntity.sendDismount(this, (EntityPlayer)rByEntity);
            }
            setUnmountPosition(rByEntity, this.getSeatsInfo()[0].pos);
         }
      }

      super.riddenByEntity = null;
      this.lastRiddenByEntity = null;
      if(this.cs_dismountAll) {
         this.unmountCrew(false);
      }

   }

   public Entity getRidingEntity() {
      return super.ridingEntity;
   }

   public void startUnmountCrew() {
      this.isParachuting = true;
      if(this.haveHatch()) {
         this.foldHatch(true, true);
      }

   }

   public void stopUnmountCrew() {
      this.isParachuting = false;
   }

   public void unmountCrew() {
      if(this.getAcInfo() != null) {
         if(this.getAcInfo().haveRepellingHook()) {
            if(!this.isRepelling()) {
               if(MCH_Lib.getBlockIdY(this, 3, -4) > 0) {
                  this.unmountCrew(false);
               } else if(this.canStartRepelling()) {
                  this.startRepelling();
               }
            } else {
               this.stopRepelling();
            }
         } else if(this.isParachuting) {
            this.stopUnmountCrew();
         } else if(this.getAcInfo().isEnableParachuting && MCH_Lib.getBlockIdY(this, 3, -10) == 0) {
            this.startUnmountCrew();
         } else {
            this.unmountCrew(false);
         }

      }
   }

   public boolean isRepelling() {
      return this.getCommonStatus(5);
   }

   public void setRepellingStat(boolean b) {
      this.setCommonStatus(5, b);
   }

   public Vec3 getRopePos(int ropeIndex) {
      return this.getAcInfo() != null && this.getAcInfo().haveRepellingHook() && ropeIndex < this.getAcInfo().repellingHooks.size()?this.getTransformedPosition(((MCH_BaseVehicleInfo.RepellingHook)this.getAcInfo().repellingHooks.get(ropeIndex)).pos):Vec3.createVectorHelper(super.posX, super.posY, super.posZ);
   }

   private void startRepelling() {
      MCH_Lib.DbgLog(super.worldObj, "MCH_EntityBaseVehicle.startRepelling()", new Object[0]);
      this.setRepellingStat(true);
      this.throttleUp = false;
      this.throttleDown = false;
      this.moveLeft = false;
      this.moveRight = false;
      this.tickRepelling = 0;
   }

   private void stopRepelling() {
      MCH_Lib.DbgLog(super.worldObj, "MCH_EntityBaseVehicle.stopRepelling()", new Object[0]);
      this.setRepellingStat(false);
   }

   public static float abs(float p_76135_0_) {
      return p_76135_0_ >= 0.0F?p_76135_0_:-p_76135_0_;
   }

   public static double abs(double p_76135_0_) {
      return p_76135_0_ >= 0.0D?p_76135_0_:-p_76135_0_;
   }

   public boolean canStartRepelling() {
      if(this.getAcInfo().haveRepellingHook() && this.isHovering() && abs(this.getRotPitch()) < 3.0F && abs(this.getRotRoll()) < 3.0F) {
         Vec3 v = ((Vec3)this.prevPosition.oldest()).addVector(-super.posX, -super.posY, -super.posZ);
         if(v.lengthVector() < 0.3D) {
            return true;
         }
      }

      return false;
   }

   public boolean unmountCrew(boolean unmountParachute) {
      boolean ret = false;
      MCH_SeatInfo[] pos = this.getSeatsInfo();

      for(int i = 0; i < this.seats.length; ++i) {
         if(this.seats[i] != null && this.seats[i].riddenByEntity != null) {
            Entity entity = this.seats[i].riddenByEntity;
            if(!(entity instanceof EntityPlayer) && !(pos[i + 1] instanceof MCH_SeatRackInfo)) {
               Vec3 dropPos;
               if(unmountParachute) {
                  if(this.getSeatIdByEntity(entity) > 1) {
                     ret = true;
                     dropPos = this.getTransformedPosition(this.getAcInfo().mobDropOption.pos, (Vec3)this.prevPosition.oldest());
                     this.seats[i].posX = dropPos.xCoord;
                     this.seats[i].posY = dropPos.yCoord;
                     this.seats[i].posZ = dropPos.zCoord;
                     entity.mountEntity((Entity)null);
                     entity.posX = dropPos.xCoord;
                     entity.posY = dropPos.yCoord;
                     entity.posZ = dropPos.zCoord;
                     this.dropEntityParachute(entity);
                     break;
                  }
               } else {
                  ret = true;
                  dropPos = pos[i + 1].pos;
                  this.setUnmountPosition(this.seats[i], pos[i + 1].pos);
                  entity.mountEntity((Entity)null);
                  this.setUnmountPosition(entity, pos[i + 1].pos);
               }
            }
         }
      }

      return ret;
   }

   public void setUnmountPosition(Entity rByEntity, Vec3 pos) {

      if (!this.isNewUAV()) {

         if (rByEntity != null) {
            MCH_BaseVehicleInfo info = this.getAcInfo();
            Vec3 v;
            if (info != null && info.unmountPosition != null) {
               v = this.getTransformedPosition(info.unmountPosition);
            } else {
               double x = pos.xCoord;
               x = x >= 0.0D ? x + 3.0D : x - 3.0D;
               v = this.getTransformedPosition(x, 2.0D, pos.zCoord);
            }

            this.applyUnmountPosition(rByEntity, v.xCoord, v.yCoord, v.zCoord);
         }

      } else if(rByEntity != null && !super.worldObj.isRemote) {
         this.returnNewUavPilotToStation(rByEntity, "uav_unmount_position");
      }

   }

   /**
    * Commits MC Heli's final post-detach player exit through the same server movement
    * handshake used by vanilla teleports. A plain Entity#setPosition here leaves
    * NetHandlerPlayServer's accepted position at vanilla's provisional dismount exit.
    */
   private void applyUnmountPosition(Entity entity, double x, double y, double z) {
      MCH_Dismount.commit(this, entity, x, y, z, entity.rotationYaw, entity.rotationPitch, "configured-exit");
   }

   private void applyUnmountLocation(Entity entity, double x, double y, double z, float yaw, float pitch) {
      MCH_Dismount.commit(this, entity, x, y, z, yaw, pitch, "rack-exit");
   }

   public boolean unmountEntityFromSeat(Entity entity) {
      if(entity == null || this.seats == null) {
         return false;
      }

      if(this.isNewUAV() && !super.worldObj.isRemote) {
         return this.returnNewUavPilotToStation(entity, "uav_seat_exit");
      }

      for(MCH_EntitySeat seat : this.seats) {
         if(seat != null && W_Entity.isEqual(seat.riddenByEntity, entity)) {
            MCH_Dismount.observeMount(this, entity, seat, seat.seatID + 1);
            entity.mountEntity((Entity)null);
            this.onUnmountPlayerSeat(seat, entity);
            return true;
         }
      }
      return false;
   }

   public void ejectSeat(Entity entity) {
      int sid = this.getSeatIdByEntity(entity);
      if(sid >= 0 && sid <= 1) {
         if(this.getGuiInventory().haveParachute()) {
            if(sid == 0) {
               this.getGuiInventory().consumeParachute();
               this.unmountEntity();
               this.ejectSeatSub(entity, 0);
               //idk how or why this decided to neck itself but hopefully this works

               if(player.ridingEntity instanceof MCH_EntityHeli) {
                  //System.out.println("player is riding heli");
                  this.attackEntityFrom(DamageSource.inWall, this.getMaxHP());
               }

               entity = this.getEntityBySeatId(1);
               if(entity instanceof EntityPlayer) {
                  entity = null;
               }
            }

            if(this.getGuiInventory().haveParachute() && entity != null) {
               this.getGuiInventory().consumeParachute();
               this.unmountEntityFromSeat(entity);
               this.ejectSeatSub(entity, 1);
            }
         }

      }
   }

   public void ejectSeatSub(Entity entity, int sid) {
      Vec3 pos = this.getSeatInfo(sid) != null?this.getSeatInfo(sid).pos:null;
      Vec3 v;
      if(pos != null) {
         v = this.getTransformedPosition(pos.xCoord, pos.yCoord + 2.0D, pos.zCoord);
         entity.setPosition(v.xCoord, v.yCoord, v.zCoord);
      }

      v = MCH_Lib.RotVec3(0.0D, 2.0D, 0.0D, -this.getRotYaw(), -this.getRotPitch(), -this.getRotRoll());
      entity.motionX = super.motionX + v.xCoord + ((double)super.rand.nextFloat() - 0.5D) * 0.1D;
      entity.motionY = super.motionY + v.yCoord;
      entity.motionZ = super.motionZ + v.zCoord + ((double)super.rand.nextFloat() - 0.5D) * 0.1D;
      MCH_EntityParachute parachute = new MCH_EntityParachute(super.worldObj, entity.posX, entity.posY, entity.posZ);
      parachute.rotationYaw = entity.rotationYaw;
      parachute.motionX = entity.motionX;
      parachute.motionY = entity.motionY;
      parachute.motionZ = entity.motionZ;
      parachute.fallDistance = entity.fallDistance;
      parachute.user = entity;
      parachute.setType(2);
      super.worldObj.spawnEntityInWorld(parachute);
      if(this.getAcInfo().haveCanopy() && this.isCanopyClose()) {
         this.openCanopy_EjectSeat();
      }

      W_WorldFunc.MOD_playSoundAtEntity(entity, "eject_seat", 5.0F, 1.0F);
   }

   public boolean canEjectSeat(Entity entity) {
      int sid = this.getSeatIdByEntity(entity);
      return sid == 0 && this.isUAV()?false:sid >= 0 && sid < 2 && this.getAcInfo() != null && this.getAcInfo().isEnableEjectionSeat;
   }

   public int getNumEjectionSeat() {
      return 0;
   }

   public int getMountedEntityNum() {
      int num = 0;
      if(super.riddenByEntity != null && !super.riddenByEntity.isDead) {
         ++num;
      }

      if(this.seats != null && this.seats.length > 0) {
         MCH_EntitySeat[] iteratedValues = this.seats;
         int iteratedValueCount = iteratedValues.length;

         for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            MCH_EntitySeat seat = iteratedValues[iteratedValueIndex];
            if(seat != null && seat.riddenByEntity != null && !seat.riddenByEntity.isDead) {
               ++num;
            }
         }
      }

      return num;
   }

   public void mountMobToSeats() {
      List list = super.worldObj.getEntitiesWithinAABB(W_Lib.getEntityLivingBaseClass(), super.boundingBox.expand(3.0D, 2.0D, 3.0D));

      for(int i = 0; i < list.size(); ++i) {
         Entity entity = (Entity)list.get(i);
         if(!(entity instanceof EntityPlayer) && entity.ridingEntity == null) {
            int sid = 1;
            MCH_EntitySeat[] iteratedValues = this.getSeats();
            int iteratedValueCount = iteratedValues.length;

            for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
               MCH_EntitySeat seat = iteratedValues[iteratedValueIndex];
               if(seat != null && seat.riddenByEntity == null && !this.isMountedEntity(entity) && this.canRideSeatOrRack(sid, entity)) {
                  if(this.getSeatInfo(sid) instanceof MCH_SeatRackInfo) {
                     break;
                  }

                  entity.mountEntity(seat);
               }

               ++sid;
            }
         }
      }

   }

   public void mountEntityToRack() {
      this.debugRackState("ADD-RACK-BEGIN");
      MCH_Config configuration = MCH_MOD.config;
      if(!MCH_Config.EnablePutRackInFlying.prmBool) {
         if(this.getCurrentThrottle() > 0.3D) {
            MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][ADD-RACK-REJECT] reason=throttle_too_high throttle=%.3f carrier=%s",
                    new Object[]{Double.valueOf(this.getCurrentThrottle()), this.debugEntity(this)});
            return;
         }

         Block countRideEntity = MCH_Lib.getBlockY(this, 1, -3, true);
         if(countRideEntity == null || W_Block.isEqual(countRideEntity, Blocks.air)) {
            MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][ADD-RACK-REJECT] reason=carrier_not_grounded carrier=%s block=%s",
                    new Object[]{this.debugEntity(this), countRideEntity});
            return;
         }
      }

      int result = 0;

      for(int sid = 0; sid < this.getSeatNum(); ++sid) {
         MCH_EntitySeat seat = this.getSeat(sid);
         if(this.getSeatInfo(1 + sid) instanceof MCH_SeatRackInfo && seat != null && seat.riddenByEntity == null) {
            MCH_SeatRackInfo info = (MCH_SeatRackInfo)this.getSeatInfo(1 + sid);
            Vec3 v = MCH_Lib.RotVec3(info.getEntryPos().xCoord, info.getEntryPos().yCoord, info.getEntryPos().zCoord, -this.getRotYaw(), -this.getRotPitch(), -this.getRotRoll());
            v.xCoord += super.posX;
            v.yCoord += super.posY;
            v.zCoord += super.posZ;
            AxisAlignedBB bb = AxisAlignedBB.getBoundingBox(v.xCoord, v.yCoord, v.zCoord, v.xCoord, v.yCoord, v.zCoord);
            float range = info.range;
            List list = super.worldObj.getEntitiesWithinAABBExcludingEntity(this, bb.expand((double)range, (double)range, (double)range));

            for(int i = 0; i < list.size(); ++i) {
               Entity entity = (Entity)list.get(i);
               if(this.canRideSeatOrRack(1 + sid, entity)) {
                  if(entity instanceof MCH_IEntityCanRideBaseVehicle) {
                     if(((MCH_IEntityCanRideBaseVehicle)entity).canRideAircraft(this, sid, info)) {
                        MCH_Lib.DbgLog(super.worldObj, "MCH_EntityBaseVehicle.mountEntityToRack:%d:%s", new Object[]{Integer.valueOf(sid), entity});
                        entity.mountEntity(seat);
                        ++result;
                        break;
                     } else if(entity instanceof MCH_EntityBaseVehicle && ((MCH_EntityBaseVehicle)entity).exceedsRackPayloadCapacity(this)) {
                        ((MCH_EntityBaseVehicle)entity).notifyRackPayloadExceeded(this);
                     }
                  } else if(entity.ridingEntity == null) {
                     NBTTagCompound nbt = entity.getEntityData();
                     if(nbt.hasKey("CanMountEntity") && nbt.getBoolean("CanMountEntity")) {
                        MCH_Lib.DbgLog(super.worldObj, "MCH_EntityBaseVehicle.mountEntityToRack:%d:%s:%s", new Object[]{Integer.valueOf(sid), entity, entity.getClass()});
                        entity.mountEntity(seat);
                        ++result;
                        break;
                     }
                  }
               }
            }
         }
      }

      if(result > 0) {
         W_WorldFunc.DEF_playSoundEffect(super.worldObj, super.posX, super.posY, super.posZ, "random.click", 1.0F, 1.0F);
         MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][ADD-RACK-ACCEPT] mounted=%d carrier=%s",
                 new Object[]{Integer.valueOf(result), this.debugEntity(this)});
      } else {
         MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][ADD-RACK-REJECT] reason=no_eligible_entity_or_rack carrier=%s",
                 new Object[]{this.debugEntity(this)});
         this.debugRackState("ADD-RACK-REJECT");
      }

   }

   public void unmountEntityFromRack() {
      for(int sid = this.getSeatNum() - 1; sid >= 0; --sid) {
         MCH_EntitySeat seat = this.getSeat(sid);
         if(this.getSeatInfo(sid + 1) instanceof MCH_SeatRackInfo && seat != null && seat.riddenByEntity != null) {
            MCH_SeatRackInfo info = (MCH_SeatRackInfo)this.getSeatInfo(sid + 1);
            Entity entity = seat.riddenByEntity;
            Vec3 rackUnmountPosition = this.getRackUnmountPosition(info);
            if(rackUnmountPosition != null) {
               seat.posX = entity.posX = rackUnmountPosition.xCoord;
               seat.posY = entity.posY = rackUnmountPosition.yCoord;
               seat.posZ = entity.posZ = rackUnmountPosition.zCoord;
               entity.rotationYaw = this.getRotYaw() + info.fixYaw;
               entity.rotationPitch = info.fixPitch;
            } else {
               Vec3 pos = info.getEntryPos();
               if(entity instanceof MCH_EntityBaseVehicle) {
                  if(pos.zCoord >= (double)this.getAcInfo().bbZ) {
                     pos = pos.addVector(0.0D, 0.0D, 12.0D);
                  } else {
                     pos = pos.addVector(0.0D, 0.0D, -12.0D);
                  }
               }

               Vec3 v = MCH_Lib.RotVec3(pos.xCoord, pos.yCoord, pos.zCoord, -this.getRotYaw(), -this.getRotPitch(), -this.getRotRoll());
               seat.posX = entity.posX = super.posX + v.xCoord;
               seat.posY = entity.posY = super.posY + v.yCoord;
               seat.posZ = entity.posZ = super.posZ + v.zCoord;
            }
            // Vanilla may choose another position during mountEntity(null). Preserve the rack's
            // selected exit once here, rather than forcing the detached entity on later ticks.
            double unmountX = entity.posX;
            double unmountY = entity.posY;
            double unmountZ = entity.posZ;
            float unmountYaw = entity.rotationYaw;
            float unmountPitch = entity.rotationPitch;
            entity.mountEntity((Entity)null);
            this.applyUnmountLocation(entity, unmountX, unmountY, unmountZ, unmountYaw, unmountPitch);
            boolean launchedAircraft = entity instanceof MCH_EntityBaseVehicle && this.isLaunchRack(this, info);
            if(entity instanceof MCH_EntityBaseVehicle) {
               ((MCH_EntityBaseVehicle)entity).applyRackLaunch(this, info);
            }
            if(launchedAircraft || MCH_Lib.getBlockIdY(this, 3, -20) > 0) {
               MCH_Lib.DbgLog(super.worldObj, "MCH_EntityBaseVehicle.unmountEntityFromRack:%d:%s", new Object[]{Integer.valueOf(sid), entity});
            } else {
               MCH_Lib.DbgLog(super.worldObj, "MCH_EntityBaseVehicle.unmountEntityFromRack:%d Parachute:%s", new Object[]{Integer.valueOf(sid), entity});
               this.dropEntityParachute(entity);
            }
            break;
         }
      }

   }

   public void dropEntityParachute(Entity entity) {
      if(entity instanceof MCH_EntityBaseVehicle) {
         double weight = Math.max(0.0D, ((MCH_EntityBaseVehicle)entity).getWorkshopWeight());
         if(weight > MCH_EntityParachute.MAX_CARGO_AIRDROP_WEIGHT_LB) {
            MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][PARADROP-REJECT] reason=overweight vehicle=%s weight=%.1f max=%.1f",
                    new Object[]{this.debugEntity(entity), Double.valueOf(weight), Double.valueOf(MCH_EntityParachute.MAX_CARGO_AIRDROP_WEIGHT_LB)});
            EntityPlayer player = ((MCH_EntityBaseVehicle)entity).getFirstMountPlayer();
            if(player == null) {
               player = this.getFirstMountPlayer();
            }
            if(player != null) {
               player.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "Cannot paradrop " + this.getVehicleDisplayName((MCH_EntityBaseVehicle)entity) + ": vehicle weighs " + this.formatRackPounds(weight) + " lb, exceeding the " + this.formatRackPounds(MCH_EntityParachute.MAX_CARGO_AIRDROP_WEIGHT_LB) + " lb cargo airdrop limit."));
            }
            return;
         }
      }
      entity.motionX = super.motionX;
      entity.motionY = super.motionY;
      entity.motionZ = super.motionZ;
      MCH_EntityParachute parachute = new MCH_EntityParachute(super.worldObj, entity.posX, entity.posY, entity.posZ);
      parachute.rotationYaw = entity.rotationYaw;
      parachute.motionX = entity.motionX;
      parachute.motionY = entity.motionY;
      parachute.motionZ = entity.motionZ;
      parachute.fallDistance = entity.fallDistance;
      parachute.user = entity;
      parachute.setType(3);
      super.worldObj.spawnEntityInWorld(parachute);
   }

   public void rideRack() {
      MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][RIDE-BEGIN] child=%s type=%s riding=%s",
              new Object[]{this.debugEntity(this), this.getTypeName(), this.debugEntity(super.ridingEntity)});
      if(super.ridingEntity != null) {
         MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][RIDE-REJECT] reason=child_already_riding child=%s parent=%s",
                 new Object[]{this.debugEntity(this), this.debugEntity(super.ridingEntity)});
         return;
      }

      AxisAlignedBB bb = this.getBoundingBox();
      List list = super.worldObj.getEntitiesWithinAABBExcludingEntity(this, bb.expand(60.0D, 60.0D, 60.0D));
      int carrierCount = 0;
      int rackCount = 0;
      for(int i = 0; i < list.size(); ++i) {
         Entity entity = (Entity)list.get(i);
         if(!(entity instanceof MCH_EntityBaseVehicle)) {
            continue;
         }
         ++carrierCount;
         MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle)entity;
         ac.repairInvalidOccupantsForInteraction("ride_rack_candidate");
         ac.debugRackState("RIDE-CANDIDATE");
         if(ac.getAcInfo() == null) {
            MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][CARRIER-REJECT] reason=aircraft_info_null carrier=%s", new Object[]{this.debugEntity(ac)});
            continue;
         }
         for(int sid = 0; sid < ac.getSeatNum(); ++sid) {
            MCH_SeatInfo seatInfo = ac.getSeatInfo(1 + sid);
            if(!(seatInfo instanceof MCH_SeatRackInfo)) {
               continue;
            }
            ++rackCount;
            MCH_SeatRackInfo info = (MCH_SeatRackInfo)seatInfo;
            MCH_EntitySeat seat = ac.resolveSeatReferenceForInteraction(sid, "ride_rack");
            if(seat == null) {
               MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][RACK-REJECT] reason=seat_reference_null carrier=%s rack=%d",
                       new Object[]{this.debugEntity(ac), Integer.valueOf(sid)});
               continue;
            }
            if(seat.isDead) {
               MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][RACK-REJECT] reason=seat_dead carrier=%s rack=%d seat=%s",
                       new Object[]{this.debugEntity(ac), Integer.valueOf(sid), this.debugEntity(seat)});
               continue;
            }
            if(seat.riddenByEntity != null) {
               MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][RACK-REJECT] reason=occupied carrier=%s rack=%d child=%s",
                       new Object[]{this.debugEntity(ac), Integer.valueOf(sid), this.debugEntity(seat.riddenByEntity)});
               continue;
            }
            if(!ac.canRideSeatOrRack(1 + sid, this)) {
               MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][RACK-REJECT] reason=carrier_seat_exclusion carrier=%s rack=%d",
                       new Object[]{this.debugEntity(ac), Integer.valueOf(sid)});
               continue;
            }
            Vec3 v = ac.getTransformedPosition(info.getEntryPos());
            float r = info.range;
            boolean inRange = super.posX >= v.xCoord - (double)r && super.posX <= v.xCoord + (double)r
                    && super.posY >= v.yCoord - (double)r && super.posY <= v.yCoord + (double)r
                    && super.posZ >= v.zCoord - (double)r && super.posZ <= v.zCoord + (double)r;
            if(!inRange) {
               MCH_Lib.DbgLog(super.worldObj,
                       "[MCH-RACK][RACK-REJECT] reason=outside_entry_range carrier=%s rack=%d childPos=%.2f,%.2f,%.2f entry=%.2f,%.2f,%.2f range=%.2f",
                       new Object[]{this.debugEntity(ac), Integer.valueOf(sid), Double.valueOf(super.posX), Double.valueOf(super.posY),
                               Double.valueOf(super.posZ), Double.valueOf(v.xCoord), Double.valueOf(v.yCoord), Double.valueOf(v.zCoord), Float.valueOf(r)});
               continue;
            }
            if(!this.canRideAircraft(ac, sid, info)) {
               if(this.exceedsRackPayloadCapacity(ac)) {
                  this.notifyRackPayloadExceeded(ac);
               }
               MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][RACK-REJECT] reason=child_type_or_nested_rack_or_payload_check carrier=%s rack=%d child=%s",
                       new Object[]{this.debugEntity(ac), Integer.valueOf(sid), this.debugEntity(this)});
               continue;
            }
            W_WorldFunc.DEF_playSoundEffect(super.worldObj, super.posX, super.posY, super.posZ, "random.click", 1.0F, 1.0F);
            this.mountEntity(seat);
            MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][RIDE-ACCEPT] carrier=%s rack=%d seat=%s child=%s",
                    new Object[]{this.debugEntity(ac), Integer.valueOf(sid), this.debugEntity(seat), this.debugEntity(this)});
            return;
         }
      }
      MCH_Lib.DbgLog(super.worldObj, "[MCH-RACK][RIDE-REJECT] reason=no_eligible_rack nearbyEntities=%d carriers=%d racks=%d child=%s",
              new Object[]{Integer.valueOf(list.size()), Integer.valueOf(carrierCount), Integer.valueOf(rackCount), this.debugEntity(this)});
   }


   public boolean canPutToRack() {
      for(int i = 0; i < this.getSeatNum(); ++i) {
         MCH_EntitySeat seat = this.getSeat(i);
         MCH_SeatInfo seatInfo = this.getSeatInfo(i + 1);
         if(seat != null && seat.riddenByEntity == null && seatInfo instanceof MCH_SeatRackInfo) {
            return true;
         }
      }

      return false;
   }

   public boolean canDownFromRack() {
      for(int i = 0; i < this.getSeatNum(); ++i) {
         MCH_EntitySeat seat = this.getSeat(i);
         MCH_SeatInfo seatInfo = this.getSeatInfo(i + 1);
         if(seat != null && seat.riddenByEntity != null && seatInfo instanceof MCH_SeatRackInfo) {
            return true;
         }
      }

      return false;
   }



   public void checkRideRack() {
      //todo carrier stuff here
      if(this.getCountOnUpdate() % 10 == 0) {
         this.canRideRackStatus = false;
         if(super.ridingEntity == null) {
            AxisAlignedBB bb = this.getBoundingBox();
            List list = super.worldObj.getEntitiesWithinAABBExcludingEntity(this, bb.expand(60.0D, 60.0D, 60.0D));

            for(int i = 0; i < list.size(); ++i) {
               Entity entity = (Entity)list.get(i);
               if(entity instanceof MCH_EntityBaseVehicle) {
                  MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle)entity;
                  if(ac.getAcInfo() != null) {
                     for(int sid = 0; sid < ac.getSeatNum(); ++sid) {
                        MCH_SeatInfo seatInfo = ac.getSeatInfo(1 + sid);
                        if(seatInfo instanceof MCH_SeatRackInfo) {
                           MCH_SeatRackInfo info = (MCH_SeatRackInfo)seatInfo;
                           MCH_EntitySeat seat = ac.getSeat(sid);
                           if(seat != null && seat.riddenByEntity == null) {
                              Vec3 v = ac.getTransformedPosition(info.getEntryPos());
                              float r = info.range;
                              boolean isValid;
                              if(super.posX >= v.xCoord - (double)r && super.posX <= v.xCoord + (double)r) {
                                 isValid = true;
                              } else {
                                 isValid = false;
                              }

                              if(super.posY >= v.yCoord - (double)r && super.posY <= v.yCoord + (double)r) {
                                 isValid = true;
                              } else {
                                 isValid = false;
                              }

                              if(super.posZ >= v.zCoord - (double)r && super.posZ <= v.zCoord + (double)r) {
                                 isValid = true;
                              } else {
                                 isValid = false;
                              }

                              if(super.posX >= v.xCoord - (double)r && super.posX <= v.xCoord + (double)r && super.posY >= v.yCoord - (double)r && super.posY <= v.yCoord + (double)r && super.posZ >= v.zCoord - (double)r && super.posZ <= v.zCoord + (double)r && this.canRideAircraft(ac, sid, info)) {
                                 this.canRideRackStatus = true;
                                 return;
                              }
                           }
                        }
                     }
                  }
               }
            }

         }
      }
   }

   public boolean canRideRack() {
      return super.ridingEntity == null && this.canRideRackStatus;
   }

   private boolean exceedsRackPayloadCapacity(MCH_EntityBaseVehicle carrier) {
      return this.getRackPayloadAfterMount(carrier) < 0.0D;
   }

   private double getRackPayloadAfterMount(MCH_EntityBaseVehicle carrier) {
      if(carrier == null || carrier.getAcInfo() == null || this.getAcInfo() == null) {
         return 0.0D;
      }

      double payloadCapacity = Math.max(0.0D, carrier.getAcInfo().maximumExternalPayloadCapacity);
      double mountedWeight = carrier.getMountedRackPayloadWeight();
      double carriedWeight = Math.max(0.0D, this.getWorkshopWeight());
      return payloadCapacity - mountedWeight - carriedWeight;
   }

   private double getMountedRackPayloadWeight() {
      double mountedWeight = 0.0D;

      for(int sid = 0; sid < this.getSeatNum(); ++sid) {
         MCH_SeatInfo seatInfo = this.getSeatInfo(sid + 1);
         MCH_EntitySeat seat = this.getSeat(sid);
         if(seatInfo instanceof MCH_SeatRackInfo && seat != null && seat.riddenByEntity instanceof MCH_EntityBaseVehicle) {
            mountedWeight += Math.max(0.0D, ((MCH_EntityBaseVehicle)seat.riddenByEntity).getWorkshopWeight());
         }
      }

      return mountedWeight;
   }

   private void notifyRackPayloadExceeded(MCH_EntityBaseVehicle carrier) {
      EntityPlayer player = this.getFirstMountPlayer();
      if(player == null && carrier != null) {
         player = carrier.getFirstMountPlayer();
      }
      if(player != null) {
         double payloadCapacity = carrier != null && carrier.getAcInfo() != null?Math.max(0.0D, carrier.getAcInfo().maximumExternalPayloadCapacity):0.0D;
         double mountedWeight = carrier != null?carrier.getMountedRackPayloadWeight():0.0D;
         double carriedWeight = Math.max(0.0D, this.getWorkshopWeight());
         double remainingCapacity = Math.max(0.0D, payloadCapacity - mountedWeight);
         player.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "Cannot mount rack: " + this.getVehicleDisplayName(this) + " weighs " + this.formatRackPounds(carriedWeight) + " lb, but " + this.getVehicleDisplayName(carrier) + " only has " + this.formatRackPounds(remainingCapacity) + " lb of external payload capacity remaining (" + this.formatRackPounds(payloadCapacity) + " lb max)."));
      }
   }

   private String getVehicleDisplayName(MCH_EntityBaseVehicle vehicle) {
      if(vehicle != null && vehicle.getAcInfo() != null && vehicle.getAcInfo().displayName != null && !vehicle.getAcInfo().displayName.isEmpty()) {
         return vehicle.getAcInfo().displayName;
      }

      return vehicle != null?vehicle.getCommandSenderName():"vehicle";
   }

   private String formatRackPounds(double pounds) {
      if(Math.abs(pounds - (double)((long)pounds)) < 0.001D) {
         return String.valueOf((long)pounds);
      }

      return String.format(java.util.Locale.ROOT, "%.1f", pounds);
   }

   public boolean canRideAircraft(MCH_EntityBaseVehicle ac, int seatID, MCH_SeatRackInfo info) {
      MCH_SemiTrailer carrier = MCH_SemiTrailer.of(ac);
      MCH_SemiTrailer ownHitch = MCH_SemiTrailer.of(this);
      if(this.isTrailerCargo() || carrier != null && carrier.isTrailer()
            || ownHitch != null && (ownHitch.isTrailer() || ownHitch.isCoupled())) return false;
      if(this.getAcInfo() == null) {
         return false;
      } else if(ac.ridingEntity != null) {
         return false;
      } else if(super.ridingEntity != null) {
         return false;
      } else if(ac instanceof MCH_EntityShip && !this.getAcInfo().canMountShip) {
         return false;
      } else {
         boolean canRide = false;
         String[] iteratedValues = info.names;
         int iteratedValueCount = iteratedValues.length;

         int iteratedValueIndex;
         for(iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            String seat = iteratedValues[iteratedValueIndex];
            if(seat.equalsIgnoreCase(this.getAcInfo().name) || seat.equalsIgnoreCase(this.getAcInfo().getKindName())) {
               canRide = true;
               break;
            }
         }

         MCH_EntitySeat result;
         if(!canRide) {
            Iterator iterator2 = this.getAcInfo().rideRacks.iterator();

            while(iterator2.hasNext()) {
               MCH_BaseVehicleInfo.RideRack rideRack = (MCH_BaseVehicleInfo.RideRack)iterator2.next();
               iteratedValueIndex = ac.getAcInfo().getNumSeat() - 1 + (rideRack.rackID - 1);
               if(iteratedValueIndex == seatID && rideRack.name.equalsIgnoreCase(ac.getAcInfo().name)) {
                  result = ac.getSeat(ac.getAcInfo().getNumSeat() - 1 + rideRack.rackID - 1);
                  if(result != null && result.riddenByEntity == null) {
                     canRide = true;
                     break;
                  }
               }
            }

            if(!canRide) {
               return false;
            }
         }

         if(this.exceedsRackPayloadCapacity(ac)) {
            return false;
         }

         MCH_EntitySeat[] result2 = this.getSeats();
         iteratedValueCount = result2.length;

         for(iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            result = result2[iteratedValueIndex];
            if(result != null && result.riddenByEntity instanceof MCH_IEntityCanRideBaseVehicle) {
               return false;
            }
         }

         return true;
      }
   }

   public boolean isMountedEntity(Entity entity) {
      return entity == null?false:this.isMountedEntity(W_Entity.getEntityId(entity));
   }

   public EntityPlayer getFirstMountPlayer() {
      if(this.getRiddenByEntity() instanceof EntityPlayer) {
         return (EntityPlayer)this.getRiddenByEntity();
      } else {
         MCH_EntitySeat[] iteratedValues = this.getSeats();
         int iteratedValueCount = iteratedValues.length;

         for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            MCH_EntitySeat seat = iteratedValues[iteratedValueIndex];
            if(seat != null && seat.riddenByEntity instanceof EntityPlayer) {
               return (EntityPlayer)seat.riddenByEntity;
            }
         }

         return null;
      }
   }

   public boolean isMountedSameTeamEntity(EntityLivingBase player) {
      if(player != null && player.getTeam() != null) {
         if(super.riddenByEntity instanceof EntityLivingBase && player.isOnSameTeam((EntityLivingBase)super.riddenByEntity)) {
            return true;
         } else {
            MCH_EntitySeat[] iteratedValues = this.getSeats();
            int iteratedValueCount = iteratedValues.length;

            for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
               MCH_EntitySeat seat = iteratedValues[iteratedValueIndex];
               if(seat != null && seat.riddenByEntity instanceof EntityLivingBase && player.isOnSameTeam((EntityLivingBase)seat.riddenByEntity)) {
                  return true;
               }
            }

            return false;
         }
      } else {
         return false;
      }
   }

   public boolean isMountedOtherTeamEntity(EntityLivingBase player) {
      if(player == null) {
         return false;
      } else {
         EntityLivingBase target = null;
         if(super.riddenByEntity instanceof EntityLivingBase) {
            target = (EntityLivingBase)super.riddenByEntity;
            if(player.getTeam() != null && target.getTeam() != null && !player.isOnSameTeam(target)) {
               return true;
            }
         }

         MCH_EntitySeat[] iteratedValues = this.getSeats();
         int iteratedValueCount = iteratedValues.length;

         for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            MCH_EntitySeat seat = iteratedValues[iteratedValueIndex];
            if(seat != null && seat.riddenByEntity instanceof EntityLivingBase) {
               target = (EntityLivingBase)seat.riddenByEntity;
               if(player.getTeam() != null && target.getTeam() != null && !player.isOnSameTeam(target)) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   public boolean isMountedEntity(int entityId) {
      if(W_Entity.getEntityId(super.riddenByEntity) == entityId) {
         return true;
      } else {
         MCH_EntitySeat[] iteratedValues = this.getSeats();
         int iteratedValueCount = iteratedValues.length;

         for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            MCH_EntitySeat seat = iteratedValues[iteratedValueIndex];
            if(seat != null && seat.riddenByEntity != null && W_Entity.getEntityId(seat.riddenByEntity) == entityId) {
               return true;
            }
         }

         return false;
      }
   }

   public void onInteractFirst(EntityPlayer player) {}

   public boolean checkTeam(EntityPlayer player) {
      for(int i = 0; i < 1 + this.getSeatNum(); ++i) {
         Entity entity = this.getEntityBySeatId(i);
         if(entity instanceof EntityPlayer || entity instanceof MCH_EntityGunner) {
            EntityLivingBase riddenPlayer = (EntityLivingBase)entity;
            if(riddenPlayer.getTeam() != null && !riddenPlayer.isOnSameTeam((EntityLivingBase)player)) {
               return false;
            }
         }
      }

      return true;
   }

   private String debugEntity(Entity entity) {
      if(entity == null) {
         return "null";
      }
      Entity resolved = entity.worldObj == null?null:entity.worldObj.getEntityByID(entity.getEntityId());
      return String.format("%s{id=%d,uuid=%s,dead=%s,side=%s,loaded=%s,riding=%d,rider=%d}",
              entity.getClass().getSimpleName(), Integer.valueOf(entity.getEntityId()), entity.getUniqueID(),
              Boolean.valueOf(entity.isDead), entity.worldObj != null && entity.worldObj.isRemote?"CLIENT":"SERVER",
              Boolean.valueOf(resolved == entity), Integer.valueOf(W_Entity.getEntityId(entity.ridingEntity)),
              Integer.valueOf(W_Entity.getEntityId(entity.riddenByEntity)));
   }

   public void debugVehicleState(String context, EntityPlayer player) {
      if(!MCH_Config.EnableMCHLibDebugLog.prmBool) {
         return;
      }
      MCH_Lib.DbgLog(super.worldObj,
              "[MCH-STATE][%s] vehicle=%s type=%s commonId=%s player=%s pilot=%s seatCount=%d",
              new Object[]{context, this.debugEntity(this), this.getTypeName(), this.getCommonUniqueId(),
                      this.debugEntity(player), this.debugEntity(super.riddenByEntity), Integer.valueOf(this.getSeats().length)});
      for(int i = 0; i < this.getSeats().length; ++i) {
         MCH_EntitySeat seat = this.getSeats()[i];
         MCH_Lib.DbgLog(super.worldObj,
                 "[MCH-STATE][%s][SEAT] index=%d seat=%s seatId=%d parent=%s parentCommonId=%s occupant=%s",
                 new Object[]{context, Integer.valueOf(i), this.debugEntity(seat), Integer.valueOf(seat == null?-1:seat.seatID),
                         seat == null?"null":this.debugEntity(seat.getParent()), seat == null?"":seat.parentUniqueID,
                         seat == null?"null":this.debugEntity(seat.riddenByEntity)});
      }
   }

   public void debugRackState(String context) {
      if(!MCH_Config.EnableMCHLibDebugLog.prmBool) {
         return;
      }
      int rackCount = 0;
      for(int i = 0; i < this.getSeatNum(); ++i) {
         if(this.getSeatInfo(i + 1) instanceof MCH_SeatRackInfo) {
            ++rackCount;
         }
      }
      MCH_Lib.DbgLog(super.worldObj,
              "[MCH-RACK][%s] carrier=%s type=%s racks=%d pendingParent=%s pendingSeat=%d riding=%s",
              new Object[]{context, this.debugEntity(this), this.getTypeName(), Integer.valueOf(rackCount),
                      this.pendingRackParentUniqueId, Integer.valueOf(this.pendingRackSeatId), this.debugEntity(super.ridingEntity)});
      for(int i = 0; i < this.getSeatNum(); ++i) {
         MCH_SeatInfo info = this.getSeatInfo(i + 1);
         if(info instanceof MCH_SeatRackInfo) {
            MCH_EntitySeat seat = this.getSeat(i);
            MCH_Lib.DbgLog(super.worldObj,
                    "[MCH-RACK][%s][RACK] index=%d seat=%s occupied=%s child=%s",
                    new Object[]{context, Integer.valueOf(i), this.debugEntity(seat),
                            Boolean.valueOf(seat != null && seat.riddenByEntity != null),
                            seat == null?"null":this.debugEntity(seat.riddenByEntity)});
         }
      }
   }

   private MCH_EntitySeat resolveSeatReferenceForInteraction(int seatIndex, String context) {
      MCH_EntitySeat current = this.getSeat(seatIndex);
      if(current != null && !current.isDead && current.worldObj == super.worldObj
              && current.seatID == seatIndex && current.getParent() == this) {
         return current;
      }
      if(super.worldObj.isRemote || this.getCommonUniqueId().isEmpty()) {
         return current;
      }
      MCH_Lib.DbgLog(super.worldObj,
              "[MCH-STATE][SEAT-RESOLVE] context=%s vehicle=%s index=%d stale=%s commonId=%s",
              new Object[]{context, this.debugEntity(this), Integer.valueOf(seatIndex), this.debugEntity(current), this.getCommonUniqueId()});
      for(Object object : super.worldObj.loadedEntityList) {
         if(object instanceof MCH_EntitySeat) {
            MCH_EntitySeat candidate = (MCH_EntitySeat)object;
            if(!candidate.isDead && candidate.seatID == seatIndex
                    && this.getCommonUniqueId().equals(candidate.parentUniqueID)) {
               candidate.setParent(this);
               this.setSeat(seatIndex, candidate);
               MCH_Lib.DbgLog(super.worldObj,
                       "[MCH-STATE][SEAT-RESOLVE-ACCEPT] context=%s vehicle=%s index=%d seat=%s",
                       new Object[]{context, this.debugEntity(this), Integer.valueOf(seatIndex), this.debugEntity(candidate)});
               return candidate;
            }
         }
      }
      MCH_Lib.DbgLog(super.worldObj,
              "[MCH-STATE][SEAT-RESOLVE-FAIL] context=%s vehicle=%s index=%d reason=no_loaded_seat_with_parent_id",
              new Object[]{context, this.debugEntity(this), Integer.valueOf(seatIndex)});
      MCH_EntitySeat recreated = this.recreateSeatInLoadedChunk(seatIndex, context);
      if(recreated != null) {
         return recreated;
      }
      return current != null && !current.isDead && current.worldObj == super.worldObj
              && current.seatID == seatIndex && current.getParent() == this?current:null;
   }

   private MCH_EntitySeat recreateSeatInLoadedChunk(int seatIndex, String context) {
      if(super.worldObj.isRemote || this.getAcInfo() == null || this.getCommonUniqueId().isEmpty()
              || seatIndex < 0 || seatIndex >= this.seats.length) {
         return null;
      }
      MCH_SeatInfo seatInfo = this.getSeatInfo(seatIndex + 1);
      if(seatInfo == null) {
         return null;
      }
      Vec3 position = this.getTransformedPosition(seatInfo.pos);
      if(!super.worldObj.blockExists(MathHelper.floor_double(position.xCoord),
              MathHelper.floor_double(position.yCoord), MathHelper.floor_double(position.zCoord))) {
         MCH_Lib.DbgLog(super.worldObj,
                 "[MCH-STATE][SEAT-RECREATE-SKIP] context=%s vehicle=%s index=%d reason=seat_chunk_not_loaded",
                 new Object[]{context, this.debugEntity(this), Integer.valueOf(seatIndex)});
         return null;
      }
      MCH_EntitySeat seat = new MCH_EntitySeat(super.worldObj);
      seat.parentUniqueID = this.getCommonUniqueId();
      seat.seatID = seatIndex;
      seat.setParent(this);
      seat.setPosition(position.xCoord, position.yCoord, position.zCoord);
      seat.prevPosX = position.xCoord;
      seat.prevPosY = position.yCoord;
      seat.prevPosZ = position.zCoord;
      if(super.worldObj.spawnEntityInWorld(seat)) {
         this.setSeat(seatIndex, seat);
         MCH_Lib.DbgLog(super.worldObj,
                 "[MCH-STATE][SEAT-RECREATE] context=%s vehicle=%s index=%d seat=%s",
                 new Object[]{context, this.debugEntity(this), Integer.valueOf(seatIndex), this.debugEntity(seat)});
         return seat;
      }
      MCH_Lib.DbgLog(super.worldObj,
              "[MCH-STATE][SEAT-RECREATE-FAIL] context=%s vehicle=%s index=%d reason=spawn_rejected",
              new Object[]{context, this.debugEntity(this), Integer.valueOf(seatIndex)});
      return null;
   }

   private void repairInvalidOccupantsForInteraction(String context) {
      if(super.worldObj.isRemote) {
         return;
      }
      if(super.riddenByEntity != null && (super.riddenByEntity.isDead || super.riddenByEntity.ridingEntity != this
              || !super.worldObj.loadedEntityList.contains(super.riddenByEntity))) {
         MCH_Lib.DbgLog(super.worldObj,
                 "[MCH-STATE][REPAIR] context=%s reason=invalid_pilot_backreference vehicle=%s stalePilot=%s",
                 new Object[]{context, this.debugEntity(this), this.debugEntity(super.riddenByEntity)});
         super.riddenByEntity = null;
      }
      for(int i = 0; i < this.getSeats().length; ++i) {
         this.clearInvalidSeatOccupant(this.getSeats()[i], i, context);
      }
   }

   /**
    * Breaks only invalid direct-riding relationships owned by a dying player.
    * Remote UAV control is deliberately excluded because it is not a normal
    * Entity riding relationship and has its own death/inventory lifecycle.
    */
   public void clearDeadNormalVehicleRider(EntityPlayerMP player) {
      if(player == null || super.worldObj.isRemote || this.isUAV() || this.isNewUAV()) {
         return;
      }
      if(super.riddenByEntity == player) {
         super.riddenByEntity = null;
         MCH_PacketNotifyOnMountEntity.sendDismount(this, player);
      }
      for(int i = 0; i < this.seats.length; ++i) {
         MCH_EntitySeat seat = this.seats[i];
         if(seat != null && seat.riddenByEntity == player) {
            seat.riddenByEntity = null;
            MCH_PacketNotifyOnMountEntity.sendDismount(this, player);
         }
      }
      if(player.ridingEntity == this || player.ridingEntity instanceof MCH_EntitySeat
            && ((MCH_EntitySeat)player.ridingEntity).getParent() == this) {
         player.mountEntity((Entity)null);
      }
   }

   private boolean clearInvalidSeatOccupant(MCH_EntitySeat seat, int seatIndex, String context) {
      if(seat == null || seat.riddenByEntity == null) {
         return false;
      }
      Entity occupant = seat.riddenByEntity;
      if(!occupant.isDead && occupant.ridingEntity == seat
              && (super.worldObj.isRemote || super.worldObj.loadedEntityList.contains(occupant))) {
         return false;
      }
      MCH_Lib.DbgLog(super.worldObj,
              "[MCH-STATE][REPAIR] context=%s reason=invalid_seat_occupant_backreference side=%s vehicle=%s seat=%d staleOccupant=%s",
              new Object[]{context, super.worldObj.isRemote?"CLIENT":"SERVER", this.debugEntity(this), Integer.valueOf(seatIndex), this.debugEntity(occupant)});
      seat.riddenByEntity = null;
      return true;
   }

   private boolean rejectInteraction(EntityPlayer player, String reason) {
      return false;
   }

   private void acceptInteraction(EntityPlayer player, String result) {}

   public boolean interactFirst(EntityPlayer player, boolean ss) {
      this.switchSeat = ss;
      boolean ret = this.interactFirst(player);
      this.switchSeat = false;
      return ret;
   }

   public boolean interactFirst(EntityPlayer player) {
      this.repairInvalidOccupantsForInteraction("vehicle_interact");
      MCH_SemiTrailer linkage = MCH_SemiTrailer.of(this);
      if(linkage != null && linkage.interactCargo(player)) return true;
      if(isDestroyed()) {
         return this.rejectInteraction(player, "destroyed");
      }
      if(getAcInfo() == null) {
         return this.rejectInteraction(player, "aircraft_info_null");
      }
      if(!mcheli.tech.MCH_TechTierManager.isUnlocked(this.getAcInfo(), player, super.worldObj)) {
         mcheli.tech.MCH_TechTierManager.notifyLocked(player, this.getAcInfo());
         return this.rejectInteraction(player, "technology_tier_locked");
      }
      if(!checkTeam(player)) {
         return this.rejectInteraction(player, "team_check_failed");
      }
      ItemStack itemStack = player.getCurrentEquippedItem();
      if(this.isTrailerCargo()) {
         if(!super.worldObj.isRemote && this.getRackParent() == null && itemStack == null && player.isSneaking()) {
            this.endTrailerCargo();
            player.addChatMessage(new ChatComponentText("Saved trailer cargo released."));
         }
         return true;
      }
      if(MCH_VehicleWorkshop.isHoldingWrench(player)) {
         if(player.isSneaking()) {
            if(!this.worldObj.isRemote) {
               if(this.canUseWorkshop(player)) {
                  player.openGui(MCH_MOD.instance, mcheli.gui.MCH_GuiCommonHandler.GUIID_VEHICLE_WORKSHOP,
                        this.worldObj, this.getEntityId(), 0, 0);
               } else {
                  player.addChatMessage(new net.minecraft.util.ChatComponentTranslation("mcheli.workshop.accessDenied"));
               }
            }
            return true;
         }
         return this.rejectInteraction(player, "wrench_action");
      }
      if(itemStack != null) {
         MCH_ItemInfo itemInfo = MCH_ItemInfoManager.get(itemStack.getItem());
         if(itemInfo != null && itemInfo.textureOverlay) {
            if(!this.worldObj.isRemote) {
               this.setTextureName(getSkinOverlayTextureName(this.getTextureName(), itemInfo.name));
               if(!player.capabilities.isCreativeMode) {
                  --itemStack.stackSize;
                  if(itemStack.stackSize <= 0) {
                     player.inventory.setInventorySlotContents(player.inventory.currentItem, (ItemStack)null);
                  }
               }
            }
            return true;
         }
      }
      if(itemStack != null && itemStack.getItem() instanceof mcheli.mob.MCH_ItemSpawnGunner) {
         return this.rejectInteraction(player, "gunner_item");
      }
      if(player.isSneaking()) {
         openInventory(player);
         return this.rejectInteraction(player, "inventory_opened");
      }
      if(!getAcInfo().canRide) {
         return this.rejectInteraction(player, "config_canRide_false");
      }
      if(this.riddenByEntity == null && !isUAV() && !isNewUAV()) {
         if(player.ridingEntity instanceof MCH_EntitySeat) {
            return this.rejectInteraction(player, "player_already_riding_seat");
         }
         if(!canRideSeatOrRack(0, player)) {
            return this.rejectInteraction(player, "pilot_seat_exclusion");
         }
         if(!super.worldObj.isRemote && !this.canPlayerEnterVehicle(player)) {
            this.notifyVehicleAccessDenied(player);
            return false;
         }
         // The click is only a request on the client. Entry effects start when
         // the server's mount reaches onRidePilotFirstUpdate.
         if(super.worldObj.isRemote) {
            return true;
         }
         if(!this.switchSeat) {
            if(getAcInfo().haveCanopy() && isCanopyClose()) {
               openCanopy();
               return this.rejectInteraction(player, "canopy_opened_retry_required");
            }
            if(getModeSwitchCooldown() > 0) {
               return this.rejectInteraction(player, "mode_switch_cooldown_" + getModeSwitchCooldown());
            }
         }
         closeCanopy();
         this.lastRiddenByEntity = null;
         initRadar();
         this.clearPlacementMotionLock();
         player.mountEntity(this);
         if(player.ridingEntity == this) {
            MCH_PacketNotifyOnMountEntity.sendToRider(this, player, 0);
         }
         if(player.ridingEntity == this && this.vehicleOwnerUUID == null) {
            this.vehicleOwnerUUID = player.getUniqueID();
         }
         if(!this.keepOnRideRotation) {
            mountMobToSeats();
         }
         setCameraId(0);
         initPilotWeapon();
         this.lowPassPartialTicks.clear();
         onInteractFirst(player);
         this.acceptInteraction(player, "pilot_mount");
         return true;
      }

      boolean seatResult = interactFirstSeat(player);
      if(seatResult) {
         this.acceptInteraction(player, "seat_search_requested pilotOccupied=" + this.debugEntity(this.riddenByEntity));
      } else {
         this.rejectInteraction(player, "no_valid_seat");
      }
      return seatResult;
   }



   public boolean canRideSeatOrRack(int seatId, Entity entity) {
      if(this.getAcInfo() == null || this.isTrailerCargo()) {
         return false;
      } else {
         Iterator iteratedValueIndex = this.getAcInfo().exclusionSeatList.iterator();

         while(iteratedValueIndex.hasNext()) {
            Integer[] a = (Integer[])iteratedValueIndex.next();
            if(Arrays.asList(a).contains(Integer.valueOf(seatId))) {
               Integer[] iteratedValues = a;
               int iteratedValueCount = a.length;

               for(int iteratedValueIndex1 = 0; iteratedValueIndex1 < iteratedValueCount; ++iteratedValueIndex1) {
                  int id = iteratedValues[iteratedValueIndex1].intValue();
                  if(this.getEntityBySeatId(id) != null) {
                     return false;
                  }
               }
            }
         }

         return true;
      }
   }

   public void updateClientSettings(int seatId) {
      MCH_Config configuration = MCH_MOD.config;
      this.cs_dismountAll = MCH_Config.DismountAll.prmBool;
      configuration = MCH_MOD.config;
      this.cs_heliAutoThrottleDown = MCH_Config.AutoThrottleDownHeli.prmBool;
      configuration = MCH_MOD.config;
      this.cs_planeAutoThrottleDown = MCH_Config.AutoThrottleDownPlane.prmBool;
      configuration = MCH_MOD.config;
      this.cs_tankAutoThrottleDown = MCH_Config.AutoThrottleDownTank.prmBool;
      configuration = MCH_MOD.config;
      this.cs_shipAutoThrottleDown = MCH_Config.AutoThrottleDownShip.prmBool;

      this.camera.setShaderSupport(seatId, Boolean.valueOf(W_EntityRenderer.isShaderSupport()));
      MCH_PacketNotifyClientSetting.send();
   }

   public boolean canLockEntity(Entity entity) {
      return !this.isMountedEntity(entity);
   }

   public void switchNextSeat(Entity entity) {
      if(!super.worldObj.isRemote && entity instanceof EntityPlayer
            && !this.canPlayerEnterVehicle((EntityPlayer)entity)) return;
      if(entity != null) {
         if(this.seats != null && this.seats.length > 0) {
            if(this.isMountedEntity(entity)) {
               boolean isFound = false;
               int sid = 1;
               MCH_EntitySeat[] iteratedValues = this.seats;
               int iteratedValueCount = iteratedValues.length;

               int iteratedValueIndex;
               MCH_EntitySeat seat;
               for(iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
                  seat = iteratedValues[iteratedValueIndex];
                  if(seat != null) {
                     if(this.getSeatInfo(sid) instanceof MCH_SeatRackInfo) {
                        break;
                     }

                     if(W_Entity.isEqual(seat.riddenByEntity, entity)) {
                        isFound = true;
                     } else if(isFound && seat.riddenByEntity == null) {
                        entity.mountEntity(seat);
                        return;
                     }

                     ++sid;
                  }
               }

               sid = 1;
               iteratedValues = this.seats;
               iteratedValueCount = iteratedValues.length;

               for(iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
                  seat = iteratedValues[iteratedValueIndex];
                  if(seat != null && seat.riddenByEntity == null) {
                     if(!(this.getSeatInfo(sid) instanceof MCH_SeatRackInfo)) {
                        entity.mountEntity(seat);
                        this.onMountPlayerSeat(seat, entity);
                        return;
                     }
                     break;
                  }

                  ++sid;
               }

            }
         }
      }
   }

   public void switchPrevSeat(Entity entity) {
      if(!super.worldObj.isRemote && entity instanceof EntityPlayer
            && !this.canPlayerEnterVehicle((EntityPlayer)entity)) return;
      if(entity != null) {
         if(this.seats != null && this.seats.length > 0) {
            if(this.isMountedEntity(entity)) {
               boolean isFound = false;

               int i;
               MCH_EntitySeat seat;
               for(i = this.seats.length - 1; i >= 0; --i) {
                  seat = this.seats[i];
                  if(seat != null) {
                     if(W_Entity.isEqual(seat.riddenByEntity, entity)) {
                        isFound = true;
                     } else if(isFound && seat.riddenByEntity == null) {
                        entity.mountEntity(seat);
                        return;
                     }
                  }
               }

               for(i = this.seats.length - 1; i >= 0; --i) {
                  seat = this.seats[i];
                  if(!(this.getSeatInfo(i + 1) instanceof MCH_SeatRackInfo) && seat != null && seat.riddenByEntity == null) {
                     entity.mountEntity(seat);
                     return;
                  }
               }

            }
         }
      }
   }

   public Entity[] getParts() {
      return this.partEntities;
   }

   public float getSoundVolume() {
      return 1.0F;
   }

   public float getSoundPitch() {
      return 1.0F;
   }

   public abstract String getDefaultSoundName();

   public String getSoundName() {
      return this.getAcInfo() == null?"":(!this.getAcInfo().soundMove.isEmpty()?this.getAcInfo().soundMove:this.getDefaultSoundName());
   }

   public boolean isSkipNormalRender() {
      return super.ridingEntity instanceof MCH_EntitySeat;
   }

   public boolean isRenderBullet(Entity entity, Entity rider) {
      return !this.isCameraView(rider) || !W_Entity.isEqual(this.getTVMissile(), entity) || !W_Entity.isEqual(this.getTVMissile().shootingEntity, rider);
   }

   public boolean isCameraView(Entity entity) {
      return this.getIsGunnerMode(entity) || this.isUAV();
   }

   public void updateCamera(double x, double y, double z) {
      if(super.worldObj.isRemote) {
         if(this.getTVMissile() != null) {
            this.camera.setPosition(this.TVmissile.posX, this.TVmissile.posY, this.TVmissile.posZ);
            this.camera.setCameraZoom(1.0F);
            this.TVmissile.isSpawnParticle = !this.isMissileCameraMode(this.TVmissile.shootingEntity);
         } else {
            this.setTVMissile((MCH_EntityTvMissile)null);
            MCH_BaseVehicleInfo.CameraPosition cpi = this.getCameraPosInfo();
            Vec3 cp = cpi != null?cpi.pos:Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
            Vec3 v = MCH_Lib.RotVec3(cp, -this.getRotYaw(), -this.getRotPitch(), -this.getRotRoll());
            this.camera.setPosition(x + v.xCoord, y + v.yCoord, z + v.zCoord);
         }

      }
   }

   public void updateCameraRotate(float yaw, float pitch) {
      this.camera.prevRotationYaw = this.camera.rotationYaw;
      this.camera.prevRotationPitch = this.camera.rotationPitch;
      this.camera.rotationYaw = yaw;
      this.camera.rotationPitch = pitch;
   }

   public void updatePartCameraRotate() {
      if(super.worldObj.isRemote) {
         Entity e = this.getEntityBySeatId(1);
         if(e == null) {
            e = this.getRiddenByEntity();
         }

         if(e != null) {
            this.camera.partRotationYaw = e.rotationYaw;
            float pitch = e.rotationPitch;
            this.camera.prevPartRotationYaw = this.camera.partRotationYaw;
            this.camera.prevPartRotationPitch = this.camera.partRotationPitch;
            this.camera.partRotationPitch = pitch;
         }
      }

   }

   public void setTVMissile(MCH_EntityTvMissile entity) {
      this.TVmissile = entity;
   }

   public MCH_EntityTvMissile getTVMissile() {
      return this.TVmissile != null && !this.TVmissile.isDead?this.TVmissile:null;
   }

   public MCH_WeaponSet[] createWeapon(int seat_num) {
      this.currentWeaponID = new int[seat_num];
      Arrays.fill(this.currentWeaponID, -1);
      return seat_num > 0 ? this.buildWeapons(this.getAcInfo(), MCH_WeaponInfoManager.getSnapshot(), false)
            : new MCH_WeaponSet[]{this.dummyWeapon};
   }

   MCH_WeaponSet[] buildWeapons(MCH_BaseVehicleInfo info, Map<String, MCH_WeaponInfo> definitions, boolean reload) {
      if(info == null || info.getWeaponNum() == 0) return new MCH_WeaponSet[]{this.dummyWeapon};
      MCH_WeaponSet[] sets = new MCH_WeaponSet[info.getWeaponNum()];
      for(int i = 0; i < sets.length; ++i) {
         MCH_BaseVehicleInfo.WeaponSet station = info.getWeaponSetById(i);
         MCH_WeaponInfo weaponInfo = definitions.get(station.type);
         MCH_WeaponBase[] barrels = new MCH_WeaponBase[station.weapons.size()];
         String[] breechIds = null;
         for(int barrel = 0; barrel < barrels.length; ++barrel) {
            MCH_BaseVehicleInfo.Weapon mount = (MCH_BaseVehicleInfo.Weapon)station.weapons.get(barrel);
            MCH_WeaponBase weapon = MCH_WeaponCreator.createWeapon(this.worldObj, weaponInfo, station.type,
                  mount.pos, mount.yaw, mount.pitch, this, mount.turret);
            if(weapon == null) {
               if(reload) throw new IllegalArgumentException(info.name + ": invalid weapon " + station.type);
               weapon = new MCH_WeaponDummy(this.worldObj, mount.pos, mount.yaw, mount.pitch, station.type, null);
            }
            barrels[barrel] = weapon;
            weapon.aircraft = this;
            if(mount.breechId != null) {
               if(breechIds == null) breechIds = new String[barrels.length];
               breechIds[barrel] = mount.breechId;
            }
         }
         MCH_WeaponSet set = new MCH_WeaponSet(barrels, station.name, breechIds, info.ammoRackStorage.containsKey(station.name));
         set.defaultRotationYaw = info.getWeaponById(i).defaultYaw;
         set.rotationYaw = set.prevRotationYaw = set.defaultRotationYaw;
         for(int barrel = 0; barrel < barrels.length; ++barrel) {
            MCH_BaseVehicleInfo.Weapon mount = (MCH_BaseVehicleInfo.Weapon)station.weapons.get(barrel);
            if(mount.muzzlePivot != null) barrels[barrel].setMuzzlePivot(mount.muzzlePivot, mount.muzzlePitchPivot, set);
         }
         sets[i] = set;
      }
      return sets;
   }

   public void switchWeapon(Entity entity, int id) {
      int sid = getSeatIdByEntity(entity);
      //int sid = this.getSeatIdByEntity(entity);
      if (!isValidSeatID(sid))
         return;
      int beforeWeaponID = this.currentWeaponID[sid];
      if (getWeaponNum() <= 0 || this.currentWeaponID.length <= 0)
         return;
      if (id < 0)
         this.currentWeaponID[sid] = -1;
      if (id >= getWeaponNum())
         id = getWeaponNum() - 1;
      MCH_Lib.DbgLog(this.worldObj, "switchWeapon:" + W_Entity.getEntityId(entity) + " -> " + id, new Object[0]);
      MCH_WeaponSet previous = getCurrentWeapon(entity);
      if (!mcheli.compat.MCH_GroundVehicleApi.externalOperator(entity) || previous.countReloadWait == 0) previous.reload();
      this.currentWeaponID[sid] = id;
      MCH_WeaponSet ws = getCurrentWeapon(entity);
      ws.onSwitchWeapon(this.worldObj.isRemote, isInfinityAmmo(entity));
      //if(ws.getCurrentWeapon().worldObj.isRemote) {
      //   W_McClient.MOD_playSoundFX(ws.getInfo().weaponSwitchSound, 3F, 1.0F);
      //}
      //we dont do that here
      if (!this.worldObj.isRemote)
         MCH_PacketNotifyWeaponID.send((Entity)this, sid, id, ws.getAmmoNum(), ws.getRestAllAmmoNum());
   }

   public void updateWeaponID(int sid, int id) {
      if(sid >= 0 && sid < this.currentWeaponID.length) {
         if(this.getWeaponNum() > 0 && this.currentWeaponID.length > 0) {
            if(id < 0) {
               this.currentWeaponID[sid] = -1;
            }

            if(id >= this.getWeaponNum()) {
               id = this.getWeaponNum() - 1;
            }

            MCH_Lib.DbgLog(super.worldObj, "switchWeapon:seatID=" + sid + ", WeaponID=" + id, new Object[0]);
            this.currentWeaponID[sid] = id;
         }
      }
   }

   public void updateWeaponRestAmmo(int id, int num) {
      if(id < this.getWeaponNum()) {
         this.getWeapon(id).setRestAllAmmoNum(num);
      }

   }

   public MCH_WeaponSet getWeaponByName(String name) {
      MCH_WeaponSet[] iteratedValues = this.weapons;
      int iteratedValueCount = iteratedValues.length;

      for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
         MCH_WeaponSet ws = iteratedValues[iteratedValueIndex];
         if(ws != null && ws != this.dummyWeapon && ws.isEqual(name)) {
            return ws;
         }
      }

      return null;
   }

   public int getWeaponIdByName(String name) {
      int id = 0;
      MCH_WeaponSet[] iteratedValues = this.weapons;
      int iteratedValueCount = iteratedValues.length;

      for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
         MCH_WeaponSet ws = iteratedValues[iteratedValueIndex];
         if(ws.isEqual(name)) {
            return id;
         }

         ++id;
      }

      return -1;
   }

   public void reloadAllWeapon() {
      if(this.aps != null) this.aps.refillAmmo();
      for(int i = 0; i < this.getWeaponNum(); ++i) {
         this.getWeapon(i).reloadMag();
      }

   }

   public MCH_WeaponSet getFirstSeatWeapon() {
      return this.currentWeaponID != null && this.currentWeaponID.length > 0 && this.currentWeaponID[0] >= 0?this.getWeapon(this.currentWeaponID[0]):this.getWeapon(0);
   }

   public void initCurrentWeapon(Entity entity) {
      int sid = this.getSeatIdByEntity(entity);
      MCH_Lib.DbgLog(super.worldObj, "initCurrentWeapon:" + W_Entity.getEntityId(entity) + ":%d", new Object[]{Integer.valueOf(sid)});
      if(sid >= 0 && sid < this.currentWeaponID.length) {
         this.currentWeaponID[sid] = -1;
         if(isWeaponOperator(entity)) {
            this.currentWeaponID[sid] = this.getNextWeaponID(entity, 1);
            this.switchWeapon(entity, this.getCurrentWeaponID(entity));
            if(super.worldObj.isRemote) {
               MCH_PacketIndNotifyAmmoNum.send(this, -1);
            }
         }

      }
   }

   public void initPilotWeapon() {
      this.currentWeaponID[0] = -1;
   }

   public MCH_WeaponSet getCurrentWeapon(Entity entity) {
      return getWeapon(getCurrentWeaponID(entity));
   }

   public MCH_WeaponSet getWeapon(int id) {
      if (id < 0 || this.weapons.length <= 0 || id >= this.weapons.length)
         return this.dummyWeapon;
      return this.weapons[id];
   }

   public int getWeaponIDBySeatID(int sid) {
      //todo: check this as well
      if (sid < 0 || sid >= this.currentWeaponID.length)
         return -1;
      return this.currentWeaponID[sid];
   }

   public double getLandInDistance(Entity user) {
      if (user == null) return -1.0D;
      MCH_WeaponSet currentWs = this.getCurrentWeapon(user);
      MCH_WeaponBase barrel = currentWs == null ? null : currentWs.getSightBarrel(this.worldObj.getTotalWorldTime());
      if (barrel == null || barrel.getInfo() == null) return -1.0D;
      int currentTick = this.getCountOnUpdate();
      int mode = barrel.getCurrentMode();

      if (barrel != this.lastRangeBarrel || user.getEntityId() != this.lastRangeUserId || mode != this.lastRangeMode
            || currentTick < this.lastCalcLandInDistanceCount || currentTick - this.lastCalcLandInDistanceCount >= 5) {
         this.lastCalcLandInDistanceCount = currentTick;
         this.lastRangeBarrel = barrel;
         this.lastRangeUserId = user.getEntityId();
         this.lastRangeMode = mode;
         MCH_WeaponParam prm = new MCH_WeaponParam();
         prm.setPosition(super.posX, super.posY, super.posZ);
         prm.entity = this;
         prm.user = user;
         this.lastLandInDistance = currentWs.getLandInDistance(prm, barrel);
      }

      return this.lastLandInDistance;
   }

   public boolean useCurrentWeapon(Entity user) {
      MCH_WeaponParam prm = new MCH_WeaponParam();
      prm.setPosition(super.posX, super.posY, super.posZ);
      prm.entity = this;
      prm.user = user;
      return this.useCurrentWeapon(prm);
   }

   public void currentWeaponLock(Entity user) {
      if(user == null ) { //|| this.aircraft.isFreeLookMode()
         return;
      }
      MCH_WeaponSet currentWs = this.getCurrentWeapon(user);
      if(currentWs != null || !this.aircraft.isFreeLookMode()) {
         MCH_WeaponParam prm = new MCH_WeaponParam();
         prm.setPosition(super.posX, super.posY, super.posZ);
         prm.entity = this;
         prm.user = user;
         currentWs.lock(prm);
      }
   }

   public void currentWeaponUnlock(Entity user) {
      if(user == null ) { //|| this.aircraft.isFreeLookMode()
         return;
      }
      MCH_WeaponSet currentWs = this.getCurrentWeapon(user);
      if(currentWs != null || !this.aircraft.isFreeLookMode()) {
         MCH_WeaponParam prm = new MCH_WeaponParam();
         prm.setPosition(super.posX, super.posY, super.posZ);
         prm.entity = this;
         prm.user = user;
         currentWs.onUnlock(prm);
      }
   }

   public boolean useCurrentWeapon(MCH_WeaponParam prm) {
      prm.isInfinity = this.isInfinityAmmo(prm.user);
      if(prm.user != null) {
         MCH_WeaponSet currentWs = this.getCurrentWeapon(prm.user);
         if(currentWs != null && currentWs.canUse()) {
            int weaponId = this.getCurrentWeaponID(prm.user);
            MCH_BaseVehicleInfo.Weapon mount = this.getAcInfo().getWeaponById(weaponId);
            if(mount != null) prm.isTurret = mount.turret;

            if(currentWs.use(prm)) {
               if (!currentWs.getInfo().group.isEmpty()) {
                  for (MCH_WeaponSet ws : this.weapons) {
                     ws.applyGroupCooldown(currentWs);
                  }
               }

               if(!super.worldObj.isRemote) {
                  if (currentWs.getFirstWeapon() instanceof MCH_WeaponLineCharge
                        && prm.user instanceof EntityPlayerMP && ((EntityPlayerMP)prm.user).playerNetServerHandler != null) {
                     MCH_PacketNotifyAmmoNum.sendAmmoNum(this, (EntityPlayerMP)prm.user, weaponId);
                  }
                  int index = 0;
                  for (MCH_WeaponSet ws : this.weapons) {
                     if(ws == currentWs) {
                        break;
                     }

                     index += ws.getWeaponNum();
                  }

                  index += prm.firedBarrel;
                  this.useWeaponStat |= index < 32?1 << index:0;
               }

               return true;
            }
            if(prm.breechBlocked && !this.worldObj.isRemote && prm.user instanceof EntityPlayerMP
                  && ((EntityPlayerMP)prm.user).playerNetServerHandler != null) {
               MCH_PacketNotifyAmmoNum.sendAmmoNum(this, (EntityPlayerMP)prm.user, weaponId);
            }
         }
      }

      return false;
   }

   public void switchCurrentWeaponMode(Entity entity) {
      this.getCurrentWeapon(entity).switchMode();
   }

   public int getWeaponNum() {
      return this.weapons.length;
   }

   public int getCurrentWeaponID(Entity entity) {
      if (!isWeaponOperator(entity)) return -1;
      int id = getSeatIdByEntity(entity);
      return id >= 0 && id < this.currentWeaponID.length ? this.currentWeaponID[id] : -1;
   }

   public int getNextWeaponID(Entity entity, int step) {
           if (getAcInfo() == null) {
                return -1;
              }
           int sid = getSeatIdByEntity(entity);
           if (sid < 0) {
                return -1;
              }
           int id = getCurrentWeaponID(entity);

           int i;
           for (i = 0; i < getWeaponNum(); i++) {
                if (step >= 0) {
                     id = (id + 1) % getWeaponNum();
                   } else {
                     id = (id > 0) ? (id - 1) : (getWeaponNum() - 1);
                   }

                MCH_BaseVehicleInfo.Weapon w = getAcInfo().getWeaponById(id);
                if (w != null) {
                     MCH_WeaponInfo wi = getWeaponInfoById(id);
                     int wpsid = getWeaponSeatID(wi, w);
                     if (wpsid < getSeatNum() + 1 + 1 && (wpsid == sid || (sid == 0 && w.canUsePilot && !isWeaponOperator(getEntityBySeatId(wpsid))))) {
                          break;
                        }
                   }
              }

           if (i >= getWeaponNum()) {
                return -1;
              }
           MCH_Lib.DbgLog(this.worldObj, "getNextWeaponID:%d:->%d", new Object[] { Integer.valueOf(W_Entity.getEntityId(entity)), Integer.valueOf(id) });
           return id;
         }

   public int getWeaponSeatID(MCH_WeaponInfo wi, MCH_BaseVehicleInfo.Weapon w) {
      return wi != null && (wi.target & 195) == 0 && wi.type.isEmpty() && (MCH_MOD.proxy.isSinglePlayer() || MCH_Config.TestMode.prmBool)?1000:w.seatID;
   }

   public boolean isMissileCameraMode(Entity entity) {
      return this.getTVMissile() != null && this.isCameraView(entity);
   }

   public boolean isPilotReloading() {
      return this.getCommonStatus(2) || this.supplyAmmoWait > 0;
   }

   public int getUsedWeaponStat() {
      if(this.getAcInfo() == null) {
         return 0;
      } else if(this.getAcInfo().getWeaponNum() <= 0) {
         return 0;
      } else {
         int stat = 0;
         int i = 0;
         MCH_WeaponSet[] iteratedValues = this.weapons;
         int iteratedValueCount = iteratedValues.length;

         for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            MCH_WeaponSet w = iteratedValues[iteratedValueIndex];
            if(i >= 32) {
               break;
            }

            for(int wi = 0; wi < w.getWeaponNum() && i < 32; ++wi) {
               stat |= w.isUsed(wi)?1 << i:0;
               ++i;
            }
         }

         return stat;
      }
   }

   public boolean isWeaponNotCooldown(MCH_WeaponSet checkWs, int index) {
      if(checkWs == null || index < 0 || index >= checkWs.getWeaponNum() || this.getAcInfo() == null) {
         return false;
      } else if(this.getAcInfo().getWeaponNum() <= 0) {
         return false;
      } else {
         int shift = 0;
         MCH_WeaponSet[] iteratedValues = this.weapons;
         int iteratedValueCount = iteratedValues.length;

         for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            MCH_WeaponSet ws = iteratedValues[iteratedValueIndex];
            if(ws == checkWs) {
               break;
            }

            shift += ws.getWeaponNum();
         }

         shift += index;
         return shift < 32?(this.useWeaponStat & 1 << shift) != 0:false;
      }
   }

   public void updateWeapons() {
      if(this.getAcInfo() != null) {
         if(this.getAcInfo().getWeaponNum() > 0) {
            int prevUseWeaponStat = this.useWeaponStat;
            if(!super.worldObj.isRemote) {
               this.useWeaponStat |= this.getUsedWeaponStat();
               this.getDataWatcher().updateObject(24, new Integer(this.useWeaponStat));
               this.useWeaponStat = 0;
            } else {
               this.useWeaponStat = this.getDataWatcher().getWatchableObjectInt(24);
            }

            float yaw = MathHelper.wrapAngleTo180_float(this.getRotYaw());
            float pitch = MathHelper.wrapAngleTo180_float(this.getRotPitch());
            int id = 0;
            int wid = 0;

            while(wid < this.weapons.length) {
               MCH_WeaponSet w = this.weapons[wid];
               boolean isLongDelay = false;
               if(w.getFirstWeapon() != null) {
                  isLongDelay = w.isLongDelayWeapon();
               }

               boolean isSelected = false;
               int[] isWpnUsed = this.currentWeaponID;
               int wi = isWpnUsed.length;
               int entity = 0;

               while(true) {
                  if(entity < wi) {
                     int ep = isWpnUsed[entity];
                     if(ep != wid) {
                        ++entity;
                        continue;
                     }

                     isSelected = true;
                  }

                  boolean result = false;

                  float ey;
                  for(wi = 0; wi < w.getWeaponNum(); ++wi) {
                     boolean isValid = id < 32 && (prevUseWeaponStat & 1 << id) != 0;
                     boolean isValid2 = id < 32 && (this.useWeaponStat & 1 << id) != 0;
                     if(isLongDelay && isValid && isValid2) {
                        isValid2 = false;
                     }

                     result |= isValid2;
                     if(!isValid && isValid2) {
                        ey = w.getInfo().recoil;
                        if(ey > 0.0F) {
                           this.recoilCount = 30;
                           this.recoilValue = ey;
                           this.recoilYaw = w.rotationYaw;
                        }
                     }

                     if(super.worldObj.isRemote && isValid2) {
                        Vec3 position = MCH_Lib.RotVec3(0.0D, 0.0D, -1.0D, -w.rotationYaw - yaw, -w.rotationPitch);
                        Vec3 targetYaw = w.getCurrentWeapon().getShotPos(this);
                        this.spawnParticleMuzzleFlash(super.worldObj, w.getInfo(), super.posX + targetYaw.xCoord, super.posY + targetYaw.yCoord, super.posZ + targetYaw.zCoord, position);
                     }

                     w.updateWeapon(this, isValid2, wi);
                     ++id;
                  }

                  w.update(this, isSelected, result);
                  MCH_BaseVehicleInfo.Weapon weapon = this.getAcInfo().getWeaponById(wid);
                  if(weapon != null && !this.isDestroyed()) {
                     Entity entity2 = this.getWeaponOperator(this.getWeaponSeatID(this.getWeaponInfoById(wid), weapon));
                     if(weapon.canUsePilot && !isWeaponOperator(entity2)) {
                        entity2 = this.getControlOperator();
                     }




                     if (!applyGroundOperatorAim(entity2, weapon, w)) {
                        if(isWeaponOperator(entity2)) {
                           float positionY;
                           if((int)weapon.minYaw != 0 || (int)weapon.maxYaw != 0) {
                              positionY = weapon.turret?MathHelper.wrapAngleTo180_float(this.getLastRiderYaw()) - yaw:0.0F;
                              ey = MathHelper.wrapAngleTo180_float(this.getWeaponOperatorYaw(entity2) - yaw - weapon.defaultYaw - positionY);
                              if(Math.abs((int)weapon.minYaw) < 360 && Math.abs((int)weapon.maxYaw) < 360) {
                                 float positionY2 = MCH_Lib.RNG(ey, weapon.minYaw, weapon.maxYaw);
                                 float wy = w.rotationYaw - weapon.defaultYaw - positionY;
                                 if(positionY2 < wy) {
                                    if(wy - positionY2 > 15.0F) {
                                       wy -= 15.0F;
                                    } else {
                                       wy = positionY2;
                                    }
                                 } else if(positionY2 > wy) {
                                    if(positionY2 - wy > 15.0F) {
                                       wy += 15.0F;
                                    } else {
                                       wy = positionY2;
                                    }
                                 }

                                 w.rotationYaw = wy + weapon.defaultYaw + positionY;
                              } else {
                                 w.rotationYaw = ey + positionY;
                              }
                           }

                           positionY = MathHelper.wrapAngleTo180_float(this.getWeaponOperatorPitch(entity2) - pitch);
                           w.rotationPitch = MCH_Lib.RNG(positionY, weapon.minPitch, weapon.maxPitch);
                           w.rotationTurretYaw = 0.0F;
                        } else {
                           w.rotationTurretYaw = this.getLastRiderYaw() - this.getRotYaw();
                           if(this.ridingEntity != null) {
                              w.rotationYaw = 0.0F;
                           }
                        }
                     }
                  }

                  //if (!(entity instanceof EntityPlayer) && !(entity instanceof mcheli.mob.MCH_EntityGunner)) {
                  ///* 5064 */             w.rotationTurretYaw = getLastRiderYaw() - getRotYaw();
                  ///* 5065 */             if (this.ridingEntity != null) {
                  ///* 5066 */               w.rotationYaw = 0.0F;
                  ///*      */             }
                  ///*      */           } else {
                  //this is the worst fucking code i have ever dealt with

                  ++wid;
                  break;
               }
            }

            this.updateWeaponBay();
            if(this.hitStatus > 0) {
               --this.hitStatus;
            }

         }
      }
   }

   public void updateWeaponsRotation() {
      if(this.getAcInfo() != null) {
         if(this.getAcInfo().getWeaponNum() > 0) {
            if(!this.isDestroyed()) {
               float yaw = MathHelper.wrapAngleTo180_float(this.getRotYaw());
               float pitch = MathHelper.wrapAngleTo180_float(this.getRotPitch());

               for(int wid = 0; wid < this.weapons.length; ++wid) {
                  MCH_WeaponSet w = this.weapons[wid];
                  MCH_BaseVehicleInfo.Weapon wi = this.getAcInfo().getWeaponById(wid);
                  if(wi != null) {
                     Entity entity = this.getWeaponOperator(this.getWeaponSeatID(this.getWeaponInfoById(wid), wi));
                     if (wi.canUsePilot && !isWeaponOperator(entity)) {
                                     entity = getControlOperator();
                                   }

                     // This method also runs during player rendering. External mount speed advances only on simulation ticks.
                     if (mcheli.compat.MCH_GroundVehicleApi.operatorAim(entity) != mcheli.compat.MCH_GroundVehicleApi.NO_AIM) {
                        continue;
                     }
                     if(isWeaponOperator(entity)) {
                        float ep;
                        if((int)wi.minYaw != 0 || (int)wi.maxYaw != 0) {
                           ep = wi.turret?MathHelper.wrapAngleTo180_float(this.getLastRiderYaw()) - yaw:0.0F;
                           float ey = MathHelper.wrapAngleTo180_float(this.getWeaponOperatorYaw(entity) - yaw - wi.defaultYaw - ep);
                           if(Math.abs((int)wi.minYaw) < 360 && Math.abs((int)wi.maxYaw) < 360) {
                              float targetYaw = MCH_Lib.RNG(ey, wi.minYaw, wi.maxYaw);
                              float wy = w.rotationYaw - wi.defaultYaw - ep;
                              if(targetYaw < wy) {
                                 if(wy - targetYaw > 15.0F) {
                                    wy -= 15.0F;
                                 } else {
                                    wy = targetYaw;
                                 }
                              } else if(targetYaw > wy) {
                                 if(targetYaw - wy > 15.0F) {
                                    wy += 15.0F;
                                 } else {
                                    wy = targetYaw;
                                 }
                              }

                              w.rotationYaw = wy + wi.defaultYaw + ep;
                           } else {
                              w.rotationYaw = ey + ep;
                           }
                        }

                        ep = MathHelper.wrapAngleTo180_float(this.getWeaponOperatorPitch(entity) - pitch);
                        w.rotationPitch = MCH_Lib.RNG(ep, wi.minPitch, wi.maxPitch);
                        w.rotationTurretYaw = 0.0F;
                     } else {
                        w.rotationTurretYaw = this.getLastRiderYaw() - this.getRotYaw();
                     }

                     //if (!(entity instanceof EntityPlayer) && !(entity instanceof mcheli.mob.MCH_EntityGunner)) {
                     ///* 5129 */             w.rotationTurretYaw = getLastRiderYaw() - getRotYaw();
                  }

                  w.prevRotationYaw = w.rotationYaw;
               }

            }
         }
      }
   }

   /** The same pitch/roll projection used by native tank seats when looking away from hull forward. */
   public float groundAimReferencePitch(float worldYaw) {
      float angle = MathHelper.wrapAngleTo180_float(this.getRotYaw() - worldYaw) * (float)Math.PI / 180F;
      return this.getRotPitch() * MathHelper.cos(angle) - this.getRotRoll() * MathHelper.sin(angle);
   }

   private boolean applyGroundOperatorAim(Entity rider, MCH_BaseVehicleInfo.Weapon mount, MCH_WeaponSet set) {
      int aim = mcheli.compat.MCH_GroundVehicleApi.operatorAim(rider);
      if (aim == mcheli.compat.MCH_GroundVehicleApi.NO_AIM) return false;
      float yaw = this.getRotYaw();
      float parent = mount.turret ? MathHelper.wrapAngleTo180_float(this.groundTurretYaw() - yaw) : 0;
      float base = mount.defaultYaw + parent;
      float relative = MathHelper.wrapAngleTo180_float(mcheli.compat.MCH_GroundVehicleApi.aimYaw(aim) - yaw - base);
      float speed = mcheli.compat.MCH_GroundVehicleApi.groundTraverseSpeed(this, set);
      float desiredYaw = MathHelper.clamp_float(relative, mount.minYaw, mount.maxYaw);
      if (mount.minYaw <= -180 && mount.maxYaw >= 180) {
         set.rotationYaw = MCH_EntityGunner.stepAim(set.rotationYaw, base + desiredYaw, speed);
      } else {
         float previous = MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(set.rotationYaw - base), mount.minYaw, mount.maxYaw);
         set.rotationYaw = base + previous + MathHelper.clamp_float(desiredYaw - previous, -speed, speed);
      }
      float direction = yaw + set.rotationYaw;
      float pitch = MathHelper.clamp_float(mcheli.compat.MCH_GroundVehicleApi.aimPitch(aim) - groundAimReferencePitch(direction),
            mount.minPitch, mount.maxPitch);
      float previousPitch = MathHelper.clamp_float(set.rotationPitch, mount.minPitch, mount.maxPitch);
      set.rotationPitch = previousPitch + MathHelper.clamp_float(pitch - previousPitch, -speed, speed);
      set.rotationTurretYaw = 0;
      return true;
   }

   public static boolean isWeaponOperator(Entity entity) {
      return entity instanceof EntityPlayer || entity instanceof MCH_EntityGunner
            || mcheli.compat.MCH_GroundVehicleApi.externalOperator(entity);
   }

   private void spawnParticleMuzzleFlash(World w, MCH_WeaponInfo wi, double px, double py, double pz, Vec3 wrv) {
      Iterator iteratedValueIndex;
      MCH_WeaponInfo.MuzzleFlash mf;
      if(wi.listMuzzleFlashSmoke != null) {
         iteratedValueIndex = wi.listMuzzleFlashSmoke.iterator();

         while(iteratedValueIndex.hasNext()) {
            mf = (MCH_WeaponInfo.MuzzleFlash)iteratedValueIndex.next();
            double color = px + -wrv.xCoord * (double)mf.dist;
            double y = py + -wrv.yCoord * (double)mf.dist;
            double z = pz + -wrv.zCoord * (double)mf.dist;
            MCH_ParticleParam p = new MCH_ParticleParam(w, "smoke", px, py, pz);
            p.size = mf.size;

            for(int i = 0; i < mf.num; ++i) {
               p.a = mf.a * 0.9F + w.rand.nextFloat() * 0.1F;
               float color1 = w.rand.nextFloat() * 0.1F;
               p.r = color1 + mf.r * 0.9F;
               p.g = color1 + mf.g * 0.9F;
               p.b = color1 + mf.b * 0.9F;
               p.age = (int)((double)mf.age + 0.1D * (double)mf.age * (double)w.rand.nextFloat());
               p.posX = color + (w.rand.nextDouble() - 0.5D) * (double)mf.range;
               p.posY = y + (w.rand.nextDouble() - 0.5D) * (double)mf.range;
               p.posZ = z + (w.rand.nextDouble() - 0.5D) * (double)mf.range;
               p.motionX = w.rand.nextDouble() * (p.posX < color?-0.2D:0.2D);
               p.motionY = w.rand.nextDouble() * (p.posY < y?-0.03D:0.03D);
               p.motionZ = w.rand.nextDouble() * (p.posZ < z?-0.2D:0.2D);
               MCH_ParticlesUtil.spawnParticle(p);
            }
         }
      }

      if(wi.listMuzzleFlash != null) {
         iteratedValueIndex = wi.listMuzzleFlash.iterator();

         while(iteratedValueIndex.hasNext()) {
            mf = (MCH_WeaponInfo.MuzzleFlash)iteratedValueIndex.next();
            float result = super.rand.nextFloat() * 0.1F + 0.9F;
            MCH_ParticlesUtil.spawnParticleExplode(super.worldObj, px + -wrv.xCoord * (double)mf.dist, py + -wrv.yCoord * (double)mf.dist, pz + -wrv.zCoord * (double)mf.dist, mf.size, result * mf.r, result * mf.g, result * mf.b, mf.a, mf.age + w.rand.nextInt(3));
         }
      }

   }

   private void updateWeaponBay() {
      for(int i = 0; i < this.weaponBays.length; ++i) {
         MCH_EntityBaseVehicle.WeaponBay wb = this.weaponBays[i];
         MCH_BaseVehicleInfo.WeaponBay info = (MCH_BaseVehicleInfo.WeaponBay)this.getAcInfo().partWeaponBay.get(i);
         boolean isSelected = false;
         Integer[] iteratedValues = info.weaponIds;
         int iteratedValueCount = iteratedValues.length;

         for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            int wid = iteratedValues[iteratedValueIndex].intValue();

            for(int sid = 0; sid < this.currentWeaponID.length; ++sid) {
               if(wid == this.currentWeaponID[sid] && this.getEntityBySeatId(sid) != null) {
                  isSelected = true;
               }
            }
         }

         wb.prevRot = wb.rot;
         if(isSelected) {
            if(wb.rot < 90.0F) {
               wb.rot += 3.0F;
            }

            if(wb.rot >= 90.0F) {
               wb.rot = 90.0F;
            }
         } else {
            if(wb.rot > 0.0F) {
               wb.rot -= 3.0F;
            }

            if(wb.rot <= 0.0F) {
               wb.rot = 0.0F;
            }
         }
      }

   }

   public int getHitStatus() {
      return this.hitStatus;
   }

   public int getMaxHitStatus() {
      return 15;
   }

   public void hitBullet() {
      this.hitStatus = this.getMaxHitStatus();
   }

   public void initRotationYaw(float yaw) {
      // Set the yaw for the current object and ensure consistency
      super.rotationYaw = yaw;
      super.prevRotationYaw = yaw;
      this.lastRiderYaw = yaw;
      this.lastSearchLightYaw = yaw;

      // Log the initial yaw value for debugging
      //System.out.println("Initializing rotation yaw to: " + yaw);

      // Ensure the weapons array is not null before processing
      if (this.weapons != null) {
         // Use an enhanced for-loop for better readability
         for (MCH_WeaponSet weapon : this.weapons) {
            // Ensure the weapon is not null before accessing its properties
            if (weapon != null) {
               weapon.rotationYaw = weapon.defaultRotationYaw;
               weapon.rotationPitch = 0.0F;
            } else {
               // Log a warning if a weapon in the array is null
               System.out.println("Warning: Null weapon encountered in weapons array.");
            }
         }
      } else {
         // Log a warning if the weapons array is null
         System.out.println("Warning: Weapons array is null.");
      }
   }

   public MCH_BaseVehicleInfo getAcInfo() {
      return this.acInfo;
   }

   public abstract Item getItem();

   /** UAVs retain their legacy cross-chunk control policy; normal vehicles do not. */
   public void updateForceSpawnPolicy() {
      super.forceSpawn = this.acInfo != null && (this.isUAV() || this.isNewUAV());
   }

   public void setAcInfo(MCH_BaseVehicleInfo info) {
      this.updateInfoReference(info);
      if(info != null) {
         this.partHatch = this.createHatch();
         this.partCanopy = this.createCanopy();
         this.partLandingGear = this.createLandingGear();
         this.weaponBays = this.createWeaponBays();
         this.rotPartRotation = new float[info.partRotPart.size()];
         this.prevRotPartRotation = new float[info.partRotPart.size()];
         this.rebuildVehicleBoxes();
         this.markVehicleBoxCacheDirty("vehicle config changed");
         this.partEntities = this.createParts();
         super.stepHeight = info.stepHeight;
      }
   }

   private void updateInfoReference(MCH_BaseVehicleInfo info) {
      MCH_BaseVehicleInfo previousInfo = this.acInfo;
      MCH_MilitaryAttachment previousAttachment = this.getMilitaryAttachment();
      boolean hadRadar = previousInfo != null && previousInfo.hasRadar();
      this.acInfo = info;
      if(info != null && !this.worldObj.isRemote) {
         boolean sameType = previousInfo != null && previousInfo.name.equals(info.name)
               && previousInfo.getDirectoryName().equals(info.getDirectoryName());
         String choice = this.pendingWorkshopAttachment != null ? this.pendingWorkshopAttachment
               : sameType ? previousAttachment == null ? MCH_MilitaryAttachment.BARE : previousAttachment.id
               : info.factoryWorkshopAttachment;
         this.pendingWorkshopAttachment = null;
         this.setMilitaryAttachmentIndex(Math.max(0, MCH_MilitaryAttachment.index(info, choice)));
      }
      if(info != null && this.getCivilianWorkshop() != 0) {
         boolean differentType = previousInfo != null && (!info.name.equals(previousInfo.name)
               || !info.getDirectoryName().equals(previousInfo.getDirectoryName()));
         this.setCivilianWorkshop(differentType ? 0 : mcheli.tank.MCH_CivilianWorkshop.validated(info, this.getCivilianWorkshop()));
      }
      if(info != null && (!MCH_VehicleWorkshop.supportsThrottle(info)
            || previousInfo != null && (!info.name.equals(previousInfo.name)
                  || !info.getDirectoryName().equals(previousInfo.getDirectoryName())))) {
         this.setWorkshopThrottle(MCH_VehicleWorkshop.ThrottleResponse.STOCK);
      }
      // Forge searches neighboring chunks by entity origin before testing the composite box.
      if(info != null) World.MAX_ENTITY_RADIUS = Math.max(World.MAX_ENTITY_RADIUS, info.turretQueryRadius);
      this.configureComponents(info);
      if(previousInfo == null && info != null) {
         boolean active = this.pendingRadarActive != null ? this.pendingRadarActive.booleanValue() : info.hasRadar();
         this.pendingRadarActive = null;
         this.setRadarActive(active);
      } else if(previousInfo != null && (info == null || !info.hasRadar())) {
         boolean wasActive = this.getCommonStatus(CMN_ID_ACTIVE_RADAR);
         this.setRadarActive(false);
         if(!wasActive && (info == null || hadRadar)) {
            this.initRadar();
         }
      } else if(previousInfo != null && !hadRadar && info.hasRadar()) {
         this.setRadarActive(true);
      }
      this.updateForceSpawnPolicy();
   }

   /** Commits a prepared reload on this entity's game thread. */
   void applyReloadedInfo(MCH_BaseVehicleInfo info, MCH_WeaponSet[] replacement) {
      MCH_BaseVehicleInfo previous = this.acInfo;
      int[] newIds = this.remapReloadedWeapons(previous, info, replacement);
      int[] oldSelections = this.currentWeaponID;
      this.currentWeaponID = new int[info.getNumSeatAndRack()];
      Arrays.fill(this.currentWeaponID, -1);
      if(info != previous) {
         this.updateInfoReference(info);
         this.newSeatsPos();
         this.refreshReloadedParts(previous);
         this.cameraId = Math.max(0, Math.min(this.cameraId, info.cameraPosition.size() - 1));
         this.rebuildVehicleBoxes();
         this.markVehicleBoxCacheDirty("vehicle definition reloaded");
         super.stepHeight = info.stepHeight;
         if(previous.bodyWidth != info.bodyWidth || previous.bodyHeight != info.bodyHeight) {
            // Keep the entity's position while letting setSize refresh tracking size.
            this.width = info.bodyWidth;
            this.setSize(info.bodyWidth, info.bodyHeight);
            this.setPosition(this.posX, this.posY, this.posZ);
         }
         this.aps.configure(info.apsUseTime, info.apsWaitTime, info.apsRange, info.apsAmmo);
         if(!this.worldObj.isRemote && this.getFuel() > this.getMaxFuel()) this.setFuel(this.getMaxFuel());
      }
      this.weapons = replacement;
      if(!this.worldObj.isRemote) {
         for(MCH_WeaponSet weapon : replacement) weapon.enforceAmmoStorageCapacity();
      }
      this.onVehicleInfoReloaded(previous);
      // The tracked bitmask uses flattened barrel indices from the previous layout.
      this.useWeaponStat = this.worldObj.isRemote ? 0 : this.getUsedWeaponStat();
      this.getDataWatcher().updateObject(24, Integer.valueOf(this.useWeaponStat));
      for(int seat = 0; seat < this.currentWeaponID.length; ++seat) {
         int oldId = seat < oldSelections.length ? oldSelections[seat] : -1;
         int id = oldId >= 0 && oldId < newIds.length ? newIds[oldId] : -1;
         MCH_BaseVehicleInfo.Weapon mount = info.getWeaponById(id);
         Entity operator = this.getEntityBySeatId(seat);
         if(mount != null) {
            int weaponSeat = this.getWeaponSeatID(replacement[id].getInfo(), mount);
            if(weaponSeat == seat || (seat == 0 && mount.canUsePilot && !this.isWeaponOperator(this.getEntityBySeatId(weaponSeat)))) {
               this.currentWeaponID[seat] = id;
            }
         }
         if(this.currentWeaponID[seat] < 0 && this.isWeaponOperator(operator)) {
            this.currentWeaponID[seat] = this.getNextWeaponID(operator, 1);
         }
      }
   }

   protected void onVehicleInfoReloaded(MCH_BaseVehicleInfo previous) {}

   private int[] remapReloadedWeapons(MCH_BaseVehicleInfo previous, MCH_BaseVehicleInfo info, MCH_WeaponSet[] replacement) {
      int[] newIds = new int[previous.getWeaponNum()];
      Arrays.fill(newIds, -1);
      int[] oldIds = new int[info.getWeaponNum()];
      Arrays.fill(oldIds, -1);
      // Bundled vehicles can use the same station name at several different mounts.
      // Pair unchanged mounts first, then match surviving names whose geometry changed.
      for(int pass = 0; pass < 2; ++pass) {
         for(int i = 0; i < oldIds.length; ++i) {
            if(oldIds[i] >= 0) continue;
            MCH_BaseVehicleInfo.WeaponSet station = info.getWeaponSetById(i);
            for(int j = 0; j < newIds.length; ++j) {
               MCH_BaseVehicleInfo.WeaponSet old = previous.getWeaponSetById(j);
               if(newIds[j] >= 0 || !station.name.equals(old.name)) continue;
               if(pass == 0 && old != station && !sameReloadedMounts(old, station)) continue;
               oldIds[i] = j;
               newIds[j] = i;
               break;
            }
         }
      }
      for(int i = 0; i < oldIds.length; ++i) {
         if(oldIds[i] >= 0) continue;
         MCH_BaseVehicleInfo.WeaponSet station = info.getWeaponSetById(i);
         int match = -1;
         for(int j = 0; j < newIds.length; ++j) {
            MCH_BaseVehicleInfo.WeaponSet old = previous.getWeaponSetById(j);
            if(newIds[j] >= 0 || j >= this.weapons.length) continue;
            MCH_WeaponSet oldSet = this.weapons[j];
            if(oldSet == null || oldSet == this.dummyWeapon || !oldSet.isEqual(old.name)
                  || !oldSet.getInfo().type.equals(replacement[i].getInfo().type)) continue;
            if(!sameReloadedMounts(old, station)) continue;
            if(match >= 0) {
               match = -1;
               break;
            }
            match = j;
         }
         if(match >= 0) {
            oldIds[i] = match;
            newIds[match] = i;
         }
      }
      for(int i = 0; i < oldIds.length; ++i) {
         int oldId = oldIds[i];
         if(oldId < 0 || oldId >= this.weapons.length) continue;
         MCH_WeaponSet old = this.weapons[oldId];
         MCH_BaseVehicleInfo.WeaponSet oldStation = previous.getWeaponSetById(oldId);
         if(old != null && old != this.dummyWeapon && old.isEqual(oldStation.name)) {
            replacement[i].restoreReloadState(old, matchReloadedBarrels(oldStation, info.getWeaponSetById(i)));
         }
      }
      return newIds;
   }

   private static boolean sameReloadedMounts(MCH_BaseVehicleInfo.WeaponSet old, MCH_BaseVehicleInfo.WeaponSet station) {
      if(station.weapons.size() != old.weapons.size()) return false;
      for(int barrel : matchReloadedBarrels(old, station)) {
         if(barrel < 0) return false;
      }
      return true;
   }

   private static int[] matchReloadedBarrels(MCH_BaseVehicleInfo.WeaponSet old, MCH_BaseVehicleInfo.WeaponSet station) {
      boolean[] used = new boolean[old.weapons.size()];
      int[] barrels = new int[station.weapons.size()];
      Arrays.fill(barrels, -1);
      for(int i = 0; i < barrels.length; ++i) {
         MCH_BaseVehicleInfo.Weapon mount = (MCH_BaseVehicleInfo.Weapon)station.weapons.get(i);
         for(int j = 0; j < used.length; ++j) {
            MCH_BaseVehicleInfo.Weapon before = (MCH_BaseVehicleInfo.Weapon)old.weapons.get(j);
            if(!used[j] && before.turret == mount.turret && before.seatID == mount.seatID
                  && before.pos.squareDistanceTo(mount.pos) == 0.0D) {
               barrels[i] = j;
               used[j] = true;
               break;
            }
         }
      }
      return barrels;
   }

   private void refreshReloadedParts(MCH_BaseVehicleInfo previous) {
      if(!this.acInfo.haveHatch() || this.partHatch == null) this.partHatch = this.createHatch();
      if(!this.acInfo.haveCanopy() || this.partCanopy == null) this.partCanopy = this.createCanopy();
      if(!this.acInfo.haveLandingGear() || this.partLandingGear == null) this.partLandingGear = this.createLandingGear();
      WeaponBay[] bays = this.createWeaponBays();
      float[] rotation = new float[this.acInfo.partRotPart.size()];
      float[] prevRotation = new float[rotation.length];
      for(int i = 0; i < bays.length; ++i) {
         int old = findReloadedPart((MCH_BaseVehicleInfo.DrawnPart)this.acInfo.partWeaponBay.get(i), previous.partWeaponBay);
         if(old >= 0 && old < this.weaponBays.length) bays[i] = this.weaponBays[old];
      }
      for(int i = 0; i < rotation.length; ++i) {
         int old = findReloadedPart((MCH_BaseVehicleInfo.DrawnPart)this.acInfo.partRotPart.get(i), previous.partRotPart);
         if(old >= 0 && old < this.rotPartRotation.length) {
            rotation[i] = this.rotPartRotation[old];
            prevRotation[i] = this.prevRotPartRotation[old];
         }
      }
      this.weaponBays = bays;
      this.rotPartRotation = rotation;
      this.prevRotPartRotation = prevRotation;
   }

   private static int findReloadedPart(MCH_BaseVehicleInfo.DrawnPart part, List<?> oldParts) {
      for(int i = 0; i < oldParts.size(); ++i) {
         MCH_BaseVehicleInfo.DrawnPart old = (MCH_BaseVehicleInfo.DrawnPart)oldParts.get(i);
         if(part.modelName.equals(old.modelName)) return i;
      }
      return -1;
   }

   private void rebuildVehicleBoxes() {
      this.builtMilitaryAttachment = this.getMilitaryAttachmentIndex();
      this.extraBoundingBox = this.createExtraBoundingBox();
      this.turretBoxPoses = null;
      this.eraTurretBoxPoses = null;
      if(this.worldObj.isRemote) {
         for(String assembly : this.acInfo.protectedAmmoCompartments.panelsByAssembly.keySet()) {
            this.registerTurretPose(assembly);
         }
      }
      int damageCount = this.acInfo.turretBoxes.size();
      for(MCH_BoundingBox box : this.acInfo.componentBoxes) {
         if(!this.acInfo.isWorkshopEraBank(box.componentId)) ++damageCount;
      }
      if(damageCount == 0) {
         this.damageBoundingBoxes = null;
      } else {
         int index = this.extraBoundingBox.length;
         this.damageBoundingBoxes = Arrays.copyOf(this.extraBoundingBox, index + damageCount);
         for(MCH_BoundingBox box : this.acInfo.turretBoxes) {
            this.damageBoundingBoxes[index++] = this.copyDamageBox(box);
         }
         for(MCH_BoundingBox box : this.acInfo.componentBoxes) {
            if(!this.acInfo.isWorkshopEraBank(box.componentId)) this.damageBoundingBoxes[index++] = this.copyDamageBox(box);
         }
      }
   }

   private void refreshMilitaryBoxes() {
      if(this.acInfo != null && this.builtMilitaryAttachment != this.getMilitaryAttachmentIndex()) {
         this.rebuildVehicleBoxes();
         this.markVehicleBoxCacheDirty("workshop attachment changed");
      }
   }

   private MCH_BoundingBox copyDamageBox(MCH_BoundingBox box) {
      if(box.assembly.startsWith("turret:") && this.isReactiveArmor(box.componentId)) {
         // The rendered ERA groups follow traverse and stay fixed as the gun elevates.
         if(this.eraTurretBoxPoses == null) this.eraTurretBoxPoses = new HashMap<>();
         this.eraTurretBoxPoses.computeIfAbsent(box.assembly,
               key -> new MCH_TurretBoxPose(this.acInfo, this.acInfo.getTurretBoxPart(key), true));
      } else {
         this.registerTurretPose(box.assembly);
      }
      return box.copy();
   }

   private void registerTurretPose(String assembly) {
      if(assembly.startsWith("turret:")) {
         if(this.turretBoxPoses == null) this.turretBoxPoses = new HashMap<>();
         this.turretBoxPoses.computeIfAbsent(assembly,
               key -> new MCH_TurretBoxPose(this.acInfo, this.acInfo.getTurretBoxPart(key)));
      }
   }

   public MCH_BoundingBox[] createExtraBoundingBox() {
      // Get the list of extra bounding boxes
      MCH_BaseVehicleInfo acInfo = this.getAcInfo();
      if (acInfo == null || acInfo.extraBoundingBox == null) {
         return new MCH_BoundingBox[0];
      }

      List<MCH_BoundingBox> boundingBoxes = acInfo.extraBoundingBox;

      // Initialize the array with the size of the list
      MCH_MilitaryAttachment attachment = this.getMilitaryAttachment();
      List<MCH_BoundingBox> result = new ArrayList<>(boundingBoxes.size());

      // Iterate over the list and copy each bounding box to the array
      for (MCH_BoundingBox bb : boundingBoxes) {
         result.add(bb.copy());
      }
      if(attachment != null) {
         for(MCH_BoundingBox box : attachment.boxes) result.add(box.copy());
         for(MCH_BoundingBox box : acInfo.componentBoxes) {
            if(attachment.hasBank(box.componentId)) result.add(box.copy());
         }
      }
      return result.toArray(new MCH_BoundingBox[0]);
   }


   public wheelBoundingBox[] createannoyingboundingbox() {
      // Get the list of extra bounding boxes
      MCH_BaseVehicleInfo acInfo = this.getAcInfo();
      if (acInfo == null || acInfo.wheelboundingbox == null) {
         return new wheelBoundingBox[0];
      }

      List<wheelBoundingBox> stupidboundingBoxes = acInfo.wheelboundingbox;

      // Initialize the array with the size of the list
      wheelBoundingBox[] ar2 = new wheelBoundingBox[stupidboundingBoxes.size()];

      // Iterate over the list and copy each bounding box to the array
      int i = 0;
      for (wheelBoundingBox bb2 : stupidboundingBoxes) {
         ar2[i++] = bb2.copy2();
      }

      return ar2;
   }

   public Entity[] createParts() {
      Entity[] list = new Entity[]{this.partEntities[0]};
      return list;
   }

   private void forceChunkLoading() {
      if (!super.worldObj.isRemote) {
         // Request a chunk loading ticket
         this.chunkTicket = ForgeChunkManager.requestTicket(MCH_MOD.instance, super.worldObj, ForgeChunkManager.Type.NORMAL);
         if (this.chunkTicket != null) {
            // Mark the chunk for loading
            int chunkX = MathHelper.floor_double(super.posX) >> 4;
            int chunkZ = MathHelper.floor_double(super.posZ) >> 4;
            ForgeChunkManager.forceChunk(this.chunkTicket, new ChunkCoordIntPair(chunkX, chunkZ));
         }
      }
   }


 //  private void fakeplayermaker() {

  // }

   public void updateUAV() {
      if(this.isUAV() || this.isNewUAV()) {
         if(super.worldObj.isRemote) {
            int udx = this.getDataWatcher().getWatchableObjectInt(22);
            if(udx > 0) {
               if(this.uavStation == null) {
                  //this is the bugged state when we first place newUAV, probably want to fetch xyz of station here maybe?
                  Entity uavEntity = super.worldObj.getEntityByID(udx);
                  if(uavEntity instanceof MCH_EntityUavStation) {
                     this.uavStation = (MCH_EntityUavStation)uavEntity;
                     this.uavStation.setControlAircract(this);
                  }
               }
            } else if(this.uavStation != null) {
               //this.uavStation.setControlAircract((MCH_EntityBaseVehicle)null);
               //this.uavStation = null;
               //System.out.println("null");
            }


            //System.out.println("everything is WORKING");
         } else if(this.uavStation != null) {
            updateNewUavStationChunkLoading();
            double udx1 = super.posX - this.uavStation.posX;
            double udz = super.posZ - this.uavStation.posZ;

            //haha gotcha
            //TODO: better uav handling
            if(udx1 * udx1 + udz * udz > 15625000.0D) {
               //System.out.println("test 4");
               this.uavStation.setControlAircract((MCH_EntityBaseVehicle)null);
               this.setUavStation((MCH_EntityUavStation)null);
               //System.out.println("null 2");

               //this will stop this shit from working

               //this.attackEntityFrom(DamageSource.outOfWorld, this.getMaxHP() + 10);
               //TODOne: teleport player as invulnerable entity
               //EntityPlayerMP


            }
            //this.forceChunkLoading();
            //System.out.println("everything is working, now chunk loading");
         } else {
            releaseNewUavStationChunk("station-cleared");
         }
         //System.out.println("everything is working 2");

         if(this.uavStation != null && this.uavStation.isDead) {
            //System.out.println("setting to null, uav station is dead");
            this.uavStation = null;
         }

      } else {
         releaseNewUavStationChunk("not-uav");
      }
      //System.out.println("working 3");
   }

   private void updateNewUavStationChunkLoading() {
      if(super.worldObj.isRemote || !this.isNewUAV() || this.uavStation == null || this.uavStation.isDead
            || this.getRiddenByEntity() == null) {
         releaseNewUavStationChunk("inactive-new-uav");
         return;
      }

      ChunkCoordIntPair stationChunk = new ChunkCoordIntPair(
            MathHelper.floor_double(this.uavStation.posX) >> 4,
            MathHelper.floor_double(this.uavStation.posZ) >> 4);

      if(this.newUavStationChunkTicket != null && stationChunk.equals(this.newUavForcedStationChunk)) {
         return;
      }

      releaseNewUavStationChunk("station-chunk-changed");
      this.newUavStationChunkTicket = ForgeChunkManager.requestTicket(MCH_MOD.instance, super.worldObj,
            ForgeChunkManager.Type.NORMAL);
      if(this.newUavStationChunkTicket == null) {
         MCH_Lib.Log((Entity)this, "Unable to request New UAV station chunk ticket", new Object[0]);
         return;
      }

      this.newUavForcedStationChunk = stationChunk;
      ForgeChunkManager.forceChunk(this.newUavStationChunkTicket, this.newUavForcedStationChunk);
      super.worldObj.getChunkFromChunkCoords(stationChunk.chunkXPos, stationChunk.chunkZPos);
   }

   private void releaseNewUavStationChunk(String reason) {
      if(this.newUavStationChunkTicket == null) {
         this.newUavForcedStationChunk = null;
         return;
      }
      if(this.newUavForcedStationChunk != null) {
         ForgeChunkManager.unforceChunk(this.newUavStationChunkTicket, this.newUavForcedStationChunk);
      }
      ForgeChunkManager.releaseTicket(this.newUavStationChunkTicket);
      this.newUavStationChunkTicket = null;
      this.newUavForcedStationChunk = null;
      MCH_Lib.Log((Entity)this, "Released New UAV station chunk ticket: %s", new Object[] { reason });
   }

   public void switchGunnerMode(boolean mode) {
      boolean debug_bk_mode = this.isGunnerMode;
      double debugThrottleBefore = this.getCurrentThrottle();
      float debugPitchBefore = this.getRotPitch();
      float debugYawBefore = this.getRotYaw();
      float debugRollBefore = this.getRotRoll();
      Entity pilot = this.getEntityBySeatId(0);
      if(!mode || this.canSwitchGunnerMode()) {
         if(this.isGunnerMode && !mode) {
            this.isGunnerMode = false;
            this.camera.setCameraZoom(1.0F);
            this.getCurrentWeapon(pilot).onSwitchWeapon(super.worldObj.isRemote, this.isInfinityAmmo(pilot));
         } else if(!this.isGunnerMode && mode) {
            this.isGunnerMode = true;
            this.camera.setCameraZoom(1.0F);
            this.getCurrentWeapon(pilot).onSwitchWeapon(super.worldObj.isRemote, this.isInfinityAmmo(pilot));
         }
      }

      MCH_Lib.DbgLog(super.worldObj, "switchGunnerMode %s->%s throttle %.4f->%.4f rot %.2f/%.2f/%.2f->%.2f/%.2f/%.2f", new Object[]{debug_bk_mode?"ON":"OFF", this.isGunnerMode?"ON":"OFF", Double.valueOf(debugThrottleBefore), Double.valueOf(this.getCurrentThrottle()), Float.valueOf(debugPitchBefore), Float.valueOf(debugYawBefore), Float.valueOf(debugRollBefore), Float.valueOf(this.getRotPitch()), Float.valueOf(this.getRotYaw()), Float.valueOf(this.getRotRoll())});
   }

   public boolean canSwitchGunnerMode() {
      return this.getAcInfo() != null && this.getAcInfo().isEnableGunnerMode?(!this.isCanopyClose()?false:(!this.getAcInfo().isEnableConcurrentGunnerMode && this.getEntityBySeatId(1) instanceof EntityPlayer?false:!this.isHoveringMode())):false;
   }

   public boolean canSwitchGunnerModeOtherSeat(EntityPlayer player) {
      int sid = this.getSeatIdByEntity(player);
      if(sid > 0) {
         MCH_SeatInfo info = this.getSeatInfo(sid);
         if(info != null) {
            return info.gunner && info.switchgunner;
         }
      }

      return false;
   }

   public void switchGunnerModeOtherSeat(EntityPlayer player) {
      this.isGunnerModeOtherSeat = !this.isGunnerModeOtherSeat;
   }

   public boolean isHoveringMode() {
      return this.isHoveringMode;
   }

   public void switchHoveringMode(boolean mode) {
      boolean debug_bk_mode = this.isHoveringMode;
      double debugThrottleBefore = this.getCurrentThrottle();
      float debugPitchBefore = this.getRotPitch();
      float debugYawBefore = this.getRotYaw();
      float debugRollBefore = this.getRotRoll();
      this.stopRepelling();
      if(this.canSwitchHoveringMode() && this.isHoveringMode() != mode) {
         this.isHoveringMode = mode;
      }

      MCH_Lib.DbgLog(super.worldObj, "switchHoveringMode %s->%s throttle %.4f->%.4f rot %.2f/%.2f/%.2f->%.2f/%.2f/%.2f", new Object[]{debug_bk_mode?"ON":"OFF", this.isHoveringMode?"ON":"OFF", Double.valueOf(debugThrottleBefore), Double.valueOf(this.getCurrentThrottle()), Float.valueOf(debugPitchBefore), Float.valueOf(debugYawBefore), Float.valueOf(debugRollBefore), Float.valueOf(this.getRotPitch()), Float.valueOf(this.getRotYaw()), Float.valueOf(this.getRotRoll())});

   }

   public boolean canSwitchHoveringMode() {
      return this.getAcInfo() == null?false:!this.isGunnerMode;
   }

   public boolean isHovering() {
      return this.isGunnerMode || this.isHoveringMode();
   }

   public boolean getIsGunnerMode(Entity entity) {
      if(this.getAcInfo() == null) {
         return false;
      } else {
         int id = this.getSeatIdByEntity(entity);
         if(id < 0) {
            return false;
         } else if(id == 0 && this.getAcInfo().isEnableGunnerMode) {
            return this.isGunnerMode;
         } else {
            MCH_SeatInfo[] st = this.getSeatsInfo();
            return id < st.length && st[id].gunner?(super.worldObj.isRemote && st[id].switchgunner?this.isGunnerModeOtherSeat:true):false;
         }
      }
   }

   public boolean isPilot(Entity player) {
      return W_Entity.isEqual(this.getControlOperator(), player);
   }

   public boolean canSwitchFreeLook() {
      return true;
   }

   public boolean isFreeLookMode() {
      return this.getCommonStatus(1) || this.isRepelling();
   }

   public void switchFreeLookMode(boolean b) {
      this.setCommonStatus(1, b);
   }

   public void switchFreeLookModeClient(boolean b) {
      this.setCommonStatus(1, b, true);
   }

   public boolean canSwitchGunnerFreeLook(EntityPlayer player) {
      MCH_SeatInfo seatInfo = this.getSeatInfo(player);
      return seatInfo != null && seatInfo.fixRot && this.getIsGunnerMode(player);
   }

   public boolean isGunnerLookMode(EntityPlayer player) {
      return this.isPilot(player)?false:this.isGunnerFreeLookMode;
   }

   public void switchGunnerFreeLookMode(boolean b) {
      this.isGunnerFreeLookMode = b;
   }

   public void switchGunnerFreeLookMode() {
      this.switchGunnerFreeLookMode(!this.isGunnerFreeLookMode);
   }

   public void updateParts(int stat) {
      if(!this.isDestroyed()) {
         MCH_Parts[] parts = new MCH_Parts[]{this.partHatch, this.partCanopy, this.partLandingGear};
         MCH_Parts[] blockId = parts;
         int unfold = parts.length;

         for(int iteratedValueIndex = 0; iteratedValueIndex < unfold; ++iteratedValueIndex) {
            MCH_Parts p = blockId[iteratedValueIndex];
            if(p != null) {
               p.updateStatusClient(stat);
               p.update();
            }
         }

         if(!this.isDestroyed() && !super.worldObj.isRemote && this.partLandingGear != null) {
            boolean isValid = false;
            int id;
            if(!this.isLandingGearFolded() && this.partLandingGear.getFactor() <= 0.1F) {
               id = MCH_Lib.getBlockIdY(this, 3, -20);
               if((this.getCurrentThrottle() <= 0.800000011920929D || super.onGround || id != 0) && this.getAcInfo().isFloat && (this.isInWater() || MCH_Lib.getBlockY(this, 3, -20, true) == W_Block.getWater())) {
                  this.partLandingGear.setStatusServer(true);
               }
            } else if(this.isLandingGearFolded() && this.partLandingGear.getFactor() >= 0.9F) {
               id = MCH_Lib.getBlockIdY(this, 3, -10);
               if(this.getCurrentThrottle() < (double)this.getUnfoldLandingGearThrottle() && id != 0) {
                  boolean isValid2 = true;
                  if(this.getAcInfo().isFloat) {
                     id = MCH_Lib.getBlockIdY(super.worldObj, super.posX, super.posY + 1.0D + (double)this.getAcInfo().floatOffset, super.posZ, 1, -150, true);
                     if(W_Block.isEqual(id, W_Block.getWater())) {
                        isValid2 = false;
                     }
                  }

                  if(isValid2) {
                     this.partLandingGear.setStatusServer(false);
                  }
               } else if(this.getVtolMode() == 2 && id != 0) {
                  this.partLandingGear.setStatusServer(false);
               }
            }
         }

      }
   }

   public float getUnfoldLandingGearThrottle() {
      return 0.8F;
   }

   private int getPartStatus() {
      return this.getDataWatcher().getWatchableObjectInt(31);
   }

   private void setPartStatus(int n) {
      this.getDataWatcher().updateObject(31, Integer.valueOf(n));
   }

   protected void initPartRotation(float yaw, float pitch) {
      this.lastRiderYaw = yaw;
      this.prevLastRiderYaw = yaw;
      this.camera.partRotationYaw = yaw;
      this.camera.prevPartRotationYaw = yaw;
      this.lastSearchLightYaw = yaw;
   }

   public int getLastPartStatusMask() {
      return 24;
   }

   public int getModeSwitchCooldown() {
      return this.modeSwitchCooldown;
   }

   public void setModeSwitchCooldown(int n) {
      this.modeSwitchCooldown = n;
   }

   protected MCH_EntityBaseVehicle.WeaponBay[] createWeaponBays() {
      MCH_EntityBaseVehicle.WeaponBay[] wbs = new MCH_EntityBaseVehicle.WeaponBay[this.getAcInfo().partWeaponBay.size()];

      for(int i = 0; i < wbs.length; ++i) {
         wbs[i] = new MCH_EntityBaseVehicle.WeaponBay();
      }

      return wbs;
   }

   protected MCH_Parts createHatch() {
      MCH_Parts hatch = null;
      if(this.getAcInfo().haveHatch()) {
         hatch = new MCH_Parts(this, 4, 31, "Hatch");
         hatch.rotationMax = 90.0F;
         hatch.rotationInv = 1.5F;
         hatch.soundEndSwichOn.setPrm("plane_cc", 1.0F, 1.0F);
         hatch.soundEndSwichOff.setPrm("plane_cc", 1.0F, 1.0F);
         hatch.soundSwitching.setPrm("plane_cv", 1.0F, 0.5F);
      }

      return hatch;
   }

   public boolean haveHatch() {
      return this.partHatch != null;
   }

   public boolean canFoldHatch() {
      return this.partHatch != null && this.modeSwitchCooldown <= 0?this.partHatch.isOFF():false;
   }

   public boolean canUnfoldHatch() {
      return this.partHatch != null && this.modeSwitchCooldown <= 0?this.partHatch.isON():false;
   }

   public void foldHatch(boolean fold) {
      this.foldHatch(fold, false);
   }

   public void foldHatch(boolean fold, boolean force) {
      if(this.partHatch != null) {
         if(force || this.modeSwitchCooldown <= 0) {
            this.partHatch.setStatusServer(fold);
            this.modeSwitchCooldown = 20;
            if(!fold) {
               this.stopUnmountCrew();
            }

         }
      }
   }

   public float getHatchRotation() {
      return this.partHatch != null?this.partHatch.rotation:0.0F;
   }

   public float getPrevHatchRotation() {
      return this.partHatch != null?this.partHatch.prevRotation:0.0F;
   }

   public void foldLandingGear() {
      if(this.partLandingGear != null && this.getModeSwitchCooldown() <= 0) {
         this.partLandingGear.setStatusServer(true);
         this.setModeSwitchCooldown(20);
      }
   }

   public void unfoldLandingGear() {
      if(this.partLandingGear != null && this.getModeSwitchCooldown() <= 0) {
         if(this.isLandingGearFolded()) {
            this.partLandingGear.setStatusServer(false);
            this.setModeSwitchCooldown(20);
         }

      }
   }

   public boolean canFoldLandingGear() {
      if(this.getLandingGearRotation() >= 1.0F) {
         return false;
      } else {
         Block block = MCH_Lib.getBlockY(this, 3, -10, true);
         return !this.isLandingGearFolded() && block == Blocks.air;
      }
   }

   public boolean canUnfoldLandingGear() {
      return this.getLandingGearRotation() < 89.0F?false:this.isLandingGearFolded();
   }

   public boolean isLandingGearFolded() {
      return this.partLandingGear != null?this.partLandingGear.getStatus():false;
   }

   protected MCH_Parts createLandingGear() {
      MCH_Parts lg = null;
      if(this.getAcInfo().haveLandingGear()) {
         lg = new MCH_Parts(this, 2, 31, "LandingGear");
         lg.rotationMax = 90.0F;
         lg.rotationInv = 2.5F;
         lg.soundStartSwichOn.setPrm("plane_cc", 1.0F, 0.5F);
         lg.soundEndSwichOn.setPrm("plane_cc", 1.0F, 0.5F);
         lg.soundStartSwichOff.setPrm("plane_cc", 1.0F, 0.5F);
         lg.soundEndSwichOff.setPrm("plane_cc", 1.0F, 0.5F);
         lg.soundSwitching.setPrm("plane_cv", 1.0F, 0.75F);
      }

      return lg;
   }

   public float getLandingGearRotation() {
      return this.partLandingGear != null?this.partLandingGear.rotation:0.0F;
   }

   public float getPrevLandingGearRotation() {
      return this.partLandingGear != null?this.partLandingGear.prevRotation:0.0F;
   }

   public int getVtolMode() {
      return 0;
   }

   public void openCanopy() {
      if(this.partCanopy != null && this.getModeSwitchCooldown() <= 0) {
         this.partCanopy.setStatusServer(true);
         this.setModeSwitchCooldown(20);
      }
   }

   public void openCanopy_EjectSeat() {
      if(this.partCanopy != null) {
         this.partCanopy.setStatusServer(true, false);
         this.setModeSwitchCooldown(40);
      }
   }

   public void closeCanopy() {
      if(this.partCanopy != null && this.getModeSwitchCooldown() <= 0) {
         if(this.getCanopyStat()) {
            this.partCanopy.setStatusServer(false);
            this.setModeSwitchCooldown(20);
         }

      }
   }

   public boolean getCanopyStat() {
      return this.partCanopy != null?this.partCanopy.getStatus():false;
   }

   public boolean isCanopyClose() {
      return this.partCanopy == null?true:!this.getCanopyStat() && this.getCanopyRotation() <= 0.01F;
   }

   public float getCanopyRotation() {
      return this.partCanopy != null?this.partCanopy.rotation:0.0F;
   }

   public float getPrevCanopyRotation() {
      return this.partCanopy != null?this.partCanopy.prevRotation:0.0F;
   }

   protected MCH_Parts createCanopy() {
      MCH_Parts canopy = null;
      if(this.getAcInfo().haveCanopy()) {
         canopy = new MCH_Parts(this, 0, 31, "Canopy");
         canopy.rotationMax = 90.0F;
         canopy.rotationInv = 3.5F;
         canopy.soundEndSwichOn.setPrm("plane_cc", 1.0F, 1.0F);
         canopy.soundEndSwichOff.setPrm("plane_cc", 1.0F, 1.0F);
      }

      return canopy;
   }

   public boolean hasBrake() {
      return false;
   }

   public void setBrake(boolean b) {
      if(!super.worldObj.isRemote) {
         this.setCommonStatus(11, b);
      }

   }

   public boolean getBrake() {
      return this.getCommonStatus(11);
   }

   public int getSizeInventory() {
      return this.getAcInfo() != null?this.getAcInfo().inventorySize:0;
   }

   public String getInvName() {
      if(this.getAcInfo() == null) {
         return super.getInvName();
      } else {
         //TODO usually unlocalized dogshit, needs to be fixed
         String s = this.getAcInfo().displayName;
         return s.length() <= 32?s:s.substring(0, 31);
      }
   }

   public boolean isInvNameLocalized() {
      return this.getAcInfo() != null;
   }

   public boolean getGunnerStatus() {
      return getCommonStatus(CMN_ID_GUNNER_STATUS);
   }

   public void setGunnerStatus(boolean b) {
      if (!this.worldObj.isRemote)
         setCommonStatus(CMN_ID_GUNNER_STATUS, b);
   }

   public MCH_EntityChain getTowChainEntity() {
      return this.towChainEntity;
   }

   public void setTowChainEntity(MCH_EntityChain chainEntity) {
      this.towChainEntity = chainEntity;
   }

   public MCH_EntityChain getTowedChainEntity() {
      return this.towedChainEntity;
   }

   public void setTowedChainEntity(MCH_EntityChain towedChainEntity) {
      this.towedChainEntity = towedChainEntity;
   }

    public String getNameOnOtherRadar(MCH_EntityBaseVehicle other) {
      switch (other.getAcInfo().radarType) {
         case MODERN_AA: return getAcInfo().nameOnModernAARadar;
         case EARLY_AA: return getAcInfo().nameOnEarlyAARadar;
         case MODERN_AS: return getAcInfo().nameOnModernASRadar;
         case EARLY_AS: return getAcInfo().nameOnEarlyASRadar;
      }
      return "?";
    }

    //public String getNameOnMyRadar(MCH_EntityBaseVehicle other) {
    //   switch (getAcInfo().radarType) {
    //      case MODERN_AA: return other.getAcInfo().nameOnModernAARadar;
    //      case EARLY_AA: return other.getAcInfo().nameOnEarlyAARadar;
    //      case MODERN_AS: return other.getAcInfo().nameOnModernASRadar;
    //      case EARLY_AS: return other.getAcInfo().nameOnEarlyASRadar;
    //   }
    //   return "?";
    //}

   public String getNameOnMyRadar(MCH_EntityInfo other) {
      MCH_BaseVehicleInfo info = MCH_BaseVehicleInfo.allBaseVehicleInfo.getOrDefault(other.entityName, null);

      try {
         switch (getAcInfo().radarType) {
            case MODERN_AA:
               return info.nameOnModernAARadar;
            case EARLY_AA:
               return info.nameOnEarlyAARadar;
            case MODERN_AS:
               return info.nameOnModernASRadar;
            case EARLY_AS:
               return info.nameOnEarlyASRadar;
         }
      } catch (Exception ex) {
         return null;
      }

      return "?";
   }

   /** Returns whether this vehicle has an enabled laser warning receiver. */
   public boolean hasLWR() {
      return this.getAcInfo() != null && this.getAcInfo().LWR;
   }

   /** Keeps legacy warning audio for non-tanks while making tanks opt in with LWR. */
   public boolean canPlayAlertSound() {
      return !(this instanceof MCH_EntityTank) || this.hasLWR();
   }

   /** Lock packets historically required flares; tank LWR is independent of them. */
   public boolean canNotifyLock() {
      return this instanceof MCH_EntityTank ? this.hasLWR() : this.haveFlare();
   }

   /** Tank warning detection may run without flares only when LWR is enabled. */
   public boolean canDetectWarning() {
      return this.haveFlare() || this instanceof MCH_EntityTank && this.hasLWR();
   }

   public class WeaponBay {

      public float rot = 0.0F;
      public float prevRot = 0.0F;


   }

   /**
    * @deprecated Retained for addon compatibility only. MC Heli no longer queues or replays
    * detached-entity positions.
    */
   @Deprecated
   protected class UnmountReserve {

      final Entity entity;
      final double posX;
      final double posY;
      final double posZ;
      int cnt = 5;


      public UnmountReserve(Entity e, double x, double y, double z) {
         this.entity = e;
         this.posX = x;
         this.posY = y;
         this.posZ = z;
      }
   }
}
