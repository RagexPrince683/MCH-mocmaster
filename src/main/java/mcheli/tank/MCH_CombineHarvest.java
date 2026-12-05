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
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.ForgeDirection;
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
        before = isEngaged(tank) && headerDown(equipment)
                ? MCH_ConstructionWork.edge(tank, equipment, equipment.definition.primaryTool()) : null;
    }

    private boolean isEngaged(MCH_EntityTank tank) {
        return weapon != null && tank.worldObj.getTotalWorldTime() - lastInputTick <= INPUT_GRACE_TICKS
                && MCH_ConstructionEquipment.canOperate(tank, operator)
                && tank.getCurrentWeapon(operator).getCurrentWeapon() == weapon;
    }

    private static boolean headerDown(MCH_ConstructionEquipment equipment) {
        MCH_ConstructionDefinition.Tool tool = equipment.definition.primaryTool();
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
            MCH_ConstructionWork.Edge current = MCH_ConstructionWork.edge(tank, equipment, equipment.definition.primaryTool());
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
            while (cells.hasNext() && isEngaged(tank) && budget.checkColumn(2)) {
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
        budget.attemptWrites(2);
        BlockEvent.BreakEvent event = ForgeHooks.onBlockBreakEvent(world, operator.theItemInWorldManager.getGameType(),
                operator, x, y, z);
        if (event.isCanceled()) return;

        // Forge may already have sent an optimistic air update to the driver.
        try {
            if (!isEngaged(tank) || world.getBlock(x, y, z) != crop || world.getBlockMetadata(x, y, z) != meta) return;
            ArrayList<ItemStack> drops = crop.getDrops(world, x, y, z, meta, 0);
            float chance = ForgeEventFactory.fireBlockHarvesting(drops, world, crop, x, y, z, meta, 0, 1.0F, false, operator);
            if (!world.getGameRules().getGameRuleBooleanValue("doTileDrops")) return;
            ArrayList<ItemStack> collected = new ArrayList<>(drops.size());
            for (ItemStack drop : drops) {
                if (drop != null && drop.getItem() != null && drop.stackSize > 0 && world.rand.nextFloat() <= chance) {
                    collected.add(drop);
                }
            }
            if (collected.isEmpty()) return;
            boolean replants = weapon.replantsCrop();
            if (replants ? replant(tank, crop, meta, x, y, z, collected)
                    : collect(tank, crop, meta, x, y, z, collected)) {
                if (replants) world.notifyBlocksOfNeighborChange(x, y, z, crop);
                crop.dropXpOnBlockBreak(world, x, y, z, event.getExpToDrop());
            }
        } finally {
            world.markBlockForUpdate(x, y, z);
        }
    }

    private boolean collect(MCH_EntityTank tank, Block crop, int meta, int x, int y, int z, ArrayList<ItemStack> drops) {
        MCH_ConstructionWork.CargoInsertion cargo = new MCH_ConstructionWork.CargoInsertion(tank);
        for (ItemStack drop : drops) {
            if (cargo.add(drop, drop.stackSize) != drop.stackSize) {
                cargoBlockedUntil = tank.worldObj.getTotalWorldTime() + 10;
                return false;
            }
        }
        World world = tank.worldObj;
        return isEngaged(tank) && world.getBlock(x, y, z) == crop && world.getBlockMetadata(x, y, z) == meta
                && cargo.hasSpaceReserved() && MCH_VehicleBlockEdit.removeToCargo(world, x, y, z, crop, cargo::commit);
    }

    private boolean replant(MCH_EntityTank tank, Block crop, int meta, int x, int y, int z, ArrayList<ItemStack> drops) {
        World world = tank.worldObj;
        Block soil = world.getBlock(x, y - 1, z);
        Seed seed = null;
        int dropIndex = -1, cargoSlot = -1;
        for (int i = 0; i < drops.size() && seed == null; ++i) {
            seed = matchingSeed(world, soil, crop, meta, x, y, z, drops.get(i));
            if (seed != null) dropIndex = i;
        }
        for (int i = 0; i < tank.getSizeInventory() && seed == null; ++i) {
            seed = matchingSeed(world, soil, crop, meta, x, y, z, tank.getStackInSlot(i));
            if (seed != null) cargoSlot = i;
        }
        if (seed == null) return false;

        MCH_ConstructionWork.CargoInsertion cargo = new MCH_ConstructionWork.CargoInsertion(tank);
        if (cargoSlot >= 0) cargo.takeOne(cargoSlot);
        for (int i = 0; i < drops.size(); ++i) {
            ItemStack drop = drops.get(i);
            int count = drop.stackSize - (i == dropIndex ? 1 : 0);
            if (cargo.add(drop, count) != count) {
                cargoBlockedUntil = world.getTotalWorldTime() + 10;
                return false;
            }
        }

        Seed reservedSeed = seed;
        return MCH_VehicleBlockEdit.canEdit(world, operator, x, y - 1, z, seed.stack)
                && MCH_VehicleBlockEdit.canEdit(world, operator, x, y, z, seed.stack)
                && MCH_VehicleBlockEdit.allowUse(world, operator, x, y - 1, z)
                && MCH_VehicleBlockEdit.replantCrop(world, operator, x, y, z, crop, meta, seed.metadata,
                        () -> isEngaged(tank) && cargo.hasSpaceReserved() && world.getBlock(x, y - 1, z) == soil
                                && soil.canSustainPlant(world, x, y - 1, z, ForgeDirection.UP, reservedSeed.plant),
                        () -> !weapon.isMatureCrop(world, crop, x, y, z, reservedSeed.metadata), cargo::commit);
    }

    private static Seed matchingSeed(World world, Block soil, Block crop, int meta, int x, int y, int z, ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || !(stack.getItem() instanceof IPlantable)) return null;
        IPlantable plant = (IPlantable)stack.getItem();
        if (plant.getPlant(world, x, y, z) != crop
                || !soil.canSustainPlant(world, x, y - 1, z, ForgeDirection.UP, plant)) return null;
        int plantingMeta = plant.getPlantMetadata(world, x, y, z);
        return plantingMeta >= 0 && plantingMeta <= 15 && plantingMeta != meta && !crop.hasTileEntity(plantingMeta)
                ? new Seed(stack, plant, plantingMeta) : null;
    }

    private static final class Seed {
        final ItemStack stack;
        final IPlantable plant;
        final int metadata;

        Seed(ItemStack stack, IPlantable plant, int metadata) {
            this.stack = stack;
            this.plant = plant;
            this.metadata = metadata;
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
