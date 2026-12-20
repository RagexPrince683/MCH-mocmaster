package mcheli.tank;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small, tick-based car slip model. All constants are gameplay tuning, not measured friction. */
public final class MCH_CarTireGrip {
   public static final float DEFAULT_GRIP = 0.12F;
   public static final float MAX_GRIP = 0.25F;
   private static final double SLIP_DAMPING = 0.85D;
   // Gameplay longitudinal budget for the entire configured wheel set. A supported
   // two-wheel axle on a four-wheel car supplies 0.12 blocks/tick squared.
   private static final double DRIVE_GRIP = 0.24D;
   private static final Pattern SIZE = Pattern.compile("(\\d{3})(?:/(\\d{2,3}))?Z?R(\\d{2}(?:\\.5)?)", Pattern.CASE_INSENSITIVE);

   private MCH_CarTireGrip() {}

   /** Unknown sizes have neutral response; no fictional factory size is substituted. */
   public static TireSize parseTireSize(String value) {
      if(value == null) return null;
      Matcher m = SIZE.matcher(value.replaceAll("\\s+", ""));
      if(!m.matches()) return null;
      int width = Integer.parseInt(m.group(1));
      int aspect = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
      double rim = Double.parseDouble(m.group(3));
      if(width < 100 || width > 500 || (aspect != 0 && (aspect < 20 || aspect > 100)) || rim < 10.0D || rim > 30.0D) return null;
      // A full-profile size such as 175R14 deliberately has no inferred aspect ratio.
      if(m.group(2) != null && aspect == 0) return null;
      return new TireSize(width, aspect, rim);
   }

   public static double response(TireSize size) {
      if(size == null) return 1.0D;
      double widthTerm = 0.02D * clamp(Math.log(size.widthMm / 205.0D), -1.0D, 1.0D);
      double sidewallTerm = 0.0D;
      if(size.aspectPercent > 0) {
         double sidewall = size.widthMm * size.aspectPercent / 100.0D;
         double diameter = size.rimInches * 25.4D + 2.0D * sidewall;
         double reference = 112.75D / 631.9D; // neutral 205/55R16 geometry, not a default fitment
         sidewallTerm = -0.03D * clamp((sidewall / diameter - reference) / reference, -1.0D, 1.0D);
      }
      return clamp(1.0D + widthTerm + sidewallTerm, 0.95D, 1.05D);
   }

   /** Signed sideways delta to subtract, never reversing slip or modifying forward velocity/yaw. */
   public static Result calculate(double sideways, double grip, double contact, double response) {
      if(!finite(sideways) || !finite(grip) || !finite(contact) || !finite(response)) return new Result(0, 0, 0, "invalid_input");
      double supported = clamp(contact, 0.0D, 1.0D);
      double limit = clamp(grip, 0.0D, MAX_GRIP) * supported;
      double requested = sideways * SLIP_DAMPING * clamp(response, 0.95D, 1.05D) * supported;
      double applied = Math.copySign(Math.min(Math.abs(requested), limit), sideways);
      String reason = grip <= 0 ? "grip_disabled" : supported <= 0 ? "no_contact" : sideways == 0 ? "no_sideways_speed" : "applied";
      return new Result(requested, applied, limit, reason);
   }

   public static double lateralCorrection(double sideways, double grip, double contact, double response) {
      return calculate(sideways, grip, contact, response).applied;
   }

