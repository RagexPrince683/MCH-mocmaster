package mcheli.aircraft;

import mcheli.MCH_Lib;
import mcheli.weapon.MCH_WeaponSet;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

/** Current simulation pose shared by all hitboxes on one rendered weapon root. */
final class MCH_TurretBoxPose {
   private final MCH_BaseVehicleInfo.PartWeapon part;
   private final int weaponId;
   private final boolean yawOnly;
   private long hullRevision = Long.MIN_VALUE;
   private long revision;
   private float parentYaw;
   private float yaw;
   private float pitch;
   private float heading;
   private Vec3 origin;
   private Vec3 axisX;
   private Vec3 axisY;
   private Vec3 axisZ;

   MCH_TurretBoxPose(MCH_BaseVehicleInfo info, MCH_BaseVehicleInfo.PartWeapon part) {
      this(info, part, false);
   }

   MCH_TurretBoxPose(MCH_BaseVehicleInfo info, MCH_BaseVehicleInfo.PartWeapon part, boolean yawOnly) {
      this.part = part;
      this.weaponId = info.getWeaponIdByName(part.name[0]);
      this.yawOnly = yawOnly;
   }

   void updateBox(MCH_EntityBaseVehicle vehicle, MCH_BoundingBox box, long hullRevision) {
      this.updatePose(vehicle, hullRevision);
      if(box.hullPoseRevision != hullRevision || box.assemblyPoseRevision != this.revision) {
         box.updatePosition(this.origin.xCoord, this.origin.yCoord, this.origin.zCoord, this.axisX, this.axisY, this.axisZ);
         box.hullPoseRevision = hullRevision;
         box.assemblyPoseRevision = this.revision;
      }
   }

   void updatePose(MCH_EntityBaseVehicle vehicle, long hullRevision) {
      MCH_WeaponSet set = this.weaponId < 0 ? null : vehicle.getWeapon(this.weaponId);
      if(set == vehicle.dummyWeapon) set = null;
      Entity rider = set == null ? vehicle.getRiddenByEntity() : null;
      float hullYaw = vehicle.getRotYaw();
      float mainYaw = vehicle.getLastRiderYaw() - hullYaw;
      float parentYaw = this.part.turret ? mainYaw : 0.0F;
      float heading = set == null ? 0.0F : set.defaultRotationYaw;
      float yaw = 0.0F;
      float pitch = 0.0F;
      if(this.part.yaw) {
         yaw = set != null ? set.rotationYaw - heading : rider != null ? rider.rotationYaw - hullYaw : mainYaw;
      }
      if(this.part.turret && set != null) yaw += set.rotationTurretYaw - mainYaw;
      if(!this.yawOnly && this.part.pitch) {
         pitch = set != null ? set.rotationPitch : rider != null ? rider.rotationPitch : vehicle.getLastRiderPitch();
         float rest = Math.abs(MathHelper.wrapAngleTo180_float(heading));
         if(rest >= 45.0F && rest <= 135.0F) pitch = -pitch;
      }
      parentYaw = MathHelper.wrapAngleTo180_float(parentYaw);
      yaw = MathHelper.wrapAngleTo180_float(yaw);
      if(this.hullRevision != hullRevision || this.parentYaw != parentYaw || this.yaw != yaw
            || this.pitch != pitch || this.heading != heading) {
         this.hullRevision = hullRevision;
         this.parentYaw = parentYaw;
         this.yaw = yaw;
         this.pitch = pitch;
         this.heading = heading;
         Vec3 pivot = vehicle.getAcInfo().turretPosition;
         Vec3 localOrigin = this.transform(0, 0, 0, pivot);
         this.origin = vehicle.getTransformedPosition(localOrigin);
         this.axisX = axis(vehicle, localOrigin, this.transform(1, 0, 0, pivot));
         this.axisY = axis(vehicle, localOrigin, this.transform(0, 1, 0, pivot));
         this.axisZ = axis(vehicle, localOrigin, this.transform(0, 0, 1, pivot));
         ++this.revision;
      }
   }

   Vec3 transformYawOnly(Vec3 point, Vec3 parentPivot) {
      Vec3 pivot = this.part.pos;
      Vec3 local = MCH_Lib.RotVec3(point.xCoord - pivot.xCoord, point.yCoord - pivot.yCoord,
            point.zCoord - pivot.zCoord, -this.yaw, 0.0F);
      return this.transformParent(local.addVector(pivot.xCoord, pivot.yCoord, pivot.zCoord), parentPivot);
   }

   private Vec3 transform(double x, double y, double z, Vec3 parentPivot) {
      if(this.yawOnly) return this.transformYawOnly(Vec3.createVectorHelper(x, y, z), parentPivot);
      Vec3 pivot = this.part.pos;
      // Match renderWeapon's matrix order. The hull is the outer frame, then
      // the shared turret pivot, then the weapon root's own yaw and elevation.
      Vec3 point = MCH_Lib.RotVec3(x - pivot.xCoord, y - pivot.yCoord, z - pivot.zCoord, -this.heading, 0.0F);
      float headingCorrection = (int)this.heading != 0 ? this.heading : 0.0F;
      point = MCH_Lib.RotVec3(point, headingCorrection - this.yaw, -this.pitch);
      return this.transformParent(point.addVector(pivot.xCoord, pivot.yCoord, pivot.zCoord), parentPivot);
   }

   private Vec3 transformParent(Vec3 point, Vec3 parentPivot) {
      if(!this.part.turret) return point;
      return MCH_Lib.RotVec3(point.xCoord - parentPivot.xCoord, point.yCoord - parentPivot.yCoord,
            point.zCoord - parentPivot.zCoord, -this.parentYaw, 0.0F)
            .addVector(parentPivot.xCoord, parentPivot.yCoord, parentPivot.zCoord);
   }

   private static Vec3 axis(MCH_EntityBaseVehicle vehicle, Vec3 origin, Vec3 point) {
      return MCH_Lib.RotVec3(point.xCoord - origin.xCoord, point.yCoord - origin.yCoord, point.zCoord - origin.zCoord,
            -vehicle.getRotYaw(), -vehicle.getRotPitch(), -vehicle.getRotRoll()).normalize();
   }
}
