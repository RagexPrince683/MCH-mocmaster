package mcheli.tank;

/** Ground steering kinematics in blocks and radians per game tick. */
public final class MCH_GroundSteering {
   public enum Type {
      WHEELED, ARTICULATED, SKID, CLUTCH_BRAKE, NEUTRAL;

      static Type parse(String value) {
         String key = value.trim().replace("_", "");
         for(Type type : values()) {
            if(type.name().replace("_", "").equalsIgnoreCase(key)) return type;
         }
         throw new IllegalArgumentException("Invalid SteeringType: " + value);
      }

      public boolean differential() {
         return this == SKID || this == CLUTCH_BRAKE || this == NEUTRAL;
      }
   }

   /** Travel at model-local X < 0 (right) and X > 0 (left). */
   static final class Travel {
      final double right, left;

      Travel(double right, double left) {
         this.right = right;
         this.left = left;
      }

      double yaw(double gauge) { return (left - right) / gauge; }
      double advance() { return (right + left) * 0.5D; }

      Arc arc(double heading, double gauge, double surfaceScale, double fraction) {
         boolean pivot = Math.abs(left) < 1.0E-8D || Math.abs(right) < 1.0E-8D;
         return new Arc(heading, this.advance() * surfaceScale * (pivot ? fraction : 1),
               this.yaw(gauge) * surfaceScale * fraction);
      }
   }

   static final class Arc {
      final double advance, yaw, x, z;

      Arc(double heading, double advance, double yaw) {
         this.advance = advance;
         this.yaw = yaw;
         double distance = chord(advance, yaw);
         double middle = heading + yaw * 0.5D;
         this.x = -Math.sin(middle) * distance;
         this.z = Math.cos(middle) * distance;
      }
   }

   static Travel differential(Type type, double speed, double yaw, double gauge, boolean stationaryAllowed,
                              double steeringPower) {
      double halfDifference = yaw * gauge * 0.5D;
      double advance = speed;
      if(!stationaryAllowed) {
         // A rolling differential needs drive on both sides. The inside side slows first.
         double limit = Math.abs(speed) * 0.48D;
         halfDifference = Math.copySign(Math.min(Math.abs(halfDifference), limit), halfDifference);
      }
      halfDifference *= steeringPower;
      if(type == Type.CLUTCH_BRAKE) {
         // Remove inner-side power. At crawl speed, drive only the outer side.
         double difference = Math.abs(halfDifference);
         advance = direction(speed) * Math.max(difference, Math.abs(speed) - difference);
      } else if(type == Type.SKID) {
         // Redistribute speed, then hold the inner side at zero for a pivot.
         advance = direction(speed) * Math.max(Math.abs(speed), Math.abs(halfDifference));
      }
      return new Travel(advance - halfDifference, advance + halfDifference);
   }

   private static double direction(double speed) { return speed < 0 ? -1.0D : 1.0D; }

   /** Chord length of a constant-curvature arc. Heading is measured at its midpoint. */
   static double chord(double travel, double yaw) {
      double half = yaw * 0.5D;
      return Math.abs(half) < 1.0E-6D ? travel : travel * Math.sin(half) / half;
   }

   static double longitudinal(double x, double z, double yaw) {
      return -x * Math.sin(yaw) + z * Math.cos(yaw);
   }
}