   /** Limits added propulsion only; existing momentum and lateral/steering rules are untouched. */
   public static double driveAcceleration(double requested, double sideways, MCH_TankInfo info,
                                          MCH_WheelManager.CarContact contact) {
      if(info.driveType == null) return requested;
      if(!finite(requested) || !finite(sideways) || contact.total <= 0) return 0.0D;
      boolean front = info.driveType != MCH_TankInfo.DriveType.RWD;
      boolean rear = info.driveType != MCH_TankInfo.DriveType.FWD;
      int configured = (front ? contact.configuredFront : 0) + (rear ? contact.configuredRear : 0);
      int supported = (front ? contact.front : 0) + (rear ? contact.rear : 0);
      if(configured <= 0 || supported <= 0) return 0.0D;
      double limit = (front ? axleDriveLimit(sideways, info, contact.front, contact.total, info.frontTireSize) : 0.0D)
              + (rear ? axleDriveLimit(sideways, info, contact.rear, contact.total, info.rearTireSize) : 0.0D);
      // Pool AWD's remaining axle capacity; do not prescribe a front/rear torque split.
      double demand = Math.abs(requested) * clamp((double)supported / configured, 0.0D, 1.0D);
      return Math.copySign(Math.min(demand, limit), requested);
   }

   static double axleDriveLimit(double sideways, MCH_TankInfo info, int supported,
                                        int total, TireSize tire) {
      return axleDriveLimit(sideways, info, supported, total, tire, 1.0D);
   }

   static double axleDriveLimit(double sideways, MCH_TankInfo info, int supported,
                                        int total, TireSize tire, double grip) {
      if(supported <= 0) return 0.0D;
      double fraction = (double)supported / total;
      double capacity = DRIVE_GRIP * fraction;
      if(!info.civilianCarGrip || info.carLateralGrip <= 0.0F) return capacity;
      Result lateral = calculate(sideways, info.carLateralGrip * grip, fraction, response(tire));
      // A bounded traction ellipse reserves the axle's existing lateral demand first.
      // Only propulsion is reduced; no extra sideways force or yaw authority is supplied.
      double usage = lateral.limit > 0.0D ? clamp(Math.abs(lateral.applied) / lateral.limit, 0.0D, 1.0D) : 0.0D;
      return capacity * Math.sqrt(Math.max(0.0D, 1.0D - usage * usage));
   }

   /** Leave 25% of the acceleration budget for residual slip unless a configured yaw floor applies. */
   public static float steeringDelta(float requestedDegrees, double speed, double grip, double contact,
                                     float tickDelta) {
      return steeringDelta(requestedDegrees, speed, grip, contact, 0.0F, tickDelta);
   }

   public static float steeringDelta(float requestedDegrees, double speed, double grip, double contact,
                                     float minimumDegrees, float tickDelta) {
      if(!finite(requestedDegrees) || !finite(speed) || !finite(grip) || !finite(contact)
              || !finite(minimumDegrees) || !finite(tickDelta)) return 0.0F;
      if(speed <= 0.0D || grip <= 0.0D || contact <= 0.0D || tickDelta <= 0.0F) return 0.0F;
      double fade = speed / (speed + 0.05D);
      double budget = 0.75D * clamp(grip, 0.0D, MAX_GRIP) * clamp(contact, 0.0D, 1.0D);
      double maxDegrees = Math.toDegrees(Math.asin(clamp(budget / speed, 0.0D, 1.0D))) * tickDelta * fade;
      double minimum = clamp(minimumDegrees, 0.0D, 10.0D) * tickDelta * clamp(contact, 0.0D, 1.0D);
      maxDegrees = Math.max(maxDegrees, minimum);
      return (float)clamp(requestedDegrees, -maxDegrees, maxDegrees);
   }

   public static final class Result {
      public final double requested, applied, limit;
      public final String reason;
      Result(double requested, double applied, double limit, String reason) {
         this.requested = requested; this.applied = applied; this.limit = limit; this.reason = reason;
      }
   }

   private static boolean finite(double value) {
      return !Double.isNaN(value) && !Double.isInfinite(value);
   }

   private static double clamp(double value, double min, double max) {
      return Math.max(min, Math.min(max, value));
   }

   public static final class TireSize {
      public final int widthMm;
      public final int aspectPercent;
      public final double rimInches;

      private TireSize(int width, int aspect, double rim) {
         this.widthMm = width;
         this.aspectPercent = aspect;
         this.rimInches = rim;
      }
   }
}
