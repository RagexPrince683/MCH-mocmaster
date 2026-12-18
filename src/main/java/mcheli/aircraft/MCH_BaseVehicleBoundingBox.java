package mcheli.aircraft;

import mcheli.weapon.MCH_ProjectileDamage;


import java.util.List;
import mcheli.ship.MCH_EntityShip;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;


public class MCH_BaseVehicleBoundingBox extends AxisAlignedBB {

   private final MCH_EntityBaseVehicle ac;
   private final boolean physical;


   protected MCH_BaseVehicleBoundingBox(MCH_EntityBaseVehicle ac) {
      this(ac, false);
   }

   protected MCH_BaseVehicleBoundingBox(MCH_EntityBaseVehicle ac, boolean physical) {
      super(ac.boundingBox.minX, ac.boundingBox.minY, ac.boundingBox.minZ, ac.boundingBox.maxX, ac.boundingBox.maxY, ac.boundingBox.maxZ);
      this.ac = ac;
      this.physical = physical;
   }

   public AxisAlignedBB NewAABB(double p_72324_1_, double p_72324_3_, double p_72324_5_, double p_72324_7_, double p_72324_9_, double p_72324_11_) {
      return (new MCH_BaseVehicleBoundingBox(this.ac, this.physical)).setBounds(p_72324_1_, p_72324_3_, p_72324_5_, p_72324_7_, p_72324_9_, p_72324_11_);
   }




   public double getDistSq(AxisAlignedBB a1, AxisAlignedBB a2) {
      double x1 = (a1.maxX + a1.minX) / 2.0D;
      double y1 = (a1.maxY + a1.minY) / 2.0D;
      double z1 = (a1.maxZ + a1.minZ) / 2.0D;
      double x2 = (a2.maxX + a2.minX) / 2.0D;
      double y2 = (a2.maxY + a2.minY) / 2.0D;
      double z2 = (a2.maxZ + a2.minZ) / 2.0D;
      double dx = x1 - x2;
      double dy = y1 - y2;
      double dz = z1 - z2;
      return dx * dx + dy * dy + dz * dz;
   }

   /**
    * Aircraft hit boxes are composite for ray tracing and damage, but only ships
    * expose those boxes as walkable world collision.  Resolving against each
    * component independently also prevents the small primary aircraft box from
    * blocking horizontal movement when a player is merely touching a deck box.
    */
   private boolean hasDeckCollision() {
      return this.ac instanceof MCH_EntityShip;
   }

   private boolean isDeckTopContact(AxisAlignedBB deck, AxisAlignedBB other, boolean movingOnX) {
      final double bobTolerance = 0.6D;
      boolean overlapsPerpendicularAxis = movingOnX
              ? other.maxZ > deck.minZ && other.minZ < deck.maxZ
              : other.maxX > deck.minX && other.minX < deck.maxX;
      return overlapsPerpendicularAxis
              && other.minY >= deck.maxY - bobTolerance
              && other.minY <= deck.maxY + bobTolerance;
   }

   @Override
   public double calculateXOffset(AxisAlignedBB other, double offset) {
      if(!this.hasDeckCollision() || !this.isDeckTopContact(this, other, true)) {
         offset = super.calculateXOffset(other, offset);
      }
      for(MCH_BoundingBox bb : this.ac.getCalculatedExtraBoundingBoxes()) {
         if(this.ac.isPhysicalBoundingBox(bb) && (!this.hasDeckCollision() || !this.isDeckTopContact(bb.boundingBox, other, true))) {
            offset = bb.boundingBox.calculateXOffset(other, offset);
         }
      }
      return offset;
   }

   private boolean isDeckSupportContact(AxisAlignedBB deck, AxisAlignedBB other) {
      final double supportTolerance = 0.6D;
      return other.maxX > deck.minX && other.minX < deck.maxX
              && other.maxZ > deck.minZ && other.minZ < deck.maxZ
              && other.minY >= deck.maxY - supportTolerance
              && other.minY <= deck.maxY + supportTolerance;
   }

