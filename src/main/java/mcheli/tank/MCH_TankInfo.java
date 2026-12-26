package mcheli.tank;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Config;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_BoundingBox;
import mcheli.aircraft.MCH_VehicleComponent;
import mcheli.tank.MCH_ItemTank;
import net.minecraft.item.Item;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.model.IModelCustom;

public class MCH_TankInfo extends MCH_BaseVehicleInfo {
   public float workshopWheelFace;
   public boolean workshopAllTerrain;
   public String[] workshopBodyGroups = new String[0];

   public boolean hasCivilianWorkshop() {
      return this.workshopWheelFace > 0 && "C".equals(this.category) && this.civilianCarDrivetrain
            && this.civilianCarGrip && !this.semiTrailer.trailer && this.driveType != null
            && this.getSteeringType() == MCH_GroundSteering.Type.WHEELED
            && this.suspensionTireRadius > 0 && this.suspensionSpring > 0 && this.partWheel.size() == 4;
   }

   public MCH_ItemTank item = null;
   private MCH_ConstructionDefinition.Builder constructionBuilder;
   MCH_ConstructionDefinition construction;
   MCH_SemiTrailer.Definition semiTrailer = new MCH_SemiTrailer.Definition();
   public boolean useLodModel;
   public String sharedModelName;
   @SideOnly(Side.CLIENT)
   public IModelCustom lodModel;
   public int weightType = 0;
   public float weightedCenterZ = 0.0F;
   public int trackMaxHP = 100;
   private boolean hasLegacyTrackMaxHP;
   private int trackArmorThickness;
   private final List<MCH_BoundingBox> legacyTrackBoxes = new ArrayList<>();
   final Map<String, MCH_GroundPowertrain.Definition> groundEngines = new LinkedHashMap<>();
   private final Map<String, MCH_GroundPowertrain.Thermal> engineThermal = new LinkedHashMap<>();
   final Set<String> engineRadiators = new LinkedHashSet<>();
   String mowerEngine;
   private final double[] trackCenterX = new double[2];
   private MCH_GroundSteering.Type steeringType;
   float steeringHingeZ;
   float steeringHingeAngle = 35.0F;
   boolean steeringHingeRear;
   private String steeringHingeJoint;
   private double steeringGauge = 3.0D;
   private double steeringWheelbase = 4.0D;
   private final float[] crawlerLinkSpacing = {1, 1};
   double trackQueryRadius;
   public boolean enableTurretPop = false;

   public MCH_BaseVehicleInfo.PartWeapon getTurretPopRoot() {
      return this.enableTurretPop ? this.getTurretBoxPart("turret:weapon0") : null;
   }
   public boolean civilianCarGrip = false;
   public boolean civilianCarDrivetrain = false;
   public float carThrottleResponse = 0.25F;
   public float carIdleRpm = 800.0F;
   public float carRedlineRpm = 6500.0F;
   public int carForwardGears = 5;
   public int carShiftTicks = 8;
   public float carServiceBrake = 0.025F;
   public float carHandbrake = 0.015F;
   public float[] carGearRatios = null;
   public float carReverseGearRatio = 3.2F;
   public float carFinalDrive = 4.0F;
   public float carWheelRadius = 0.32F;
   /** Optional model-scale tire dimensions. When present, SetWheelPos Y is the neutral tread bottom. */
   public float suspensionTireRadius;
   public float suspensionTireWidth;
   /** Local lower face of the center chassis collider, when authored from the model. */
   public float suspensionChassisFloor = Float.NaN;
   public float carDriveForce = 0.0015F;
   public float carDrag = 0.0015F;
   public float carLongitudinalGrip = 0.03F;
   private float configuredSpeed = -1.0F;
   /** Explicit axle selection; null is legacy propulsion or axle-neutral with the engine opt-in. */
   public DriveType driveType = null;

   public enum DriveType {
      FWD, RWD, AWD;

