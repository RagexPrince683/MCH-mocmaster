package mcheli.uav;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.List;
import java.util.UUID;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntityHitBox;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.wrapper.W_Item;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.EntityInteractEvent;

public final class MCH_ItemRemoteControl extends W_Item {
    private static final String PAIRING = "MCH_RemoteVehicle";
    private static final String LABEL = "MCH_RemoteVehicleName";
    private static MCH_ItemRemoteControl module, controller;

    private MCH_ItemRemoteControl() {
        super(0);
        setMaxStackSize(1);
    }

    public static void registerItems() {
        module = new MCH_ItemRemoteControl();
        controller = new MCH_ItemRemoteControl();
        MCH_MOD.registerItem(module, "drone_module", MCH_MOD.creativeTabs);
        MCH_MOD.registerItem(controller, "rc_controller", MCH_MOD.creativeTabs);
    }

    public static void registerRecipes() {
        GameRegistry.addRecipe(new ItemStack(module), "IRI", "RCR", "IGI",
                'I', Items.iron_ingot, 'R', Items.redstone, 'C', Items.comparator, 'G', Items.gold_ingot);
        GameRegistry.addRecipe(new ItemStack(controller), " R ", "ICI", "IGI",
                'R', Items.redstone, 'I', Items.iron_ingot, 'C', Items.clock, 'G', Items.gold_ingot);
    }

    public static boolean isController(ItemStack stack) {
        return stack != null && stack.getItem() == controller;
    }

    static UUID pairing(ItemStack stack) {
        if (!isController(stack) || !stack.hasTagCompound()) return null;
        try {
            return UUID.fromString(stack.getTagCompound().getString(PAIRING));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    static void pair(EntityPlayer player, ItemStack controller, MCH_EntityBaseVehicle vehicle) {
        if (!controller.hasTagCompound()) controller.setTagCompound(new NBTTagCompound());
        controller.getTagCompound().setString(PAIRING, vehicle.getUniqueID().toString());
        controller.getTagCompound().setString(LABEL, vehicle.getAcInfo().displayName);
        player.inventory.markDirty();
    }

    static void clearPairing(ItemStack controller) {
        controller.getTagCompound().removeTag(PAIRING);
        controller.getTagCompound().removeTag(LABEL);
    }

    public static boolean interact(EntityInteractEvent event) {
        EntityPlayer player = event.entityPlayer;
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null || (held.getItem() != module && !isController(held))) return false;
        Entity clicked = event.target;
        if (clicked instanceof MCH_EntitySeat) clicked = ((MCH_EntitySeat)clicked).getParent();
        if (clicked instanceof MCH_EntityHitBox) clicked = ((MCH_EntityHitBox)clicked).parent;
        if (!(clicked instanceof MCH_EntityBaseVehicle)) return false;
        MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle)clicked;
        if (!player.worldObj.isRemote && !vehicle.isDead && !vehicle.isDestroyed()
                && vehicle.getAcInfo() != null && player.ridingEntity == null
                && player.worldObj == vehicle.worldObj && player.getDistanceSqToEntity(event.target) <= 36.0D) {
            if (held.getItem() == module) {
                install(player, vehicle, held);
            } else if (player.isSneaking()) {
                if (MCH_RemoteControl.isNativeUav(vehicle)) {
                    message(player, MCH_HandheldUavDeployment.recover(player, held, vehicle));
                } else {
                    remove(player, vehicle);
                }
            } else if (MCH_RemoteControl.canPair(player, vehicle)) {
                pair(player, held, vehicle);
                message(player, "Paired with " + vehicle.getAcInfo().displayName);
            } else {
                message(player, "Pairing requires a remote-capable vehicle you own.");
            }
        }
        return true;
    }

    private static void install(EntityPlayer player, MCH_EntityBaseVehicle vehicle, ItemStack held) {
        UUID owner = vehicle.getVehicleOwnerUUID();
        if (MCH_RemoteControl.isNativeUav(vehicle) || vehicle.hasDroneModule() || vehicle.hasRemoteControlOccupants()
                || (owner != null && !owner.equals(player.getUniqueID()))) {
            message(player, "Install the module on an unoccupied vehicle you own.");
            return;
        }
        if (owner == null) vehicle.setVehicleOwnerUUID(player.getUniqueID());
        vehicle.setDroneModule(true);
        if (!player.capabilities.isCreativeMode && --held.stackSize <= 0) {
            player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
        }
        player.inventory.markDirty();
        message(player, "Drone conversion module installed.");
    }

    private static void remove(EntityPlayer player, MCH_EntityBaseVehicle vehicle) {
        if (!vehicle.hasDroneModule() || !player.getUniqueID().equals(vehicle.getVehicleOwnerUUID())) {
            message(player, "Module removal requires a converted vehicle you own.");
            return;
        }
        MCH_RemoteControl.release(vehicle);
        vehicle.setDroneModule(false);
        ItemStack recovered = new ItemStack(module);
        if (!player.inventory.addItemStackToInventory(recovered)) player.dropPlayerItemWithRandomChoice(recovered, false);
        player.inventory.markDirty();
        message(player, "Drone conversion module removed.");
    }

    private static void message(EntityPlayer player, String text) {
        player.addChatMessage(new ChatComponentText(text));
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (isController(stack) && world.isRemote && player.ridingEntity == null) {
            MCH_MOD.proxy.openRemoteConsole(false);
        }
        return stack;
    }

    @SideOnly(Side.CLIENT)
    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        if (isController(stack)) {
            if (pairing(stack) == null) lines.add("Right-click your remote-capable vehicle to pair.");
            else lines.add("Paired with " + stack.getTagCompound().getString(LABEL));
            lines.add("Open the controller to deploy a small UAV from inventory.");
            lines.add("Sneak-right-click a paired, recoverable UAV after landing.");
            lines.add("Sneak-right-click a converted vehicle to remove its module.");
        } else {
            lines.add("Right-click an unoccupied vehicle you own to install.");
        }
    }
}
