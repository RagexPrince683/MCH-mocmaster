package mcheli.tank;

import java.util.ArrayList;
import java.util.List;

import mcheli.aircraft.MCH_BoundingBox;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntityHitBox;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.wrapper.W_Entity;
import mcheli.wrapper.W_Lib;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.block.Block;
import net.minecraft.crash.CrashReport;
import net.minecraft.crash.CrashReportCategory;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public class MCH_EntityWheel extends W_Entity {
   private static final double TREAD_SHOULDER = 0.475D;

   private MCH_EntityBaseVehicle parents;
   public Vec3 pos;
   boolean isPlus;
   public float suspensionCompression;
   public float prevSuspensionCompression;
   public float suspensionCompressionRate;
   public boolean suspensionCurrentSupported;
   public boolean suspensionCompressionInitialized;
   public double suspensionSupportY = Double.NaN;
   // Compatibility for crawler and add-on definitions using the legacy box anchor.
   double legacyRequiredLift;


   public MCH_EntityWheel(World w) {
      super(w);
      this.setSize(1.0F, 1.0F);
      super.stepHeight = 1.5F;
      super.isImmuneToFire = true;
      this.isPlus = false;
   }

   public void setWheelPos(Vec3 pos, Vec3 weightedCenter) {
      this.pos = pos;
      this.isPlus = pos.zCoord >= weightedCenter.zCoord;
   }

   //public MCH_BoundingBox copy() {
   //   return new MCH_BoundingBox(this.offsetX, this.offsetY, this.offsetZ, this.width, this.height, this.damegeFactor);
   //}

   public void travelToDimension(int p_71027_1_) {}

   public MCH_EntityBaseVehicle getParents() {
      return this.parents;
   }

   public void setParents(MCH_EntityBaseVehicle parents) {
      this.parents = parents;
   }

   protected void readEntityFromNBT(NBTTagCompound p_70037_1_) {
      this.setDead();
   }

   protected void writeEntityToNBT(NBTTagCompound p_70014_1_) {}

   /** Actual support at the current wheel position, independent of paired onGround flags. */
   public boolean hasGroundContact() {
      if(this.isDead || this.worldObj == null || this.boundingBox == null) return false;
      double probe = -0.05D;
      List boxes = this.getCollidingBoundingBoxes(this, this.boundingBox.addCoord(0.0D, probe, 0.0D));
      return hasGroundSupport(this.boundingBox, boxes);
   }

   /** Correct low collision anchors without changing authored model positions or terrain pose. */
   double legacySuspensionAnchorOffset() {
      double levelBottom = this.parents.posY + this.pos.yCoord + this.boundingBox.minY - this.posY;
      return Math.max(0.0D, Math.min(this.parents.getUnrotatedBodyFloor() - levelBottom,
            this.boundingBox.maxY - this.boundingBox.minY));
   }

   double measureLegacyCompression(Vec3 anchor, double travel) {
      AxisAlignedBB probe = this.boundingBox.copy();
      double centerX = (probe.minX + probe.maxX) * 0.5D;
      double centerZ = (probe.minZ + probe.maxZ) * 0.5D;
      double anchorOffset = this.legacySuspensionAnchorOffset();
      // Keep the level reference independent of pitch/roll so unequal wheel heights
      // still describe terrain. Bound normalization and the tracking skin by the
      // original wheel height; a box wholly below the body floor gains no reach.
      double lift = Math.max(0.0D, Math.min(0.05D, probe.maxY - probe.minY - anchorOffset));
      probe.offset(anchor.xCoord - centerX, anchor.yCoord - this.posY + anchorOffset + lift,
            anchor.zCoord - centerZ);

      // Select real top faces rather than calculateYOffset alone: an overlapping
      // start box cannot produce a downward hit with that API. Neither the skin
      // nor overlap recovery extends the lower suspension endpoint.
      double sweep = -(travel + 0.08D + lift);
      List boxes = this.getBlockCollisionBoxes(this, probe.addCoord(0.0D, sweep, 0.0D));
      double anchorBottom = probe.minY - lift;
      double highest = Double.NaN;
      double requiredLift = 0;
      for(int i = 0; i < boxes.size(); ++i) {
         AxisAlignedBB box = (AxisAlignedBB)boxes.get(i);
         if(box.maxX <= probe.minX || box.minX >= probe.maxX
               || box.maxZ <= probe.minZ || box.minZ >= probe.maxZ) continue;
         if(box.maxY < anchorBottom - travel - 0.08D - 1.0E-5D) continue;
         if(box.maxY > anchorBottom + lift + 1.0E-5D) {
            // This is over-compression, not an unsupported downward sweep. Only
            // the body solver may lift the chassis, within its existing budget.
            if(box.minY <= probe.minY + 1.0E-5D)
               requiredLift = Math.max(requiredLift, box.maxY - anchorBottom);
            continue;
         }
         if(Double.isNaN(highest) || box.maxY > highest) highest = box.maxY;
      }
      this.legacyRequiredLift = requiredLift;
      this.suspensionSupportY = requiredLift > 0 ? Double.NaN : highest;
      if(Double.isNaN(this.suspensionSupportY)) return -1.0D;
      return MathHelper.clamp_double(travel + highest - anchorBottom, 0.0D, travel);
   }

   Vec3 suspensionAnchor(float yaw, float pitch, float roll) {
      return this.suspensionAnchor(new MCH_CarCollisionBox.Rotation(yaw, pitch, roll));
   }

   private Vec3 suspensionAnchor(MCH_CarCollisionBox.Rotation rotation) {
      return rotation.at(this.pos, this.parents.posX, this.parents.posY, this.parents.posZ);
   }

   /**
    * Two overlapping chords approximate the tire's rounded tread. The wider chord
    * meets a riser above the lowest tread, in either direction. Y stays vertical
    * because compression is measured along world Y.
    */
   void addBumpStops(List<MCH_CarCollisionBox> body, MCH_TankInfo info, MCH_CarCollisionBox.Rotation rotation,
         MCH_CarCollisionBox.Rotation yaw, double lift, double pitchRollArc, double yawArc) {
      Vec3 anchor = this.suspensionAnchor(rotation);
      double reach = this.pos.lengthVector() + info.suspensionTireRadius * 2 + info.suspensionTireWidth;
      double margin = reach * (pitchRollArc + yawArc);
      double verticalMargin = reach * pitchRollArc;
      body.add(this.tireChord(anchor, info, yaw, lift, 0, margin, verticalMargin));
      body.add(this.tireChord(anchor, info, yaw, lift, info.suspensionTireRadius * TREAD_SHOULDER, margin, verticalMargin));
   }

   private MCH_CarCollisionBox tireChord(Vec3 anchor, MCH_TankInfo info, MCH_CarCollisionBox.Rotation yaw, double lift,
         double shoulder, double margin, double verticalMargin) {
      double radius = info.suspensionTireRadius;
      double height = radius * (shoulder == 0 ? 1.9D : 1.05D);
      double depth = radius * (shoulder == 0 ? 0.8D : 1.7D);
      MCH_BoundingBox chord = new MCH_BoundingBox(0, height * 0.5D, 0,
            (float)(info.suspensionTireWidth + 2 * margin), (float)(height + 2 * verticalMargin),
            (float)(depth + 2 * margin), 1);
      yaw.position(chord, anchor.xCoord,
            anchor.yCoord + lift + shoulder + info.suspensionTravel * MCH_WheelManager.SUSPENSION_REST,
            anchor.zCoord);
      return new MCH_CarCollisionBox(chord, true);
   }

   /** Effective tread height under the given pose, accounting for the curved shoulder. */
   double suspensionSurface(Vec3 anchor, MCH_TankInfo info, float yaw) {
      return this.treadSurface(anchor, info, yaw, 0, false);
   }

   /** Read-only terrain below an extended tire, used for chassis alignment and clearance recovery. */
   double terrainBelowTire(Vec3 anchor, MCH_TankInfo info, float yaw) {
      return this.treadSurface(anchor, info, yaw, info.stepHeight, false);
   }

   boolean looseCarContact;

   private double treadSurface(Vec3 anchor, MCH_TankInfo info, float yaw, double extraDepth, boolean sampleMaterial) {
      // Tracking quantizes client position to 1/32 block. Server contact uses a
      // much smaller skin, so a wheel against a vertical face cannot supply grip.
      double skin = this.worldObj.isRemote ? 0.04D : 1.0E-4D;
      double sweep = info.suspensionTravel + skin * 2 + extraDepth;
      MCH_CarCollisionBox.Rotation heading = new MCH_CarCollisionBox.Rotation(yaw, 0, 0);
      double shoulder = info.suspensionTireRadius * TREAD_SHOULDER;
      MCH_CarCollisionBox center = this.tireChord(anchor, info, heading, skin, 0, 0, 0);
      MCH_CarCollisionBox rim = this.tireChord(anchor, info, heading, skin, shoulder, 0, 0);
      double surface = Double.NEGATIVE_INFINITY;
      AxisAlignedBB support = null;
      for(AxisAlignedBB obstacle : getBlockCollisionBoxes(this.parents, center.bounds.func_111270_a(rim.bounds)
            .addCoord(0, -sweep, 0))) {
         if(obstacle.maxY > surface && obstacle.maxY <= center.bounds.minY && center.clip(obstacle, 1, -sweep) > -sweep) {
            surface = obstacle.maxY;
            support = obstacle;
         }
         if(obstacle.maxY - shoulder > surface && obstacle.maxY <= rim.bounds.minY && rim.clip(obstacle, 1, -sweep) > -sweep) {
            surface = obstacle.maxY - shoulder;
            support = obstacle;
         }
      }
      if(sampleMaterial && support != null) {
         int x = MathHelper.floor_double(MathHelper.clamp_double(anchor.xCoord, support.minX + skin, support.maxX - skin));
         int z = MathHelper.floor_double(MathHelper.clamp_double(anchor.zCoord, support.minZ + skin, support.maxZ - skin));
         net.minecraft.block.material.Material material = this.worldObj.getBlock(x,
               MathHelper.floor_double(support.maxY - 1.0E-4D), z).getMaterial();
         this.looseCarContact = material == net.minecraft.block.material.Material.ground
               || material == net.minecraft.block.material.Material.grass || material == net.minecraft.block.material.Material.sand
               || material == net.minecraft.block.material.Material.snow || material == net.minecraft.block.material.Material.craftedSnow;
      }
      return surface == Double.NEGATIVE_INFINITY ? Double.NaN : surface;
   }

   double suspensionCompression(Vec3 anchor, double surface, MCH_TankInfo info) {
      return Double.isNaN(surface) ? 0 : MathHelper.clamp_double(surface - anchor.yCoord
            + info.suspensionTravel * MCH_WheelManager.SUSPENSION_REST, 0, info.suspensionTravel);
   }

   /** Grip-only support sweep. The invisible suspension box is not the rendered tire patch. */
   public boolean hasCarGroundContact() {
      this.looseCarContact = false;
      if(this.isDead || this.worldObj == null || this.boundingBox == null || this.parents == null || this.pos == null) return false;
      AxisAlignedBB box = this.boundingBox.copy();
      // Use the actual box offset/height, including ySize, rather than assuming
      // every authored wheel anchor is above the body's collision floor.
      Vec3 anchor = this.parents.getTransformedPosition(this.pos);
      double targetBottom = anchor.yCoord + box.minY - this.posY;
      MCH_TankInfo info = this.parents instanceof MCH_EntityTank ? ((MCH_EntityTank)this.parents).getTankInfo() : null;
      if(info != null && info.civilianCarGrip) {
         if(info.suspensionTireRadius == 0) {
            double savedY = this.suspensionSupportY;
            double savedLift = this.legacyRequiredLift;
            boolean contact = this.measureLegacyCompression(anchor, info.suspensionTravel) >= 0;
            this.suspensionSupportY = savedY;
            this.legacyRequiredLift = savedLift;
            return contact;
         }
         MCH_EntityTank tank = (MCH_EntityTank)this.parents;
         float yaw = tank.suspensionYaw();
         Vec3 rest = this.suspensionAnchor(yaw, tank.suspensionPitch(), tank.suspensionRoll());
         boolean sampleMaterial = MCH_CivilianWorkshop.Slot.TIRES.value(tank.getCivilianWorkshop()) != 0;
         return !Double.isNaN(this.treadSurface(rest, info, yaw, 0, sampleMaterial));
      }
      double bodyBottom = this.parents.getUnrotatedBodyFloor();
      double restGap = Math.max(0.0D, targetBottom - bodyBottom);
      // Low anchors (e.g. Chiron Y=-0.74) put the invisible box through the road.
      // calculateYOffset cannot find downward support from an overlapping box.
      // Move only the query bottom to the body floor within the anchored wheel's
      // real height; never promote a box wholly below that floor into contact.
      double height = box.maxY - box.minY;
      double supportBottom = Math.max(targetBottom, Math.min(bodyBottom, targetBottom + height));
      // A suspension wheel can lag below the body during takeoff. Never use that stale support.
      double queryBottom = Math.max(box.minY, supportBottom);
      // Entity tracking floors client positions to 1/32 block. A grounded body's
      // interpolated floor can therefore sit just inside the road, where a downward
      // calculateYOffset finds no support. Lift through the existing collision skin,
      // within the anchored box height, and extend the sweep by exactly that lift.
      // Its lower endpoint is unchanged: unsupported/airborne wheels gain no reach.
      double lift = Math.max(0.0D, Math.min(0.05D, targetBottom + height - queryBottom));
      box.offset(0.0D, queryBottom + lift - box.minY, 0.0D);
      double reach = 0.05D + restGap + lift;
      return hasGroundSupport(box, this.getCollidingBoundingBoxes(this, box.addCoord(0.0D, -reach, 0.0D)), reach);
   }

   static boolean hasGroundSupport(AxisAlignedBB wheelBox, List boxes) {
      return hasGroundSupport(wheelBox, boxes, 0.05D);
   }

   static boolean hasGroundSupport(AxisAlignedBB wheelBox, List boxes, double reach) {
      double probe = -reach;
      for(int i = 0; i < boxes.size(); ++i) {
         if(((AxisAlignedBB)boxes.get(i)).calculateYOffset(wheelBox, probe) > probe) return true;
      }
      return false;
   }

   public void moveEntity(double parX, double parY, double parZ) {
      super.worldObj.theProfiler.startSection("move");
      super.ySize *= 0.4F;
      double nowPosX = super.posX;
      double nowPosY = super.posY;
      double nowPosZ = super.posZ;
      double mx = parX;
      double my = parY;
      double mz = parZ;
      AxisAlignedBB axisalignedbb = super.boundingBox.copy();
      List list = this.getCollidingBoundingBoxes(this, super.boundingBox.addCoord(parX, parY, parZ));

      for(int flag1 = 0; flag1 < list.size(); ++flag1) {
         parY = ((AxisAlignedBB)list.get(flag1)).calculateYOffset(super.boundingBox, parY);
      }

      super.boundingBox.offset(0.0D, parY, 0.0D);
      boolean isValid = super.onGround || my != parY && my < 0.0D;

      int bkParY;
      for(bkParY = 0; bkParY < list.size(); ++bkParY) {
         parX = ((AxisAlignedBB)list.get(bkParY)).calculateXOffset(super.boundingBox, parX);
      }

      super.boundingBox.offset(parX, 0.0D, 0.0D);

      for(bkParY = 0; bkParY < list.size(); ++bkParY) {
         parZ = ((AxisAlignedBB)list.get(bkParY)).calculateZOffset(super.boundingBox, parZ);
      }

      super.boundingBox.offset(0.0D, 0.0D, parZ);
      if(super.stepHeight > 0.0F && isValid && super.ySize < 0.05F && (mx != parX || mz != parZ)) {
         double bkParX = parX;
         double result = parY;
         double bkParZ = parZ;
         parX = mx;
         parY = (double)super.stepHeight;
         parZ = mz;
         AxisAlignedBB throwable = super.boundingBox.copy();
         super.boundingBox.setBB(axisalignedbb);
         list = this.getCollidingBoundingBoxes(this, super.boundingBox.addCoord(mx, parY, mz));

         int crashreport;
         for(crashreport = 0; crashreport < list.size(); ++crashreport) {
            parY = ((AxisAlignedBB)list.get(crashreport)).calculateYOffset(super.boundingBox, parY);
         }

         super.boundingBox.offset(0.0D, parY, 0.0D);

         for(crashreport = 0; crashreport < list.size(); ++crashreport) {
            parX = ((AxisAlignedBB)list.get(crashreport)).calculateXOffset(super.boundingBox, parX);
         }

         super.boundingBox.offset(parX, 0.0D, 0.0D);

         for(crashreport = 0; crashreport < list.size(); ++crashreport) {
            parZ = ((AxisAlignedBB)list.get(crashreport)).calculateZOffset(super.boundingBox, parZ);
         }

         super.boundingBox.offset(0.0D, 0.0D, parZ);
         parY = (double)(-super.stepHeight);

         for(crashreport = 0; crashreport < list.size(); ++crashreport) {
            parY = ((AxisAlignedBB)list.get(crashreport)).calculateYOffset(super.boundingBox, parY);
         }

         super.boundingBox.offset(0.0D, parY, 0.0D);
         if(bkParX * bkParX + bkParZ * bkParZ >= parX * parX + parZ * parZ) {
            parX = bkParX;
            parY = result;
            parZ = bkParZ;
            super.boundingBox.setBB(throwable);
         }
      }

      super.worldObj.theProfiler.endSection();
      super.worldObj.theProfiler.startSection("rest");
      super.posX = (super.boundingBox.minX + super.boundingBox.maxX) / 2.0D;
      super.posY = super.boundingBox.minY + (double)super.yOffset - (double)super.ySize;
      super.posZ = (super.boundingBox.minZ + super.boundingBox.maxZ) / 2.0D;
      super.isCollidedHorizontally = mx != parX || mz != parZ;
      super.isCollidedVertically = my != parY;
      super.onGround = my != parY && my < 0.0D;
      super.isCollided = super.isCollidedHorizontally || super.isCollidedVertically;
      this.updateFallState(parY, super.onGround);
      if(mx != parX) {
         super.motionX = 0.0D;
      }

      if(my != parY) {
         super.motionY = 0.0D;
      }

      if(mz != parZ) {
         super.motionZ = 0.0D;
      }

      try {
         this.doBlockCollisions();
      } catch (Throwable throwable2) {
         CrashReport crashReport = CrashReport.makeCrashReport(throwable2, "Checking entity tile collision");
         CrashReportCategory crashreportcategory = crashReport.makeCategory("Entity being checked for collision");
         this.addEntityCrashInfo(crashreportcategory);
      }

      super.worldObj.theProfiler.endSection();
   }

   static List<AxisAlignedBB> getBlockCollisionBoxes(Entity par1Entity, AxisAlignedBB par2AxisAlignedBB) {
      List<AxisAlignedBB> collidingBoundingBoxes = new ArrayList<AxisAlignedBB>();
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
                     j2.addCollisionBoxesToList(par1Entity.worldObj, d0, list, l1, par2AxisAlignedBB, collidingBoundingBoxes, par1Entity);
                  }
               }
            }
         }
      }

      return collidingBoundingBoxes;
   }

   public List getCollidingBoundingBoxes(Entity par1Entity, AxisAlignedBB par2AxisAlignedBB) {
      List collidingBoundingBoxes = this.getBlockCollisionBoxes(par1Entity, par2AxisAlignedBB);
      double result = 0.25D;
      List entities = par1Entity.worldObj.getEntitiesWithinAABBExcludingEntity(par1Entity, par2AxisAlignedBB.expand(result, result, result));

      for(int index = 0; index < entities.size(); ++index) {
         Entity entity = (Entity)entities.get(index);
         if(!W_Lib.isEntityLivingBase(entity) && !(entity instanceof MCH_EntitySeat) && !(entity instanceof MCH_EntityHitBox) && entity != this.parents) {
            AxisAlignedBB axisalignedbb1 = entity.getBoundingBox();
            if(axisalignedbb1 != null && axisalignedbb1.intersectsWith(par2AxisAlignedBB)) {
               collidingBoundingBoxes.add(axisalignedbb1);
            }

            axisalignedbb1 = par1Entity.getCollisionBox(entity);
            if(axisalignedbb1 != null && axisalignedbb1.intersectsWith(par2AxisAlignedBB)) {
               collidingBoundingBoxes.add(axisalignedbb1);
            }
         }
      }

      return collidingBoundingBoxes;
   }
}