      public static DriveType parse(String value) {
         if(value != null) for(DriveType type : values()) {
            if(type.name().equalsIgnoreCase(value.trim())) return type;
         }
         return null;
      }
   }
   /** Explicit civilian reverse opt-in; zero retains legacy behavior. Blocks/tick, absolute. */
   public float civilianCarReverseSpeed = 0.0F;
   public boolean enableBrakeLights = false;
   public boolean carGripDiagnostics = false;
   public MCH_CarTireGrip.TireSize frontTireSize = null;
   public MCH_CarTireGrip.TireSize rearTireSize = null;
   public float carLateralGrip = MCH_CarTireGrip.DEFAULT_GRIP;
   public float carMinimumSteering = 0.0F;
   /** Spring acceleration span across travel, around gravity preload at half compression. */
   public float suspensionSpring = 0.055F;
   /** Damper acceleration per block/tick while the tire is compressing. */
   public float suspensionCompressionDamping = 0.035F;
   /** Damper acceleration per block/tick while the tire is rebounding. */
   public float suspensionReboundDamping = 0.050F;
   /** Maximum vertical wheel travel in blocks. */
   public float suspensionTravel = 0.45F;


   public Item getItem() {
      return this.item;
   }

   public MCH_TankInfo(String name) {
      super(name);
   }

   public List getDefaultWheelList() {
      ArrayList list = new ArrayList();
      list.add(new MCH_BaseVehicleInfo.Wheel(Vec3.createVectorHelper(1.5D, -0.24D, 2.0D)));
      list.add(new MCH_BaseVehicleInfo.Wheel(Vec3.createVectorHelper(1.5D, -0.24D, -2.0D)));
      return list;
   }

   public float getDefaultSoundRange() {
      return 50.0F;
   }

   public float getDefaultRotorSpeed() {
      return 47.94F;
   }

   private float getDefaultStepHeight() {
      return 0.6F;
   }

   public float getMaxSpeed() {
      return this.civilianCarDrivetrain ? 8.0F : 4.0F;
   }

   public int getDefaultMaxZoom() {
      return 8;
   }

   public String getDefaultHudName(int seatId) {
      return seatId <= 0?"tank":(seatId == 1?"tank":"gunner");
   }

