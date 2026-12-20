package mcheli.aircraft;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import mcheli.MCH_ResourceHelper;
import mcheli.tank.MCH_TankInfo;
import mcheli.tool.MCH_ItemWrench;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;

/** Shared workshop catalog backed by the selected vehicle's definition. */
public final class MCH_VehicleWorkshop {
   public static final int KEEP_THROTTLE = -1;
   public static final int MAX_LIVERY_LENGTH = 128;
   public static final String ITEM_LIVERY_TAG = "MCH_WorkshopLivery";
   private static final String THROTTLE_TAG = "MCH_WorkshopThrottle";
   private static final String OVERLAY_SEPARATOR = "|skinoverlays/";

   private MCH_VehicleWorkshop() {}

   public enum ThrottleResponse {
      STOCK(0, "stock", 1.0F),
      SMOOTH(1, "smooth", 0.55F),
      DIRECT(2, "direct", 1.6F);

      public final int id;
      public final String key;
      private final float multiplier;

      ThrottleResponse(int id, String key, float multiplier) {
         this.id = id;
         this.key = key;
         this.multiplier = multiplier;
      }

      public float rate(float configuredRate) {
         return Math.min(1.0F, configuredRate * this.multiplier);
      }

      public static ThrottleResponse byId(int id) {
         switch(id) {
            case 0: return STOCK;
            case 1: return SMOOTH;
            case 2: return DIRECT;
            default: return null;
         }
      }
   }

   public static boolean supportsThrottle(MCH_BaseVehicleInfo info) {
      return info instanceof MCH_TankInfo && ((MCH_TankInfo)info).civilianCarDrivetrain;
   }

   public static boolean isHoldingWrench(EntityPlayer player) {
      ItemStack held = player.getCurrentEquippedItem();
      return held != null && held.getItem() instanceof MCH_ItemWrench;
   }

   public static boolean isWithinReach(EntityPlayer player, AxisAlignedBB box) {
      double x = Math.max(0.0D, Math.max(box.minX - player.posX, player.posX - box.maxX));
      double y = Math.max(0.0D, Math.max(box.minY - player.posY, player.posY - box.maxY));
      double z = Math.max(0.0D, Math.max(box.minZ - player.posZ, player.posZ - box.maxZ));
      return x * x + y * y + z * z <= 36.0D;
   }

   public static List<String> availableLiveries(MCH_BaseVehicleInfo info) {
      List<String> available = new ArrayList<>();
      for(String livery : new LinkedHashSet<>(info.getConfiguredTextures())) {
         if(hasLiveryAsset(info, livery)) available.add(livery);
      }
      return available;
   }

   public static boolean isLiveryAvailable(MCH_BaseVehicleInfo info, String livery) {
      return info.getConfiguredTextures().contains(livery) && hasLiveryAsset(info, livery);
   }

   private static boolean hasLiveryAsset(MCH_BaseVehicleInfo info, String livery) {
      return !livery.isEmpty() && livery.length() <= MAX_LIVERY_LENGTH && livery.indexOf('|') < 0
            && MCH_ResourceHelper.resourceExists("assets/mcheli/"
                  + MCH_EntityBaseVehicle.getTexturePath(info.getDirectoryName(), livery));
   }

   public static String baseLivery(String texture) {
      int separator = texture.indexOf(OVERLAY_SEPARATOR);
      return separator >= 0 ? texture.substring(0, separator) : texture;
   }

   public static String withLivery(String texture, String livery) {
      int separator = texture.indexOf(OVERLAY_SEPARATOR);
      return separator >= 0 ? livery + texture.substring(separator) : livery;
   }

   public static ThrottleResponse readThrottle(NBTTagCompound tag) {
      String key = tag.getString(THROTTLE_TAG);
      for(ThrottleResponse response : ThrottleResponse.values()) {
         if(response.key.equals(key)) return response;
      }
      return ThrottleResponse.STOCK;
   }

   public static void writeThrottle(NBTTagCompound tag, ThrottleResponse response) {
      if(response == ThrottleResponse.STOCK) tag.removeTag(THROTTLE_TAG);
      else tag.setString(THROTTLE_TAG, response.key);
   }
}
