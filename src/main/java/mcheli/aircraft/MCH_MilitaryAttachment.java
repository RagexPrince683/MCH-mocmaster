package mcheli.aircraft;

import java.util.ArrayList;
import java.util.List;

/** A vehicle-specific gameplay attachment. A vehicle has one external mounting slot. */
public final class MCH_MilitaryAttachment {
   public static final String BARE = "bare";
   public static final String KEEP = "";
   public final String id;
   public final double mass;
   public final float mobility;
   final String[] eraBanks;
   public final List<MCH_BoundingBox> boxes = new ArrayList<>();

   MCH_MilitaryAttachment(String[] fields) {
      if(fields.length < 3 || !fields[0].matches("[a-z0-9_]{1,40}") || BARE.equals(fields[0])) {
         throw new IllegalArgumentException("Invalid workshop attachment");
      }
      this.id = fields[0];
      this.mass = Double.parseDouble(fields[1]);
      this.mobility = Float.parseFloat(fields[2]);
      if(!Double.isFinite(this.mass) || this.mass < 0 || this.mass > 50000
            || !Float.isFinite(this.mobility) || this.mobility <= 0 || this.mobility > 1) {
         throw new IllegalArgumentException("Invalid attachment mass or mobility: " + this.id);
      }
      this.eraBanks = java.util.Arrays.copyOfRange(fields, 3, fields.length);
   }

   void addBox(String[] fields) {
      if(fields.length != 8 || this.boxes.size() >= 32) throw new IllegalArgumentException("Invalid attachment box: " + this.id);
      float[] values = new float[7];
      for(int i = 0; i < values.length; i++) {
         values[i] = Float.parseFloat(fields[i + 1]);
         if(!Float.isFinite(values[i]) || Math.abs(values[i]) > 32 || i >= 3 && values[i] <= 0)
            throw new IllegalArgumentException("Invalid attachment box dimension: " + this.id);
      }
      if(values[6] > 1) throw new IllegalArgumentException("Invalid attachment damage factor: " + this.id);
      this.boxes.add(new MCH_BoundingBox(values[0], values[1], values[2], values[3], values[4], values[5], values[6]));
   }

   boolean hasBank(String id) {
      if(id == null) return false;
      for(String bank : this.eraBanks) if(bank.equals(id)) return true;
      return false;
   }

   public static MCH_MilitaryAttachment at(MCH_BaseVehicleInfo info, int index) {
      return info != null && index > 0 && index <= info.workshopAttachments.size() ? info.workshopAttachments.get(index - 1) : null;
   }

   public static int index(MCH_BaseVehicleInfo info, String id) {
      if(BARE.equals(id)) return 0;
      if(info != null) for(int i = 0; i < info.workshopAttachments.size(); i++) {
         if(info.workshopAttachments.get(i).id.equals(id)) return i + 1;
      }
      return -1;
   }
}