   public boolean isValidData() throws Exception {
      this.semiTrailer.validate(this);
      this.validateGroundEngines();
      boolean left = this.legacyTrackBoxes.stream().anyMatch(box -> box.offsetX > 0.0D);
      boolean right = this.legacyTrackBoxes.stream().anyMatch(box -> box.offsetX < 0.0D);
      if(left && right) {
         int maxHP = this.trackArmorThickness > 0 ? this.trackArmorThickness : this.trackMaxHP;
         int pooledSaveMaxHP = this.trackArmorThickness > 0 ? this.getHistoricalTrackMaxHP() : this.trackMaxHP;
         this.configureLegacyTracks(maxHP, pooledSaveMaxHP);
         this.componentBoxes.addAll(this.legacyTrackBoxes);
      }
      this.legacyTrackBoxes.clear();
      this.trackQueryRadius = 0.0D;
      for(int side = 0; side < this.trackCenterX.length; ++side) {
         String id = side == 1 ? MCH_VehicleComponent.LEFT_TRACK : MCH_VehicleComponent.RIGHT_TRACK;
         double min = Double.POSITIVE_INFINITY;
         double max = Double.NEGATIVE_INFINITY;
         if(this.isTrackComponent(id)) {
            for(MCH_BoundingBox box : this.componentBoxes) {
               if(!id.equals(box.componentId) || !"hull".equals(box.getAssembly())
                     || (side == 1 ? box.offsetX <= 0.0D : box.offsetX >= 0.0D)) continue;
               min = Math.min(min, box.offsetX - box.width * 0.5D);
               max = Math.max(max, box.offsetX + box.width * 0.5D);
               double x = Math.abs(box.offsetX) + box.width * 0.5D;
               double y = Math.abs(box.offsetY) + box.height * 0.5D;
               double z = Math.abs(box.offsetZ) + box.depth * 0.5D;
               this.trackQueryRadius = Math.max(this.trackQueryRadius, Math.sqrt(x * x + y * y + z * z));
            }
         }
         this.trackCenterX[side] = min <= max ? (min + max) * 0.5D : 0.0D;
      }
      double minZ = Double.POSITIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
      double halfGauge = 0.0D;
      for(Object value : this.wheels) {
         Vec3 wheel = ((Wheel)value).pos;
         halfGauge = Math.max(halfGauge, Math.abs(wheel.xCoord));
         minZ = Math.min(minZ, wheel.zCoord);
         maxZ = Math.max(maxZ, wheel.zCoord);
      }
      this.steeringGauge = this.trackCenterX[1] > 0 && this.trackCenterX[0] < 0
            ? this.trackCenterX[1] - this.trackCenterX[0] : Math.max(0.5D, 2.0D * halfGauge);
      double[] pathX = new double[2];
      int[] pathCount = new int[2];
      for(Object value : this.partCrawlerTrack) {
         CrawlerTrack track = (CrawlerTrack)value;
         if(track == null) continue;
         if(pathCount[track.side]++ == 0) this.crawlerLinkSpacing[track.side] = track.len;
         pathX[track.side] += track.z;
      }
      if(pathCount[0] > 0 && pathCount[1] > 0 && !(this.trackCenterX[1] > 0 && this.trackCenterX[0] < 0)) {
         this.steeringGauge = Math.max(0.5D, pathX[1] / pathCount[1] - pathX[0] / pathCount[0]);
      } else if(this.partCrawlerTrack.size() == 1) {
         if(pathCount[0] == 0) this.crawlerLinkSpacing[0] = this.crawlerLinkSpacing[1];
         else this.crawlerLinkSpacing[1] = this.crawlerLinkSpacing[0];
      }
      if(maxZ > minZ) this.steeringWheelbase = maxZ - minZ;
      if(!(this.stepHeight >= 1.0F) && !this.semiTrailer.trailer
            && (this.civilianCarGrip || this.civilianCarDrivetrain || "C".equals(this.category))) {
         this.stepHeight = 1.0F;
      }
      this.construction = this.constructionBuilder == null ? null
            : this.constructionBuilder.build(this.inventorySize, this.steeringHingeJoint);
      if(this.steeringHingeJoint != null && (this.getSteeringType() != MCH_GroundSteering.Type.ARTICULATED
            || this.construction == null || this.construction.steeringJoint < 0)) {
         throw new IllegalArgumentException("SteeringHinge joint requires articulated construction equipment");
      }
      if(this.steeringHingeJoint != null) {
         MCH_ConstructionDefinition.Joint joint = this.construction.joints.get(this.construction.steeringJoint);
         if(joint.min > -this.steeringHingeAngle || joint.max < this.steeringHingeAngle
               || Math.abs(joint.pivot.zCoord - this.steeringHingeZ) > 1.0E-5D) {
            throw new IllegalArgumentException("SteeringHinge and its joint must have the same pivot and compatible limits");
         }
      }
      // Resolve after all keys: a car opt-in may appear after Speed in a content pack.
      double result = this.configuredSpeed >= 0 ? Math.min(this.configuredSpeed, this.getMaxSpeed()) : super.speed;
      if(this.carGearRatios == null || this.carGearRatios.length != this.carForwardGears) {
         this.carGearRatios = new float[this.carForwardGears];
         for(int i = 0; i < this.carForwardGears; ++i) {
            this.carGearRatios[i] = this.carForwardGears == 1 ? 1.0F
                  : (float)(3.5D * Math.pow(0.22D, (double)i / (this.carForwardGears - 1)));
         }
      }
      super.speed = (float)(result * MCH_Config.AllTankSpeed.prmDouble);
      return super.isValidData();
   }

   public boolean hasTrackHealth() {
      return this.trackCenterX[0] < 0.0D && this.trackCenterX[1] > 0.0D;
   }

   private int getHistoricalTrackMaxHP() {
      if(this.hasLegacyTrackMaxHP) return this.trackMaxHP;
      // Interpret old pooled damage with the capacity that was in use before the thickness setting.
      switch(this.name) {
         case "goliath_302":
         case "goliath_303a":
            return 8;
         case "k1_type88":
         case "k1a1":
         case "k1a2":
         case "k1e1":
            return 95;
         default:
            return 100;
      }
   }

   @Override
   protected boolean supportsComponentType(MCH_VehicleComponent.Type type) {
      return true;
   }

   private void validateGroundEngines() {
      this.validateComponentBindings(MCH_VehicleComponent.Type.ENGINE, this.groundEngines.keySet());
      if(!this.groundEngines.keySet().equals(this.engineThermal.keySet())) {
         throw new IllegalArgumentException("GroundEngineThermal must match the AddGroundEngine IDs");
      }
      if(this.mowerEngine != null && !this.groundEngines.containsKey(this.mowerEngine)) {
         throw new IllegalArgumentException("Unknown MowerEngine: " + this.mowerEngine);
      }
      if(this.semiTrailer.trailer && !this.groundEngines.isEmpty()) {
         throw new IllegalArgumentException("A passive semitrailer cannot have ground engines");
      }
      this.engineRadiators.clear();
      for(Map.Entry<String, MCH_GroundPowertrain.Definition> entry : this.groundEngines.entrySet()) {
         MCH_GroundPowertrain.Definition definition = entry.getValue();
         this.engineRadiators.addAll(definition.radiators);
         entry.setValue(definition.withThermal(this.engineThermal.get(entry.getKey())));
      }
      this.validateComponentBindings(MCH_VehicleComponent.Type.RADIATOR, this.engineRadiators);
   }

