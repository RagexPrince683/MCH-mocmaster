package mcheli.weapon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/** The item cost of one replenishment increment. Magazine reloads use the vehicle's reserve. */
public final class MCH_AmmoSupply {
   private MCH_AmmoSupply() {}

   public static List<ItemStack> getRequiredItems(MCH_WeaponInfo weapon) {
      if(weapon == null || weapon.roundItems == null || weapon.roundItems.isEmpty()) {
         return Collections.emptyList();
      }
      List<ItemStack> required = new ArrayList<ItemStack>(weapon.roundItems.size());
      for(Object entry : weapon.roundItems) {
         MCH_WeaponInfo.RoundItem round = (MCH_WeaponInfo.RoundItem)entry;
         if(round == null || round.itemStack == null || round.itemStack.getItem() == null || round.num <= 0) {
            return Collections.emptyList();
         }
         ItemStack matching = null;
         for(ItemStack stack : required) {
            if(matches(stack, round.itemStack)) {
               matching = stack;
               break;
            }
         }
         if(matching == null) {
            matching = round.itemStack.copy();
            matching.stackSize = 0;
            required.add(matching);
         }
         matching.stackSize += round.num;
      }
      return required;
   }

   public static int availablePackages(List<ItemStack> required, IInventory inventory, int slots,
                                       int limit, boolean returnBuckets) {
      if(required.isEmpty()) return 0;
      for(ItemStack ingredient : required) {
         long available = 0;
         for(int slot = 0; slot < slots; ++slot) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if(matches(stack, ingredient, returnBuckets)) available += stack.stackSize;
         }
         limit = (int)Math.min(limit, available / ingredient.stackSize);
         if(limit <= 0) return 0;
      }
      return limit;
   }

   public static int consumePackages(List<ItemStack> required, IInventory inventory, int slots,
                                     int limit, boolean returnBuckets) {
      // Player and cargo inventories are accessed on the owning game thread.
      int packages = availablePackages(required, inventory, slots, limit, returnBuckets);
      if(packages <= 0) return 0;
      for(ItemStack ingredient : required) {
         int remaining = ingredient.stackSize * packages;
         for(int slot = 0; slot < slots && remaining > 0; ++slot) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if(!matches(stack, ingredient, returnBuckets)) continue;
            int amount = Math.min(remaining, stack.stackSize);
            if(returnBuckets && isFilledBucket(stack)) {
               inventory.setInventorySlotContents(slot, new ItemStack(Items.bucket));
            } else {
               inventory.decrStackSize(slot, amount);
            }
            remaining -= amount;
         }
      }
      inventory.markDirty();
      return packages;
   }

   private static boolean matches(ItemStack stack, ItemStack ingredient, boolean returnBuckets) {
      return matches(stack, ingredient) && stack.stackSize > 0
            && (!returnBuckets || !isFilledBucket(stack) || stack.stackSize == 1);
   }

   public static boolean matches(ItemStack stack, ItemStack ingredient) {
      return stack != null && ingredient != null && stack.getItem() != null
            && stack.getItem() == ingredient.getItem() && stack.getItemDamage() == ingredient.getItemDamage();
   }

   private static boolean isFilledBucket(ItemStack stack) {
      return stack.getItem() == Items.water_bucket || stack.getItem() == Items.lava_bucket;
   }
}
