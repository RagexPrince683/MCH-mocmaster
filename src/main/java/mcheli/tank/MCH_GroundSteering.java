package mcheli.tank;

import net.minecraft.util.MathHelper;

/** Ground steering kinematics in blocks and radians per game tick. */
public final class MCH_GroundSteering {
   static final double[] ARC_FRACTIONS = {1.0D, 0.5D, 0.25D};

   /** Heading samples are independent of the position interpolation countdown. */
   static final class ClientHeading {
      // The vanilla tracker sends yaw in bytes and can withhold changes of up to four bins.
      private static final float TRACKER_YAW_THRESHOLD = 4 * 360.0F / 256;
      private float target;
      private int sampleTick = -1;
      private int ticksRemaining;
      private boolean predictedLastTick;
      private boolean authoritative;

      void initialize(float yaw, int tick) {
         if(this.sampleTick >= 0) return;
         this.target = yaw;
         this.sampleTick = tick;
      }

      void sample(float yaw, int tick, int interpolationTicks) {
         if(this.authoritative) return;
         if(this.sampleTick >= 0 && MathHelper.wrapAngleTo180_float(yaw - this.target) == 0) return;
         int elapsed = tick - this.sampleTick;
         this.ticksRemaining = this.sampleTick < 0 || elapsed > 8 ? interpolationTicks
               : Math.max(2, elapsed);
         this.target = yaw;
         this.sampleTick = tick;
      }

      void authoritativeSample(float yaw) {
         if(!this.authoritative || MathHelper.wrapAngleTo180_float(yaw - this.target) != 0.0F) {
            this.target = yaw;
            // Changed metadata is sent on the movement tick, even below the look threshold.
            // One normal render interval connects the two vehicle poses.
            this.ticksRemaining = 1;
         }
         this.authoritative = true;
      }

      float advance(float yaw, float turn, boolean predict) {
         if(predict) {
            // An accepted local step can lead the most recent server sample.
            // Allow a prediction lead of one tracker interval.
            float next = yaw + turn;
            float error = MathHelper.wrapAngleTo180_float(this.target - next);
            boolean ahead = turn * error < 0.0F;
            float tolerance = (this.authoritative ? 0.0F : TRACKER_YAW_THRESHOLD)
                  + (ahead ? 2 * Math.abs(turn) : 0);
            float correction = Math.max(0, Math.abs(error) - tolerance) * 0.25F;
            this.predictedLastTick = true;
            // A delayed sample can consume a predicted step, but cannot turn against the key.
            float maximumCorrection = Math.abs(turn) + (ahead ? 0.0F : 1.0F);
            return next + Math.copySign(Math.min(correction, maximumCorrection), error);
         }
         if(this.predictedLastTick) {
            this.ticksRemaining = Math.max(this.ticksRemaining, this.authoritative ? 1 : 3);
            this.predictedLastTick = false;
         }
         if(this.ticksRemaining == 0) return yaw;
         return yaw + MathHelper.wrapAngleTo180_float(this.target - yaw) / this.ticksRemaining--;
      }
   }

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
               this.yaw(gauge) * surfaceScale * fraction, pivot);
      }
   }

   static final class Arc {
      final double advance, yaw, x, z;
      final boolean pivot;

      Arc(double heading, double advance, double yaw, boolean pivot) {
         this.advance = advance;
         this.yaw = yaw;
         this.pivot = pivot;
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