   double getTrackCenterX(int side) {
      return this.trackCenterX[side];
   }

   public MCH_GroundSteering.Type getSteeringType() {
      if(this.steeringType != null) return this.steeringType;
      if(this.civilianCarDrivetrain || this.pivotTurnThrottle > 0) return MCH_GroundSteering.Type.WHEELED;
      // Preserve the center turn used by old definitions with no rolling threshold.
      return MCH_GroundSteering.Type.NEUTRAL;
   }

   public boolean canSteerFromRest() {
      return this.canMoveOnGround && this.canRotOnGround && !this.semiTrailer.trailer
            && this.pivotTurnThrottle <= 0 && this.getSteeringType().differential()
            && this.mobilityYawOnGround > 0 && this.throttleUpDown > 0 && this.speed > 0;
   }

   public boolean canNeutralSteer() {
      return this.canSteerFromRest() && this.getSteeringType() == MCH_GroundSteering.Type.NEUTRAL;
   }

   boolean supportsDamagedTrackPivot() {
      return this.steeringType == null || this.canSteerFromRest();
   }

   boolean usesLegacyTurntable() {
      return this.steeringType == null && this.getSteeringType() == MCH_GroundSteering.Type.NEUTRAL
            && !this.semiTrailer.trailer
            && (this.speed <= 0.001F || !this.canMoveOnGround);
   }

   public double getSteeringGauge() { return this.steeringGauge; }

   float getCrawlerLinkSpacing(int side) { return this.crawlerLinkSpacing[side]; }

   public double getArticulatedTurnRadius() {
      return this.steeringWheelbase / (2.0D * Math.tan(Math.toRadians(this.steeringHingeAngle) * 0.5D));
   }

   @Override
   protected boolean supportsComponentAssembly(String assembly) {
      return super.supportsComponentAssembly(assembly)
            || assembly.startsWith("joint:") && this.componentJointIndex(assembly) >= 0;
   }

   int componentJointIndex(String assembly) {
      return this.construction != null ? this.construction.index(assembly.substring("joint:".length())) : -1;
   }

