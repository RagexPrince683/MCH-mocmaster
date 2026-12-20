package mcheli.tank;

import mcheli.aircraft.MCH_BaseVehicleInfo;
import net.minecraft.nbt.NBTTagCompound;

/** Vehicle-defined fitment and compact per-vehicle selections. Zero is factory in every slot. */
public final class MCH_CivilianWorkshop {
   public static final int MASK = 1023;
   private static final String TAG = "MCH_CivilianWorkshop";

   public enum Slot {
      RIMS("alloy", "graphite"),
      TIRES("road", "allTerrain"),
      SUSPENSION("comfort", "sport"),
      ENGINE("street", "performance"),
      BODY("deleteTrim");

      private final String[] options;

      Slot(String... options) { this.options = options; }

      public String key(int value) { return value == 0 ? "stock" : this.options[value - 1]; }

      public int value(int packed) { return packed >>> (this.ordinal() * 2) & 3; }

      public int with(int packed, int value) {
         int shift = this.ordinal() * 2;
         return (packed & ~(3 << shift)) | value << shift;
      }

      public int limit(MCH_BaseVehicleInfo info) {
         if(!(info instanceof MCH_TankInfo)) return 0;
         MCH_TankInfo car = (MCH_TankInfo)info;
         if(!car.hasCivilianWorkshop()) return 0;
         switch(this) {
            case TIRES: return car.workshopAllTerrain ? 2 : 1;
            case ENGINE: return car.workshopAllTerrain ? 1 : 2;
            case BODY: return car.workshopBodyGroups.length == 0 ? 0 : 1;
            default: return this.options.length;
         }
      }
   }

   public static int validated(MCH_BaseVehicleInfo info, int packed) {
      int valid = 0;
      for(Slot slot : SLOTS) {
         int value = slot.value(packed);
         if(value <= slot.limit(info)) valid = slot.with(valid, value);
      }
      return valid;
   }

   public static final Slot[] SLOTS = Slot.values();

   public static int read(NBTTagCompound tag) { return tag.getInteger(TAG) & MASK; }

   public static void write(NBTTagCompound tag, int packed) {
      if(packed == 0) tag.removeTag(TAG);
      else tag.setInteger(TAG, packed);
   }

   public static double engineMultiplier(int packed) {
      switch(Slot.ENGINE.value(packed)) {
         case 1: return 1.12D;
         case 2: return 1.22D;
         default: return 1.0D;
      }
   }

   public static double gripMultiplier(int tires, double looseFraction) {
      switch(tires) {
         case 1: return 1.12D - 0.28D * looseFraction;
         case 2: return 0.92D + 0.30D * looseFraction;
         default: return 1.0D;
      }
   }

   private MCH_CivilianWorkshop() {}
}
