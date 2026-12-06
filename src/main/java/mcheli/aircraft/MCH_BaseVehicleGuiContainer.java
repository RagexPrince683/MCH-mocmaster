package mcheli.aircraft;

import java.util.List;
import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_BaseVehicleInventory;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_ItemFuel;
import mcheli.parachute.MCH_ItemParachute;
import mcheli.uav.MCH_EntityUavStation;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class MCH_BaseVehicleGuiContainer
extends Container {
    public final EntityPlayer player;
    public final MCH_EntityBaseVehicle aircraft;

    public MCH_BaseVehicleGuiContainer(EntityPlayer player, MCH_EntityBaseVehicle ac) {
        this.player = player;
        this.aircraft = ac;
        MCH_BaseVehicleInventory iv = this.aircraft.getGuiInventory();
        iv.getClass();
        this.addSlotToContainer(fuelSlot(iv, 0, 30));
        iv.getClass();
        this.addSlotToContainer(fuelSlot(iv, 1, 48));
        iv.getClass();
        this.addSlotToContainer(fuelSlot(iv, 2, 66));
        int num = this.aircraft.getNumEjectionSeat();
        for (int i = 0; i < num; ++i) {
            iv.getClass();
            this.addSlotToContainer(new Slot((IInventory)iv, 3 + i, 10 + 18 * i, 105));
        }
        for (int y = 0; y < 3; ++y) {
            for (int x = 0; x < 9; ++x) {
                this.addSlotToContainer(new Slot((IInventory)player.inventory, 9 + x + y * 9, 25 + x * 18, 135 + y * 18));
            }
        }
        for (int x = 0; x < 9; ++x) {
            this.addSlotToContainer(new Slot((IInventory)player.inventory, x, 25 + x * 18, 195));
        }
    }

    public int getInventoryStartIndex() {
        if (this.aircraft == null) {
            return 3;
        }
        return 3 + this.aircraft.getNumEjectionSeat();
    }

    private Slot fuelSlot(IInventory inventory, int index, int y) {
        return new Slot(inventory, index, 10, y) {
            @Override public int getSlotStackLimit() { return 1; }
            @Override public boolean isItemValid(ItemStack stack) {
                return stack != null && stack.getItem() instanceof MCH_ItemFuel;
            }
        };
    }

    public void detectAndSendChanges() {
        super.detectAndSendChanges();
    }

    public boolean canInteractWith(EntityPlayer player) {
        MCH_EntityUavStation us;
        if (this.aircraft.getGuiInventory().isUseableByPlayer(player)) {
            return true;
        }
        if (this.aircraft.isUAV() && (us = this.aircraft.getUavStation()) != null
                && player.ridingEntity == us && MCH_EntityBaseVehicle.getVehicleForGui(player) == this.aircraft) {
            double x = us.posX + (double)us.posUavX;
            double z = us.posZ + (double)us.posUavZ;
            if (this.aircraft.posX < x + 10.0 && this.aircraft.posX > x - 10.0 && this.aircraft.posZ < z + 10.0 && this.aircraft.posZ > z - 10.0) {
                return true;
            }
        }
        return false;
    }

    public ItemStack transferStackInSlot(EntityPlayer player, int slotIndex) {
        block6 : {
            Slot slot;
            ItemStack itemStack;
            MCH_BaseVehicleInventory iv;
            block7 : {
                block5 : {
                    iv = this.aircraft.getGuiInventory();
                    slot = (Slot)this.inventorySlots.get(slotIndex);
                    if (slot == null) {
                        return null;
                    }
                    itemStack = slot.getStack();
                    MCH_Lib.DbgLog(player.worldObj, "transferStackInSlot : %d :" + (Object)itemStack, slotIndex);
                    if (itemStack == null) {
                        return null;
                    }
                    if (slotIndex >= this.getInventoryStartIndex()) break block5;
                    for (int i = this.getInventoryStartIndex(); i < this.inventorySlots.size(); ++i) {
                        Slot playerSlot = (Slot)this.inventorySlots.get(i);
                        if (playerSlot.getStack() != null) continue;
                        playerSlot.putStack(itemStack);
                        slot.putStack(null);
                        return itemStack;
                    }
                    break block6;
                }
                if (!(itemStack.getItem() instanceof MCH_ItemFuel)) break block7;
                for (int i = 0; i < 3; ++i) {
                    if (iv.getFuelSlotItemStack(i) != null) continue;
                    iv.getClass();
                    ItemStack equipped = itemStack.splitStack(1);
                    iv.setInventorySlotContents(0 + i, equipped);
                    if (itemStack.stackSize <= 0) slot.putStack(null);
                    else slot.onSlotChanged();
                    return equipped;
                }
                break block6;
            }
            if (!(itemStack.getItem() instanceof MCH_ItemParachute)) break block6;
            int num = this.aircraft.getNumEjectionSeat();
            for (int i = 0; i < num; ++i) {
                if (iv.getParachuteSlotItemStack(i) != null) continue;
                iv.getClass();
                iv.setInventorySlotContents(3 + i, itemStack);
                slot.putStack(null);
                return itemStack;
            }
        }
        return null;
    }

    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        if (!player.worldObj.isRemote) {
            ItemStack is;
            int i;
            MCH_BaseVehicleInventory iv = this.aircraft.getGuiInventory();
            for (i = 0; i < 3; ++i) {
                is = iv.getFuelSlotItemStack(i);
                if (is == null || is.getItem() instanceof MCH_ItemFuel) continue;
                iv.getClass();
                this.dropPlayerItem(player, 0 + i);
            }
            for (i = 0; i < 2; ++i) {
                is = iv.getParachuteSlotItemStack(i);
                if (is == null || is.getItem() instanceof MCH_ItemParachute) continue;
                iv.getClass();
                this.dropPlayerItem(player, 3 + i);
            }
        }
    }

    public void dropPlayerItem(EntityPlayer player, int slotID) {
        ItemStack itemstack;
        if (!player.worldObj.isRemote && (itemstack = this.aircraft.getGuiInventory().getStackInSlotOnClosing(slotID)) != null) {
            player.dropPlayerItemWithRandomChoice(itemstack, false);
        }
    }
}