   public void loadItemData(String item, String data) {
      if(handled(this.semiTrailer.read(item, data))) return;
      if(directive(item, "SteeringType")) {
         this.steeringType = MCH_GroundSteering.Type.parse(data);
         return;
      }
      if(directive(item, "SteeringHinge")) {
         String[] values = data.split(",");
         if(values.length < 2 || values.length > 4) throw new IllegalArgumentException("Invalid SteeringHinge");
         this.steeringHingeZ = this.toFloat(values[0].trim(), -100.0F, 100.0F);
         this.steeringHingeAngle = this.toFloat(values[1].trim(), 5.0F, 65.0F);
         if(values.length >= 3) {
            String section = values[2].trim();
            if(!section.equalsIgnoreCase("Rear") && !section.equalsIgnoreCase("Front")) {
               throw new IllegalArgumentException("SteeringHinge section must be Front or Rear");
            }
            this.steeringHingeRear = section.equalsIgnoreCase("Rear");
         }
         if(values.length == 4) this.steeringHingeJoint = values[3].trim();
         return;
      }
      if(directive(item, "AddGroundEngine")) {
         MCH_GroundPowertrain.Definition engine = MCH_GroundPowertrain.Definition.parse(data);
         if(this.groundEngines.putIfAbsent(engine.id, engine) != null) {
            throw new IllegalArgumentException("Duplicate AddGroundEngine: " + engine.id);
         }
         return;
      }
      if(directive(item, "GroundEngineThermal")) {
         String[] fields = data.trim().split("\\s*,\\s*", -1);
         MCH_GroundPowertrain.Thermal thermal = MCH_GroundPowertrain.Thermal.parse(fields);
         String id = MCH_VehicleComponent.parseId(fields[0]);
         if(this.engineThermal.putIfAbsent(id, thermal) != null) {
            throw new IllegalArgumentException("Duplicate GroundEngineThermal: " + id);
         }
         return;
      }
      if(directive(item, "MowerEngine")) {
         this.mowerEngine = MCH_VehicleComponent.parseId(data.trim());
         return;
      }
      if (handled(MCH_ConstructionDefinition.isKey(item))) {
         if (this.constructionBuilder == null) this.constructionBuilder = new MCH_ConstructionDefinition.Builder();
         this.constructionBuilder.read(item, data);
         return;
      }
      if (directive(item, "LODModel")) {
         this.useLodModel = this.toBool(data, false);
         return;
      }
      if (directive(item, "SharedModel")) {
         String modelName = data.trim();
         this.sharedModelName = modelName.matches("[a-z0-9_-]+") && !modelName.equals(this.name) ? modelName : null;
         checkArgument(this.sharedModelName != null, "Invalid SharedModel: " + data);
         return;
      }
      // Handle car-only keys before the shared parser's client HUD/model branch.
      if(directive(item, "WorkshopWheelFace")) {
         this.workshopWheelFace = carValue(data, 0, 0, 1);
         return;
      }
      if(directive(item, "WorkshopAllTerrain")) {
         this.workshopAllTerrain = this.toBool(data, false);
         return;
      }
      if(directive(item, "WorkshopBodyGroups")) {
         this.workshopBodyGroups = data.trim().matches("[a-zA-Z0-9_]+(\\s*,\\s*[a-zA-Z0-9_]+)*")
               ? data.trim().split("\\s*,\\s*") : new String[0];
         return;
      }
      if(directive(item, "CivilianCarDrivetrain")) {
         this.civilianCarDrivetrain = this.toBool(data, false);
         return;
      } else if(directive(item, "CarThrottleResponse")) {
         this.carThrottleResponse = carValue(data, 0.25F, 0.05F, 1.0F);
         return;
      } else if(directive(item, "CarIdleRPM")) {
         this.carIdleRpm = carValue(data, 800, 500, 2000);
         return;
      } else if(directive(item, "CarRedlineRPM")) {
         this.carRedlineRpm = carValue(data, 6500, 3000, 12000);
         return;
      } else if(directive(item, "CarForwardGears")) {
         this.carForwardGears = (int)carValue(data, 5, 1, 8);
         if(checkingDefinition()) toInt(data);
         return;
      } else if(directive(item, "CarShiftTicks")) {
         this.carShiftTicks = (int)carValue(data, 8, 1, 40);
         if(checkingDefinition()) toInt(data);
         return;
      } else if(directive(item, "CarGearRatios")) {
         this.carGearRatios = parseCarRatios(data);
         checkArgument(this.carGearRatios != null, "Invalid gear ratios: " + data);
         return;
      } else if(directive(item, "CarReverseGearRatio")) {
         this.carReverseGearRatio = carValue(data, 3.2F, 0.2F, 6.0F);
         return;
      } else if(directive(item, "CarFinalDrive")) {
         this.carFinalDrive = carValue(data, 4.0F, 1.0F, 8.0F);
         return;
      } else if(directive(item, "CarWheelRadius")) {
         this.carWheelRadius = carValue(data, 0.32F, 0.2F, 0.6F);
         return;
      } else if(directive(item, "CarDriveForce")) {
         this.carDriveForce = carValue(data, 0.0015F, 0.0001F, 0.02F);
         return;
      } else if(directive(item, "CarDrag")) {
         this.carDrag = carValue(data, 0.0015F, 0.00001F, 0.1F);
         return;
      } else if(directive(item, "CarLongitudinalGrip")) {
         this.carLongitudinalGrip = carValue(data, 0.03F, 0.005F, 0.24F);
         return;
      } else if(directive(item, "CarServiceBrake")) {
         this.carServiceBrake = carValue(data, 0.025F, 0.001F, 0.5F);
         return;
      } else if(directive(item, "CarHandbrake")) {
         this.carHandbrake = carValue(data, 0.015F, 0.001F, 0.5F);
         return;
      } else if(directive(item, "Speed")) {
         this.configuredSpeed = this.toFloat(data, 0.0F, 8.0F);
         super.speed = Math.min(this.configuredSpeed, 4.0F);
         return;
      } else if(directive(item, "CivilianCarGrip")) {
         this.civilianCarGrip = this.toBool(data, false);
         return;
      } else if(directive(item, "DriveType")) {
         this.driveType = DriveType.parse(data);
         return;
      } else if(directive(item, "CivilianCarReverseSpeed")) {
         this.civilianCarReverseSpeed = MCH_CarReverseControl.parseSpeed(data);
         return;
      } else if(directive(item, "EnableBrakeLights")) {
         this.enableBrakeLights = this.toBool(data, false);
         return;
      } else if(directive(item, "CarGripDiagnostics")) {
         this.carGripDiagnostics = this.toBool(data, false);
         return;
      } else if(directive(item, "FrontTireSize")) {
         this.frontTireSize = MCH_CarTireGrip.parseTireSize(data);
         return;
      } else if(directive(item, "RearTireSize")) {
         this.rearTireSize = MCH_CarTireGrip.parseTireSize(data);
         return;
      } else if(directive(item, "CarLateralGrip")) {
         float grip;
         try {
            grip = this.toFloat(data);
         } catch(NumberFormatException ex) {
            grip = MCH_CarTireGrip.DEFAULT_GRIP;
         }
         this.carLateralGrip = Float.isNaN(grip) || Float.isInfinite(grip) ? MCH_CarTireGrip.DEFAULT_GRIP
                 : Math.max(0.0F, Math.min(MCH_CarTireGrip.MAX_GRIP, grip));
         return;
      } else if(directive(item, "CarMinimumSteering")) {
         float steering;
         try {
            steering = this.toFloat(data);
         } catch(NumberFormatException ex) {
            steering = 0.0F;
         }
         this.carMinimumSteering = Float.isNaN(steering) || Float.isInfinite(steering) ? 0.0F
                 : Math.max(0.0F, Math.min(10.0F, steering));
         return;
      } else if(directive(item, "SuspensionTireSize")) {
         String[] dimensions = data.split(",", -1);
         checkArguments(dimensions, 2, 2);
         if(dimensions.length == 2) {
            float radius = carValue(dimensions[0], 0, 0.1F, 3.0F);
            float width = carValue(dimensions[1], 0, 0.05F, 3.0F);
            if(radius > 0 && width > 0) {
               this.suspensionTireRadius = radius;
               this.suspensionTireWidth = width;
            }
         }
         return;
      } else if(directive(item, "SuspensionChassisFloor")) {
         this.suspensionChassisFloor = carValue(data, Float.NaN, -10.0F, 10.0F);
         return;
      } else if(directive(item, "SuspensionSpring")) {
         this.suspensionSpring = this.toFloat(data, 0.0F, 0.25F);
         return;
      } else if(directive(item, "SuspensionCompressionDamping")) {
         this.suspensionCompressionDamping = this.toFloat(data, 0.0F, 0.25F);
         return;
      } else if(directive(item, "SuspensionReboundDamping")) {
         this.suspensionReboundDamping = this.toFloat(data, 0.0F, 0.25F);
         return;
      } else if(directive(item, "SuspensionTravel")) {
         this.suspensionTravel = this.toFloat(data, 0.05F, 1.5F);
         return;
      }
      super.loadItemData(item, data);
      if(directive(item, "WeightType")) {
         data = data.toLowerCase();
         this.weightType = data.equals("tank")?2:(data.equals("car")?1:0);
      } else if(directive(item, "WeightedCenterZ")) {
         this.weightedCenterZ = this.toFloat(data, -1000.0F, 1000.0F);
      } else if(directive(item, "TrackArmorThickness")) {
         this.trackArmorThickness = this.toInt(data, 1, 1000000);
      } else if(directive(item, "TrackMaxHP")) {
         this.trackMaxHP = this.toInt(data, 1, 1000000);
         this.hasLegacyTrackMaxHP = true;
      } else if(directive(item, "EnableTurretPop")) {
         this.enableTurretPop = this.toBool(data, false);
      } else if(directive(item, "AddTrackHitBox")) {
         String[] fields = data.split(",", -1);
         checkArguments(fields, 5, 7);
         if(fields.length < 5 || fields.length > 7) return;
         float[] values = new float[fields.length];
         try {
            for(int i = 0; i < values.length; ++i) {
               values[i] = Float.parseFloat(fields[i].trim());
               checkArgument(Float.isFinite(values[i]), "Non-finite track geometry: " + fields[i]);
               if(!Float.isFinite(values[i])) return;
            }
         } catch(NumberFormatException ignored) {
            return;
         }
         float width = values[3], height = values[4];
         float depth = values.length == 7 ? values[5] : width;
         float factor = values.length >= 6 ? values[values.length - 1] : 1.0F;
         if(width <= 0.0F || height <= 0.0F || depth <= 0.0F || factor < 0.0F
               || Math.abs(values[0]) < width * 0.5F) return;
         String id = values[0] > 0.0F ? MCH_VehicleComponent.LEFT_TRACK : MCH_VehicleComponent.RIGHT_TRACK;
         this.legacyTrackBoxes.add(new MCH_BoundingBox(values[0], values[1], values[2], width, height, depth, factor, id, "hull"));
      }
   }

