package mcheli.uav;

import java.util.Objects;
import mcheli.MCH_Config;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_BaseVehicleInventory;
import mcheli.aircraft.MCH_BoundingBox;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_ItemBaseVehicle;
import mcheli.aircraft.MCH_VehicleBlockEdit;
import mcheli.aircraft.MCH_VehiclePaint;
import mcheli.tech.MCH_TechTierManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Inventory-to-entity transfer for the handheld console, on the server thread. */
final class MCH_HandheldUavDeployment {
    private MCH_HandheldUavDeployment() {}

    static boolean supports(MCH_BaseVehicleInfo info) {
        return info != null && info.isSmallUAV && (info.isUAV || info.isNewUAV) && !info.isTargetDrone;
    }

    static boolean isDroneItem(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() instanceof MCH_ItemBaseVehicle
                && supports(((MCH_ItemBaseVehicle)stack.getItem()).getAircraftInfo());
    }

    static void deploy(EntityPlayerMP player, MCH_PacketRemoteRequest request) {
        String failure = tryDeploy(player, request);
        if (failure != null) MCH_RemoteControl.deploymentFailed(player, failure);
    }

    private static String tryDeploy(EntityPlayerMP player, MCH_PacketRemoteRequest request) {
        ItemStack controller = player.getCurrentEquippedItem();
        // A successful launch changes the pairing, invalidating queued copies of this request.
        if (player.inventory.currentItem != request.controllerSlot
                || !Objects.equals(request.uuid, MCH_ItemRemoteControl.pairing(controller))) {
            return "Controller changed. Select the drone again.";
        }
        if (request.droneSlot < 0 || request.droneSlot >= player.inventory.mainInventory.length) {
            return "Select a drone from your inventory.";
        }
        ItemStack stack = player.inventory.getStackInSlot(request.droneSlot);
        if (!isDroneItem(stack) || request.droneItemId != Item.getIdFromItem(stack.getItem())) {
            return "The selected drone item is missing or unsupported.";
        }

        World world = player.worldObj;
        MCH_ItemBaseVehicle item = (MCH_ItemBaseVehicle)stack.getItem();
        if (!MCH_TechTierManager.isUnlocked(item.getAircraftInfo(), player, world)) return "Technology locked.";

        Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        Vec3 look = player.getLook(1.0F);
        MovingObjectPosition hit = world.rayTraceBlocks(eye,
                eye.addVector(look.xCoord * 5.0D, look.yCoord * 5.0D, look.zCoord * 5.0D), true);
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK || hit.sideHit != 1
                || !world.blockExists(hit.blockX, hit.blockY, hit.blockZ)
                || world.getBlock(hit.blockX, hit.blockY, hit.blockZ)
                        .getCollisionBoundingBoxFromPool(world, hit.blockX, hit.blockY, hit.blockZ) == null) {
            return "Aim at a solid surface within five blocks.";
        }
        if (!MCH_VehicleBlockEdit.canEdit(world, player, hit.blockX, hit.blockY, hit.blockZ, controller)
                || !MCH_VehicleBlockEdit.canEdit(world, player, hit.blockX, hit.blockY + 1, hit.blockZ, controller)
                || !MCH_VehicleBlockEdit.allowUse(world, player, hit.blockX, hit.blockY, hit.blockZ)) {
            return "Deployment is blocked at this position.";
        }

        ItemStack deployed = stack.copy();
        deployed.stackSize = 1;
        MCH_VehiclePaint.applyDefaultIfUnpainted(player, deployed);
        MCH_EntityBaseVehicle drone = item.createAircraft(world, hit.hitVec.xCoord, hit.hitVec.yCoord + 0.15D,
                hit.hitVec.zCoord, deployed);
        if (drone == null || drone.isDead || !supports(drone.getAcInfo())) return "Could not create the selected drone.";

