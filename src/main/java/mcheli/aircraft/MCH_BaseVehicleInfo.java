package mcheli.aircraft;

import mcheli.MCH_BaseInfo;
import mcheli.MCH_Lib;
import mcheli.MCH_MOD;
import mcheli.hud.MCH_Hud;
import mcheli.hud.MCH_HudManager;
import mcheli.weapon.MCH_WeaponInfoManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.model.IModelCustom;

import java.util.*;

/**
 * Shared vehicle info/config base for helicopters, planes, ships, tanks, and turret/static weapons.
 *
 * <p>Historical MCHeli code called this layer "Aircraft", but the parser and state here are
 * intentionally vehicle-generic. Keep config keys and directories backward compatible when moving
 * logic between vehicle families.</p>
 */

public abstract class MCH_BaseVehicleInfo extends MCH_BaseInfo {
   public final List<MCH_MilitaryAttachment> workshopAttachments = new ArrayList<>();
   String factoryWorkshopAttachment = MCH_MilitaryAttachment.BARE;

   private void validateWorkshopAttachments() {
      if(this.workshopAttachments.isEmpty()) return;
      if(!(this instanceof mcheli.tank.MCH_TankInfo) || "C".equals(this.category))
         throw new IllegalArgumentException("Military attachments require a military ground vehicle: " + this.name);
      if(MCH_MilitaryAttachment.index(this, this.factoryWorkshopAttachment) < 0)
         throw new IllegalArgumentException("Unknown default workshop attachment: " + this.factoryWorkshopAttachment);
      for(MCH_MilitaryAttachment attachment : this.workshopAttachments) {
         if(attachment.boxes.isEmpty() && attachment.eraBanks.length == 0)
            throw new IllegalArgumentException("Workshop attachment has no geometry: " + attachment.id);
         for(String bank : attachment.eraBanks) {
            if(!this.reactiveArmor.containsKey(bank)
                  || !this.reactiveArmorByAssembly.getOrDefault("hull", Collections.emptyList()).stream().anyMatch(model -> bank.equals(model.id))
                  || this.componentBoxes.stream().anyMatch(box -> bank.equals(box.componentId) && !"hull".equals(box.assembly)))
               throw new IllegalArgumentException("Workshop ERA requires an existing hull bank: " + bank);
         }
         for(MCH_BoundingBox box : attachment.boxes) {
            this.turretQueryRadius = Math.max(this.turretQueryRadius, Math.hypot(
                  Math.abs(box.offsetX) + box.width / 2, Math.abs(box.offsetZ) + box.depth / 2));
         }
      }
   }

   public boolean isWorkshopEraBank(String id) {
      if(id == null) return false;
      for(MCH_MilitaryAttachment attachment : this.workshopAttachments) if(attachment.hasBank(id)) return true;
      return false;
   }

   public static volatile Map<String, MCH_BaseVehicleInfo> allBaseVehicleInfo = new LinkedHashMap<String, MCH_BaseVehicleInfo>();

   /** Atomically rebuilds the cross-family registry from published manager snapshots. */
   public static void rebuildGlobalRegistry() {
      LinkedHashMap<String, MCH_BaseVehicleInfo> registry = new LinkedHashMap<String, MCH_BaseVehicleInfo>();
      registry.putAll(mcheli.helicopter.MCH_HeliInfoManager.map);
      registry.putAll(mcheli.plane.MCP_PlaneInfoManager.map);
      registry.putAll(mcheli.ship.MCH_ShipInfoManager.map);
      registry.putAll(mcheli.tank.MCH_TankInfoManager.map);
      registry.putAll(mcheli.vehicle.MCH_TurretInfoManager.map);
      allBaseVehicleInfo = registry;
   }

   public final String name;
   /** Optional real-world introduction/service year. Null preserves legacy unrestricted behavior. */
   public Integer techYear;
   /** Optional explicit tier override, stored as 0..10 half-steps; -1 means derive from techYear. */
   public mcheli.MCH_DraftingEra draftingEra;
   public int techTierHalfSteps = -1;
   public String displayName;
   public HashMap displayNameLang;
   public int itemID;
   /** Enables the tank laser-warning alert sound. */
   public boolean LWR = false;
   /** Enables client-side CCIP bomb impact reticle for plane HUDs. */
   public boolean hasBallisticComputer = false;
   /** Enables first-person gunner bombsight mode when ballistic prediction is available. */
   public boolean hasBombSight = true;
   public double maximumExternalPayloadCapacity;
   public double weight;
   public List recipeString;
   public List recipe;
   public boolean isShapedRecipe;
   public String category;
   public boolean isEnableGunnerMode;
   public int cameraZoom;
   public boolean isEnableConcurrentGunnerMode;
   public boolean isEnableNightVision;
   public boolean isEnableEntityRadar;
   private Boolean explicitHasRadar;
   private boolean radarTypeExplicit;

   /** True only when active radar equipment was explicitly configured. */
   public boolean hasRadar() {
      return this.explicitHasRadar != null ? this.explicitHasRadar.booleanValue()
              : this.radarTypeExplicit || this.isEnableEntityRadar;
   }
   public boolean isEnableEjectionSeat;
   public boolean isEnableParachuting;
   public MCH_BaseVehicleInfo.Flare flare;
   public MCH_BaseVehicleInfo.Chaff chaff;
   public MCH_BaseVehicleInfo.Maintenance maintenance;
   public MCH_BaseVehicleInfo.APS aps;
   public float bodyHeight;
   public float bodyWidth;
   public boolean isFloat;
   public float floatOffset;
   public float gravity;
   public float gravityInWater;
   public int maxHp;
   public int maxWheelDMG;
   public float armorMinDamage;
   public float armorMaxDamage;
   public float armorDamageFactor;

   /** Applies the configured hull and hit-zone modifiers to incoming damage. */
   public float applyHullArmor(float damage, float hitZone) {
      return this.applyHullArmor(damage, hitZone, 0.0F);
   }

   float applyHullArmor(float damage, float hitZone, float reactiveProtection) {
      damage = Math.min(damage, this.armorMaxDamage);
      if (hitZone <= 1.0F) damage *= hitZone;
      damage = damage * this.armorDamageFactor - this.armorMinDamage - reactiveProtection;
      return hitZone > 1.0F && damage > 0.0F ? damage * hitZone : damage;
   }

   public boolean enableBack;
   public int inventorySize;
   public boolean isUAV;
   public boolean isSmallUAV;
   public boolean handheldUavRecovery;
   public int fiberOpticCableLength;
   public boolean isNewUAV;
   public boolean onboardUavControl;
   public boolean isTargetDrone;
   public float autoPilotRot;
   public float onGroundPitch;
   public boolean canMoveOnGround;
   public boolean canRotOnGround;
   public List weaponSetList;
   private final Map<String, String> weaponStationLabels = new LinkedHashMap<>();
   public List seatList;
   public List exclusionSeatList;
   public List hudList;
   public MCH_Hud hudTvMissile;
   public float damageFactor;
   public float submergedDamageHeight;
   public boolean regeneration;
   public List extraBoundingBox;
   final Map<String, MCH_VehicleComponent.Definition> componentDefinitions = new LinkedHashMap<>();
   final Map<String, List<AmmoRackSlot>> ammoRackStorage = new LinkedHashMap<>();
   final MCH_ProtectedAmmoCompartments protectedAmmoCompartments = new MCH_ProtectedAmmoCompartments();
   final Map<String, MCH_ReactiveArmor> reactiveArmor = new LinkedHashMap<>();
   final List<MCH_ReactiveArmor.Model> reactiveArmorModels = new ArrayList<>();
   Map<String, List<MCH_ReactiveArmor.Model>> reactiveArmorByAssembly = Collections.emptyMap();
   final List<MCH_OpticView> opticViews = new ArrayList<>();
   protected final List<MCH_BoundingBox> componentBoxes = new ArrayList<>();
   final List<MCH_BoundingBox> turretBoxes = new ArrayList<>();
   double turretQueryRadius;
   public List wheelboundingbox;
   public List wheels;
   public int maxFuel;
   public float fuelConsumption;
   public float fuelSupplyRange;
   public float ammoSupplyRange;
   /** Opts this vehicle into finite, cargo-backed fuel service. */
   public boolean gasPump;
   /** Opts this vehicle into finite, cargo-backed ammunition service. */
   public boolean ammoLoader;
   /** Restricts finite service to targets on the same block Y level. */
   public boolean forceY;
   public float repairOtherVehiclesRange;
   public int repairOtherVehiclesValue;
   public float stealth;
   public boolean canRide;
   public boolean canMountShip;
   public float entityWidth;
   public float entityHeight;
   public float entityPitch;
   public float entityRoll;
   public float stepHeight;
   public List entityRackList;
   public int mobSeatNum;
   public int entityRackNum;
   public MCH_MobDropOption mobDropOption;
   public List repellingHooks;
   public List rideRacks;
   public List particleSplashs;
   public List searchLights;
   public float rotorSpeed;
   public boolean enableSeaSurfaceParticle;
   public float pivotTurnThrottle;
   public float trackRollerRot;
   public float partWheelRot;
   public float onGroundPitchFactor;
   public float onGroundRollFactor;
   public Vec3 turretPosition;
   public boolean defaultFreelook;
   public Vec3 unmountPosition;
   public float thirdPersonDist;
   public float markerWidth;
   public float markerHeight;
   public float bbZmin;
   public float bbZmax;
   public float bbZ;
   public boolean alwaysCameraView;
   public List<CameraPosition> cameraPosition;
   public float cameraRotationSpeed;
   public float speed;
   public float motionFactor;
   public float mobilityYaw;
   public float mobilityPitch;
   public float mobilityRoll;
   public float mobilityYawOnGround;
   public float minRotationPitch;
   public float maxRotationPitch;
   public float minRotationRoll;
   public float maxRotationRoll;
   public boolean limitRotation;
   public float throttleUpDown;
   public float throttleUpDownOnEntity;
   /** Soft altitude limit. Lift fades before this height and excess altitude adds sink. */
   public float flightCeiling;
   /** Vertical distance over which lift fades when approaching the flight ceiling. */
   public float flightCeilingRange;
   /**
    * Explicit opt-in for the post-legacy mobility/flight-model helpers.
    *
    * <p>Legacy MCHeli packs predate these keys, so absence must keep the original
    * movement, rotation, throttle, and damping paths intact.</p>
    */
   public boolean useNewMobilitySystem;
   /** Optional per-vehicle override for new-flight gravity. NaN falls back to global config. */
   public float newFlightGravity;
    private List<String> textureNameList;
   public int textureCount;
   public float particlesScale;
   public boolean enable3DItemIcon;
   public float itemIconScaleFactor;
   public boolean hideEntity;
   public boolean smoothShading;
   public String soundMove;
   public float soundRange;
   public float soundVolume;
   public float soundPitch;
   public IModelCustom model;
   public boolean hasExternalModelParts;
   public List hatchList;
   public List cameraList;
   public List partWeapon;
   private java.util.Map<String, mcheli.weapon.MCH_WeaponInfo> reloadWeapons;
   private MCH_BaseVehicleInfo previousReloadInfo;
   private final java.util.List<String> ignoredWeaponMounts = new ArrayList<String>();
   public List partWeaponBay;
   public List canopyList;
   public List landingGear;
   public List partThrottle;
   public List partRotPart;
   public List partCrawlerTrack;
   public List partTrackRoller;
   public List partWheel;
   public List partSteeringWheel;
   public List lightHatchList;
   private String lastWeaponType = "";
   private int lastWeaponIndex = -1;
   private MCH_BaseVehicleInfo.PartWeapon lastWeaponPart;

   /**
    * Radar type
    */
   public EnumRadarType radarType = EnumRadarType.EARLY_AA;

   /**
    * RWR type
    */
   public EnumRWRType rwrType = EnumRWRType.NONE;

   /**
    * Name shown for this vehicle on modern air-search radar
    */
   public String nameOnModernAARadar = "?";
   /**
    * Name shown for this vehicle on early air-search radar
    */
   public String nameOnEarlyAARadar = "?";
   /**
    * Name shown for this vehicle on modern ground-search radar
    */
   public String nameOnModernASRadar = "?";
   /**
    * Name shown for this vehicle on early ground-search radar
    */
   public String nameOnEarlyASRadar = "?";
   /**
    * Explosion range when the vehicle is destroyed
    */
   public float explosionSizeByCrash = 5;
   /**
    * Tank reverse throttle buildup multiplier, default 1; not a speed limit.
    */
   public float throttleDownFactor = 1;

   /**
    * Chaff active duration
    */
   public int chaffUseTime = 100;

   /**
    * Chaff cooldown duration
    */
   public int chaffWaitTime = 400;

   /**
    * Maintenance system active duration  (duration is the healing percentage)
    */
   public int maintenanceUseTime = 20;

   /**
    * Maintenance system cooldown duration
    */
   public int maintenanceWaitTime = 300;

   /**
    * Vehicle disable threshold; engine shuts down below this health percentage
    */
   public int engineShutdownThreshold = 20;

   /**
    * APS reload duration after an interception
    */
   public int apsUseTime = 100;
   /**
    * APS arming delay
    */
   public int apsWaitTime = 400;

   /**
    * APS range
    */
   public int apsRange = 8;
   public int apsAmmo = -1;

   public abstract Item getItem();

   public ItemStack getItemStack() {
      return new ItemStack(this.getItem());
   }

   public abstract String getDirectoryName();

   public abstract String getKindName();