   @Override
   public double calculateYOffset(AxisAlignedBB other, double offset) {
      offset = super.calculateYOffset(other, offset);
      for(MCH_BoundingBox bb : this.ac.getCalculatedExtraBoundingBoxes()) {
         if(!this.ac.isPhysicalBoundingBox(bb)) continue;
         AxisAlignedBB deck = bb.boundingBox;
         AxisAlignedBB previousDeck = bb.backupBoundingBox;
         offset = deck.calculateYOffset(other, offset);

         // When a floating deck rises into an entity, vanilla's Y resolver sees
         // overlapping boxes and no longer treats the deck as floor support. Use
         // the previous top for that one transition; finishDeckMovement then
         // carries the entity by the matching surface delta.
         if(this.hasDeckCollision() && this.ac.canFloatWater() && deck.maxY > previousDeck.maxY
                 && this.isDeckSupportContact(previousDeck, other)) {
            offset = previousDeck.calculateYOffset(other, offset);
         }
      }
      return offset;
   }

   @Override
   public double calculateZOffset(AxisAlignedBB other, double offset) {
      if(!this.hasDeckCollision() || !this.isDeckTopContact(this, other, false)) {
         offset = super.calculateZOffset(other, offset);
      }
      for(MCH_BoundingBox bb : this.ac.getCalculatedExtraBoundingBoxes()) {
         if(this.ac.isPhysicalBoundingBox(bb) && (!this.hasDeckCollision() || !this.isDeckTopContact(bb.boundingBox, other, false))) {
            offset = bb.boundingBox.calculateZOffset(other, offset);
         }
      }
      return offset;
   }

   /** Test physical envelopes for movement and composite geometry for broad-phase hit queries. */
   public boolean intersectsWith(AxisAlignedBB aabb) {
      MCH_BoundingBox primary = this.ac.getPrimaryBoundingBox();
      if(primary != null ? primary.intersectsWith(aabb) : super.intersectsWith(aabb)) return true;
      for(MCH_BoundingBox box : this.physical ? this.ac.getCalculatedExtraBoundingBoxes() : this.ac.getCalculatedDamageBoundingBoxes()) {
         if(!this.physical && !this.ac.prepareDamageBox(box)) continue;
         if(this.ac.isPhysicalBoundingBox(box)) {
            // The movement resolver uses these same axis-aligned envelopes.
            if(box.boundingBox.intersectsWith(aabb)) return true;
         } else if(!this.physical && box.intersectsWith(aabb)) {
            return true;
         }
      }
      return false;
   }

   /** Optional compatibility contract: this instance represents movement obstacles. */
   public boolean isPhysicalCollisionBox() {
      return this.physical;
   }
   public AxisAlignedBB expand(double p_72314_1_, double p_72314_3_, double p_72314_5_) {
      double d3 = super.minX - p_72314_1_;
      double d4 = super.minY - p_72314_3_;
      double d5 = super.minZ - p_72314_5_;
      double d6 = super.maxX + p_72314_1_;
      double d7 = super.maxY + p_72314_3_;
      double d8 = super.maxZ + p_72314_5_;
      return this.NewAABB(d3, d4, d5, d6, d7, d8);
   }

   public AxisAlignedBB func_111270_a(AxisAlignedBB p_111270_1_) {
      double d0 = Math.min(super.minX, p_111270_1_.minX);
      double d1 = Math.min(super.minY, p_111270_1_.minY);
      double d2 = Math.min(super.minZ, p_111270_1_.minZ);
      double d3 = Math.max(super.maxX, p_111270_1_.maxX);
      double d4 = Math.max(super.maxY, p_111270_1_.maxY);
      double d5 = Math.max(super.maxZ, p_111270_1_.maxZ);
      return this.NewAABB(d0, d1, d2, d3, d4, d5);
   }

