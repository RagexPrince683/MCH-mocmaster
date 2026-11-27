package mcheli.aircraft;

import net.minecraft.entity.DataWatcher;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/** Tracks the selected cargo item and its total remaining supply for the operator HUD. */
public enum MCH_VehicleItemSupply {
    SEEDS(12, 13), PAVING(14, 15);

    private final int itemId, countId;

    MCH_VehicleItemSupply(int itemId, int countId) {
        this.itemId = itemId;
        this.countId = countId;
    }

    public void register(DataWatcher watcher) {
        watcher.addObjectByDataType(itemId, 5); // Vanilla ItemStack, nullable.
        watcher.addObject(countId, Integer.valueOf(0));
    }

    public void publish(MCH_EntityBaseVehicle vehicle, ItemStack selected) {
        DataWatcher watcher = vehicle.getDataWatcher();
        int remaining = 0;
        if (selected != null) {
            for (int slot = 0; slot < vehicle.getSizeInventory(); ++slot) {
                ItemStack stack = vehicle.getStackInSlot(slot);
                if (stack != null && stack.isItemEqual(selected) && ItemStack.areItemStackTagsEqual(stack, selected)) {
                    remaining += stack.stackSize;
                }
            }
        }
        ItemStack current = getItem(vehicle);
        if (selected == null ? current != null : current == null || !current.isItemEqual(selected)
                || !ItemStack.areItemStackTagsEqual(current, selected)) {
            ItemStack sample = selected == null ? null : selected.copy();
            if (sample != null) sample.stackSize = 1;
            watcher.updateObject(itemId, sample);
        }
        watcher.updateObject(countId, Integer.valueOf(remaining));
    }

    public ItemStack getItem(MCH_EntityBaseVehicle vehicle) {
        return vehicle.getDataWatcher().getWatchableObjectItemStack(itemId);
    }

    public int getCount(MCH_EntityBaseVehicle vehicle) {
        return vehicle.getDataWatcher().getWatchableObjectInt(countId);
    }

    public static boolean stillAvailable(IInventory inventory, int slot, ItemStack stack, ItemStack expected) {
        return inventory.getStackInSlot(slot) == stack && stack.stackSize > 0 && stack.isItemEqual(expected)
                && ItemStack.areItemStackTagsEqual(stack, expected);
    }
}