   public String getDirectoryName() {
      return "tanks";
   }

   private static float[] parseCarRatios(String data) {
      String[] values = data.split(",", -1);
      if(values.length < 1 || values.length > 8) return null;
      float[] ratios = new float[values.length];
      try {
         for(int i = 0; i < values.length; ++i) {
            float ratio = Float.parseFloat(values[i].trim());
            if(Float.isNaN(ratio) || Float.isInfinite(ratio) || ratio < 0.2F || ratio > 6.0F
                  || i > 0 && ratio >= ratios[i - 1]) return null;
            ratios[i] = ratio;
         }
      } catch(NumberFormatException ex) {
         return null;
      }
      return ratios;
   }

   private float carValue(String data, float fallback, float min, float max) {
      if(checkingDefinition()) return toFloat(data.trim(), min, max);
      try {
         float value = Float.parseFloat(data.trim());
         return Float.isNaN(value) || Float.isInfinite(value) ? fallback : Math.max(min, Math.min(max, value));
      } catch(NumberFormatException ex) {
         return fallback;
      }
   }

   public String getKindName() {
      return "tank";
   }

   public void preReload() {
      super.preReload();
      this.steeringType = null;
      this.steeringHingeZ = 0.0F;
      this.steeringHingeAngle = 35.0F;
      this.steeringHingeRear = false;
      this.steeringHingeJoint = null;
      this.steeringGauge = 3.0D;
      this.steeringWheelbase = 4.0D;
      this.crawlerLinkSpacing[0] = this.crawlerLinkSpacing[1] = 1.0F;
      this.groundEngines.clear();
      this.engineThermal.clear();
      this.engineRadiators.clear();
      this.mowerEngine = null;
      this.legacyTrackBoxes.clear();
      this.trackMaxHP = 100;
      this.hasLegacyTrackMaxHP = false;
      this.trackArmorThickness = 0;
      this.semiTrailer = new MCH_SemiTrailer.Definition();
      this.constructionBuilder = null;
      this.useLodModel = false;
      this.sharedModelName = null;
      this.civilianCarDrivetrain = false;
      this.workshopWheelFace = 0;
      this.workshopAllTerrain = false;
      this.workshopBodyGroups = new String[0];
      this.carThrottleResponse = 0.25F;
      this.carIdleRpm = 800.0F;
      this.carRedlineRpm = 6500.0F;
      this.carForwardGears = 5;
      this.carShiftTicks = 8;
      this.carServiceBrake = 0.025F;
      this.carHandbrake = 0.015F;
      this.carGearRatios = null;
      this.carReverseGearRatio = 3.2F;
      this.carFinalDrive = 4.0F;
      this.carWheelRadius = 0.32F;
      this.suspensionTireRadius = 0;
      this.suspensionTireWidth = 0;
      this.suspensionChassisFloor = Float.NaN;
      this.carDriveForce = 0.0015F;
      this.carDrag = 0.0015F;
      this.carLongitudinalGrip = 0.03F;
      this.configuredSpeed = -1.0F;
      this.civilianCarGrip = false;
      this.driveType = null;
      this.civilianCarReverseSpeed = 0.0F;
      this.enableBrakeLights = false;
      this.carGripDiagnostics = false;
      this.frontTireSize = null;
      this.rearTireSize = null;
      this.carLateralGrip = MCH_CarTireGrip.DEFAULT_GRIP;
      this.carMinimumSteering = 0.0F;
      this.suspensionSpring = 0.055F;
      this.suspensionCompressionDamping = 0.035F;
      this.suspensionReboundDamping = 0.050F;
      this.suspensionTravel = 0.45F;
   }

   public void postReload() {
      MCH_MOD.proxy.registerModelsTank(super.name, true);
   }
}
