package mcheli.tank;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import mcheli.MCH_Config;
import mcheli.MCH_Lib;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.particles.MCH_ParticlesUtil;
import mcheli.tank.MCH_EntityWheel;
import mcheli.wrapper.W_Block;
import mcheli.wrapper.W_Lib;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.util.MathHelper;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public class MCH_WheelManager {

   //from my understanding, wheels are essentially invisible entities that track the position of the 'aircraft's'
   // (vehicle general category) wheels behaving somewhat like suspension.

   public final MCH_EntityBaseVehicle parent;
   public MCH_EntityWheel[] wheels;
   private double minZ;
   private double maxZ;
   private double avgZ;
   private boolean[] configuredFront = new boolean[0];
   private int configuredFrontCount;
   private int configuredRearCount;
   public Vec3 weightedCenter;
   public float targetPitch;
   public float targetRoll;
   public float prevYaw;
   // Captured at the actual terrain decision, for CSV or subscribed HUD diagnostics.
   TerrainTrace carDiagnosticTerrain;
   static final class TerrainTrace {
      String reason = "missing_axle";
      float pitch = Float.NaN;
      double front = Double.NaN, rear = Double.NaN;
      int frontCount, rearCount;
   }
   static final class SupportBounds {
      double minX = Double.POSITIVE_INFINITY, maxX = Double.NEGATIVE_INFINITY;
      double minZ = Double.POSITIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
      void add(double x, double z) {
         minX = Math.min(minX, x); maxX = Math.max(maxX, x);
         minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
      }
      boolean exists() { return minX <= maxX; }
   }
   // Defined equilibrium; never learned from a slope, missing contact or a fall.
   static final float SUSPENSION_REST = 0.5F;
   private float terrainRoll = Float.NaN;
   private boolean terrainHasAxles;
   private static Random rand = new Random();

   // per-wheel state (persist during runtime)
   //*unused helper
   //public double lastGroundY = Double.NEGATIVE_INFINITY; // last measured solid surface Y
   //public double groundYFiltered = Double.NEGATIVE_INFINITY; // low-pass filter
   //public int lastContactTick = 0; // tick when last seen on ground
   //public double restDistance = 0.0D; // nominal wheel offset (from wheel spec)

   private final java.util.Map<Integer, Double> wheelGroundFilter = new java.util.HashMap<Integer, Double>();




   public MCH_WheelManager(MCH_EntityBaseVehicle ac) {
      this.parent = ac;
      this.wheels = new MCH_EntityWheel[0];
      this.weightedCenter = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
   }

   /** Returns whether any wheel currently has collision-derived ground contact. */
   public boolean hasWheelContact() {
      for(int i = 0; i < this.wheels.length; ++i) {
         if(this.wheels[i] != null && this.wheels[i].onGround) {
            return true;
         }
      }
      return false;
   }

   boolean hasSettledSuspensionSupport() {
      for (MCH_EntityWheel wheel : this.wheels) {
         if (wheel != null && !wheel.isDead && wheel.suspensionCurrentSupported) return true;
      }
      return false;
   }

   boolean isFrontWheel(int index) {
      return index >= 0 && index < this.configuredFront.length && this.configuredFront[index];
   }

   boolean hasTerrainBelowDrivenTire(MCH_TankInfo info) {
      MCH_EntityTank car = (MCH_EntityTank)this.parent;
      float yaw = car.getRotYaw(), pitch = car.getRotPitch(), roll = car.getRotRoll();
      for(int i = 0; i < Math.min(this.wheels.length, this.configuredFront.length); ++i) {
         MCH_EntityWheel wheel = this.wheels[i];
         if(wheel == null || wheel.isDead || wheel.pos == null) continue;
         if(info.driveType == (this.configuredFront[i] ? MCH_TankInfo.DriveType.RWD : MCH_TankInfo.DriveType.FWD)) continue;
         if(!Double.isNaN(wheel.terrainBelowTire(wheel.suspensionAnchor(yaw, pitch, roll), info, yaw))) return true;
      }
      return false;
   }

   /** One read-only snapshot; paired onGround flags never supply grip. */
   public CarContact getCarGroundContact(boolean diagnostics) {
      int front = 0, rear = 0, raw = 0, paired = 0;
      for(int i = 0; i < Math.min(this.wheels.length, this.configuredFront.length); ++i) {
         MCH_EntityWheel wheel = this.wheels[i];
         if(wheel == null || wheel.isDead || wheel.pos == null) continue;
         if(diagnostics) {
            if(wheel.hasGroundContact()) ++raw;
            if(wheel.onGround) ++paired;
         }
         if(wheel.hasCarGroundContact()) {
            if(this.configuredFront[i]) ++front;
            else ++rear;
         }
      }
      // Missing/dead wheels cannot raise the available grip by shrinking the denominator.
      return new CarContact(this.configuredFrontCount, this.configuredRearCount, front, rear, raw, paired);
   }

   public static final class CarContact {
      public final int total, front, rear, rawProbe, pairedFlags;
      public final int configuredFront, configuredRear;
      CarContact(int configuredFront, int configuredRear, int front, int rear, int rawProbe, int pairedFlags) {
         this.configuredFront = configuredFront; this.configuredRear = configuredRear;
         this.total = configuredFront + configuredRear; this.front = front; this.rear = rear;
         this.rawProbe = rawProbe; this.pairedFlags = pairedFlags;
      }
      public double fraction() { return this.total > 0 ? (double)(this.front + this.rear) / this.total : 0.0D; }
      public double response(MCH_TankInfo info) {
         int supported = this.front + this.rear;
         return supported > 0 ? (this.front * MCH_CarTireGrip.response(info.frontTireSize)
                 + this.rear * MCH_CarTireGrip.response(info.rearTireSize)) / supported : 1.0D;
      }
   }

   // fast top-surface query (returns top solid/liquid block Y)
   private double getGroundYAt(double wx, double wz) {
      int ix = MathHelper.floor_double(wx + 0.5D);
      int iz = MathHelper.floor_double(wz + 0.5D);
      int top = this.parent.worldObj.getTopSolidOrLiquidBlock(ix, iz);
      return (double)top;
   }


   public void createWheels(World w, List list, Vec3 weightedCenter) {
      this.wheels = new MCH_EntityWheel[list.size() * 2];
      this.minZ = 999999.0D;
      this.maxZ = -999999.0D;
      this.weightedCenter = weightedCenter;

      for(int i = 0; i < this.wheels.length; ++i) {
         MCH_EntityWheel wheel = new MCH_EntityWheel(w);
         wheel.setParents(this.parent);
         Vec3 wp = ((MCH_BaseVehicleInfo.Wheel)list.get(i / 2)).pos;
         wheel.setWheelPos(Vec3.createVectorHelper(i % 2 == 0?wp.xCoord:-wp.xCoord, wp.yCoord, wp.zCoord), this.weightedCenter);
         Vec3 v = this.getWheelWorldPosition(this.parent, wheel.pos);
         wheel.setLocationAndAngles(v.xCoord, v.yCoord + 1.0D, v.zCoord, 0.0F, 0.0F);
         this.wheels[i] = wheel;
         if(wheel.pos.zCoord <= this.minZ) {
            this.minZ = wheel.pos.zCoord;
         }

         if(wheel.pos.zCoord >= this.maxZ) {
            this.maxZ = wheel.pos.zCoord;
         }
      }

      this.avgZ = this.maxZ - this.minZ;
      this.configuredFront = new boolean[this.wheels.length];
      this.configuredFrontCount = 0;
      this.configuredRearCount = 0;
      double centerZ = (this.minZ + this.maxZ) * 0.5D;
      for(int i = 0; i < this.wheels.length; ++i) {
         this.configuredFront[i] = this.wheels[i].pos.zCoord >= centerZ;
         if(this.configuredFront[i]) ++this.configuredFrontCount;
         else ++this.configuredRearCount;
      }
   }


   //new working shit, also has a speedcap, just higher (2.20 instead of 1.80)

   public void move(double x, double y, double z) {
      MCH_EntityBaseVehicle ac = this.parent;
      if (ac.getAcInfo() == null) return;

      MCH_TankInfo tankInfo = ac instanceof MCH_EntityTank ? ((MCH_EntityTank)ac).getTankInfo() : null;
      if(tankInfo != null && tankInfo.civilianCarGrip) {
         this.moveCivilianSuspension(x, z, tankInfo);
         return;
      }

      boolean unevenContact = false;
      double frontAvgY = 0.0D;
      double rearAvgY  = 0.0D;
      int frontCount = 0;
      int rearCount  = 0;

      for (MCH_EntityWheel w : this.wheels) {
         if (w == null || !w.onGround) continue;

         if (w.pos.zCoord >= 0.0D) {
            frontAvgY += w.posY;
            frontCount++;
         } else {
            rearAvgY += w.posY;
            rearCount++;
         }
      }

      if (frontCount > 0 && rearCount > 0) {
         frontAvgY /= frontCount;
         rearAvgY  /= rearCount;

         // 1 block step ≈ 1.0, so this is conservative
         if (Math.abs(frontAvgY - rearAvgY) > 0.08D) {
            unevenContact = true;
         }
      }

      // store prev wheel positions & compute wheel desired motion
      for (int wi = 0; wi < this.wheels.length; ++wi) {
         MCH_EntityWheel w = this.wheels[wi];
         if (w == null) continue;
         w.prevPosX = w.posX;
         w.prevPosY = w.posY;
         w.prevPosZ = w.posZ;
         Vec3 worldPos = this.getWheelWorldPosition(ac, w.pos);
         w.motionX = worldPos.xCoord - w.posX + x;
         w.motionY = worldPos.yCoord - w.posY;
         w.motionZ = worldPos.zCoord - w.posZ + z;
      }

      // move wheels (soft vertical damping)
      for (MCH_EntityWheel w : this.wheels) {
         if (w == null) continue;
         w.motionY *= 0.15D;
         w.moveEntity(w.motionX, w.motionY, w.motionZ);
      }

      // preserve original pairing-onGround behavior
      int pairCount = this.wheels.length / 2;
      for (int i = 0; i < pairCount; ++i) {
         MCH_EntityWheel a = this.wheels[i * 2];
         MCH_EntityWheel b = this.wheels[i * 2 + 1];
         if (a == null || b == null) continue;
         if ((!a.isPlus && (a.onGround || b.onGround)) || (a.isPlus && (a.onGround || b.onGround))) {
            a.onGround = true;
            b.onGround = true;
         }
      }

      // horizontal speed and small-stop guard (prevent jitter when stopped)
      double horizSpeed = Math.sqrt(ac.motionX * ac.motionX + ac.motionZ * ac.motionZ);
      boolean allowBumpCheck = horizSpeed > 0.02D;

      // per-wheel ground sampling + low-pass filtering
      int groundCount = 0;
      int stableCount = 0;
      double minWheelY = Double.POSITIVE_INFINITY;
      double maxWheelY = Double.NEGATIVE_INFINITY;

      for (int wi = 0; wi < this.wheels.length; ++wi) {
         MCH_EntityWheel w = this.wheels[wi];
         if (w == null) continue;
         Vec3 worldPos = this.getWheelWorldPosition(ac, w.pos);
         double sampleGroundY = getGroundYAt(worldPos.xCoord, worldPos.zCoord);

         // initialize filter if needed
         Double prevFiltered = this.wheelGroundFilter.get(wi);
         if (prevFiltered == null) prevFiltered = sampleGroundY;

         // low-pass filter: alpha near 0.8-0.9 for inertia (strong smoothing)
         double alpha = 0.86D;
         double filtered = prevFiltered * alpha + sampleGroundY * (1.0D - alpha);
         this.wheelGroundFilter.put(wi, filtered);

         // contact: wheel considered on surface if within stepHeight + tolerance of ground
         double wheelY = worldPos.yCoord;
         double contactTolerance = 0.6D; // tolerate a bit of vertical difference
         boolean onSurface = (wheelY - sampleGroundY) <= (w.stepHeight + contactTolerance);
         if (onSurface) groundCount++;

         // stability test: raw change vs filtered difference
         double rawDelta = Math.abs(sampleGroundY - prevFiltered);
         double filtDiff = Math.abs(filtered - sampleGroundY);

         // thresholds scale with speed slightly, and use conservative defaults
         double rawThreshold = Math.max(0.35D, horizSpeed * 0.02D);
         double filtThreshold = 0.35D;

         boolean wheelStable = rawDelta <= rawThreshold && filtDiff <= filtThreshold;
         if (wheelStable) stableCount++;

         // track min/max wheel world Y for spread test
         minWheelY = Math.min(minWheelY, wheelY);
         maxWheelY = Math.max(maxWheelY, wheelY);
      }

      // bump detection uses spread + per-wheel stability; disable when nearly stopped
      boolean bumpDetected = false;
      if (allowBumpCheck) {
         if (maxWheelY - minWheelY > Math.max(0.18D, horizSpeed * 0.03D)) bumpDetected = true;
         // if many wheels unstable, treat as bump/rough
         if (stableCount < Math.max(1, this.wheels.length / 4)) bumpDetected = true;
      }

      // majority contact check
      boolean mostlyGrounded = groundCount >= Math.max(1, this.wheels.length / 2);

      // apply weighted-center influence only when airborne or legitimately bumped
      if ((!ac.onGround && MCH_Lib.getBlockIdY(ac, 1, -2) <= 0)
              || bumpDetected
              || unevenContact) {

         Vec3 position = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
         Vec3 position2 = ac.getTransformedPosition(this.weightedCenter);
         position2.xCoord -= ac.posX;
         position2.yCoord = this.weightedCenter.yCoord;
         position2.zCoord -= ac.posZ;

         for (int i = 0; i < pairCount; ++i) {
            MCH_EntityWheel wL = this.wheels[i * 2];
            MCH_EntityWheel wR = this.wheels[i * 2 + 1];
            if (wL == null || wR == null) continue;

            Vec3 ogrf = Vec3.createVectorHelper(wL.posX - (ac.posX + position2.xCoord),
                    wL.posY - (ac.posY + position2.yCoord),
                    wL.posZ - (ac.posZ + position2.zCoord));
            Vec3 iteratedValues = Vec3.createVectorHelper(wR.posX - (ac.posX + position2.xCoord),
                    wR.posY - (ac.posY + position2.yCoord),
                    wR.posZ - (ac.posZ + position2.zCoord));
            Vec3 iteratedValueCount = wL.pos.zCoord >= 0.0D ? iteratedValues.crossProduct(ogrf) : ogrf.crossProduct(iteratedValues);
            iteratedValueCount = iteratedValueCount.normalize();
            double iteratedValueIndex = Math.abs(wL.pos.zCoord / this.avgZ);
            if (!wL.onGround && !wR.onGround) {
               iteratedValueIndex = 0.0D;
            }

            position.xCoord += iteratedValueCount.xCoord * iteratedValueIndex;
            position.yCoord += iteratedValueCount.yCoord * iteratedValueIndex;
            position.zCoord += iteratedValueCount.zCoord * iteratedValueIndex;
         }

         // defensive normalize
         try {
            double len = position.lengthVector();
            if (len > 0.0001D) {
               position.xCoord /= len;
               position.yCoord /= len;
               position.zCoord /= len;
            }

            // scale torque strength
            double groundScale = unevenContact ? 0.65D : 1.0D;
            position.xCoord *= groundScale;
            position.yCoord *= groundScale;
            position.zCoord *= groundScale;
         } catch (Throwable t) {
            position = Vec3.createVectorHelper(0.0D, 0.0D, 1.0D);
         }

         // lateral nudge scaled by stability/speed (preserve a bit of previous behavior)
         if (position.yCoord > 0.01D && position.yCoord < 0.7D) {
            double speedScale = Math.max(0.12D, 1.0D - horizSpeed * 0.09D); // reduce at high speed
            double stabilityScale = (double)stableCount / (double)Math.max(1, this.wheels.length); // stable fraction
            double lateralScale = 1.0D * speedScale * stabilityScale;
            ac.motionX += position.xCoord / 50.0D * lateralScale;
            ac.motionZ += position.zCoord / 50.0D * lateralScale;
         }

         position.rotateAroundY((float)((double)ac.getRotYaw() * Math.PI / 180.0D));
         float candidatePitch = (float)(90.0D - Math.atan2(position.yCoord, position.zCoord) * 180.0D / Math.PI);
         float candidateRoll  = -((float)(90.0D - Math.atan2(position.yCoord, position.xCoord) * 180.0D / Math.PI));

         // clamp per-tick delta and absolute safe angle
         float maxDelta = ac.getAcInfo().onGroundPitchFactor;
         if (maxDelta <= 0.0001F) maxDelta = 2.5F;
         candidatePitch = MathHelper.clamp_float(candidatePitch, ac.getRotPitch() - maxDelta, ac.getRotPitch() + maxDelta);
         candidateRoll  = MathHelper.clamp_float(candidateRoll,  ac.getRotRoll()  - maxDelta, ac.getRotRoll()  + maxDelta);

         float maxAbs = 18.0F;
         candidatePitch = MathHelper.clamp_float(candidatePitch, -maxAbs, maxAbs);
         candidateRoll  = MathHelper.clamp_float(candidateRoll,  -maxAbs, maxAbs);

         // stability-based rotation influence (0..1)
         double speedInfluence = Math.max(0.09D, 1.0D - horizSpeed * 0.12D);
         double contactInfluence = (double)groundCount / (double)Math.max(1, this.wheels.length);
         double stabilityInfluence = (double)stableCount / (double)Math.max(1, this.wheels.length);
         double rotationInfluence = MathHelper.clamp_double(speedInfluence * contactInfluence * stabilityInfluence, 0.0D, 1.0D);

         // PENETRATION CHECK USING FILTERED GROUND (no nudges)
         double worstPen = 0.0D;
         for (int wi = 0; wi < this.wheels.length; ++wi) {
            MCH_EntityWheel w = this.wheels[wi];
            if (w == null) continue;
            Vec3 test = this.getTransformedPosition(w.pos.xCoord, w.pos.yCoord, w.pos.zCoord, ac, ac.getRotYaw(), candidatePitch, candidateRoll);
            double groundY = this.wheelGroundFilter.containsKey(wi) ? this.wheelGroundFilter.get(wi) : getGroundYAt(test.xCoord, test.zCoord);
            double pen = (groundY + 0.05D) - test.yCoord;
            if (pen > worstPen) worstPen = pen;
         }
         if (worstPen > 0.04D) {
            double penFactor = Math.max(0.04D, 1.0D - Math.min(1.0D, worstPen * 10.0D));
            rotationInfluence *= penFactor;
         }

         // if too small, decay target slightly; otherwise apply a smooth lerp toward candidate
         if (rotationInfluence < 0.06D) {
            // decay to prevent micro-wobble
            this.targetPitch *= 0.92F;
            this.targetRoll  *= 0.92F;
            if (Math.abs(this.targetPitch) < 0.25F) this.targetPitch = 0.0F;
            if (Math.abs(this.targetRoll)  < 0.25F) this.targetRoll  = 0.0F;
            if (!W_Lib.isClientPlayer(ac.getRiddenByEntity())) {
               ac.setRotPitch(this.targetPitch);
               ac.setRotRoll(this.targetRoll);
            }
         } else {
            float smoothing = 0.42F; // how aggressively we move toward candidate
            float apply = (float)(rotationInfluence * smoothing);
            this.targetPitch = this.targetPitch + (candidatePitch - this.targetPitch) * apply;
            this.targetRoll  = this.targetRoll  + (candidateRoll  - this.targetRoll)  * apply;

            // small additional damping at low speed to stop jitter
            if (horizSpeed < 0.05D) {
               this.targetPitch *= 0.94F;
               this.targetRoll  *= 0.94F;
            }

            if (!W_Lib.isClientPlayer(ac.getRiddenByEntity())) {
               ac.setRotPitch(this.targetPitch);
               ac.setRotRoll(this.targetRoll);
            }
         }
      } else {
         // Only level if all wheels are basically even
         if (!unevenContact) {
            float smoothFactor = 0.85F;
            this.targetPitch *= smoothFactor;
            this.targetRoll  *= smoothFactor;

            if (Math.abs(this.targetPitch) < 0.2F) this.targetPitch = 0.0F;
            if (Math.abs(this.targetRoll)  < 0.2F) this.targetRoll  = 0.0F;
         }

         if (!W_Lib.isClientPlayer(ac.getRiddenByEntity())) {
            ac.setRotPitch(this.targetPitch);
            ac.setRotRoll(this.targetRoll);
         }
      }

      // The body is moved after the wheels, so their target for this tick includes the
      // pending horizontal body displacement. Comparing against the body's current
      // position made any speed above rangeH look like a runaway wheel. The recovery
      // then lifted the wheel by half its step height, removing real flat-ground contact.
      for (int wi = 0; wi < this.wheels.length; ++wi) {
         MCH_EntityWheel w = this.wheels[wi];
         if (w == null) continue;
         Vec3 v = this.getTransformedPosition(w.pos.xCoord, w.pos.yCoord, w.pos.zCoord, ac, ac.getRotYaw(), this.targetPitch, this.targetRoll);
         double rangeH = 2.0D;
         double targetX = v.xCoord + x;
         double targetZ = v.zCoord + z;
         w.posX = MathHelper.clamp_double(w.posX, targetX - rangeH, targetX + rangeH);
         w.posZ = MathHelper.clamp_double(w.posZ, targetZ - rangeH, targetZ + rangeH);
         w.setPositionAndRotation(w.posX, w.posY, w.posZ, 0.0F, 0.0F);
      }
   }

   /** Civilian-car-only suspension. Collision and vertical force remain server authoritative. */
   private void moveCivilianSuspension(double x, double z, MCH_TankInfo info) {
      MCH_EntityBaseVehicle car = this.parent;
      if(car.worldObj.isRemote) {
         for(MCH_EntityWheel wheel : this.wheels) {
            if(wheel == null || wheel.isDead || wheel.pos == null) continue;
            wheel.prevPosX = wheel.posX; wheel.prevPosY = wheel.posY; wheel.prevPosZ = wheel.posZ;
            wheel.prevSuspensionCompression = wheel.suspensionCompression;
         }
         return;
      }
      double travel = info.suspensionTravel;
      boolean tires = info.suspensionTireRadius > 0;
      MCH_EntityTank tank = (MCH_EntityTank)car;
      float contactYaw = tank.suspensionYaw(), contactPitch = tank.suspensionPitch(), contactRoll = tank.suspensionRoll();
      double totalResponse = 0.0D;
      SupportBounds support = new SupportBounds();

      for(int i = 0; i < this.wheels.length; ++i) {
         MCH_EntityWheel wheel = this.wheels[i];
         if(wheel == null || wheel.isDead || wheel.pos == null || wheel.boundingBox == null) {
            continue;
         }

         wheel.prevPosX = wheel.posX;
         wheel.prevPosY = wheel.posY;
         wheel.prevPosZ = wheel.posZ;
         wheel.prevSuspensionCompression = wheel.suspensionCompression;

         double measured;
         if(tires) {
            Vec3 anchor = wheel.suspensionAnchor(contactYaw, contactPitch, contactRoll);
            double surface = wheel.suspensionSurface(anchor, info, contactYaw);
            wheel.suspensionSupportY = surface;
            if(Double.isNaN(surface)) continue;
            measured = wheel.suspensionCompression(anchor, surface, info);
         } else {
            measured = wheel.measureLegacyCompression(this.getWheelWorldPosition(car, wheel.pos), travel);
            if(measured < 0) continue;
         }

         double halfWidth = tires ? info.suspensionTireWidth * 0.5D : wheel.width * 0.5D;
         double halfLength = tires ? info.suspensionTireRadius : wheel.width * 0.5D;
         support.add(wheel.pos.xCoord - halfWidth, wheel.pos.zCoord - halfLength);
         support.add(wheel.pos.xCoord + halfWidth, wheel.pos.zCoord + halfLength);
         double normalized = measured / travel;
         double damping = wheel.suspensionCompressionRate >= 0.0F
               ? info.suspensionCompressionDamping : info.suspensionReboundDamping;
         // Each configured wheel carries 1/N of the actual downward load.
         // Averaging N copies preserves the preload, rather than dividing it twice.
         // Positive compression rate means the body is descending: damping pushes up.
         double preload = info.suspensionSpring > 0 ? ((MCH_EntityTank)car).carSuspensionLoad : 0;
         double response = preload + (normalized - SUSPENSION_REST) * info.suspensionSpring
               + wheel.suspensionCompressionRate * damping;
         totalResponse += tires ? Math.max(0, response) : response;
      }

      if(!car.worldObj.isRemote && this.wheels.length > 0) {
         car.motionY += totalResponse / this.wheels.length;
      }

      // A joint fit separates longitudinal and lateral slope on diagonal terrain.
      float terrainPitch = tires ? this.getCivilianTerrainPitch(x, z, info)
            : this.getLegacyTerrainPitch(x, z, info);
      this.targetRoll = MCH_CarTerrainPitch.approach(this.targetRoll, this.terrainRoll, 0.45F);
      // The stationary balance correction uses only the current support patch.
      if(Math.hypot(x, z) < (tires ? MCH_CarTerrainPitch.EPSILON : 0.03D)
            && (!this.terrainHasAxles || Float.isNaN(terrainPitch) || Math.abs(terrainPitch) < 0.01F)) {
         if(!support.exists() && car instanceof MCH_EntityTank) {
            support = ((MCH_EntityTank)car).getCivilianBodySupportBounds();
         }
         if(support.exists()) {
            float tipPitch = tip(this.weightedCenter.zCoord, support.minZ, support.maxZ, tires ? 18 : 45);
            float tipRoll = tip(0.0D, support.minX, support.maxX, tires ? 18 : 45);
            if(!Float.isNaN(tipPitch)) terrainPitch = tipPitch;
            if(!Float.isNaN(tipRoll)) this.targetRoll = MCH_CarTerrainPitch.approach(
                  this.targetRoll, tipRoll, car.worldObj.isRemote ? 0.28F : 0.45F);
         }
      }
      this.targetPitch = MCH_CarTerrainPitch.approach(this.targetPitch, terrainPitch,
            0.45F);
   }

   private static float tip(double center, double minimum, double maximum, double limit) {
      double overhang = center > maximum + 0.03D ? center - maximum
            : center < minimum - 0.03D ? center - minimum : 0.0D;
      return overhang == 0.0D ? Float.NaN
            : (float)MathHelper.clamp_double(Math.toDegrees(Math.atan2(overhang, 0.5D)), -limit, limit);
   }

   /** Settle wheel travel at the accepted or displayed body pose without a second spring impulse. */
   public void settleCivilianWheels() {
      MCH_EntityBaseVehicle car = this.parent;
      MCH_TankInfo info = ((MCH_EntityTank)car).getTankInfo();
      this.targetPitch = car.getRotPitch();
      this.targetRoll = car.getRotRoll();
      float yaw = car.getRotYaw();
      boolean tires = info.suspensionTireRadius > 0;
      double travel = info.suspensionTravel;
      for(MCH_EntityWheel wheel : this.wheels) {
         if(wheel == null || wheel.isDead || wheel.pos == null) continue;
         Vec3 anchor = tires ? wheel.suspensionAnchor(yaw, car.getRotPitch(), car.getRotRoll())
               : this.getWheelWorldPosition(car, wheel.pos);
         double compression, bottom;
         if(tires) {
            wheel.suspensionSupportY = wheel.suspensionSurface(anchor, info, yaw);
            wheel.suspensionCurrentSupported = !Double.isNaN(wheel.suspensionSupportY);
            wheel.onGround = wheel.suspensionCurrentSupported;
            compression = wheel.suspensionCompression(anchor, wheel.suspensionSupportY, info);
            bottom = anchor.yCoord + wheel.yOffset - travel * SUSPENSION_REST;
         } else {
            double measured = wheel.measureLegacyCompression(anchor, travel);
            wheel.suspensionCurrentSupported = measured >= 0;
            compression = measured >= 0 ? measured : wheel.legacyRequiredLift > 0 ? travel : 0;
            bottom = anchor.yCoord + wheel.legacySuspensionAnchorOffset() - travel;
         }
         if(!wheel.suspensionCompressionInitialized) {
            wheel.prevSuspensionCompression = (float)compression;
            wheel.suspensionCompressionInitialized = true;
         }
         wheel.suspensionCompressionRate = (float)compression - wheel.prevSuspensionCompression;
         wheel.suspensionCompression = (float)compression;
         wheel.setPosition(anchor.xCoord, bottom + compression, anchor.zCoord);
      }
   }

   public boolean isFrontAxle(double z) {
      return z >= (this.minZ + this.maxZ) * 0.5D;
   }

   /** At most one small puff per supported spinning axle every four client ticks. */
   public void particleCarWheelSlip(MCH_CarDrivetrain state) {
      if(!this.parent.worldObj.isRemote || this.parent.ticksExisted % 4 != 0) return;
      boolean frontDone = false, rearDone = false;
      for(int i = 0; i < Math.min(this.wheels.length, this.configuredFront.length); ++i) {
         MCH_EntityWheel wheel = this.wheels[i];
         boolean front = this.configuredFront[i];
         if(wheel == null || wheel.isDead || (front ? frontDone : rearDone)) continue;
         if(front ? !state.frontContact || state.frontSlip < 0.35F : !state.rearContact || state.rearSlip < 0.35F) continue;
         if(!wheel.hasCarGroundContact()) continue;
         mcheli.particles.MCH_ParticleParam puff = new mcheli.particles.MCH_ParticleParam(this.parent.worldObj,
               "smoke", wheel.posX, wheel.posY - wheel.yOffset + 0.02D, wheel.posZ);
         puff.size = 0.6F; puff.age = 12; puff.motionY = 0.025D;
         puff.setColor(0.35F, 0.65F, 0.65F, 0.65F);
         MCH_ParticlesUtil.spawnParticle(puff);
         if(front) frontDone = true;
         else rearDone = true;
      }
   }

   /** Existing wheel layout supplies points only; no wheel state is read as terrain height. */
   private float getLegacyTerrainPitch(double x, double z, MCH_TankInfo info) {
      MCH_EntityBaseVehicle car = this.parent;
      TerrainTrace trace = !car.worldObj.isRemote && (info.carGripDiagnostics
            || car instanceof MCH_EntityTank && MCH_WheelDiagnostics.hasViewer((MCH_EntityTank)car)) ? new TerrainTrace() : null;
      this.carDiagnosticTerrain = trace;
      double step = Math.max(0.0D, info.stepHeight);
      double referenceY = car.getUnrotatedBodyFloor();
      double clearance = car.height;
      // A blocked level-body probe is not evidence of level axle terrain. The
      // compound-body solver checks walls/headroom using the requested pose.

      double front = 0.0D, rear = 0.0D;
      int frontCount = 0, rearCount = 0;
      boolean axleFallback = false;
      boolean axleWalk = false;
      MCH_CarTerrainPitch.Contacts contacts = new MCH_CarTerrainPitch.Contacts();
      double yaw = Math.toRadians(car.getRotYaw());
      for(MCH_EntityWheel wheel : this.wheels) {
         if(wheel == null || wheel.isDead || wheel.pos == null) continue;
         // Use each transformed anchor's footprint, expressed in the yaw frame.
         // Suspension extension never changes X/Z along the world-vertical axis.
         Vec3 anchor = this.getWheelWorldPosition(car, wheel.pos);
         double dx = anchor.xCoord - car.posX, dz = anchor.zCoord - car.posZ;
         double localX = dx * Math.cos(yaw) + dz * Math.sin(yaw);
         double localZ = -dx * Math.sin(yaw) + dz * Math.cos(yaw);
         double height = this.walkCivilianTerrainHeight(localX, 0,
               localZ, x, z, referenceY, step, clearance);
         if(Double.isNaN(height)) {
            // Any gap in the walk, including an intermediate column, must still
            // allow an independently reachable axle surface. Do not reuse the last
            // tread's height as support across the gap.
            height = this.sampleLegacyTerrainHeight(localX, localZ,
                  x, z, referenceY, step, clearance);
            axleFallback |= !Double.isNaN(height);
         }
         if(Double.isNaN(height)) {
            // A stepped body can sit more than StepHeight above the center or
            // trailing axle while its leading axle is still reachable. Walk the
            // real treads back from that axle, bounding every local height change.
            double otherZ = wheel.pos.zCoord >= (this.minZ + this.maxZ) * 0.5D
                  ? this.minZ : this.maxZ;
            height = this.walkCivilianTerrainHeight(localX, otherZ,
                  localZ, x, z, referenceY, step, clearance);
            axleWalk |= !Double.isNaN(height);
         }
         if(Double.isNaN(height)) continue;
         contacts.add(localX, localZ, height);
         if(wheel.pos.zCoord >= this.weightedCenter.zCoord) {
            front += height; ++frontCount;
         } else {
            rear += height; ++rearCount;
         }
      }
      if(trace != null) {
         trace.frontCount = frontCount; trace.rearCount = rearCount;
         trace.front = frontCount > 0 ? front / frontCount : Double.NaN;
         trace.rear = rearCount > 0 ? rear / rearCount : Double.NaN;
      }
      float[] pose = contacts.orientation(car.getRotPitch(), car.getRotRoll());
      this.terrainHasAxles = frontCount > 0 && rearCount > 0;
      // Incomplete terrain constrains fewer directions. Bound its influence without
      // inserting zero-height contacts or assuming the missing wheels share a plane.
      float available = this.wheels.length > 0 ? (float)contacts.count / this.wheels.length : 0;
      if(!Float.isNaN(pose[0])) pose[0] = car.getRotPitch() + (pose[0] - car.getRotPitch()) * available;
      if(!Float.isNaN(pose[1])) pose[1] = car.getRotRoll() + (pose[1] - car.getRotRoll()) * available;
      this.terrainRoll = pose[1];
      float pitch = pose[0];
      if(trace != null) { trace.reason = contacts.count == 0 ? "missing_axle" : axleWalk ? "sampled_axle_walk"
            : axleFallback ? "sampled_fallback" : "sampled"; trace.pitch = pitch; }
      return pitch;
   }

   private double walkCivilianTerrainHeight(double localX, double startZ, double endZ,
         double x, double z, double referenceY, double step, double clearance) {
      double height = this.sampleLegacyTerrainHeight(localX, startZ, x, z,
            referenceY, step, clearance);
      // StepHeight bounds each adjacent tread, not the total rise across a car.
      // No missing column can inherit the preceding tread as support.
      int samples = Math.max(1, (int)Math.ceil(Math.abs(endZ - startZ) / 0.5D));
      for(int sample = 1; sample <= samples && !Double.isNaN(height); ++sample) {
         height = this.sampleLegacyTerrainHeight(localX,
               startZ + (endZ - startZ) * sample / samples,
               x, z, height, step, clearance);
      }
      return height;
   }

   private double sampleLegacyTerrainHeight(double localX, double localZ, double x, double z,
         double referenceY, double step, double clearance) {
      Vec3 point = this.getTransformedPosition(localX, 0, localZ,
            this.parent, this.parent.getRotYaw(), 0, 0);
      return this.sampleCivilianTerrainHeight(point.xCoord + x, point.zCoord + z, referenceY, step, clearance);
   }

   /** Fit the slope from independent tire contacts, with approach preview for the leading axle. */
   private float getCivilianTerrainPitch(double x, double z, MCH_TankInfo info) {
      MCH_EntityTank car = (MCH_EntityTank)this.parent;
      TerrainTrace trace = info.carGripDiagnostics || MCH_WheelDiagnostics.hasViewer(car) ? new TerrainTrace() : null;
      this.carDiagnosticTerrain = trace;
      float yaw = car.getRotYaw();
      double radians = Math.toRadians(yaw);
      double forward = z * Math.cos(radians) - x * Math.sin(radians);
      double speed = Math.hypot(x, z);
      double lowest = Double.POSITIVE_INFINITY;
      for(MCH_EntityWheel wheel : this.wheels) {
         if(wheel != null && !wheel.isDead && !Double.isNaN(wheel.suspensionSupportY))
            lowest = Math.min(lowest, wheel.suspensionSupportY);
      }
      boolean chassisSupported = lowest == Double.POSITIVE_INFINITY && car.onGround;

      double front = 0, rear = 0;
      int frontCount = 0, rearCount = 0;
      boolean previewed = false;
      MCH_CarTerrainPitch.Contacts contacts = new MCH_CarTerrainPitch.Contacts();
      for(MCH_EntityWheel wheel : this.wheels) {
         if(wheel == null || wheel.isDead || wheel.pos == null) continue;
         double height = wheel.suspensionSupportY;
         boolean frontWheel = this.isFrontAxle(wheel.pos.zCoord);
         Vec3 anchor = wheel.suspensionAnchor(yaw, car.getRotPitch(), car.getRotRoll());
         if(Double.isNaN(height) && (lowest != Double.POSITIVE_INFINITY || chassisSupported)) {
            // A tire at full extension still describes the slope below it.
            // These samples steer the body back toward a tread without adding grip or spring force.
            height = wheel.terrainBelowTire(anchor, info, yaw);
            previewed |= !Double.isNaN(height);
         }
         if(Math.abs(forward) > MCH_CarTerrainPitch.EPSILON && lowest != Double.POSITIVE_INFINITY
               && frontWheel == (forward > 0)) {
            double reference = Double.isNaN(height) ? lowest : height;
            // The bumper can meet a tread before the tire reaches it. Look ahead
            // only in the travel direction and only while a real tire carries load.
            double overhang = car.getCivilianOverhang(wheel.pos.zCoord, forward > 0);
            double look = speed + overhang * Math.abs(forward) / speed + info.suspensionTireRadius * 0.2D;
            double ahead = this.sampleCivilianTerrainHeight(anchor.xCoord + x / speed * look,
                  anchor.zCoord + z / speed * look, reference, info.stepHeight, car.height);
            if(!Double.isNaN(ahead) && ahead > reference + info.suspensionTravel * SUSPENSION_REST) {
               height = ahead;
               previewed = true;
            } else if(Double.isNaN(height)) {
               // Ease the unsupported leading axle into a reachable lower tread.
               // This height steers pitch only; the tire still has no grip or load.
               double lower = this.sampleCivilianTerrainHeight(anchor.xCoord + x,
                     anchor.zCoord + z, reference, info.stepHeight, car.height);
               if(!Double.isNaN(lower) && lower < reference - info.suspensionTravel * SUSPENSION_REST) {
                  height = lower;
                  previewed = true;
               }
            }
         }
         if(Double.isNaN(height)) continue;
         contacts.add(wheel.pos.xCoord, wheel.pos.zCoord, height - wheel.pos.yCoord);
         if(frontWheel) {
            front += height;
            ++frontCount;
         } else {
            rear += height;
            ++rearCount;
         }
      }
      float[] pose = contacts.orientation(car.getRotPitch(), car.getRotRoll());
      this.terrainHasAxles = frontCount > 0 && rearCount > 0;
      this.terrainRoll = pose[1];
      float pitch = pose[0];
      if(trace != null) {
         trace.frontCount = frontCount; trace.rearCount = rearCount;
         trace.front = frontCount > 0 ? front / frontCount : Double.NaN;
         trace.rear = rearCount > 0 ? rear / rearCount : Double.NaN;
         trace.reason = previewed ? "approach_tread" : contacts.count == 0 ? "missing_axle" : "tire_contact";
         trace.pitch = pitch;
      }
      return pitch;
   }

   private double sampleCivilianTerrainHeight(double wx, double wz, double referenceY, double step, double clearance) {
      double epsilon = MCH_CarTerrainPitch.EPSILON;
      AxisAlignedBB column = AxisAlignedBB.getBoundingBox(wx - epsilon, referenceY - step - epsilon, wz - epsilon,
            wx + epsilon, referenceY + step + clearance + epsilon, wz + epsilon);
      return MCH_CarTerrainPitch.highestSurface(this.getCivilianTerrainBoxes(column),
            column, referenceY, step, clearance);
   }

   List<AxisAlignedBB> getCivilianTerrainBoxes(AxisAlignedBB area) {
      return MCH_EntityWheel.getBlockCollisionBoxes(this.parent, area);
   }

   public float getRenderWheelTravel(double x, double z, float tickTime) {
      MCH_EntityWheel closest = null;
      double closestDistance = Double.POSITIVE_INFINITY;
      for(MCH_EntityWheel wheel : this.wheels) {
         if(wheel == null || wheel.pos == null) {
            continue;
         }
         double dx = wheel.pos.xCoord - x;
         double dz = wheel.pos.zCoord - z;
         double distance = dx * dx + dz * dz;
         if(distance < closestDistance) {
            closest = wheel;
            closestDistance = distance;
         }
      }
      // Model packs are free to use decorative or differently arranged wheels.
      if(closest == null || closestDistance > 0.85D * 0.85D) {
         return 0.0F;
      }
      float compression = closest.prevSuspensionCompression
            + (closest.suspensionCompression - closest.prevSuspensionCompression) * tickTime;
      float travel = ((MCH_EntityTank)this.parent).getTankInfo().suspensionTravel;
      return MathHelper.clamp_float(compression, 0, travel) - travel * SUSPENSION_REST;
   }

   /** World-vertical suspension displacement expressed in the interpolated model frame. */
   public Vec3 getRenderSuspensionAxis(float tickTime) {
      float yaw = this.parent.calcRotYaw(tickTime);
      float pitch = this.parent.calcRotPitch(tickTime);
      float roll = this.parent.calcRotRoll(tickTime);
      Vec3 right = MCH_Lib.RotVec3(1, 0, 0, -yaw, -pitch, -roll);
      Vec3 up = MCH_Lib.RotVec3(0, 1, 0, -yaw, -pitch, -roll);
      Vec3 forward = MCH_Lib.RotVec3(0, 0, 1, -yaw, -pitch, -roll);
      return Vec3.createVectorHelper(right.yCoord, up.yCoord, forward.yCoord);
   }

   /** No support is inferred here; a bounded lift still requires present body/wheel contact. */
   double getLegacySuspensionLift() {
      double lift = 0;
      for(MCH_EntityWheel wheel : this.wheels) {
         if(wheel == null || wheel.isDead || wheel.pos == null) continue;
         Vec3 anchor = this.getWheelWorldPosition(this.parent, wheel.pos);
         wheel.measureLegacyCompression(anchor, ((MCH_EntityTank)this.parent).getTankInfo().suspensionTravel);
         lift = Math.max(lift, wheel.legacyRequiredLift);
      }
      return lift;
   }

   private Vec3 getWheelWorldPosition(MCH_EntityBaseVehicle vehicle, Vec3 position) {
      Vec3 anchor = vehicle instanceof MCH_EntityTank ? ((MCH_EntityTank)vehicle).getSteeringWheelAnchor(position) : position;
      return vehicle.getTransformedPosition(anchor);
   }

   public Vec3 getTransformedPosition(double x, double y, double z, MCH_EntityBaseVehicle ac, float yaw, float pitch, float roll) {
      if(ac instanceof MCH_EntityTank && ((MCH_EntityTank)ac).isArticulatedSection(z)) {
         Vec3 anchor = ((MCH_EntityTank)ac).getSteeringWheelAnchor(Vec3.createVectorHelper(x, y, z));
         x = anchor.xCoord;
         y = anchor.yCoord;
         z = anchor.zCoord;
      }
      Vec3 v = MCH_Lib.RotVec3(x, y, z, -yaw, -pitch, -roll);
      return v.addVector(ac.posX, ac.posY, ac.posZ);
   }

   public void updateBlock() {
      MCH_Config configuration = MCH_MOD.config;
      this.trampleGrassUnderWheels();
      if(MCH_Config.Collision_DestroyBlock.prmBool) {
         MCH_EntityBaseVehicle ac = this.parent;
         MCH_EntityWheel[] iteratedValues = this.wheels;
         int iteratedValueCount = iteratedValues.length;

         for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            MCH_EntityWheel w = iteratedValues[iteratedValueIndex];
            Vec3 v = this.getWheelWorldPosition(ac, w.pos);
            int x = (int)(v.xCoord + 0.5D);
            int y = (int)(v.yCoord + 0.5D);
            int z = (int)(v.zCoord + 0.5D);
            Block block = ac.worldObj.getBlock(x, y, z);
            if(block == W_Block.getSnowLayer()) {
               ac.worldObj.setBlockToAir(x, y, z);
            }

            if(block == Blocks.waterlily || block == Blocks.cake) {
               W_WorldFunc.destroyBlock(ac.worldObj, x, y, z, false);
            }
         }

      }
   }

   private void trampleGrassUnderWheels() {
      MCH_EntityBaseVehicle ac = this.parent;
      if(ac == null || ac.worldObj == null || ac.worldObj.isRemote || this.wheels == null || this.wheels.length <= 0) {
         return;
      }

      double horizontalMotionSq = ac.motionX * ac.motionX + ac.motionZ * ac.motionZ;
      if(horizontalMotionSq < 1.0E-4D && Math.abs(this.prevYaw - ac.getRotYaw()) < 0.05F) {
         return;
      }

      for(int i = 0; i < this.wheels.length; ++i) {
         MCH_EntityWheel w = this.wheels[i];
         if(w == null || w.pos == null) {
            continue;
         }

         Vec3 v = this.getWheelWorldPosition(ac, w.pos);
         int x = MathHelper.floor_double(v.xCoord + 0.5D);
         int y = MathHelper.floor_double(v.yCoord - 0.5D);
         int z = MathHelper.floor_double(v.zCoord + 0.5D);
         Block block = ac.worldObj.getBlock(x, y, z);
         if(Block.isEqualTo(block, Blocks.air)) {
            --y;
            block = ac.worldObj.getBlock(x, y, z);
         }

         if(Block.isEqualTo(block, Blocks.grass)) {
            ac.worldObj.setBlock(x, y, z, Blocks.dirt, 0, 3);
         }
      }
   }

   public void particleLandingGear() {
      if(this.wheels.length > 0) {
         MCH_EntityBaseVehicle ac = this.parent;
         double d = ac.motionX * ac.motionX + ac.motionZ * ac.motionZ + (double)Math.abs(this.prevYaw - ac.getRotYaw());
         this.prevYaw = ac.getRotYaw();
         if(d > 0.001D) {
            for(int i = 0; i < 2; ++i) {
               MCH_EntityWheel w = this.wheels[rand.nextInt(this.wheels.length)];
               Vec3 v = this.getWheelWorldPosition(ac, w.pos);
               int x = MathHelper.floor_double(v.xCoord + 0.5D);
               int y = MathHelper.floor_double(v.yCoord - 0.5D);
               int z = MathHelper.floor_double(v.zCoord + 0.5D);
               Block block = ac.worldObj.getBlock(x, y, z);
               if(Block.isEqualTo(block, Blocks.air)) {
                  y = MathHelper.floor_double(v.yCoord + 0.5D);
                  block = ac.worldObj.getBlock(x, y, z);
               }

               if(!Block.isEqualTo(block, Blocks.air)) {
                  MCH_ParticlesUtil.spawnParticleTileCrack(ac.worldObj, x, y, z, v.xCoord + ((double)rand.nextFloat() - 0.5D), v.yCoord + 0.1D, v.zCoord + ((double)rand.nextFloat() - 0.5D), -ac.motionX * 4.0D + ((double)rand.nextFloat() - 0.5D) * 0.1D, (double)rand.nextFloat() * 0.5D, -ac.motionZ * 4.0D + ((double)rand.nextFloat() - 0.5D) * 0.1D);
               }
            }
         }

      }
   }

}
