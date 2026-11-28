package mcheli.tank;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;
import mcheli.aircraft.MCH_VehicleBlockEdit;
import mcheli.weapon.MCH_WeaponAgriculture;
import mcheli.weapon.MCH_WeaponHarvester;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.world.BlockEvent;

/** Server-side crop work. Pending cells come only from the swept cutter edge. */
final class MCH_CombineHarvest {
    static final int STATUS_WATCHER_ID = 11;
    static final int CARGO_SLOTS = 63, HARVESTING = 64, HEADER_UP = 128, CARGO_FULL = 256;
    private static final int MAX_PENDING_CELLS = 256;
    private static final int INPUT_GRACE_TICKS = 1;
    private final Set<ChunkPosition> pending = new LinkedHashSet<>();
    private EntityPlayerMP operator;
    private MCH_WeaponHarvester weapon;
    private long lastInputTick, nextWorkTick, cargoBlockedUntil;
    private MCH_ConstructionWork.Edge before;
    private int status;

    void request(MCH_EntityTank tank, EntityPlayerMP player, MCH_WeaponHarvester selected) {
        if (operator != player || weapon != selected) {
            pending.clear();
            nextWorkTick = 0;
        }
        operator = player;
        weapon = selected;
        lastInputTick = tank.worldObj.getTotalWorldTime();
    }

    void beforeMove(MCH_EntityTank tank, MCH_ConstructionEquipment equipment) {
        before = isEngaged(tank) && headerDown(equipment) ? MCH_ConstructionWork.edge(tank, equipment) : null;
    }

    private boolean isEngaged(MCH_EntityTank tank) {
        return weapon != null && tank.worldObj.getTotalWorldTime() - lastInputTick <= INPUT_GRACE_TICKS
                && MCH_ConstructionEquipment.canOperate(tank, operator)
                && tank.getCurrentWeapon(operator).getCurrentWeapon() == weapon;
    }

    private static boolean headerDown(MCH_ConstructionEquipment equipment) {
        MCH_ConstructionDefinition.Tool tool = equipment.definition.tool;
        return tool.isWorkingAngle(equipment.angle(tool.joint));
    }

    boolean tick(MCH_EntityTank tank, MCH_ConstructionEquipment equipment) {
        World world = tank.worldObj;
        boolean lowered = headerDown(equipment);
        status = lowered ? 0 : HEADER_UP;
        if (!isEngaged(tank)) {
            operator = null;
            weapon = null;
            pending.clear();
            return false;
        }
        if (!lowered || world.captureBlockSnapshots || world.restoringBlockSnapshots) {
            pending.clear();
            return false;
        }

        double dx = tank.posX - tank.prevPosX, dz = tank.posZ - tank.prevPosZ;
        double yaw = Math.toRadians(tank.getRotYaw());
        double forward = dz * Math.cos(yaw) - dx * Math.sin(yaw);
        if (forward < -0.001 || dx * dx + dz * dz > 16.0) {
            pending.clear();
            return false;
        }
        boolean movingForward = forward > 0.001;
        if (movingForward) {
            MCH_ConstructionWork.Edge current = MCH_ConstructionWork.edge(tank, equipment);
            if (before != null && before.movementSquared(current) > 16.0) {
                pending.clear();
                return false;
            }
            MCH_ConstructionWork.queueHarvestSweep(world, before == null ? current : before, current,
                    pending, MAX_PENDING_CELLS);
        }
        boolean working = movingForward || !pending.isEmpty();
        if (working) status |= HARVESTING;
        long now = world.getTotalWorldTime();
        if (!pending.isEmpty() && now >= nextWorkTick) {
            nextWorkTick = now + Math.max(1, weapon.getInfo().delay);
            MCH_WeaponAgriculture.WorkBudget budget = MCH_WeaponAgriculture.workBudget(world);
            Iterator<ChunkPosition> cells = pending.iterator();
            while (cells.hasNext() && isEngaged(tank) && budget.checkColumn()) {
                ChunkPosition cell = cells.next();
                cells.remove();
                harvest(tank, budget, cell.chunkPosX, cell.chunkPosY, cell.chunkPosZ);
            }
        }
        return working && !tank.isDead && !tank.isDestroyed();
    }

    private void harvest(MCH_EntityTank tank, MCH_WeaponAgriculture.WorkBudget budget, int x, int y, int z) {
        World world = tank.worldObj;
        if (!MCH_ConstructionWork.loaded(world, x, y, z)) return;
        Block crop = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if (!weapon.isMatureCrop(world, crop, x, y, z, meta) || operator.playerNetServerHandler == null
                || !MCH_VehicleBlockEdit.canEdit(world, operator, x, y, z, operator.getHeldItem())) return;
        budget.attemptWrite();
        BlockEvent.BreakEvent event = ForgeHooks.onBlockBreakEvent(world, operator.theItemInWorldManager.getGameType(),
                operator, x, y, z);
        if (event.isCanceled()) return;

        // Forge may already have sent an optimistic air update to the driver.
        try {
            if (!isEngaged(tank) || world.getBlock(x, y, z) != crop || world.getBlockMetadata(x, y, z) != meta) return;
            ArrayList<ItemStack> drops = crop.getDrops(world, x, y, z, meta, 0);
            float chance = ForgeEventFactory.fireBlockHarvesting(drops, world, crop, x, y, z, meta, 0, 1.0F, false, operator);
            MCH_ConstructionWork.CargoInsertion insertion = null;
            if (world.getGameRules().getGameRuleBooleanValue("doTileDrops")) {
                for (ItemStack drop : drops) {
                    if (drop == null || drop.getItem() == null || drop.stackSize <= 0 || !(world.rand.nextFloat() <= chance)) continue;
                    if (insertion == null) insertion = new MCH_ConstructionWork.CargoInsertion(tank);
                    if (insertion.add(drop, drop.stackSize) != drop.stackSize) {
                        cargoBlockedUntil = world.getTotalWorldTime() + 10;
                        return;
                    }
                }
            }
            MCH_ConstructionWork.CargoInsertion cargo = insertion;
            if (MCH_VehicleBlockEdit.removeCrop(world, x, y, z, crop, meta,
                    () -> isEngaged(tank) && (cargo == null || cargo.hasSpaceReserved()),
                    () -> { if (cargo != null) cargo.commit(); })) {
                world.notifyBlocksOfNeighborChange(x, y, z, crop);
                crop.dropXpOnBlockBreak(world, x, y, z, event.getExpToDrop());
            }
        } finally {
            world.markBlockForUpdate(x, y, z);
        }
    }

    void publishCargo(MCH_EntityTank tank) {
        if (!(tank.getRiddenByEntity() instanceof EntityPlayerMP) || tank.isDestroyed()) return;
        int size = tank.getSizeInventory(), used = 0;
        boolean allStacksFull = true;
        for (int slot = 0; slot < size; ++slot) {
            ItemStack stack = tank.getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0) {
                ++used;
                allStacksFull &= stack.stackSize >= Math.min(stack.getMaxStackSize(), tank.getInventoryStackLimit());
            }
        }
        int value = status | used;
        if (used == size && (allStacksFull || tank.worldObj.getTotalWorldTime() < cargoBlockedUntil)) value |= CARGO_FULL;
        tank.getDataWatcher().updateObject(STATUS_WATCHER_ID, Integer.valueOf(value));
    }
}