   public AxisAlignedBB addCoord(double p_72321_1_, double p_72321_3_, double p_72321_5_) {
      double d3 = super.minX;
      double d4 = super.minY;
      double d5 = super.minZ;
      double d6 = super.maxX;
      double d7 = super.maxY;
      double d8 = super.maxZ;
      if(p_72321_1_ < 0.0D) {
         d3 += p_72321_1_;
      }

      if(p_72321_1_ > 0.0D) {
         d6 += p_72321_1_;
      }

      if(p_72321_3_ < 0.0D) {
         d4 += p_72321_3_;
      }

      if(p_72321_3_ > 0.0D) {
         d7 += p_72321_3_;
      }

      if(p_72321_5_ < 0.0D) {
         d5 += p_72321_5_;
      }

      if(p_72321_5_ > 0.0D) {
         d8 += p_72321_5_;
      }

      return this.NewAABB(d3, d4, d5, d6, d7, d8);
   }

   public AxisAlignedBB contract(double p_72331_1_, double p_72331_3_, double p_72331_5_) {
      double d3 = super.minX + p_72331_1_;
      double d4 = super.minY + p_72331_3_;
      double d5 = super.minZ + p_72331_5_;
      double d6 = super.maxX - p_72331_1_;
      double d7 = super.maxY - p_72331_3_;
      double d8 = super.maxZ - p_72331_5_;
      return this.NewAABB(d3, d4, d5, d6, d7, d8);
   }

   public AxisAlignedBB copy() {
      return this.NewAABB(super.minX, super.minY, super.minZ, super.maxX, super.maxY, super.maxZ);
   }

   public AxisAlignedBB getOffsetBoundingBox(double x, double y, double z) {
      return this.NewAABB(super.minX + x, super.minY + y, super.minZ + z, super.maxX + x, super.maxY + y, super.maxZ + z);
   }





   @Override
   public MovingObjectPosition calculateIntercept(Vec3 start, Vec3 end) {
      return this.findNearestIntercept(start, end, false, null, false, MCH_ProjectileDamage.LEGACY);
   }

   /** Keep disabled modules available to interaction rays, including wrench repairs. */
   public MovingObjectPosition calculateInteractionIntercept(Vec3 start, Vec3 end) {
      return this.findNearestIntercept(start, end, true, null, false, MCH_ProjectileDamage.LEGACY);
   }

   /** Collect each live module and the first structural region on a piercing sweep. */
   public void collectProjectileHits(Vec3 start, Vec3 end, List<MovingObjectPosition> hits) {
      this.collectProjectileHits(start, end, hits, true, MCH_ProjectileDamage.LEGACY);
   }

   public void collectProjectileHits(Vec3 start, Vec3 end, List<MovingObjectPosition> hits,
         boolean piercing, MCH_ProjectileDamage projectile) {
      MovingObjectPosition structure = this.findNearestIntercept(start, end, false, hits, piercing, projectile);
      if(structure != null) hits.add(entityHit(this.ac, structure.hitVec, structure));
   }