        drone.onAcInfoReloaded();
        drone.initRotationYaw(player.rotationYaw);
        drone.getAcDataFromItem(deployed);
        if (drone.getHP() <= 0) return "Repair the drone item before deploying it.";
        if (!MCH_Config.ItemFuel.prmBool || !deployed.hasTagCompound() || !deployed.getTagCompound().hasKey("MCH_Fuel")) {
            drone.setFuel(Math.max(2, (int)(drone.getMaxFuel() * 0.05F)));
        }
        if (!clearAt(world, drone, drone.boundingBox)) return "The drone needs more clearance.";
        for (MCH_BoundingBox box : drone.getCalculatedExtraBoundingBoxes()) {
            if (drone.isPhysicalBoundingBox(box) && !clearAt(world, drone, box.boundingBox)) {
                return "The drone needs more clearance.";
            }
        }
        String fiberError = MCH_FiberUavLink.attachError(player, drone);
        if (fiberError != null) return fiberError;

        // A fresh launch must honor the loaded-chunk check and Forge's join cancellation.
        drone.forceSpawn = false;
        if (!world.spawnEntityInWorld(drone)) {
            drone.setDead();
            return "The server rejected the drone spawn.";
        }
        drone.updateForceSpawnPolicy();
        if (drone.isDead || player.worldObj != world || player.ridingEntity != null
                || player.openContainer != player.inventoryContainer || player.getCurrentEquippedItem() != controller
                || !Objects.equals(request.uuid, MCH_ItemRemoteControl.pairing(controller))
                || player.inventory.getStackInSlot(request.droneSlot) != stack || stack.stackSize <= 0) {
            drone.setDead();
            return "Deployment was interrupted.";
        }

        drone.setOwnerUUID(player.getUniqueID());
        drone.setVehicleOwnerUUID(player.getUniqueID());
        if (--stack.stackSize == 0) player.inventory.setInventorySlotContents(request.droneSlot, null);
        MCH_ItemRemoteControl.pair(player, controller, drone);
        player.inventoryContainer.detectAndSendChanges();
        MCH_RemoteControl.connect(player, drone, null);
        return null;
    }

    private static boolean clearAt(World world, MCH_EntityBaseVehicle drone, AxisAlignedBB box) {
        return box.minY >= 0.0D && box.maxY <= world.getActualHeight()
                && world.checkChunksExist(MathHelper.floor_double(box.minX), MathHelper.floor_double(box.minY),
                        MathHelper.floor_double(box.minZ), MathHelper.floor_double(box.maxX),
                        MathHelper.floor_double(box.maxY), MathHelper.floor_double(box.maxZ))
                && world.getCollidingBoundingBoxes(drone, box).isEmpty() && world.checkNoEntityCollision(box, drone)
                && !world.isAnyLiquid(box);
    }

    static String recover(EntityPlayer player, ItemStack controller, MCH_EntityBaseVehicle drone) {
        if (!supports(drone.getAcInfo()) || !drone.getAcInfo().handheldUavRecovery || drone.getItem() == null) {
            return "This UAV design cannot be recovered by hand.";
        }
        if (!MCH_RemoteControl.canPair(player, drone) || !drone.getUniqueID().equals(MCH_ItemRemoteControl.pairing(controller))) {
            return "Recovery requires your paired UAV.";
        }
        if (drone.getLinkedUavStationUUID() != null || drone.getUavStation() != null) {
            return "This UAV is linked to a UAV station.";
        }
        if (MCH_RemoteControl.operator(drone) != null || drone.hasRemoteControlOccupants()
                || drone.getTowChainEntity() != null || drone.getAcInfo().getNumRack() != 0) {
            return "Disconnect the UAV and clear its occupants and attachments before recovery.";
        }
        if (!drone.onGround || Math.abs(drone.motionY) > 0.1D
                || drone.motionX * drone.motionX + drone.motionZ * drone.motionZ > 0.01D) {
            return "Land and stop the UAV before recovery.";
        }
        MCH_BaseVehicleInventory cargo = drone.getGuiInventory();
        for (int slot = 0; slot < cargo.getSizeInventory(); slot++) {
            if (cargo.getStackInSlot(slot) != null) return "Empty the UAV inventory before recovery.";
        }
        ItemStack recovered = new ItemStack(drone.getItem());
        drone.setAcDataToItem(recovered);
        if (!player.inventory.addItemStackToInventory(recovered)) return "Make room for the UAV in your inventory.";
        drone.setDead();
        MCH_ItemRemoteControl.clearPairing(controller);
        player.inventory.markDirty();
        return "Recovered " + drone.getAcInfo().displayName + ".";
    }
}
