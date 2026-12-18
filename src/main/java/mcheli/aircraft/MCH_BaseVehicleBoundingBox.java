package mcheli.aircraft;



import java.util.List;
import mcheli.ship.MCH_EntityShip;
import mcheli.weapon.MCH_ProjectileDamage;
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
      return this.findNearestIntercept(start, end, false, null, false);
   }

   /** Keep disabled modules available to interaction rays, including wrench repairs. */
   public MovingObjectPosition calculateInteractionIntercept(Vec3 start, Vec3 end) {
      return this.findNearestIntercept(start, end, true, null, false);
   }

   public MovingObjectPosition calculateRepairIntercept(Vec3 start, Vec3 end) {
      MovingObjectPosition nearest = this.calculateInteractionIntercept(start, end);
      if(!(nearest instanceof Hit) || !this.hasReactiveArmor()) return nearest;
      MCH_BoundingBox backing = ((Hit)nearest).box;
      if(backing.componentId != null) return nearest;
      Vec3 coveredEnd = incomingBackingEnd(start, end, nearest.hitVec, backing);
      if(coveredEnd == null) return nearest;
      if(start.squareDistanceTo(end) < start.squareDistanceTo(coveredEnd)) coveredEnd = end;
      double distance = Double.POSITIVE_INFINITY;
      for(MCH_BoundingBox bank : this.ac.getCalculatedDamageBoundingBoxes()) {
         if(!bank.assembly.equals(backing.assembly) || !this.ac.isReactiveArmor(bank.componentId)
               || !this.ac.prepareDamageBox(bank)) continue;
         MovingObjectPosition contact = bank.calculateIntercept(start, coveredEnd);
         if(contact == null) continue;
         double candidate = start.squareDistanceTo(contact.hitVec);
         if(candidate < distance && !this.hasOtherAssemblyCover(start, contact.hitVec, backing)) {
            distance = candidate;
            nearest = new Hit(this.ac, bank, contact);
         }
      }
      return nearest;
   }

   /** Collect candidate modules and the first structural region. Damage rules decide which contacts are reached. */
   public void collectProjectileHits(Vec3 start, Vec3 end, List<MovingObjectPosition> hits, boolean piercing,
         MCH_ProjectileDamage.Category category) {
      int first = hits.size();
      MovingObjectPosition structure = this.findNearestIntercept(start, end, false, hits, piercing);
      if(structure instanceof Hit && this.hasReactiveArmor()) {
         structure = this.orderEraBeforeBacking(start, end, (Hit)structure, hits, first, category);
      }
      if(structure != null) hits.add(entityHit(this.ac, structure.hitVec, structure));
   }

   private boolean hasReactiveArmor() {
      return !this.physical && this.ac.getAcInfo() != null && this.ac.getAcInfo().hasReactiveArmor();
   }

   private MovingObjectPosition orderEraBeforeBacking(Vec3 start, Vec3 end, Hit structure,
         List<MovingObjectPosition> hits, int first, MCH_ProjectileDamage.Category category) {
      MCH_BoundingBox backing = structure.box;
      Vec3 coveredEnd = incomingBackingEnd(start, end, structure.hitVec, backing);
      if(coveredEnd == null) return structure;
      double entry = start.squareDistanceTo(structure.hitVec);
      double coveredDistance = start.squareDistanceTo(coveredEnd);
      Hit closest = null;
      double closestDistance = Double.POSITIVE_INFINITY;
      for(int i = first; i < hits.size(); ++i) {
         Hit contact = (Hit)hits.get(i);
         if(!this.isEraLayer(contact.box, backing, category)) continue;
         double distance = start.squareDistanceTo(contact.hitVec);
         if(distance <= entry) return structure;
         if(distance <= coveredDistance && distance < closestDistance) {
            closest = contact;
            closestDistance = distance;
         }
      }

      // A short sweep may end between the proxy surface and its exterior bank.
      // Defer the proxy in that case and collect the physical contact on the next sweep.
      double sweepDistance = start.squareDistanceTo(end);
      if(closest == null && coveredDistance > sweepDistance) {
         for(MCH_BoundingBox box : this.ac.getCalculatedDamageBoundingBoxes()) {
            if(!this.isEraLayer(box, backing, category) || !this.ac.isProjectileComponentActive(box.componentId)
                  || !this.ac.prepareDamageBox(box)) continue;
            MovingObjectPosition contact = box.calculateIntercept(start, coveredEnd);
            if(contact != null && start.squareDistanceTo(contact.hitVec) > sweepDistance
                  && !this.hasOtherAssemblyCover(start, contact.hitVec, backing)) {
               this.orderCoveredModules(hits, first, start, entry, sweepDistance, null);
               return null;
            }
         }
      }
      if(closest != null && !this.hasOtherAssemblyCover(start, closest.hitVec, backing)) {
         this.orderCoveredModules(hits, first, start, entry, closestDistance, closest.hitVec);
         return new Hit(structure, structure.hitVec, closest.hitVec);
      }
      return structure;
   }

   private void orderCoveredModules(List<MovingObjectPosition> hits, int first, Vec3 start,
         double backingEntry, double bankEntry, Vec3 bankPoint) {
      // Keep internal modules behind the relocated backing contact. Tracks retain
      // their own exposed contact order, as do other ERA banks.
      for(int i = hits.size() - 1; i >= first; --i) {
         Hit hit = (Hit)hits.get(i);
         MCH_VehicleComponent part = this.ac.getComponent(hit.box.componentId);
         if(part == null || part.getType() == MCH_VehicleComponent.Type.ERA
               || part.getType() == MCH_VehicleComponent.Type.TRACK) continue;
         double distance = start.squareDistanceTo(hit.hitVec);
         if(distance >= backingEntry && distance < bankEntry) {
            if(bankPoint == null) hits.remove(i);
            else hits.set(i, new Hit(hit, hit.hitVec, bankPoint));
         }
      }
   }

   private static Vec3 incomingBackingEnd(Vec3 start, Vec3 end, Vec3 entry, MCH_BoundingBox backing) {
      double length = start.distanceTo(end);
      if(length == 0.0D) return null;
      double dx = (end.xCoord - start.xCoord) / length;
      double dy = (end.yCoord - start.yCoord) / length;
      double dz = (end.zCoord - start.zCoord) / length;
      double nearSide = (backing.nowPos.xCoord - start.xCoord) * dx
            + (backing.nowPos.yCoord - start.yCoord) * dy + (backing.nowPos.zCoord - start.zCoord) * dz;
      if(nearSide <= 0.0D || nearSide * nearSide <= start.squareDistanceTo(entry)) return null;

      // The paired layer is limited to the incoming half of the backing volume.
      // Trace backward from that plane to clip it at the actual end of the volume.
      Vec3 middle = start.addVector(dx * nearSide, dy * nearSide, dz * nearSide);
      MovingObjectPosition back = backing.calculateIntercept(middle, entry);
      return back == null ? null : back.hitVec;
   }

   private boolean isEraLayer(MCH_BoundingBox bank, MCH_BoundingBox backing, MCH_ProjectileDamage.Category category) {
      MCH_ReactiveArmor era = this.ac.getAcInfo().reactiveArmor.get(bank.componentId);
      return era != null && bank.assembly.equals(backing.assembly) && era.protectionFor(category) > 0.0F;
   }

   private boolean hasOtherAssemblyCover(Vec3 start, Vec3 end, MCH_BoundingBox backing) {
      for(MCH_BoundingBox box : this.ac.getCalculatedDamageBoundingBoxes()) {
         if(box.componentId == null && !box.assembly.equals(backing.assembly)
               && this.ac.prepareDamageBox(box) && box.calculateIntercept(start, end) != null) return true;
      }
      return false;
   }

   private MovingObjectPosition findNearestIntercept(Vec3 start, Vec3 end, boolean interaction,
         List<MovingObjectPosition> contacts, boolean piercing) {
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
         if(reactive && !interaction && contacts == null) continue;
         if(!interaction && box.componentId != null && !this.ac.isProjectileComponentActive(box.componentId)) continue;
         MovingObjectPosition intersection = box.calculateIntercept(start, end);
         if(intersection == null) continue;
         if(!interaction && contacts != null && box.componentId != null) {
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
            ? new Hit((Hit)ray, point, ((Hit)ray).orderPoint) : new MovingObjectPosition(target, point);
   }

   public static Vec3 projectileOrderPoint(MovingObjectPosition hit) {
      return hit instanceof Hit && ((Hit)hit).orderPoint != null ? ((Hit)hit).orderPoint : hit.hitVec;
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
      final Vec3 orderPoint;

      Hit(MCH_EntityBaseVehicle vehicle, MCH_BoundingBox box, MovingObjectPosition ray) {
         super(ray.blockX, ray.blockY, ray.blockZ, ray.sideHit, ray.hitVec);
         this.vehicle = vehicle;
         this.info = vehicle.getAcInfo();
         this.box = box;
         this.tick = vehicle.worldObj.getTotalWorldTime();
         this.orderPoint = null;
      }

      Hit(Hit ray, Vec3 point, Vec3 orderPoint) {
         this(ray.vehicle, ray.info, ray.box, ray.tick, point, orderPoint);
      }

      Hit(MCH_EntityBaseVehicle vehicle, MCH_BaseVehicleInfo info, MCH_BoundingBox box, long tick, Vec3 point) {
         this(vehicle, info, box, tick, point, null);
      }

      Hit(MCH_EntityBaseVehicle vehicle, MCH_BaseVehicleInfo info, MCH_BoundingBox box, long tick, Vec3 point,
            Vec3 orderPoint) {
         super(vehicle, point);
         this.vehicle = vehicle;
         this.info = info;
         this.box = box;
         this.tick = tick;
         this.orderPoint = orderPoint;
      }
   }
}