   private MovingObjectPosition findNearestIntercept(Vec3 start, Vec3 end, boolean interaction,
         List<MovingObjectPosition> contacts, boolean piercing, MCH_ProjectileDamage projectile) {
      MCH_BoundingBox primary = this.ac.getPrimaryBoundingBox();
      MovingObjectPosition primaryHit = primary != null ? primary.calculateIntercept(start, end) : super.calculateIntercept(start, end);
      if(primary == null && piercing && super.isVecInside(start)) {
         primaryHit = new MovingObjectPosition(this.ac, start);
      }
      // The nominal primary box can cover authored hull and track surfaces on small tanks.
      boolean useAuthoredRegions = !this.physical && (this.ac.usesAuthoredDamageRegions() || this.ac.hasTurretDamageBoxes());
      MovingObjectPosition nearest = useAuthoredRegions ? null : primaryHit;
      double distance = nearest == null ? Double.POSITIVE_INFINITY : start.squareDistanceTo(nearest.hitVec);
      MCH_BoundingBox region = primary;
      boolean hitModule = false;
      MCH_BoundingBox[] boxes = this.physical ? this.ac.getCalculatedExtraBoundingBoxes() : this.ac.getCalculatedDamageBoundingBoxes();
      for(MCH_BoundingBox box : boxes) {
         if(this.physical ? !this.ac.isPhysicalBoundingBox(box) : !this.ac.prepareDamageBox(box)) continue;
         boolean reactive = box.componentId != null && this.ac.isReactiveArmor(box.componentId);
         if(reactive && !interaction && (contacts == null || this.ac.getEraProtection(box.componentId, projectile) <= 0.0F)) continue;
         if(!interaction && box.componentId != null && !this.ac.isProjectileComponentActive(box.componentId)) continue;
         MovingObjectPosition intersection = box.calculateIntercept(start, end);
         if(intersection == null) continue;
         boolean sweepRack = contacts != null && projectile.hasArmorPenetration() && this.ac.isAmmoRack(box.componentId);
         if(!interaction && (reactive || sweepRack || (piercing && box.componentId != null))) {
            contacts.add(new Hit(this.ac, this.ac.getAcInfo(), box, this.ac.worldObj.getTotalWorldTime(), intersection.hitVec));
            hitModule |= !reactive;
            continue;
         }
         double candidate = start.squareDistanceTo(intersection.hitVec);
         boolean track = MCH_VehicleComponent.isSidedTrackId(box.componentId);
         boolean sameSurface = useAuthoredRegions && Math.abs(candidate - distance) < 1.0E-8D;
         boolean nearer = sameSurface && track != (region != null && MCH_VehicleComponent.isSidedTrackId(region.componentId))
               ? track : candidate < distance;
         if(sameSurface && box.componentId != null && region != null && region.componentId == null
               && !"hull".equals(box.assembly) && box.assembly.equals(region.assembly)) {
            nearer = true;
         }
         if(nearer) {
            nearest = intersection;
            distance = candidate;
            region = box;
         }
      }
      if(nearest == null && !hitModule) nearest = primaryHit;
      return nearest == null || this.physical || region == null ? nearest : new Hit(this.ac, region, nearest);
   }

   /** Keep the selected region when a ray result becomes an entity impact. */
   public static MovingObjectPosition entityHit(Entity target, Vec3 point, MovingObjectPosition ray) {
      return ray instanceof Hit && ((Hit)ray).vehicle == target
            ? new Hit((Hit)ray, point) : new MovingObjectPosition(target, point);
   }

   public static MCH_BoundingBox getHitBox(MovingObjectPosition impact, MCH_EntityBaseVehicle vehicle) {
      if(!(impact instanceof Hit) || impact.entityHit != vehicle) return null;
      Hit hit = (Hit)impact;
      return hit.vehicle == vehicle && hit.info == vehicle.getAcInfo()
            && hit.tick == vehicle.worldObj.getTotalWorldTime() ? hit.box : null;
   }

   private static final class Hit extends MovingObjectPosition {
      final MCH_EntityBaseVehicle vehicle;
      final MCH_BaseVehicleInfo info;
      final MCH_BoundingBox box;
      final long tick;

      Hit(MCH_EntityBaseVehicle vehicle, MCH_BoundingBox box, MovingObjectPosition ray) {
         super(ray.blockX, ray.blockY, ray.blockZ, ray.sideHit, ray.hitVec);
         this.vehicle = vehicle;
         this.info = vehicle.getAcInfo();
         this.box = box;
         this.tick = vehicle.worldObj.getTotalWorldTime();
      }

      Hit(Hit ray, Vec3 point) {
         this(ray.vehicle, ray.info, ray.box, ray.tick, point);
      }

      Hit(MCH_EntityBaseVehicle vehicle, MCH_BaseVehicleInfo info, MCH_BoundingBox box, long tick, Vec3 point) {
         super(vehicle, point);
         this.vehicle = vehicle;
         this.info = info;
         this.box = box;
         this.tick = tick;
      }
   }
}