   public MCH_BaseVehicleInfo(String s) {
      this.name = s;
      this.displayName = this.name;
      this.displayNameLang = new HashMap();
      this.itemID = 0;
      this.maximumExternalPayloadCapacity = 0.0D;
      this.weight = 50000.0D;
      this.recipeString = new ArrayList();
      this.recipe = new ArrayList();
      this.isShapedRecipe = true;
      this.category = "zzz";
      this.isEnableGunnerMode = false;
      this.isEnableConcurrentGunnerMode = false;
      this.isEnableNightVision = false;
      this.isEnableEntityRadar = false;
      this.isEnableEjectionSeat = false;
      this.isEnableParachuting = false;
      this.flare = new MCH_BaseVehicleInfo.Flare();
      this.weaponSetList = new ArrayList();
      this.seatList = new ArrayList();
      this.exclusionSeatList = new ArrayList();
      this.hudList = new ArrayList();
      this.hudTvMissile = null;
      this.bodyHeight = 0.7F;
      this.bodyWidth = 2.0F;
      this.isFloat = false;
      this.floatOffset = 0.0F;
      this.gravity = -0.04F;
      this.gravityInWater = -0.04F;
      this.maxHp = 50;
      this.maxWheelDMG = 20;
      this.damageFactor = 0.2F;
      this.submergedDamageHeight = 0.0F;
      this.inventorySize = 0;
      this.armorDamageFactor = 1.0F;
      this.armorMaxDamage = 100000.0F;
      this.armorMinDamage = 0.0F;
      this.enableBack = false;
      this.isUAV = false;
      this.isSmallUAV = false;
      this.isNewUAV = false;
      this.isTargetDrone = false;
      this.autoPilotRot = -0.6F;
      this.regeneration = false;
      this.onGroundPitch = 0.0F;
      this.canMoveOnGround = true;
      this.canRotOnGround = true;
      this.cameraZoom = this.getDefaultMaxZoom();
      this.extraBoundingBox = new ArrayList();
      this.wheelboundingbox = new ArrayList();
      this.maxFuel = 0;
      this.fuelConsumption = 1.0F;
      this.fuelSupplyRange = 0.0F;
      this.ammoSupplyRange = 0.0F;
      this.gasPump = false;
      this.ammoLoader = false;
      this.forceY = false;
      this.repairOtherVehiclesRange = 0.0F;
      this.repairOtherVehiclesValue = 10;
      this.stealth = 0.0F;
      this.canRide = true;
      this.canMountShip = true;
      this.entityWidth = 1.0F;
      this.entityHeight = 1.0F;
      this.entityPitch = 0.0F;
      this.entityRoll = 0.0F;
      this.stepHeight = this.getDefaultStepHeight();
      this.entityRackList = new ArrayList();
      this.mobSeatNum = 0;
      this.entityRackNum = 0;
      this.mobDropOption = new MCH_MobDropOption();
      this.repellingHooks = new ArrayList();
      this.rideRacks = new ArrayList();
      this.particleSplashs = new ArrayList();
      this.searchLights = new ArrayList();
      this.markerHeight = 1.0F;
      this.markerWidth = 2.0F;
      this.bbZmax = 1.0F;
      this.bbZmin = -1.0F;
      this.rotorSpeed = this.getDefaultRotorSpeed();
      this.wheels = this.getDefaultWheelList();
      this.onGroundPitchFactor = 0.0F;
      this.onGroundRollFactor = 0.0F;
      this.turretPosition = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
      this.defaultFreelook = false;
      this.unmountPosition = null;
      this.thirdPersonDist = 4.0F;
      this.cameraPosition = new ArrayList();
      this.alwaysCameraView = false;
      this.cameraRotationSpeed = 1000.0F;
      this.speed = 0.1F;
      this.motionFactor = 0.96F;
      this.mobilityYaw = 1.0F;
      this.mobilityPitch = 1.0F;
      this.mobilityRoll = 1.0F;
      this.mobilityYawOnGround = 1.0F;
      this.minRotationPitch = this.getMinRotationPitch();
      this.maxRotationPitch = this.getMaxRotationPitch();
      this.minRotationRoll = this.getMinRotationPitch();
      this.maxRotationRoll = this.getMaxRotationPitch();
      this.limitRotation = false;
      this.throttleUpDown = 1.0F;
      this.throttleUpDownOnEntity = 2.0F;
      this.flightCeiling = 9100.0F;
      this.flightCeilingRange = 24.0F;
      this.useNewMobilitySystem = false;
      this.newFlightGravity = Float.NaN;
      this.pivotTurnThrottle = 0.0F;
      this.trackRollerRot = 30.0F;
      this.partWheelRot = 30.0F;
      this.textureNameList = new ArrayList<>();
      this.textureNameList.add(this.name);
      this.textureCount = 0;
      this.particlesScale = 1.0F;
      this.enable3DItemIcon = true;
      this.itemIconScaleFactor = 1.0F;
      this.enableSeaSurfaceParticle = false;
      this.hideEntity = false;
      this.smoothShading = true;
      this.soundMove = "";
      this.soundPitch = 1.0F;
      this.soundVolume = 1.0F;
      this.soundRange = this.getDefaultSoundRange();
      this.model = null;
      this.hatchList = new ArrayList();
      this.cameraList = new ArrayList();
      this.partWeapon = new ArrayList();
      this.lastWeaponPart = null;
      this.partWeaponBay = new ArrayList();
      this.canopyList = new ArrayList();
      this.landingGear = new ArrayList();
      this.partThrottle = new ArrayList();
      this.partRotPart = new ArrayList();
      this.partCrawlerTrack = new ArrayList();
      this.partTrackRoller = new ArrayList();
      this.partWheel = new ArrayList();
      this.partSteeringWheel = new ArrayList();
      this.lightHatchList = new ArrayList();
   }

   public float getDefaultSoundRange() {
      return 100.0F;
   }

   public List getDefaultWheelList() {
      return new ArrayList();
   }

   public float getDefaultRotorSpeed() {
      return 0.0F;
   }

   private float getDefaultStepHeight() {
      return 0.0F;
   }

   public boolean haveRepellingHook() {
      return this.repellingHooks.size() > 0;
   }

   public boolean haveFlare() {
      return this.flare.types.length > 0;
   }

   public boolean haveCanopy() {
      return this.canopyList.size() > 0;
   }

   public boolean hasBlowoutPanels() {
      return !this.protectedAmmoCompartments.definitions.isEmpty();
   }

   public boolean hasReactiveArmor() {
      return !this.reactiveArmor.isEmpty();
   }

   public boolean hasAmmoRacks() { return !this.ammoRackStorage.isEmpty(); }

   public boolean hasDamageModelGroups() {
      return this.hasBlowoutPanels() || this.hasReactiveArmor();
   }

   public boolean haveLandingGear() {
      return this.landingGear.size() > 0;
   }

   public abstract String getDefaultHudName(int result1);

   public boolean isValidData() throws Exception {
      if(this.componentDefinitions.size() > 64) throw new IllegalArgumentException("Too many vehicle components");
      this.turretQueryRadius = 0.0D;
      for(MCH_BoundingBox box : this.turretBoxes) {
         if(!"turret".equals(box.assembly) && this.getTurretBoxPart(box.assembly) == null) {
            throw new IllegalArgumentException("Unknown turret assembly: " + box.assembly);
         }
         this.markerHeight = Math.max(this.markerHeight, (float)box.boundingBox.maxY);
         this.includeTurretQueryRadius(box);
      }
      for(MCH_BoundingBox box : this.componentBoxes) {
         if(!this.componentDefinitions.containsKey(box.componentId)) {
            throw new IllegalArgumentException("Unknown vehicle component: " + box.componentId);
         }
         if(!this.supportsComponentAssembly(box.assembly)) {
            throw new IllegalArgumentException("Unknown component assembly: " + box.assembly);
         }
         this.includeTurretQueryRadius(box);
      }
      if(this.cameraPosition.size() <= 0) {
         this.cameraPosition.add(new MCH_BaseVehicleInfo.CameraPosition());
      }

      this.bbZ = (this.bbZmax + this.bbZmin) / 2.0F;
      if(this.isTargetDrone) {
         this.isUAV = true;
      }

      if(this.isEnableParachuting && this.repellingHooks.size() > 0) {
         this.isEnableParachuting = false;
         this.repellingHooks.clear();
      }

      if(this.isUAV || this.isNewUAV) {
         this.alwaysCameraView = true;
         if(this.seatList.size() == 0) {
            //I think it adds the seat to the UAV to keep the UAV working beyond its usual range. Maybe not.
            MCH_SeatInfo i = new MCH_SeatInfo(Vec3.createVectorHelper(0.0D, 0.0D, 0.0D), false);
            this.seatList.add(i);
         }
      }

      this.mobSeatNum = this.seatList.size();
      for(String station : this.weaponStationLabels.keySet()) {
         if(this.getWeaponIdByName(station) < 0) {
            throw new IllegalArgumentException("Unknown weapon station for WeaponStationLabel: " + station);
         }
      }
      for(MCH_OpticView view : this.opticViews) view.validate(this, this.opticViews);
      this.validateGunBreeches();
      Set<String> boundRacks = new HashSet<>();
      for(Map.Entry<String, List<AmmoRackSlot>> entry : this.ammoRackStorage.entrySet()) {
         int matches = 0;
         for(int i = 0; i < this.getWeaponNum(); ++i) {
            if(this.getWeaponSetById(i).name.equals(entry.getKey())) ++matches;
         }
         if(matches != 1) throw new IllegalArgumentException("Ammunition rack requires a unique weapon station: " + entry.getKey());
         for(AmmoRackSlot slot : entry.getValue()) boundRacks.add(slot.rackId);
      }
      this.validateComponentBindings(MCH_VehicleComponent.Type.AMMO_RACK, boundRacks);
      this.protectedAmmoCompartments.validate(this, boundRacks);
      this.validateComponentBindings(MCH_VehicleComponent.Type.ERA, this.reactiveArmor.keySet());
      this.reactiveArmorByAssembly = MCH_ReactiveArmor.validate(this);
      this.validateWorkshopAttachments();
      for(MCH_VehicleComponent.Definition component : this.componentDefinitions.values()) {
         if(component.type == MCH_VehicleComponent.Type.OPTIC
               && (this.opticViews.stream().noneMatch(view -> component.id.equals(view.componentId))
               || this.componentBoxes.stream().noneMatch(box -> component.id.equals(box.componentId)))) {
            throw new IllegalArgumentException("Optic requires a view and a hitbox: " + component.id);
         }
      }
      this.entityRackNum = this.entityRackList.size();
      if(this.getNumSeat() < 1) {
         throw new Exception();
      } else {
         int index;
         if(this.getNumHud() < this.getNumSeat()) {
            for(index = this.getNumHud(); index < this.getNumSeat(); ++index) {
               this.hudList.add(MCH_HudManager.get(this.getDefaultHudName(index)));
            }
         }

         if(this.getNumSeat() == 1 && this.getNumHud() == 1) {
            this.hudList.add(MCH_HudManager.get(this.getDefaultHudName(1)));
         }

         Iterator iterator2 = this.entityRackList.iterator();

         while(iterator2.hasNext()) {
            MCH_SeatRackInfo wb = (MCH_SeatRackInfo)iterator2.next();
            this.seatList.add(wb);
         }

         this.entityRackList.clear();
         if(this.hudTvMissile == null) {
            this.hudTvMissile = MCH_HudManager.get("tv_missile");
         }

         if(this.textureNameList.size() < 1) {
            throw new Exception();
         } else {
            if(this.itemID <= 0) {
               ;
            }

            for(index = 0; index < this.partWeaponBay.size(); ++index) {
               MCH_BaseVehicleInfo.WeaponBay weaponBay = (MCH_BaseVehicleInfo.WeaponBay)this.partWeaponBay.get(index);
               String[] weaponNames = weaponBay.weaponName.split("\\s*/\\s*");
               if(weaponNames.length <= 0) {
                  this.partWeaponBay.remove(index);
               } else {
                  ArrayList list = new ArrayList();
                  String[] iteratedValues = weaponNames;
                  int iteratedValueCount = weaponNames.length;

                  for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
                     String s = iteratedValues[iteratedValueIndex];
                     int id = this.getWeaponIdByName(s);
                     if(id >= 0) {
                        list.add(Integer.valueOf(id));
                     }
                  }

                  if(list.size() <= 0) {
                     this.partWeaponBay.remove(index);
                  } else {
                     ((MCH_BaseVehicleInfo.WeaponBay)this.partWeaponBay.get(index)).weaponIds = (Integer[])list.toArray(new Integer[0]);
                  }
               }
            }

            return true;
         }
      }
   }

   public int getInfo_MaxSeatNum() {
      return 500;
   }

   public int getNumSeatAndRack() {
      return this.seatList.size();
   }

   public int getNumSeat() {
      return this.mobSeatNum;
   }

   public int getNumRack() {
      return this.entityRackNum;
   }

   void loadReloadLine(String line, MCH_BaseVehicleInfo previous, java.util.Map<String, mcheli.weapon.MCH_WeaponInfo> weapons) {
      String text = line.trim();
      int equals = text.indexOf('=');
      if(equals < 0 || equals + 1 == text.length()) return;
      this.reloadWeapons = weapons;
      this.previousReloadInfo = previous;
      try {
         this.loadItemData(text.substring(0, equals).trim().toLowerCase(), text.substring(equals + 1).trim());
      } finally {
         this.reloadWeapons = null;
         this.previousReloadInfo = null;
      }
   }

   /** Resolve weapons against the offline registry with startup's mount handling. */
   public void loadCheckedVehicleLine(String item, String data, Map<String, mcheli.weapon.MCH_WeaponInfo> weapons,
         java.util.function.Consumer<String> warning) {
      this.reloadWeapons = weapons;
      try {
         loadChecked(item, data, warning);
      } finally {
         this.reloadWeapons = null;
      }
   }

   private boolean hasWeaponDefinition(String name) {
      return this.reloadWeapons != null ? this.reloadWeapons.containsKey(name) : MCH_WeaponInfoManager.contains(name);
   }

   private void ignoreInvalidWeaponMount(String item, String data) {
      String entry = item + "=" + data;
      checkArgument(false, "Startup skips invalid weapon mount: " + data);
      if(!checkingDefinition() && this.reloadWeapons != null && (this.previousReloadInfo == null
            || java.util.Collections.frequency(this.previousReloadInfo.ignoredWeaponMounts, entry)
                  <= java.util.Collections.frequency(this.ignoredWeaponMounts, entry))) {
         throw new IllegalArgumentException("Invalid weapon mount: " + data);
      }
      this.ignoredWeaponMounts.add(entry);
   }

   public int getNumHud() {
      return this.hudList.size();
   }

   public float getMaxSpeed() {
      return 4.0F;
   }

   protected boolean supportsComponentAssembly(String assembly) {
      return "hull".equals(assembly) || "turret".equals(assembly) || this.getTurretBoxPart(assembly) != null;
   }

   private void validateGunBreeches() {
      Set<String> assigned = new HashSet<>();
      for(Object entrySet : this.weaponSetList) {
         WeaponSet station = (WeaponSet)entrySet;
         for(Object entry : station.weapons) {
            Weapon mount = (Weapon)entry;
            if(mount.breechId == null) continue;
            MCH_VehicleComponent.Definition component = this.componentDefinitions.get(mount.breechId);
            if(component == null || component.type != MCH_VehicleComponent.Type.BREECH) {
               throw new IllegalArgumentException("Unknown gun breech " + mount.breechId + " on " + station.name);
            }
            boolean attached = this.componentBoxes.stream().anyMatch(box -> {
               if(!mount.breechId.equals(box.componentId)) return false;
               if("hull".equals(box.assembly)) return !mount.turret;
               if("turret".equals(box.assembly)) return mount.turret;
               PartWeapon part = this.getTurretBoxPart(box.assembly);
               return part != null && Arrays.asList(part.name).contains(station.name);
            });
            if(!attached) throw new IllegalArgumentException("Gun breech requires a hitbox on " + station.name + ": " + mount.breechId);
            assigned.add(mount.breechId);
         }
      }
      for(MCH_VehicleComponent.Definition component : this.componentDefinitions.values()) {
         if(component.type == MCH_VehicleComponent.Type.BREECH && !assigned.contains(component.id)) {
            throw new IllegalArgumentException("Gun breech requires a weapon mount: " + component.id);
         }
      }
   }

   public PartWeapon getTurretBoxPart(String assembly) {
      if(assembly.startsWith("turret:")) {
         String partName = assembly.substring("turret:".length());
         for(Object entry : this.partWeapon) {
            PartWeapon part = (PartWeapon)entry;
            if(part.modelName.equals(partName) && (part.yaw || part.turret) && !part.rotBarrel && !part.isMissile) {
               return part;
            }
         }
      }
      return null;
   }

   public PartWeapon getSharedTurretRoot() {
      if(!(this instanceof mcheli.tank.MCH_TankInfo)) return null;
      PartWeapon root = ((mcheli.tank.MCH_TankInfo)this).getTurretPopRoot();
      return root != null && root.yaw && !root.turret ? root : null;
   }

   public Vec3 getSharedTurretPivot() {
      PartWeapon root = this.getSharedTurretRoot();
      return root == null ? this.turretPosition : root.pos;
   }

   private void includeTurretQueryRadius(MCH_BoundingBox box) {
      Vec3 parent = this.turretPosition;
      double radius;
      if("turret".equals(box.assembly)) {
         radius = parent.lengthVector() + box.radiusAround(parent);
      } else {
         PartWeapon part = this.getTurretBoxPart(box.assembly);
         if(part == null) return;
         double pivotRadius = part.turret ? parent.lengthVector() + parent.distanceTo(part.pos) : part.pos.lengthVector();
         radius = pivotRadius + box.radiusAround(part.pos);
      }
      this.turretQueryRadius = Math.max(this.turretQueryRadius, radius);
   }

   protected void configureLegacyTracks(int maxHP, int pooledSaveMaxHP) {
      MCH_VehicleComponent.Definition old = this.componentDefinitions.get(MCH_VehicleComponent.LEGACY_TRACKS);
      if(old != null && old.type != MCH_VehicleComponent.Type.TRACK) {
         throw new IllegalArgumentException("AddTrackHitBox requires a TRACK definition for tracks");
      }
      for(String id : new String[]{MCH_VehicleComponent.LEFT_TRACK, MCH_VehicleComponent.RIGHT_TRACK}) {
         MCH_VehicleComponent.Definition definition = new MCH_VehicleComponent.Definition(id,
               MCH_VehicleComponent.Type.TRACK, old == null ? maxHP : old.maxHP,
               old == null ? 1.0F : old.damageFactor, old == null ? 10 : old.wrenchHP,
               old == null ? pooledSaveMaxHP : old.maxHP);
         this.componentDefinitions.putIfAbsent(id, definition);
         if(!this.isTrackComponent(id)) throw new IllegalArgumentException("AddTrackHitBox requires a TRACK definition for " + id);
      }
      if(this.componentBoxes.stream().noneMatch(box -> MCH_VehicleComponent.LEGACY_TRACKS.equals(box.componentId))) {
         this.componentDefinitions.remove(MCH_VehicleComponent.LEGACY_TRACKS);
      }
   }

   protected boolean isTrackComponent(String id) {
      MCH_VehicleComponent.Definition definition = this.componentDefinitions.get(id);
      return definition != null && definition.type == MCH_VehicleComponent.Type.TRACK;
   }

   protected boolean supportsComponentType(MCH_VehicleComponent.Type type) {
      return type != MCH_VehicleComponent.Type.ENGINE && type != MCH_VehicleComponent.Type.RADIATOR;
   }

   static final class AmmoRackSlot {
      final String rackId;
      final int capacity;

      AmmoRackSlot(String rackId, int capacity) {
         this.rackId = rackId;
         this.capacity = capacity;
      }
   }

   protected void validateComponentBindings(MCH_VehicleComponent.Type type, Set<String> ids) {
      for(String id : ids) {
         MCH_VehicleComponent.Definition component = this.componentDefinitions.get(id);
         if(component == null || component.type != type) {
            throw new IllegalArgumentException("Missing " + type + " component: " + id);
         }
         if(this.componentBoxes.stream().noneMatch(box -> id.equals(box.componentId))) {
            throw new IllegalArgumentException(type + " requires a hitbox: " + id);
         }
      }
      for(MCH_VehicleComponent.Definition component : this.componentDefinitions.values()) {
         if(component.type == type && !ids.contains(component.id)) {
            throw new IllegalArgumentException("Unbound " + type + " component: " + component.id);
         }
      }
   }

   public float getMinRotationPitch() {
      return -89.9F;
   }

   public float getMaxRotationPitch() {
      return 80.0F;
   }

   public float getMinRotationRoll() {
      return -80.0F;
   }

   public float getMaxRotationRoll() {
      return 80.0F;
   }

   public int getDefaultMaxZoom() {
      return 1;
   }

   public boolean haveHatch() {
      return this.hatchList.size() > 0;
   }

   public boolean havePartCamera() {
      return this.cameraList.size() > 0;
   }

   public boolean havePartThrottle() {
      return this.partThrottle.size() > 0;
   }

   public MCH_BaseVehicleInfo.WeaponSet getWeaponSetById(int id) {
      return id >= 0 && id < this.weaponSetList.size()?(MCH_BaseVehicleInfo.WeaponSet)this.weaponSetList.get(id):null;
   }

   public MCH_BaseVehicleInfo.Weapon getWeaponById(int id) {
      MCH_BaseVehicleInfo.WeaponSet ws = this.getWeaponSetById(id);
      return ws != null?(MCH_BaseVehicleInfo.Weapon)ws.weapons.get(0):null;
   }

   public int getWeaponIdByName(String s) {
      for(int i = 0; i < this.weaponSetList.size(); ++i) {
         if(((MCH_BaseVehicleInfo.WeaponSet)this.weaponSetList.get(i)).name.equalsIgnoreCase(s)) {
            return i;
         }
      }

      return -1;
   }

   public MCH_BaseVehicleInfo.Weapon getWeaponByName(String s) {
      return this.getWeaponById(this.getWeaponIdByName(s));
   }

   public int getWeaponNum() {
      return this.weaponSetList.size();
   }

   String getWeaponStationLabel(String station) {
      return this.weaponStationLabels.getOrDefault(station, "");
   }

   public void loadItemData(String item, String data) {
      if(directive(item, "WeaponStationLabel")) {
         String[] fields = data.trim().split("\\s*,\\s*", 2);
         if(fields.length != 2 || fields[0].isEmpty() || fields[1].isEmpty()) {
            throw new IllegalArgumentException("Expected weapon station ID and label: " + data);
         }
         String station = fields[0].toLowerCase(Locale.ROOT);
         if(this.weaponStationLabels.putIfAbsent(station, fields[1]) != null) {
            throw new IllegalArgumentException("Duplicate WeaponStationLabel for " + station);
         }
         return;
      }
      if(directive(item, "WorkshopAttachment")) {
         MCH_MilitaryAttachment attachment = new MCH_MilitaryAttachment(data.trim().split("\\s*,\\s*"));
         if(this.workshopAttachments.size() >= 3 || MCH_MilitaryAttachment.index(this, attachment.id) >= 0)
            throw new IllegalArgumentException("Duplicate or excessive workshop attachments: " + attachment.id);
         this.workshopAttachments.add(attachment);
         return;
      }
      if(directive(item, "WorkshopAttachmentBox")) {
         String[] fields = data.trim().split("\\s*,\\s*");
         MCH_MilitaryAttachment attachment = MCH_MilitaryAttachment.at(this, MCH_MilitaryAttachment.index(this, fields[0]));
         if(attachment == null) throw new IllegalArgumentException("Unknown workshop attachment: " + fields[0]);
         attachment.addBox(fields);
         return;
      }
      if(directive(item, "WorkshopAttachmentDefault")) {
         this.factoryWorkshopAttachment = data.trim();
         return;
      }
      if(handled(this.protectedAmmoCompartments.load(item.toLowerCase(Locale.ROOT), data))) return;
      if(directive(item, "AddERA")) {
         MCH_ReactiveArmor region = MCH_ReactiveArmor.parse(data);
         MCH_VehicleComponent.Definition definition =
               new MCH_VehicleComponent.Definition(region.id, MCH_VehicleComponent.Type.ERA, 1, 0.0F, 0, 1);
         if(this.componentDefinitions.putIfAbsent(region.id, definition) != null) {
            throw new IllegalArgumentException("Duplicate ERA component: " + region.id);
         }
         this.reactiveArmor.put(region.id, region);
         return;
      }
      if(directive(item, "AddERAModel")) {
         this.reactiveArmorModels.add(MCH_ReactiveArmor.Model.parse(data));
         return;
      }
      if(directive(item, "AddOpticView")) {
         this.opticViews.add(MCH_OpticView.parse(data));
         return;
      }
      if(directive(item, "AddAmmoRackStorage")) {
         String[] fields = data.trim().split("\\s*,\\s*", -1);
         if(fields.length != 3 || fields[1].isEmpty()) throw new IllegalArgumentException("Invalid AddAmmoRackStorage: " + data);
         String rackId = MCH_VehicleComponent.parseId(fields[0]);
         String station = fields[1].toLowerCase(Locale.ROOT);
         int capacity = Integer.parseInt(fields[2]);
         if(capacity < 1 || capacity > Short.MAX_VALUE) throw new IllegalArgumentException("Invalid ammunition rack capacity: " + data);
         List<AmmoRackSlot> slots = this.ammoRackStorage.computeIfAbsent(station, key -> new ArrayList<>());
         if(slots.stream().anyMatch(slot -> rackId.equals(slot.rackId))) {
            throw new IllegalArgumentException("Duplicate ammunition rack storage: " + data);
         }
         slots.add(new AmmoRackSlot(rackId, capacity));
         return;
      }
      if(directive(item, "AddComponent")) {
         MCH_VehicleComponent.Definition component = MCH_VehicleComponent.Definition.parse(data);
         if(!this.supportsComponentType(component.type)) {
            throw new IllegalArgumentException("Unsupported vehicle component type: " + component.type);
         }
         if(this.componentDefinitions.putIfAbsent(component.id, component) != null) {
            throw new IllegalArgumentException("Duplicate vehicle component: " + component.id);
         }
         return;
      }
      boolean componentBox = directive(item, "AddComponentHitBox");
      if(componentBox || directive(item, "AddTurretHitBox")) {
         String[] fields = data.trim().split("\\s*,\\s*", -1);
         int geometryStart = componentBox ? 2 : 1;
         float[] geometry = new float[6];
         int factorIndex = geometryStart + geometry.length;
         if(fields.length < factorIndex || fields.length > factorIndex + 1) {
            throw new IllegalArgumentException("Invalid " + item + ": " + data);
         }
         for(int i = 0; i < geometry.length; ++i) {
            float value = Float.parseFloat(fields[geometryStart + i]);
            if(!Float.isFinite(value) || i >= 3 && value <= 0.0F) {
               throw new IllegalArgumentException("Invalid " + item + " geometry: " + data);
            }
            geometry[i] = value;
         }
         float factor = fields.length > factorIndex ? MCH_VehicleComponent.parseFactor(fields[factorIndex]) : 1.0F;
         String id = componentBox ? MCH_VehicleComponent.parseId(fields[0]) : null;
         String assembly = fields[geometryStart - 1].toLowerCase(Locale.ROOT);
         (componentBox ? this.componentBoxes : this.turretBoxes).add(new MCH_BoundingBox(geometry[0], geometry[1], geometry[2],
               geometry[3], geometry[4], geometry[5], factor, id, assembly));
         return;
      }
      if(directive(item, "DraftingEra")) {
         this.draftingEra = mcheli.MCH_DraftingEra.parse(data, this.name);
         checkArgument(this.draftingEra != null, "Invalid drafting era: " + data);
      } else if(directive(item, "TechYear")) {
         try {
            this.techYear = Integer.valueOf(Integer.parseInt(data.trim()));
         } catch (NumberFormatException invalidYear) {
            checkArgument(false, "Ignoring malformed TechYear: " + data);
            MCH_Lib.Log("Ignoring malformed TechYear for %s: %s", new Object[]{this.name, data});
         }
      } else if(directive(item, "TechTier")) {
         try {
            float tier = Float.parseFloat(data.trim());
            if(!mcheli.tech.MCH_TechTierManager.isValidTier(tier)) throw new NumberFormatException("invalid tier");
            this.techTierHalfSteps = mcheli.tech.MCH_TechTierManager.toHalfSteps(tier);
         } catch (NumberFormatException invalidTier) {
            checkArgument(false, "Ignoring malformed TechTier: " + data);
            MCH_Lib.Log("Ignoring malformed TechTier for %s: %s", new Object[]{this.name, data});
         }
      } else if(directiveKey(item, "displayname")) {
         this.displayName = data.trim();
      } else {
         String[] s;
         if(directiveKey(item, "adddisplayname")) {
            s = data.split("\\s*,\\s*");
            checkArguments(s, 2, 2);
            if(s != null && s.length == 2) {
               this.displayNameLang.put(s[0].trim(), s[1].trim());
            }
         } else if(directive(item, "Category")) {
            this.category = data.toUpperCase().replaceAll("[,;:]", ".").replaceAll("[ \t]", "");
         } else if(directive(item, "CanRide")) {
            this.canRide = this.toBool(data, true);
         } else if(directive(item, "CanMountShip")) {
            this.canMountShip = this.toBool(data, true);
         } else if(directive(item, "MaximumExternalPayloadCapacity")) {
            this.maximumExternalPayloadCapacity = Math.max(0.0D, Math.min(1000000000.0D, this.toDouble(data)));
         } else if(directive(item, "Weight")) {
            this.weight = Math.max(0.0D, Math.min(1000000000.0D, this.toDouble(data)));
         } else if(directive(item, "MaxFuel")) {
            this.maxFuel = this.toInt(data, 0, 100000000);
         } else if(directive(item, "FuelConsumption")) {
            this.fuelConsumption = this.toFloat(data, 0.0F, 10000.0F);
         } else if(directive(item, "FuelSupplyRange")) {
            this.fuelSupplyRange = this.toFloat(data, 0.0F, 1000.0F);
         } else if(directive(item, "AmmoSupplyRange")) {
            this.ammoSupplyRange = this.toFloat(data, 0.0F, 1000.0F);
         } else if(directive(item, "GasPump")) {
            this.gasPump = this.toBool(data, false);
         } else if(directive(item, "AmmoLoader")) {
            this.ammoLoader = this.toBool(data, false);
         } else if(directive(item, "ForceY")) {
            this.forceY = this.toBool(data, false);
         } else if(directive(item, "RepairOtherVehicles")) {
            s = this.splitParam(data);
            checkArguments(s, 1, 2);
            if(s.length >= 1) {
               this.repairOtherVehiclesRange = this.toFloat(s[0], 0.0F, 1000.0F);
               if(s.length >= 2) {
                  this.repairOtherVehiclesValue = this.toInt(s[1], 0, 10000000);
               }
            }
         }

         else if(directive(item, "RadarType")) {
            this.radarTypeExplicit = true;
            try {
               this.radarType = EnumRadarType.valueOf(data);
            } catch (Exception e) {
            checkArgument(false, "Invalid radar type, using MODERN_AA: " + data);
               this.radarType = EnumRadarType.MODERN_AA;
            }
         }
         else if(directive(item, "HasRadar")) {
            this.explicitHasRadar = Boolean.valueOf(this.toBool(data));
         }
         else if(directive(item, "RWRType")) {
            try {
               this.rwrType = EnumRWRType.valueOf(data);
            } catch (Exception e) {
            checkArgument(false, "Invalid RWR type, using NONE: " + data);
               this.rwrType = EnumRWRType.NONE;
            }
         }
         else if(directive(item, "LWR")) {
            this.LWR = this.toBool(data);
         }
         else if(directive(item, "NameOnModernAARadar")) {
            nameOnModernAARadar = data;
         }else if(directive(item, "NameOnEarlyAARadar")) {
            nameOnEarlyAARadar = data;
         }else if(directive(item, "NameOnModernASRadar")) {
            nameOnModernASRadar = data;
         }else if(directive(item, "NameOnEarlyASRadar")) {
            nameOnEarlyASRadar = data;
         } else if(directive(item, "ExplosionSizeByCrash")) {
            explosionSizeByCrash = this.toInt(data, 0, 100);
         } else if(directive(item, "ThrottleDownFactor")) {
            throttleDownFactor = this.toFloat(data, 0, 10);
         }

         else if(directiveKey(item, "itemid")) {
            this.itemID = this.toInt(data, 0, '\uffff');
         } else if(directiveKey(item, "addtexture")) {
            this.textureNameList.add(data.toLowerCase());
         } else if(directive(item, "Enable3DItemIcon")) {
            this.enable3DItemIcon = this.toBool(data, true);
         } else if(directive(item, "ItemIconScaleFactor") || directive(item, "3DItemIconScaleFactor")) {
            this.itemIconScaleFactor = this.toFloat(data, 0.01F, 100.0F);
         } else if(directiveKey(item, "particlesscale")) {
            this.particlesScale = this.toFloat(data, 0.0F, 50.0F);
         } else if(directive(item, "EnableSeaSurfaceParticle")) {
            this.enableSeaSurfaceParticle = this.toBool(data);
         } else {
            Vec3 df;
            int c;
            float ry;
            float rz;
            int px;
            float py;
            float pz;
            if(directive(item, "AddParticleSplash")) {
               s = this.splitParam(data);
               checkArguments(s, 3, 9);
               if(s.length >= 3) {
                  df = this.toVec3(s[0], s[1], s[2]);
                  c = s.length >= 4?this.toInt(s[3], 1, 100):2;
                  ry = s.length >= 5?this.toFloat(s[4]):2.0F;
                  rz = s.length >= 6?this.toFloat(s[5]):1.0F;
                  px = s.length >= 7?this.toInt(s[6], 1, 100000):80;
                  py = s.length >= 8?this.toFloat(s[7]):0.01F;
                  pz = s.length >= 9?this.toFloat(s[8]):0.0F;
                  this.particleSplashs.add(new MCH_BaseVehicleInfo.ParticleSplash(df, c, ry, rz, px, py, pz));
               }
            } else {
               float w;
               int index;
               float result;
               if(!directive(item, "AddSearchLight") && !directive(item, "AddFixedSearchLight")
                     && !directive(item, "AddSteeringSearchLight") && !directive(item, "AddBrakeLight")) {
                  float result2;
                  if(directive(item, "AddPartLightHatch")) {
                     s = this.splitParam(data);
                     checkArguments(s, 6, 7);
                     if(s.length >= 6) {
                        result2 = s.length >= 7?this.toFloat(s[6], -1800.0F, 1800.0F):90.0F;
                        this.lightHatchList.add(new MCH_BaseVehicleInfo.Hatch(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), result2, "light_hatch" + this.lightHatchList.size(), false));
                     }
                  } else {
                     int index2;
                     if(directive(item, "AddRepellingHook")) {
                        s = this.splitParam(data);
                        checkArguments(s, 3, 4);
                        if(s != null && s.length >= 3) {
                           index2 = s.length >= 4?this.toInt(s[3], 1, 100000):10;
                           this.repellingHooks.add(new MCH_BaseVehicleInfo.RepellingHook(this.toVec3(s[0], s[1], s[2]), index2));
                        }
                     } else {
                        String[] text;
                        float result3;
                        boolean isValid;
                        if(directive(item, "AddRack")) {
                           //parent vehicle to eat child
                           //todo: fix addrack bug where it won't go up block with a vehicle racked or something
                           if(this.seatList.size() + this.entityRackList.size() >= this.getInfo_MaxSeatNum()) {
                              return;
                           }

                           s = data.toLowerCase().split("\\s*,\\s*");
                           checkArguments(s, 7, 13);
                           if(s != null && s.length >= 7) {
                              //todo rename whatever the fuck I am looking at to be readable non compiled schizobabbel
                              text = s[0].split("\\s*/\\s*");
                              result3 = s.length >= 8?this.toFloat(s[7]):6.0F;
                              ry = s.length >= 9?this.toFloat(s[8], 0.0F, 1000000.0F):20.0F;
                              rz = s.length >= 10?this.toFloat(s[9]):0.0F;
                              result = s.length >= 11?this.toFloat(s[10]):0.0F;
                              isValid = s.length >= 12?this.toBool(s[11]):false;
                              boolean launchRack = s.length >= 13 && this.toBool(s[12]);
                              this.entityRackList.add(new MCH_SeatRackInfo(text, this.toDouble(s[1]), this.toDouble(s[2]), this.toDouble(s[3]), new MCH_BaseVehicleInfo.CameraPosition(this.toVec3(s[4], s[5], s[6]).addVector(0.0D, MCH_SeatRackInfo.ENTRY_CAMERA_HEIGHT, 0.0D)), result3, ry, rz, result, isValid, launchRack));
                           }
                        } else if(directive(item, "RideRack")) {
                           //child vehicle to ride parent
                           s = this.splitParam(data);
                           checkArguments(s, 2, 2);
                           if(s.length >= 2) {
                              MCH_BaseVehicleInfo.RideRack rideRack = new MCH_BaseVehicleInfo.RideRack(s[0].trim().toLowerCase(), this.toInt(s[1], 1, 10000));
                              this.rideRacks.add(rideRack);
                           }
                        } else {
                           Vec3 direction;
                           boolean isValid2;
                           boolean isValid3;
                           boolean isValid4;
                           if(!directive(item, "AddSeat") && !directive(item, "AddGunnerSeat") && !directive(item, "AddFixRotSeat")) {
                              if(directive(item, "SetWheelPos")) {
                                 s = this.splitParam(data);
                                 checkArguments(s, 4, Integer.MAX_VALUE);
                                 if(s.length >= 4) {
                                    result2 = Math.abs(this.toFloat(s[0]));
                                    result3 = this.toFloat(s[1]);
                                    this.wheels.clear();

                                    for(index = 2; index < s.length; ++index) {
                                       this.wheels.add(new MCH_BaseVehicleInfo.Wheel(Vec3.createVectorHelper((double)result2, (double)result3, (double)this.toFloat(s[index]))));
                                    }

                                    Collections.sort(this.wheels, new Comparator<Wheel>(){
                                       public int compare(MCH_BaseVehicleInfo.Wheel arg0, MCH_BaseVehicleInfo.Wheel arg1) {
                                          return arg0.pos.zCoord > arg1.pos.zCoord?-1:1;
                                       }
                                    });
                                 }
                              } else if(directive(item, "ExclusionSeat")) {
                                 s = this.splitParam(data);
                                 checkArguments(s, 2, Integer.MAX_VALUE);
                                 if(s.length >= 2) {
                                    Integer[] integer = new Integer[s.length];

                                    for(c = 0; c < integer.length; ++c) {
                                       integer[c] = Integer.valueOf(this.toInt(s[c], 1, 10000) - 1);
                                    }

                                    this.exclusionSeatList.add(integer);
                                 }
                              } else if(directive(item, "HUD") && !checkingDefinition() && MCH_MOD.proxy.isRemote()) {
                                 this.hudList.clear();
                                 s = data.split("\\s*,\\s*");
                                 text = s;
                                 c = s.length;

                                 for(index = 0; index < c; ++index) {
                                    String text2 = text[index];
                                    MCH_Hud hud = MCH_HudManager.get(text2);
                                    if(hud == null) {
                                       hud = MCH_Hud.NoDisp;
                                    }

                                    this.hudList.add(hud);
                                 }
                              } else if(directiveKey(item, "enablenightvision")) {
                                 this.isEnableNightVision = this.toBool(data);
                              } else if(directiveKey(item, "enableentityradar")) {
                                 this.isEnableEntityRadar = this.toBool(data);
                              } else if(directive(item, "EnableEjectionSeat")) {
                                 this.isEnableEjectionSeat = this.toBool(data);
                              } else if(directive(item, "EnableParachuting")) {
                                 this.isEnableParachuting = this.toBool(data);
                              } else if(directive(item, "MobDropOption")) {
                                 s = this.splitParam(data);
                                 checkArguments(s, 3, 4);
                                 if(s.length >= 3) {
                                    this.mobDropOption.pos = this.toVec3(s[0], s[1], s[2]);
                                    this.mobDropOption.interval = s.length >= 4?this.toInt(s[3]):12;
                                 }
                              } else if(directive(item, "Width")) {
                                 this.bodyWidth = this.toFloat(data, 0.1F, 1000.0F);
                              } else if(directive(item, "Height")) {
                                 this.bodyHeight = this.toFloat(data, 0.1F, 1000.0F);
                              } else if(directiveKey(item, "float")) {
                                 this.isFloat = this.toBool(data);
                              } else if(directiveKey(item, "floatoffset")) {
                                 this.floatOffset = -this.toFloat(data);
                              } else if(directiveKey(item, "gravity")) {
                                 this.gravity = this.toFloat(data, -50.0F, 50.0F);
                              } else if(directiveKey(item, "gravityinwater")) {
                                 this.gravityInWater = this.toFloat(data, -50.0F, 50.0F);
                              } else {
                                 boolean isValid5;
                                 if(directiveKey(item, "cameraposition")) {
                                    s = data.split("\\s*,\\s*");
                                    checkArguments(s, 3, 6);
                                    if(s.length >= 3) {
                                       this.alwaysCameraView = s.length >= 4?this.toBool(s[3]):false;
                                       boolean hullRelative = s.length >= 5 && s[4].equalsIgnoreCase("hull");
                                       isValid5 = s.length >= 5 && !hullRelative;
                                       result3 = isValid5?this.toFloat(s[4]):0.0F;
                                       ry = s.length >= 6?this.toFloat(s[5]):0.0F;
                                       this.cameraPosition.add(new MCH_BaseVehicleInfo.CameraPosition(this.toVec3(s[0], s[1], s[2]), isValid5, result3, ry, hullRelative));
                                    }
                                 } else if(directive(item, "UnmountPosition")) {
                                    s = data.split("\\s*,\\s*");
                                    checkArguments(s, 3, 3);
                                    if(s.length >= 3) {
                                       this.unmountPosition = this.toVec3(s[0], s[1], s[2]);
                                    }
                                 } else if (directive(item, "ThirdPersonDist")) {
                                    this.thirdPersonDist = toFloat(data, 4.0F, 100.0F);
                                 } else if(directive(item, "TurretPosition")) {
                                    s = data.split("\\s*,\\s*");
                                    checkArguments(s, 3, 3);
                                    if(s.length >= 3) {
                                       this.turretPosition = this.toVec3(s[0], s[1], s[2]);
                                    }
                                 } else if(directive(item, "CameraRotationSpeed")) {
                                    this.cameraRotationSpeed = this.toFloat(data, 0.0F, 10000.0F);
                                 } else if(directiveKey(item, "regeneration")) {
                                    this.regeneration = this.toBool(data);
                                 } else if(directiveKey(item, "speed")) {
                                    this.speed = this.toFloat(data, 0.0F, this.getMaxSpeed());
                                 } else if(directive(item, "EnableBack")) {
                                    this.enableBack = this.toBool(data);
                                 } else if(directive(item, "MotionFactor")) {
                                    this.motionFactor = this.toFloat(data, 0.0F, 1.0F);
                                 } else if(directive(item, "MobilityYawOnGround")) {
                                    this.mobilityYawOnGround = this.toFloat(data, 0.0F, 100.0F);
                                 } else if(directive(item, "MobilityYaw")) {
                                    this.mobilityYaw = this.toFloat(data, 0.0F, 100.0F);
                                 } else if(directive(item, "MobilityPitch")) {
                                    this.mobilityPitch = this.toFloat(data, 0.0F, 100.0F);
                                 } else if(directive(item, "MobilityRoll")) {
                                    this.mobilityRoll = this.toFloat(data, 0.0F, 100.0F);
                                 } else if(directive(item, "MinRotationPitch")) {
                                    this.limitRotation = true;
                                    this.minRotationPitch = this.toFloat(data, this.getMinRotationPitch(), 0.0F);
                                 } else if(directive(item, "MaxRotationPitch")) {
                                    this.limitRotation = true;
                                    this.maxRotationPitch = this.toFloat(data, 0.0F, this.getMaxRotationPitch());
                                 } else if(directive(item, "MinRotationRoll")) {
                                    this.limitRotation = true;
                                    this.minRotationRoll = this.toFloat(data, this.getMinRotationRoll(), 0.0F);
                                 } else if(directive(item, "MaxRotationRoll")) {
                                    this.limitRotation = true;
                                    this.maxRotationRoll = this.toFloat(data, 0.0F, this.getMaxRotationRoll());
                                 } else if(directiveKey(item, "throttleupdown")) {
                                    this.throttleUpDown = this.toFloat(data, 0.0F, 3.0F);
                                 } else if(directive(item, "ThrottleUpDownOnEntity")) {
                                    this.throttleUpDownOnEntity = this.toFloat(data, 0.0F, 100000.0F);
                                 } else if(directive(item, "FlightCeiling")) {
                                    this.flightCeiling = this.toFloat(data, 32.0F, 37650.0F);
                                 } else if(directive(item, "FlightCeilingRange")) {
                                    this.flightCeilingRange = this.toFloat(data, 1.0F, 128.0F);
                                 } else if(directive(item, "HasBallisticComputer")
                                       || directive(item, "EnableBallisticComputer")) {
                                    this.hasBallisticComputer = this.toBool(data);
                                 } else if(directive(item, "HasBombSight")
                                       || directive(item, "EnableBombSight")
                                       || directive(item, "EnableBomberSight")) {
                                    this.hasBombSight = this.toBool(data);
                                 } else if(directive(item, "UseNewMobilitySystem")
                                       || directive(item, "EnableNewMobilitySystem")
                                       || directive(item, "UseNewFlightModel")
                                       || directive(item, "EnableNewFlightModel")) {
                                    this.useNewMobilitySystem = this.toBool(data);
                                 } else if(directive(item, "NewFlightGravity")
                                       || directive(item, "FlightGravity")
                                       || directive(item, "GravityOverride")) {
                                    this.newFlightGravity = this.toFloat(data, 0.0F, 1.0F);
                                 } else if(directive(item, "Stealth")) {
                                    this.stealth = this.toFloat(data, 0.0F, 1.0F);
                                 } else if(directive(item, "EntityWidth")) {
                                    this.entityWidth = this.toFloat(data, -100.0F, 100.0F);
                                 } else if(directive(item, "EntityHeight")) {
                                    this.entityHeight = this.toFloat(data, -100.0F, 100.0F);
                                 } else if(directive(item, "EntityPitch")) {
                                    this.entityPitch = this.toFloat(data, -360.0F, 360.0F);
                                 } else if(directive(item, "EntityRoll")) {
                                    this.entityRoll = this.toFloat(data, -360.0F, 360.0F);
                                 } else if(directive(item, "StepHeight")) {
                                    this.stepHeight = this.toFloat(data, 0.0F, 1000.0F);
                                 } else if(directive(item, "CanMoveOnGround")) {
                                    this.canMoveOnGround = this.toBool(data);
                                 } else if(directive(item, "CanRotOnGround")) {
                                    this.canRotOnGround = this.toBool(data);
                                 } else if(!directive(item, "AddWeapon") && !directive(item, "AddTurretWeapon")) {
                                    if(!directive(item, "AddPartWeapon") && !directive(item, "AddPartRotWeapon") && !directive(item, "AddPartTurretWeapon") && !directive(item, "AddPartTurretRotWeapon") && !directive(item, "AddPartWeaponMissile")) {
                                       if(directive(item, "AddPartWeaponChild")) {
                                          s = data.split("\\s*,\\s*");
                                          checkArguments(s, 5, 6);
                                          checkArgument(this.lastWeaponPart != null, "Weapon child requires a preceding weapon part");
                                          if(s.length >= 5 && this.lastWeaponPart != null) {
                                             result2 = s.length >= 6?this.toFloat(s[5]):0.0F;
                                             MCH_BaseVehicleInfo.PartWeaponChild partWeaponChild = new MCH_BaseVehicleInfo.PartWeaponChild(this.lastWeaponPart.name, this.toBool(s[0]), this.toBool(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.lastWeaponPart.modelName + "_" + this.lastWeaponPart.child.size(), 0.0F, 0.0F, 0.0F, result2);
                                             this.lastWeaponPart.child.add(partWeaponChild);
                                          }
                                       } else if(!directiveKey(item, "addrecipe") && !directiveKey(item, "addshapelessrecipe")) {
                                          if(directiveKey(item, "maxhp")) {
                                             this.maxHp = this.toInt(data, 1, 100000);
                                          } else if(directiveKey(item, "inventorysize")) {
                                             this.inventorySize = this.toInt(data, 0, 54);
                                          } else if(directiveKey(item, "damagefactor")) {
                                             this.damageFactor = this.toFloat(data, 0.0F, 1.0F);
                                          } else if(directive(item, "SubmergedDamageHeight")) {
                                             this.submergedDamageHeight = this.toFloat(data, -1000.0F, 1000.0F);
                                          } else if(directive(item, "ArmorDamageFactor")) {
                                             this.armorDamageFactor = this.toFloat(data, 0.0F, 10000.0F);
                                          } else if(directive(item, "ArmorMinDamage")) {
                                             this.armorMinDamage = this.toFloat(data, 0.0F, 1000000.0F);
                                          } else if(directive(item, "ArmorMaxDamage")) {
                                             this.armorMaxDamage = this.toFloat(data, 0.0F, 1000000.0F);
                                          } else if(directive(item, "FlareType")) {
                                             s = data.split("\\s*,\\s*");
                                             this.flare.types = new int[s.length];

                                             for(index2 = 0; index2 < s.length; ++index2) {
                                                this.flare.types[index2] = this.toInt(s[index2], 1, 10);
                                             }
                                          } else if(directive(item, "FlareOption")) {
                                             s = this.splitParam(data);
                                             checkArguments(s, 3, 3);
                                             if(s.length >= 3) {
                                                this.flare.pos = this.toVec3(s[0], s[1], s[2]);
                                             }
                                          } else if(directive(item, "HasChaff")) {
                                             chaff = new MCH_BaseVehicleInfo.Chaff();
                                          } else if(directive(item, "ChaffUseTime")) {
                                             chaffUseTime = this.toInt(data, 0, 10000);
                                          } else if(directive(item, "ChaffWaitTime")) {
                                             chaffWaitTime = this.toInt(data, 0, 10000);
                                          } else if(directive(item, "HasMaintenance")) {
                                             maintenance = new MCH_BaseVehicleInfo.Maintenance();
                                          } else if(directive(item, "MaintenanceUseTime")) {
                                             maintenanceUseTime = this.toInt(data, 0, 100);
                                          } else if(directive(item, "MaintenanceWaitTime")) {
                                             maintenanceWaitTime = this.toInt(data, 0, 10000);
                                          } else if(directive(item, "EngineShutdownThreshold")) {
                                             engineShutdownThreshold = this.toInt(data, 0, 100);
                                          } else if(directive(item, "HasAPS")) {
                                             aps = new MCH_BaseVehicleInfo.APS();
                                          } else if(directive(item, "APSUseTime")) {
                                             apsUseTime = this.toInt(data, 0, 10000);
                                          } else if(directive(item, "APSWaitTime")) {
                                             apsWaitTime = this.toInt(data, 0, 10000);
                                          } else if(directive(item, "APSRange")) {
                                             apsRange = this.toInt(data, 1, 128);
                                          } else if(directive(item, "APSAmmo")) {
                                             apsAmmo = this.toInt(data, -1, 1024);
                                          }
                                          else if(directive(item, "Sound")) {
                                             this.soundMove = data.toLowerCase();
                                          } else if(directive(item, "SoundRange")) {
                                             this.soundRange = this.toFloat(data, 1.0F, 1000.0F);
                                          } else if(directive(item, "SoundVolume")) {
                                             this.soundVolume = this.toFloat(data, 0.0F, 10.0F);
                                          } else if(directive(item, "SoundPitch")) {
                                             this.soundPitch = this.toFloat(data, 0.0F, 10.0F);
                                          } else if(directive(item, "OnboardUAVControl")) {
                                             this.onboardUavControl = this.toBool(data);
                                          } else if(directive(item, "UAV")) {
                                             this.isUAV = this.toBool(data);
                                             this.isSmallUAV = false;
                                          } else if(directive(item, "SmallUAV")) {
                                             this.isUAV = this.toBool(data);
                                             this.isSmallUAV = true;
                                          } else if (directive(item, "NewUAV")) {
                                             this.isNewUAV = toBool(data);
                                             this.isSmallUAV = false;
                                          } else if (directive(item, "NewSmallUAV")) {
                                             this.isNewUAV = toBool(data);
                                             this.isSmallUAV = true;
                                          } else if(directive(item, "TargetDrone")) {
                                             this.isTargetDrone = this.toBool(data);
                                          } else if(directive(item, "HandheldUAVRecovery")) {
                                             this.handheldUavRecovery = this.toBool(data);
                                          } else if(directive(item, "FiberOpticCableLength")) {
                                             this.fiberOpticCableLength = this.toInt(data, 0, 128);
                                             if(this.fiberOpticCableLength > 0) this.fiberOpticCableLength = Math.max(8, this.fiberOpticCableLength);
                                          } else if(directiveKey(item, "autopilotrot")) {
                                             this.autoPilotRot = this.toFloat(data, -5.0F, 5.0F);
                                          } else if(directiveKey(item, "ongroundpitch")) {
                                             this.onGroundPitch = -this.toFloat(data, -90.0F, 90.0F);
                                          } else if(directiveKey(item, "enablegunnermode")) {
                                             this.isEnableGunnerMode = this.toBool(data);
                                          } else if(directiveKey(item, "hideentity")) {
                                             this.hideEntity = this.toBool(data);
                                          } else if(directive(item, "SmoothShading")) {
                                             this.smoothShading = this.toBool(data);
                                          } else if(directiveKey(item, "concurrentgunnermode")) {
                                             this.isEnableConcurrentGunnerMode = this.toBool(data);
                                          } else {
                                             boolean isValid6;
                                             if(!directive(item, "AddPartWeaponBay") && !directive(item, "AddPartSlideWeaponBay")) {
                                                if(!directiveKey(item, "addparthatch") && !directiveKey(item, "addpartslidehatch")) {
                                                   if(!directiveKey(item, "addpartcanopy") && !directiveKey(item, "addpartslidecanopy")) {
                                                      if(!directive(item, "AddPartLG") && !directive(item, "AddPartSlideRotLG") && !directive(item, "AddPartLGRev") && !directive(item, "AddPartLGHatch")) {
                                                         if(directive(item, "AddPartThrottle")) {
                                                            s = data.split("\\s*,\\s*");
                                                            checkArguments(s, 7, 10);
                                                            if(s.length >= 7) {
                                                               result2 = s.length >= 8?this.toFloat(s[7]):0.0F;
                                                               result3 = s.length >= 9?this.toFloat(s[8]):0.0F;
                                                               ry = s.length >= 10?this.toFloat(s[9]):0.0F;
                                                               MCH_BaseVehicleInfo.Throttle throttle = new MCH_BaseVehicleInfo.Throttle(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), this.toFloat(s[6]), "throttle" + this.partThrottle.size(), result2, result3, ry);
                                                               this.partThrottle.add(throttle);
                                                            }
                                                         } else if(directive(item, "AddPartRotation")) {
                                                            s = data.split("\\s*,\\s*");
                                                            checkArguments(s, 7, 8);
                                                            if(s.length >= 7) {
                                                               isValid5 = s.length >= 8?this.toBool(s[7]):true;
                                                               MCH_BaseVehicleInfo.RotPart rotPart = new MCH_BaseVehicleInfo.RotPart(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), this.toFloat(s[6]), isValid5, "rotpart" + this.partThrottle.size());
                                                               this.partRotPart.add(rotPart);
                                                            }
                                                         } else if(directiveKey(item, "addpartcamera")) {
                                                            s = data.split("\\s*,\\s*");
                                                            checkArguments(s, 3, 5);
                                                            if(s.length >= 3) {
                                                               isValid5 = s.length >= 4?this.toBool(s[3]):true;
                                                               boolean isValid7 = s.length >= 5?this.toBool(s[4]):false;
                                                               MCH_BaseVehicleInfo.Camera camera = new MCH_BaseVehicleInfo.Camera(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), 0.0F, -1.0F, 0.0F, "camera" + this.cameraList.size(), isValid5, isValid7);
                                                               this.cameraList.add(camera);
                                                            }
                                                         } else if(directive(item, "AddPartWheel")) {
                                                            s = this.splitParam(data);
                                                            checkArgument(s.length == 3 || s.length == 4 || s.length == 7 || s.length == 10,
                                                                  "Expected wheel position, optional angle, axis and pivot");
                                                            if(s.length >= 3) {
                                                               result2 = s.length >= 4?this.toFloat(s[3], -1800.0F, 1800.0F):0.0F;
                                                               result3 = s.length >= 7?this.toFloat(s[4]):0.0F;
                                                               ry = s.length >= 7?this.toFloat(s[5]):1.0F;
                                                               rz = s.length >= 7?this.toFloat(s[6]):0.0F;
                                                               result = s.length >= 10?this.toFloat(s[7]):this.toFloat(s[0]);
                                                               py = s.length >= 10?this.toFloat(s[8]):this.toFloat(s[1]);
                                                               pz = s.length >= 10?this.toFloat(s[9]):this.toFloat(s[2]);
                                                               this.partWheel.add(new MCH_BaseVehicleInfo.PartWheel(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), result3, ry, rz, result2, result, py, pz, "wheel" + this.partWheel.size()));
                                                               //TODO: define a boundingbox here
                                                            }
                                                         } else if(directive(item, "AddPartSteeringWheel")) {
                                                            s = this.splitParam(data);
                                                            checkArguments(s, 7, 7);
                                                            if(s.length >= 7) {
                                                               this.partSteeringWheel.add(new MCH_BaseVehicleInfo.PartWheel(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), this.toFloat(s[6]), "steering_wheel" + this.partSteeringWheel.size()));
                                                            }
                                                         } else if(directive(item, "AddTrackRoller")) {


                                                            //TODO: define a boundingbox here aswell
                                                            s = this.splitParam(data);
                                                            checkArguments(s, 3, 3);
                                                            if(s.length >= 3) {
                                                               //caused tracked vehicles to stop working :(
                                                               //todo fix
                                                               //wheelBoundingBox wheelBoundingBox = new wheelBoundingBox((double)this.toFloat(s[0]), (double)this.toFloat(s[1]), (double)this.toFloat(s[2]), this.toFloat(s[3]), 1, 1); //xyz, height, damagefactor, we need a new boundingbox type for this to work correctly
                                                               //this.partTrackRoller.size() is probably causing errors, removing for now
                                                               //this.wheelboundingbox.add(wheelBoundingBox);
                                                               //god will declare this to NOT WORK
                                                               //FUCK THIS GODDAMN MOD EVERY THING I DO DOES NOT WORK FOR LITERALLY NO REASON

                                                               this.partTrackRoller.add(new MCH_BaseVehicleInfo.TrackRoller(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), "track_roller" + this.partTrackRoller.size()));
                                                            }
                                                         } else if(directive(item, "AddCrawlerTrack")) {
                                                            this.partCrawlerTrack.add(this.createCrawlerTrack(data, "crawler_track" + this.partCrawlerTrack.size()));
                                                         } else if(directive(item, "PivotTurnThrottle")) {
                                                            this.pivotTurnThrottle = this.toFloat(data, 0.0F, 1.0F);
                                                         } else if(directive(item, "TrackRollerRot")) {
                                                            this.trackRollerRot = this.toFloat(data, -10000.0F, 10000.0F);
                                                         } else if(directive(item, "PartWheelRot")) {
                                                            this.partWheelRot = this.toFloat(data, -10000.0F, 10000.0F);
                                                         } else if(directiveKey(item, "camerazoom")) {
                                                            this.cameraZoom = this.toInt(data, 1, 10);
                                                         } else if(directive(item, "DefaultFreelook")) {
                                                            this.defaultFreelook = this.toBool(data);
                                                         } else if(directive(item, "BoundingBox")) {
                                                            s = data.split("\\s*,\\s*");
                                                            checkArguments(s, 5, 8);
                                                            if(s.length >= 5) {
                                                               float x = this.toFloat(s[0]);
                                                               float y = this.toFloat(s[1]);
                                                               float z = this.toFloat(s[2]);
                                                               float width = this.toFloat(s[3]);
                                                               float height = this.toFloat(s[4]);
                                                               MCH_BoundingBox boundingBox2;
                                                               if(s.length == 8) {
                                                                  boundingBox2 = new MCH_BoundingBox(x, y, z, width, height,
                                                                        this.toFloat(s[5]), this.toFloat(s[6]), this.toFloat(s[7]));
                                                               } else {
                                                                  float depth = s.length >= 7 ? this.toFloat(s[5]) : width;
                                                                  float factor = s.length >= 7 ? this.toFloat(s[6]) : (s.length == 6 ? this.toFloat(s[5]) : 1.0F);
                                                                  boundingBox2 = new MCH_BoundingBox(x, y, z, width, height, depth, factor);
                                                               }
                                                               this.extraBoundingBox.add(boundingBox2);
                                                               if(boundingBox2.boundingBox.maxY > (double)this.markerHeight) {
                                                                  this.markerHeight = (float)boundingBox2.boundingBox.maxY;
                                                               }

                                                               this.markerWidth = (float)Math.max((double)this.markerWidth, Math.abs(boundingBox2.boundingBox.maxX) / 2.0D);
                                                               this.markerWidth = (float)Math.max((double)this.markerWidth, Math.abs(boundingBox2.boundingBox.minX) / 2.0D);
                                                               this.markerWidth = (float)Math.max((double)this.markerWidth, Math.abs(boundingBox2.boundingBox.maxZ) / 2.0D);
                                                               this.markerWidth = (float)Math.max((double)this.markerWidth, Math.abs(boundingBox2.boundingBox.minZ) / 2.0D);
                                                               this.bbZmin = (float)Math.min((double)this.bbZmin, boundingBox2.boundingBox.minZ);
                                                               this.bbZmax = (float)Math.min((double)this.bbZmax, boundingBox2.boundingBox.maxZ);
                                                            }
                                                         } else if(directive(item, "RotorSpeed")) {
                                                            this.rotorSpeed = this.toFloat(data, -10000.0F, 10000.0F);
                                                            if((double)this.rotorSpeed > 0.01D) {
                                                               this.rotorSpeed = (float)((double)this.rotorSpeed - 0.01D);
                                                            }

                                                            if((double)this.rotorSpeed < -0.01D) {
                                                               this.rotorSpeed = (float)((double)this.rotorSpeed + 0.01D);
                                                            }
                                                         } else if(directive(item, "OnGroundPitchFactor")) {
                                                            this.onGroundPitchFactor = this.toFloat(data, 0.0F, 180.0F);
                                                         } else if(directive(item, "OnGroundRollFactor")) {
                                                            this.onGroundRollFactor = this.toFloat(data, 0.0F, 180.0F);
                                                         }
                                                      } else {
                                                         s = data.split("\\s*,\\s*");
                                                         checkArgument(directive(item, "AddPartSlideRotLG") ? s.length == 9 || s.length == 10
                                                               : s.length == 6 || s.length == 7 || s.length == 10 || s.length == 11,
                                                               "Expected complete landing gear axis and pivot");
                                                         MCH_BaseVehicleInfo.LandingGear landingGear2;
                                                         if(!directive(item, "AddPartSlideRotLG") && s.length >= 6) {
                                                            result2 = s.length >= 7?this.toFloat(s[6], -180.0F, 180.0F):90.0F;
                                                            result2 /= 90.0F;
                                                            landingGear2 = new MCH_BaseVehicleInfo.LandingGear(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), "lg" + this.landingGear.size(), result2, directive(item, "AddPartLgRev"), directive(item, "AddPartLGHatch"));
                                                            if(s.length >= 8) {
                                                               landingGear2.enableRot2 = true;
                                                               landingGear2.maxRotFactor2 = s.length >= 11?this.toFloat(s[10], -180.0F, 180.0F):90.0F;
                                                               landingGear2.maxRotFactor2 /= 90.0F;
                                                               landingGear2.rot2 = Vec3.createVectorHelper((double)this.toFloat(s[7]), (double)this.toFloat(s[8]), (double)this.toFloat(s[9]));
                                                            }

                                                            this.landingGear.add(landingGear2);
                                                         }

                                                         if(directive(item, "AddPartSlideRotLG") && s.length >= 9) {
                                                            result2 = s.length >= 10?this.toFloat(s[9], -180.0F, 180.0F):90.0F;
                                                            result2 /= 90.0F;
                                                            landingGear2 = new MCH_BaseVehicleInfo.LandingGear(this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), this.toFloat(s[6]), this.toFloat(s[7]), this.toFloat(s[8]), "lg" + this.landingGear.size(), result2, false, false);
                                                            landingGear2.slide = Vec3.createVectorHelper((double)this.toFloat(s[0]), (double)this.toFloat(s[1]), (double)this.toFloat(s[2]));
                                                            this.landingGear.add(landingGear2);
                                                         }
                                                      }
                                                   } else {
                                                      s = data.split("\\s*,\\s*");
                                                      isValid5 = directiveKey(item, "addpartslidecanopy");
                                                      checkArguments(s, isValid5 ? 3 : 6, isValid5 ? 3 : 7);
                                                      index = this.canopyList.size();
                                                      if(index > 0) {
                                                         --index;
                                                      }

                                                      MCH_BaseVehicleInfo.Canopy canopy;
                                                      if(isValid5) {
                                                         if(s.length >= 3) {
                                                            canopy = new MCH_BaseVehicleInfo.Canopy(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), 0.0F, 0.0F, 0.0F, 90.0F, "canopy" + index, isValid5);
                                                            this.canopyList.add(canopy);
                                                            if(index == 0) {
                                                               canopy = new MCH_BaseVehicleInfo.Canopy(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), 0.0F, 0.0F, 0.0F, 90.0F, "canopy", isValid5);
                                                               this.canopyList.add(canopy);
                                                            }
                                                         }
                                                      } else if(s.length >= 6) {
                                                         result3 = s.length >= 7?this.toFloat(s[6], -180.0F, 180.0F):90.0F;
                                                         result3 /= 90.0F;
                                                         canopy = new MCH_BaseVehicleInfo.Canopy(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), result3, "canopy" + index, isValid5);
                                                         this.canopyList.add(canopy);
                                                         if(index == 0) {
                                                            canopy = new MCH_BaseVehicleInfo.Canopy(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), result3, "canopy", isValid5);
                                                            this.canopyList.add(canopy);
                                                         }
                                                      }
                                                   }
                                                } else {
                                                   isValid6 = directiveKey(item, "addpartslidehatch");
                                                   text = data.split("\\s*,\\s*");
                                                   checkArguments(text, isValid6 ? 3 : 6, isValid6 ? 3 : 7);
                                                   direction = null;
                                                   MCH_BaseVehicleInfo.Hatch hatch;
                                                   if(isValid6) {
                                                      if(text.length >= 3) {
                                                         hatch = new MCH_BaseVehicleInfo.Hatch(this.toFloat(text[0]), this.toFloat(text[1]), this.toFloat(text[2]), 0.0F, 0.0F, 0.0F, 90.0F, "hatch" + this.hatchList.size(), isValid6);
                                                         this.hatchList.add(hatch);
                                                      }
                                                   } else if(text.length >= 6) {
                                                      ry = text.length >= 7?this.toFloat(text[6], -180.0F, 180.0F):90.0F;
                                                      hatch = new MCH_BaseVehicleInfo.Hatch(this.toFloat(text[0]), this.toFloat(text[1]), this.toFloat(text[2]), this.toFloat(text[3]), this.toFloat(text[4]), this.toFloat(text[5]), ry, "hatch" + this.hatchList.size(), isValid6);
                                                      this.hatchList.add(hatch);
                                                   }
                                                }
                                             } else {
                                                isValid6 = directive(item, "AddPartSlideWeaponBay");
                                                text = data.split("\\s*,\\s*");
                                                checkArguments(text, isValid6 ? 4 : 7, isValid6 ? 4 : 8);
                                                direction = null;
                                                MCH_BaseVehicleInfo.WeaponBay weaponBay;
                                                if(isValid6) {
                                                   if(text.length >= 4) {
                                                      weaponBay = new MCH_BaseVehicleInfo.WeaponBay(text[0].trim().toLowerCase(), this.toFloat(text[1]), this.toFloat(text[2]), this.toFloat(text[3]), 0.0F, 0.0F, 0.0F, 90.0F, "wb" + this.partWeaponBay.size(), isValid6);
                                                      this.partWeaponBay.add(weaponBay);
                                                   }
                                                } else if(text.length >= 7) {
                                                   ry = text.length >= 8?this.toFloat(text[7], -180.0F, 180.0F):90.0F;
                                                   weaponBay = new MCH_BaseVehicleInfo.WeaponBay(text[0].trim().toLowerCase(), this.toFloat(text[1]), this.toFloat(text[2]), this.toFloat(text[3]), this.toFloat(text[4]), this.toFloat(text[5]), this.toFloat(text[6]), ry / 90.0F, "wb" + this.partWeaponBay.size(), isValid6);
                                                   this.partWeaponBay.add(weaponBay);
                                                }
                                             }
                                          }
                                       } else {
                                          this.isShapedRecipe = directiveKey(item, "addrecipe");
                                          this.recipeString.add(data);
                                       }
                                    } else {
                                       s = data.split("\\s*,\\s*");
                                       boolean rotating = directive(item, "AddPartRotWeapon") || directive(item, "AddPartTurretRotWeapon");
                                       checkArguments(s, 7, rotating ? 10 : 8);
                                       checkArgument(!rotating || s.length == 7 || s.length == 10, "Expected complete rotation axis");
                                       if(s.length >= 7) {
                                          result2 = 0.0F;
                                          result3 = 0.0F;
                                          ry = 0.0F;
                                          rz = 0.0F;
                                          isValid3 = rotating;
                                          isValid = directive(item, "AddPartWeaponMissile");
                                          isValid4 = directive(item, "AddPartTurretWeapon") || directive(item, "AddPartTurretRotWeapon");
                                          if(isValid3) {
                                             result2 = s.length >= 10?this.toFloat(s[7]):0.0F;
                                             result3 = s.length >= 10?this.toFloat(s[8]):0.0F;
                                             ry = s.length >= 10?this.toFloat(s[9]):-1.0F;
                                          } else {
                                             rz = s.length >= 8?this.toFloat(s[7]):0.0F;
                                          }

                                          MCH_BaseVehicleInfo.PartWeapon partWeapon2 = new MCH_BaseVehicleInfo.PartWeapon(this.splitParamSlash(s[0].toLowerCase().trim()), isValid3, isValid, this.toBool(s[1]), this.toBool(s[2]), this.toBool(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), this.toFloat(s[6]), "weapon" + this.partWeapon.size(), result2, result3, ry, rz, isValid4);
                                          this.lastWeaponPart = partWeapon2;
                                          this.partWeapon.add(partWeapon2);
                                       }
                                    }
                                 } else {
                                    s = data.trim().split("\\s*,\\s*");
                                    String breechId = null;
                                    String last = s[s.length - 1];
                                    if(s.length > 1 && last.regionMatches(true, 0, "breech=", 0, "breech=".length())) {
                                       breechId = MCH_VehicleComponent.parseId(last.substring("breech=".length()).trim());
                                       s = Arrays.copyOf(s, s.length - 1);
                                    }
                                    String token = s[0].toLowerCase(Locale.ROOT);
                                    int station = token.indexOf('@');
                                    if(station >= 0 && this.hasWeaponDefinition(token)) station = -1;
                                    String weaponType = station < 0 ? token : token.substring(0, station);
                                    checkArguments(s, 4, 19);
                                    checkArgument(s.length <= 13 || s.length == 16 || s.length == 19, "Expected complete muzzle pivot triples");
                                    checkArgument(station < 0 || station + 1 < token.length(), "Missing station after @");
                                    if(s.length < 4 || !this.hasWeaponDefinition(weaponType)) {
                                       this.ignoreInvalidWeaponMount(item, data);
                                    } else {
                                       result3 = s.length >= 5?this.toFloat(s[4]):0.0F;
                                       ry = s.length >= 6?this.toFloat(s[5]):0.0F;
                                       isValid2 = s.length >= 7?this.toBool(s[6]):true;
                                       px = s.length >= 8?this.toInt(s[7], 1, this.getInfo_MaxSeatNum()) - 1:0;
                                       if(px <= 0) {
                                          isValid2 = true;
                                       }

                                       py = s.length >= 9?this.toFloat(s[8]):0.0F;
                                       py = MathHelper.wrapAngleTo180_float(py);
                                       pz = s.length >= 10?this.toFloat(s[9]):0.0F;
                                       w = s.length >= 11?this.toFloat(s[10]):0.0F;
                                       float result4 = s.length >= 12?this.toFloat(s[11]):0.0F;
                                       float result5 = s.length >= 13?this.toFloat(s[12]):0.0F;
                                       boolean sharedTurret = directive(item, "AddTurretWeapon");
                                       // Bare legacy forward rows sometimes carry unused triples. An oriented
                                       // mount or a complete pair of pivots can use them without renaming its station.
                                       Vec3 muzzlePivot = (station >= 0 || sharedTurret || py != 0.0F || s.length == 19)
                                             && s.length >= 16 ? this.toVec3(s[13], s[14], s[15]) : null;
                                       Vec3 muzzlePitchPivot = muzzlePivot != null && s.length >= 19 ? this.toVec3(s[16], s[17], s[18]) : muzzlePivot;
                                       MCH_BaseVehicleInfo.Weapon e = new MCH_BaseVehicleInfo.Weapon(this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), result3, ry, isValid2, px, py, pz, w, result4, result5, sharedTurret, muzzlePivot, muzzlePitchPivot, breechId);
                                       if(token.compareTo(this.lastWeaponType) != 0) {
                                          this.weaponSetList.add(new MCH_BaseVehicleInfo.WeaponSet(weaponType, token));
                                          ++this.lastWeaponIndex;
                                          this.lastWeaponType = token;
                                       }

                                       ((MCH_BaseVehicleInfo.WeaponSet)this.weaponSetList.get(this.lastWeaponIndex)).weapons.add(e);
                                    }
                                 }
                              }
                           } else {
                              if(this.seatList.size() + this.entityRackList.size() >= this.getInfo_MaxSeatNum()) {
                                 return;
                              }

                              s = this.splitParam(data);
                              checkArguments(s, 3, directive(item, "AddSeat") ? 4 : 10);
                              checkArgument(directive(item, "AddSeat") || s.length == 3 || s.length >= 6 && s.length != 8,
                                    "Expected complete camera coordinates and angle pair");
                              if(s.length < 3) {
                                 return;
                              }

                              direction = this.toVec3(s[0], s[1], s[2]);
                              MCH_SeatInfo seatInfo;
                              if(directive(item, "AddSeat")) {
                                 boolean isValid8 = s.length >= 4?this.toBool(s[3]):false;
                                 seatInfo = new MCH_SeatInfo(direction, isValid8);
                                 this.seatList.add(seatInfo);
                              } else {
                                 if(s.length >= 6) {
                                    MCH_BaseVehicleInfo.CameraPosition cameraPosition2 = new MCH_BaseVehicleInfo.CameraPosition(this.toVec3(s[3], s[4], s[5]));
                                    isValid2 = s.length >= 7?this.toBool(s[6]):false;
                                    if(directive(item, "AddGunnerSeat")) {
                                       if(s.length >= 9) {
                                          result = this.toFloat(s[7], -90.0F, 90.0F);
                                          py = this.toFloat(s[8], -90.0F, 90.0F);
                                          if(result > py) {
                                             pz = result;
                                             result = py;
                                             py = pz;
                                          }

                                          isValid4 = s.length >= 10?this.toBool(s[9]):false;
                                          seatInfo = new MCH_SeatInfo(direction, true, cameraPosition2, true, isValid2, false, 0.0F, 0.0F, result, py, isValid4);
                                       } else {
                                          seatInfo = new MCH_SeatInfo(direction, true, cameraPosition2, true, isValid2, false, 0.0F, 0.0F, false);
                                       }
                                    } else {
                                       isValid3 = s.length >= 9;
                                       py = isValid3?this.toFloat(s[7]):0.0F;
                                       pz = isValid3?this.toFloat(s[8]):0.0F;
                                       boolean isValid9 = s.length >= 10?this.toBool(s[9]):false;
                                       seatInfo = new MCH_SeatInfo(direction, true, cameraPosition2, true, isValid2, isValid3, py, pz, isValid9);
                                    }
                                 } else {
                                    seatInfo = new MCH_SeatInfo(direction, true, new MCH_BaseVehicleInfo.CameraPosition(), false, false, false, 0.0F, 0.0F, false);
                                 }

                                 this.seatList.add(seatInfo);
                              }
                           }
                        }
                     }
                  }
               } else {
                  s = this.splitParam(data);
                  checkArguments(s, 7, 10);
                  if(s.length >= 7) {
                     df = this.toVec3(s[0], s[1], s[2]);
                     c = this.hex2dec(s[3]);
                     index = this.hex2dec(s[4]);
                     rz = this.toFloat(s[5]);
                     result = this.toFloat(s[6]);
                     py = s.length >= 8?this.toFloat(s[7]):0.0F;
                     pz = s.length >= 9?this.toFloat(s[8]):0.0F;
                     w = s.length >= 10?this.toFloat(s[9]):0.0F;
                     boolean mnp = !directive(item, "AddSearchLight");
                     boolean mxp = directive(item, "AddSteeringSearchLight");
                     boolean brakeLight = directive(item, "AddBrakeLight");
                     this.searchLights.add(new MCH_BaseVehicleInfo.SearchLight(df, c, index, rz, result, mnp, py, pz, mxp, w, brakeLight));
                  }
               }
            }
         }
      }

   }

   public MCH_BaseVehicleInfo.CrawlerTrack createCrawlerTrack(String data, String name) {
      String[] s = this.splitParam(data);
      String[] steering = s.length > 3 ? this.splitParamSlash(s[s.length - 1]) : new String[0];
      boolean steers = steering.length == 5 && "steer".equalsIgnoreCase(steering[0]);
      int PC = s.length - 3 - (steers ? 1 : 0);
      boolean REV = this.toBool(s[0]);
      float LEN = this.toFloat(s[1], 0.001F, 1000.0F) * 0.9F;
      float Z = this.toFloat(s[2]);
      checkArgument(PC >= 4, "Expected at least four crawler track points");
      if(PC < 4) {
         return null;
      } else {
         double[] cx = new double[PC];
         double[] cy = new double[PC];

         for(int lp = 0; lp < PC; ++lp) {
            int dist = !REV?lp:PC - lp - 1;
            String[] xy = this.splitParamSlash(s[3 + dist]);
            checkArguments(xy, 2, 2);
            cx[lp] = (double)this.toFloat(xy[0]);
            cy[lp] = (double)this.toFloat(xy[1]);
         }

         ArrayList arrayList = new ArrayList();
         arrayList.add(new MCH_BaseVehicleInfo.CrawlerTrackPrm((float)cx[0], (float)cy[0]));
         double distance = 0.0D;

         int c;
         for(c = 0; c < PC; ++c) {
            double pp = cx[(c + 1) % PC] - cx[c];
            double np = cy[(c + 1) % PC] - cy[c];
            distance += Math.sqrt(pp * pp + np * np);
            double nr = distance;

            for(int nnr = 1; distance >= (double)LEN; ++nnr) {
               arrayList.add(new MCH_BaseVehicleInfo.CrawlerTrackPrm((float)(cx[c] + pp * ((double)(LEN * (float)nnr) / nr)), (float)(cy[c] + np * ((double)(LEN * (float)nnr) / nr))));
               distance -= (double)LEN;
            }
         }

         for(c = 0; c < arrayList.size(); ++c) {
            MCH_BaseVehicleInfo.CrawlerTrackPrm crawlerTrackPrm = (MCH_BaseVehicleInfo.CrawlerTrackPrm)arrayList.get((c + arrayList.size() - 1) % arrayList.size());
            MCH_BaseVehicleInfo.CrawlerTrackPrm cp = (MCH_BaseVehicleInfo.CrawlerTrackPrm)arrayList.get(c);
            MCH_BaseVehicleInfo.CrawlerTrackPrm crawlerTrackPrm2 = (MCH_BaseVehicleInfo.CrawlerTrackPrm)arrayList.get((c + 1) % arrayList.size());
            float pr = (float)(Math.atan2((double)(crawlerTrackPrm.x - cp.x), (double)(crawlerTrackPrm.y - cp.y)) * 180.0D / 3.141592653589793D);
            float result = (float)(Math.atan2((double)(crawlerTrackPrm2.x - cp.x), (double)(crawlerTrackPrm2.y - cp.y)) * 180.0D / 3.141592653589793D);
            float ppr = (pr + 360.0F) % 360.0F;
            float result2 = result + 180.0F;
            if(((double)result2 < (double)ppr - 0.3D || (double)result2 > (double)ppr + 0.3D) && result2 - ppr < 100.0F && result2 - ppr > -100.0F) {
               result2 = (result2 + ppr) / 2.0F;
            }

            cp.r = result2;
         }

         MCH_BaseVehicleInfo.CrawlerTrack crawlerTrack = new MCH_BaseVehicleInfo.CrawlerTrack(name);
         crawlerTrack.len = LEN;
         crawlerTrack.cx = cx;
         crawlerTrack.cy = cy;
         crawlerTrack.lp = arrayList;
         crawlerTrack.z = Z;
         crawlerTrack.side = Z >= 0.0F?1:0;
         if (steers) {
            crawlerTrack.steeringPivot = this.toVec3(steering[1], steering[2], steering[3]);
            crawlerTrack.steeringAngle = this.toFloat(steering[4], -60, 60);
         }
         return crawlerTrack;
      }
   }

   public String getTextureName() {
      String s = (String)this.textureNameList.get(this.textureCount);
      this.textureCount = (this.textureCount + 1) % this.textureNameList.size();
      return s;
   }

   public List<String> getConfiguredTextures() {
      return Collections.unmodifiableList(this.textureNameList);
   }

   public String getNextTextureName(String base) {
      if(this.textureNameList.size() >= 2) {
         for(int i = 0; i < this.textureNameList.size(); ++i) {
            String s = (String)this.textureNameList.get(i);
            if(s.equalsIgnoreCase(base)) {
               i = (i + 1) % this.textureNameList.size();
               return (String)this.textureNameList.get(i);
            }
         }
      }

      return base;
   }

   public void preReload() {
      this.textureNameList.clear();
      this.textureNameList.add(this.name);
      this.cameraList.clear();
      this.cameraPosition.clear();
      this.canopyList.clear();
      this.flare = new MCH_BaseVehicleInfo.Flare();
      this.hatchList.clear();
      this.hudList.clear();
      this.landingGear.clear();
      this.particleSplashs.clear();
      this.searchLights.clear();
      this.partThrottle.clear();
      this.partRotPart.clear();
      this.partCrawlerTrack.clear();
      this.partTrackRoller.clear();
      this.partWheel.clear();
      this.partSteeringWheel.clear();
      this.lightHatchList.clear();
      this.partWeapon.clear();
      this.partWeaponBay.clear();
      this.repellingHooks.clear();
      this.rideRacks.clear();
      this.seatList.clear();
      this.exclusionSeatList.clear();
      this.entityRackList.clear();
      this.extraBoundingBox.clear();
      this.componentDefinitions.clear();
      this.ammoRackStorage.clear();
      this.protectedAmmoCompartments.clear();
      this.reactiveArmor.clear();
      this.reactiveArmorModels.clear();
      this.reactiveArmorByAssembly = Collections.emptyMap();
      this.workshopAttachments.clear();
      this.factoryWorkshopAttachment = MCH_MilitaryAttachment.BARE;
      this.opticViews.clear();
      this.componentBoxes.clear();
      this.turretBoxes.clear();
      this.wheelboundingbox.clear();
      this.weaponSetList.clear();
      this.lastWeaponIndex = -1;
      this.lastWeaponType = "";
      this.lastWeaponPart = null;
      this.wheels.clear();
      this.unmountPosition = null;

   }

   public static String[] getCannotReloadItem() {
      return new String[]{"DisplayName", "AddDisplayName", "ItemID", "AddRecipe", "AddShapelessRecipe", "InventorySize", "Sound", "UAV", "SmallUAV", "NewUAV", "NewSmallUAV", "TargetDrone", "Category"};
   }

   public boolean canReloadItem(String item) {
      String[] ignoreItems = getCannotReloadItem();
      String[] iteratedValues = ignoreItems;
      int iteratedValueCount = ignoreItems.length;

      for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
         String s = iteratedValues[iteratedValueIndex];
         if(s.equalsIgnoreCase(item)) {
            return false;
         }
      }

      return true;
   }

   public boolean haveChaff() {
      return this.chaff != null;
   }

   public boolean haveMaintenance() {
      return this.maintenance != null;
   }

   public boolean haveAPS() {
      return this.aps != null;
   }

   public class RotPart extends MCH_BaseVehicleInfo.DrawnPart {

      public final float rotSpeed;
      public final boolean rotAlways;


      public RotPart(float px, float py, float pz, float rx, float ry, float rz, float mr, boolean a, String name) {
         super(px, py, pz, rx, ry, rz, name);
         this.rotSpeed = mr;
         this.rotAlways = a;
      }
   }

   public class Hatch extends MCH_BaseVehicleInfo.DrawnPart {

      public final float maxRotFactor;
      public final float maxRot;
      public final boolean isSlide;


      public Hatch(float px, float py, float pz, float rx, float ry, float rz, float mr, String name, boolean slide) {
         super(px, py, pz, rx, ry, rz, name);
         this.maxRot = mr;
         this.maxRotFactor = this.maxRot / 90.0F;
         this.isSlide = slide;
      }
   }

   public class TrackRoller extends MCH_BaseVehicleInfo.DrawnPart {

      final int side;


      public TrackRoller(float px, float py, float pz, String name) {
         super(px, py, pz, 0.0F, 0.0F, 0.0F, name);
         this.side = px >= 0.0F?1:0;
      }
   }

   public class LandingGear extends MCH_BaseVehicleInfo.DrawnPart {

      public Vec3 slide = null;
      public final float maxRotFactor;
      public boolean enableRot2;
      public Vec3 rot2;
      public float maxRotFactor2;
      public final boolean reverse;
      public final boolean hatch;


      public LandingGear(float x, float y, float z, float rx, float ry, float rz, String model, float maxRotF, boolean rev, boolean isHatch) {
         super(x, y, z, rx, ry, rz, model);
         this.maxRotFactor = maxRotF;
         this.enableRot2 = false;
         this.rot2 = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
         this.maxRotFactor2 = 0.0F;
         this.reverse = rev;
         this.hatch = isHatch;
      }
   }

   public class PartWeaponChild extends MCH_BaseVehicleInfo.DrawnPart {

      public final String[] name;
      public final boolean yaw;
      public final boolean pitch;
      public final float recoilBuf;


      public PartWeaponChild(String[] name, boolean y, boolean p, float px, float py, float pz, String modelName, float rx, float ry, float rz, float rb) {
         super(px, py, pz, rx, ry, rz, modelName);
         this.name = name;
         this.yaw = y;
         this.pitch = p;
         this.recoilBuf = rb;
      }
   }

   public class Canopy extends MCH_BaseVehicleInfo.DrawnPart {

      public final float maxRotFactor;
      public final boolean isSlide;


      public Canopy(float px, float py, float pz, float rx, float ry, float rz, float mr, String name, boolean slide) {
         super(px, py, pz, rx, ry, rz, name);
         this.maxRotFactor = mr;
         this.isSlide = slide;
      }
   }

   public class SearchLight {

      public final int colorStart;
      public final int colorEnd;
      public final Vec3 pos;
      public final float height;
      public final float width;
      public final float angle;
      public final boolean fixDir;
      public final float yaw;
      public final float pitch;
      public final boolean steering;
      public final float stRot;
      public final boolean brakeLight;


      public SearchLight(Vec3 pos, int cs, int ce, float h, float w, boolean fix, float y, float p, boolean st, float stRot, boolean brakeLight) {
         this.colorStart = cs;
         this.colorEnd = ce;
         this.pos = pos;
         this.height = h;
         this.width = w;
         this.angle = (float)(Math.atan2((double)(w / 2.0F), (double)h) * 180.0D / 3.141592653589793D);
         this.fixDir = fix;
         this.steering = st;
         this.yaw = y;
         this.pitch = p;
         this.stRot = stRot;
         this.brakeLight = brakeLight;
      }
   }

   public class DrawnPart {

      public final Vec3 pos;
      public final Vec3 rot;
      public final String modelName;
      public IModelCustom model;


      public DrawnPart(float px, float py, float pz, float rx, float ry, float rz, String name) {
         this.pos = Vec3.createVectorHelper((double)px, (double)py, (double)pz);
         this.rot = Vec3.createVectorHelper((double)rx, (double)ry, (double)rz);
         this.modelName = name;
         this.model = null;
      }
   }

   public class Throttle extends MCH_BaseVehicleInfo.DrawnPart {

      public final Vec3 slide;
      public final float rot2;


      public Throttle(float px, float py, float pz, float rx, float ry, float rz, float rot, String name, float px2, float py2, float pz2) {
         super(px, py, pz, rx, ry, rz, name);
         this.rot2 = rot;
         this.slide = Vec3.createVectorHelper((double)px2, (double)py2, (double)pz2);
      }
   }

   public class PartWeapon extends MCH_BaseVehicleInfo.DrawnPart {

      public final String[] name;
      public final boolean rotBarrel;
      public final boolean isMissile;
      public final boolean hideGM;
      public final boolean yaw;
      public final boolean pitch;
      public final float recoilBuf;
      public List child;
      public final boolean turret;


      public PartWeapon(String[] name, boolean rotBrl, boolean missile, boolean hgm, boolean y, boolean p, float px, float py, float pz, String modelName, float rx, float ry, float rz, float rb, boolean turret) {
         super(px, py, pz, rx, ry, rz, modelName);
         this.name = name;
         this.rotBarrel = rotBrl;
         this.isMissile = missile;
         this.hideGM = hgm;
         this.yaw = y;
         this.pitch = p;
         this.recoilBuf = rb;
         this.child = new ArrayList();
         this.turret = turret;
      }
   }

   public class PartWheel extends MCH_BaseVehicleInfo.DrawnPart {

      final float rotDir;
      final Vec3 pos2;


      public PartWheel(float px, float py, float pz, float rx, float ry, float rz, float rd, float px2, float py2, float pz2, String name) {
         super(px, py, pz, rx, ry, rz, name);
         this.rotDir = rd;
         this.pos2 = Vec3.createVectorHelper((double)px2, (double)py2, (double)pz2);
      }

      public PartWheel(float px, float py, float pz, float rx, float ry, float rz, float rd, String name) {
         this(px, py, pz, rx, ry, rz, rd, px, py, pz, name);
      }

      //public AxisAlignedBB getBoundingBox() {
      //   // Define a bounding box around pos2
      //   float size = 0.5F; // Adjust size to match wheel dimensions
      //   return AxisAlignedBB.getBoundingBox(
      //           pos2.xCoord - size, pos2.yCoord - size, pos2.zCoord - size,
      //           pos2.xCoord + size, pos2.yCoord + size, pos2.zCoord + size
      //   );
      //}

   }

   public class Camera extends MCH_BaseVehicleInfo.DrawnPart {

      public final boolean yawSync;
      public final boolean pitchSync;


      public Camera(float px, float py, float pz, float rx, float ry, float rz, String name, boolean ys, boolean ps) {
         super(px, py, pz, rx, ry, rz, name);
         this.yawSync = ys;
         this.pitchSync = ps;
      }
   }

   public class Weapon {

      public final Vec3 pos;
      public final float yaw;
      public final float pitch;
      public final boolean canUsePilot;
      public final int seatID;
      public final float defaultYaw;
      public final float minYaw;
      public final float maxYaw;
      public final float minPitch;
      public final float maxPitch;
      public final boolean turret;
      public final Vec3 muzzlePivot;
      public final Vec3 muzzlePitchPivot;
      public final String breechId;

      public boolean usesMountFrame() {
         return this.defaultYaw != 0.0F || this.muzzlePitchPivot != this.muzzlePivot;
      }


      public Weapon(float x, float y, float z, float yaw, float pitch, boolean canPilot, int seatId, float defy, float mny, float mxy, float mnp, float mxp, boolean turret) {
         this(x, y, z, yaw, pitch, canPilot, seatId, defy, mny, mxy, mnp, mxp, turret, null);
      }

      public Weapon(float x, float y, float z, float yaw, float pitch, boolean canPirot, int seatId, float defy, float mny, float mxy, float mnp, float mxp, boolean turret, Vec3 muzzlePivot) {
         this(x, y, z, yaw, pitch, canPirot, seatId, defy, mny, mxy, mnp, mxp, turret, muzzlePivot, muzzlePivot, null);
      }

      private Weapon(float x, float y, float z, float yaw, float pitch, boolean canPirot, int seatId, float defy, float mny, float mxy, float mnp, float mxp, boolean turret, Vec3 muzzlePivot, Vec3 muzzlePitchPivot, String breechId) {
         this.pos = Vec3.createVectorHelper((double)x, (double)y, (double)z);
         this.yaw = yaw;
         this.pitch = pitch;
         this.canUsePilot = canPirot;
         this.seatID = seatId;
         this.defaultYaw = defy;
         this.minYaw = mny;
         this.maxYaw = mxy;
         this.minPitch = mnp;
         this.maxPitch = mxp;
         this.turret = turret;
         this.muzzlePivot = muzzlePivot;
         this.muzzlePitchPivot = muzzlePitchPivot;
         this.breechId = breechId;
      }
   }

   public class WeaponSet {

      public final String type;
      public final String name;
      public ArrayList weapons;


      public WeaponSet(String type) {
         this(type, type);
      }

      public WeaponSet(String type, String name) {
         this.type = type;
         this.name = name;
         this.weapons = new ArrayList();
      }
   }

   public class RepellingHook {

      final Vec3 pos;
      final int interval;


      public RepellingHook(Vec3 pos, int inv) {
         this.pos = pos;
         this.interval = inv;
      }
   }

   public class Wheel {

      public final float size;
      public final Vec3 pos;


      public Wheel(Vec3 v, float sz) {
         this.pos = v;
         this.size = sz;
      }

      public Wheel(Vec3 v) {
         this(v, 1.0F);
      }
   }

   public class Flare {

      public int[] types = new int[0];
      public Vec3 pos = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);


   }

   public class Chaff {

      public Vec3 pos = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);

   }

   public class Maintenance {

   }

   public class APS {

   }

   public class RideRack {

      public final String name;
      public final int rackID;


      public RideRack(String n, int id) {
         this.name = n;
         this.rackID = id;
      }
   }

   public class CameraPosition {

      public final Vec3 pos;
      public final boolean fixRot;
      public final boolean hullRelative;
      public final float yaw;
      public final float pitch;


      public CameraPosition(Vec3 vec3, boolean fixRot, float yaw, float pitch) {
         this(vec3, fixRot, yaw, pitch, false);
      }

      public CameraPosition(Vec3 vec3, boolean fixRot, float yaw, float pitch, boolean hullRelative) {
         this.pos = vec3;
         this.fixRot = fixRot;
         this.hullRelative = hullRelative;
         this.yaw = yaw;
         this.pitch = pitch;
      }

      public CameraPosition(Vec3 vec3) {
         this(vec3, false, 0.0F, 0.0F);
      }

      public CameraPosition() {
         this(Vec3.createVectorHelper(0.0D, 0.0D, 0.0D));
      }
   }

   public class WeaponBay extends MCH_BaseVehicleInfo.DrawnPart {

      public final float maxRotFactor;
      public final boolean isSlide;
      private final String weaponName;
      public Integer[] weaponIds;


      public WeaponBay(String wn, float px, float py, float pz, float rx, float ry, float rz, float mr, String name, boolean slide) {
         super(px, py, pz, rx, ry, rz, name);
         this.maxRotFactor = mr;
         this.isSlide = slide;
         this.weaponName = wn;
         this.weaponIds = new Integer[0];
      }
   }

   public class ParticleSplash {

      public final int num;
      public final float acceleration;
      public final float size;
      public final Vec3 pos;
      public final int age;
      public final float motionY;
      public final float gravity;


      public ParticleSplash(Vec3 v, int nm, float siz, float acc, int ag, float my, float gr) {
         this.num = nm;
         this.pos = v;
         this.size = siz;
         this.acceleration = acc;
         this.age = ag;
         this.motionY = my;
         this.gravity = gr;
      }
   }

   public class CrawlerTrack extends MCH_BaseVehicleInfo.DrawnPart {

      public Vec3 steeringPivot;
      public float steeringAngle;
      public float len = 0.35F;
      public double[] cx;
      public double[] cy;
      public List lp;
      public float z;
      public int side;


      public CrawlerTrack(String name) {
         super(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, name);
      }
   }

   public class CrawlerTrackPrm {

      float x;
      float y;
      float nx;
      float ny;
      float r;


      public CrawlerTrackPrm(float x, float y) {
         this.x = x;
         this.y = y;
      }
   }
}
