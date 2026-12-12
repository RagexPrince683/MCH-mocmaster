package mcheli.tank;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import mcheli.aircraft.MCH_BoundingBox;
import mcheli.aircraft.MCH_VehicleBlockEdit;
import mcheli.aircraft.MCH_VehicleItemSupply;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.world.BlockEvent;

/** Server-side work at the transformed attachment. All cargo uses the existing tank inventory. */
public final class MCH_ConstructionWork {
    enum Excavation {
        READY, REMOVED, NO_CONTACT, UNSUPPORTED_MATERIAL, HARDNESS_LIMIT, PROTECTED, NO_CAPACITY,
        GRIEFING_DISABLED, STABILIZERS_NOT_DEPLOYED, VEHICLE_MOVING, VEHICLE_UNSUPPORTED, WAITING
    }

    private static final int WORK_ATTEMPTS_PER_WORLD_TICK = 32;
    private static final WeakHashMap<World, Budget> BUDGETS = new WeakHashMap<World, Budget>();
    private static final double MIN_MOVEMENT_SQUARED = 0.000001;
    private static final double MAX_SWEEP_SQUARED = 16;
    private static final double SCREED_SURFACE_REACH = 1.125;

    static Edge edge(MCH_EntityTank tank, MCH_ConstructionEquipment pose, MCH_ConstructionDefinition.Tool tool) {
        return edge(tank, pose, tool, tool.width);
    }

    static Edge edge(MCH_EntityTank tank, MCH_ConstructionEquipment pose, MCH_ConstructionDefinition.Tool tool, float width) {
        return new Edge(tank.getTransformedPosition(pose.transform(tool.joint, tool.point.addVector(-width / 2, 0, 0))),
                tank.getTransformedPosition(pose.transform(tool.joint, tool.point.addVector(width / 2, 0, 0))));
    }

    static void queueHarvestSweep(World world, Edge before, Edge current, Set<ChunkPosition> pending, int limit) {
        queueSweepQuad(world, before.left, before.right, current.left, current.right, pending, limit);
    }

    private static void queueSweepQuad(World world, Vec3 a, Vec3 b, Vec3 c, Vec3 d, Set<ChunkPosition> pending, int limit) {
        Triangle first = new Triangle(a, b, c);
        Triangle second = new Triangle(c, b, d);
        int minY = Math.max(1, Math.min(first.minY, second.minY));
        int maxY = Math.min(world.getHeight() - 2, Math.max(first.maxY, second.maxY));
        for (int x = Math.min(first.minX, second.minX); x <= Math.max(first.maxX, second.maxX); ++x) {
            for (int z = Math.min(first.minZ, second.minZ); z <= Math.max(first.maxZ, second.maxZ); ++z) {
                for (int y = minY; y <= maxY; ++y) {
                    if (pending.size() >= limit) return;
                    if (first.intersects(x, y, z) || second.intersects(x, y, z)) pending.add(new ChunkPosition(x, y, z));
                }
            }
        }
    }

    /** Queue the deck footprint and the four strips swept by its edges between poses. */
    public static void queueMowerSweep(World world, Vec3[] before, Vec3[] current, Set<ChunkPosition> pending, int limit) {
        queueSweepQuad(world, current[0], current[1], current[3], current[2], pending, limit);
        if (before == null) return;
        for (int i = 0; i < current.length && pending.size() < limit; ++i) {
            int j = (i + 1) % current.length;
            if (before[i].squareDistanceTo(current[i]) > MIN_MOVEMENT_SQUARED
                    || before[j].squareDistanceTo(current[j]) > MIN_MOVEMENT_SQUARED) {
                queueSweepQuad(world, before[i], before[j], current[i], current[j], pending, limit);
            }
        }
    }

    private static Budget budget(World world) {
        Budget budget = BUDGETS.get(world);
        long tick = world.getTotalWorldTime();
        if (budget == null || budget.tick != tick) {
            budget = new Budget(tick);
            BUDGETS.put(world, budget);
        }
        return budget;
    }

    static boolean tryWork(World world) {
        return !world.isRemote && !world.captureBlockSnapshots && !world.restoringBlockSnapshots && budget(world).use();
    }

    static void apply(MCH_EntityTank tank, MCH_ConstructionEquipment pose, MCH_ConstructionDefinition.Tool tool,
                      EntityPlayerMP operator, int action, Edge before, Edge current, Map<ChunkPosition, Float> checked) {
        World world = tank.worldObj;
        if (world.isRemote || world.captureBlockSnapshots || world.restoringBlockSnapshots) return;
        Budget budget = budget(world);
        if (budget.remaining <= 0) return;
        MCH_ConstructionDefinition definition = pose.definition;
        long tick = budget.tick;
        boolean discharge = action == MCH_ConstructionEquipment.DISCHARGE;
        if (discharge || tool.operation == MCH_ConstructionDefinition.Operation.DUMP) {
            float angle = pose.angle(tool.joint);
            boolean raised = discharge ? angle >= definition.dischargeMin && angle <= definition.dischargeMax
                    : tool.isWorkingAngle(angle);
            if (raised && pose.canUnload(tick) && budget.use()) {
                Vec3 outlet = tank.getTransformedPosition(pose.transform(tool.joint, tool.point));
                unload(tank, definition, operator, outlet, discharge);
                pose.delayUnload(tick);
            }
            return;
        }
        if (current == null) return;
        boolean paving = tool.operation == MCH_ConstructionDefinition.Operation.PAVE;
        if (!paving && !world.getGameRules().getGameRuleBooleanValue("mobGriefing")) return;
        if (tool.operation == MCH_ConstructionDefinition.Operation.COLLECT) {
            if (before == null || before.movementSquared(current) <= MIN_MOVEMENT_SQUARED) return;
        } else {
            double dx = tank.posX - tank.prevPosX, dz = tank.posZ - tank.prevPosZ;
            double movement = dx * dx + dz * dz;
            if (movement <= MIN_MOVEMENT_SQUARED || movement > MAX_SWEEP_SQUARED) return;
            double yaw = Math.toRadians(tank.getRotYaw());
            double forward = dz * Math.cos(yaw) - dx * Math.sin(yaw);
            if (forward <= (paving ? 0.001 : 0)) return;
        }
        if (before == null) before = current;
        if (before.movementSquared(current) > MAX_SWEEP_SQUARED) return;

        // The two triangles cover the edge between consecutive poses. Test each voxel once.
        Triangle first = new Triangle(before.left, before.right, current.left);
        Triangle second = new Triangle(current.left, before.right, current.right);
        int minX = Math.min(first.minX, second.minX), maxX = Math.max(first.maxX, second.maxX);
        int minZ = Math.min(first.minZ, second.minZ), maxZ = Math.max(first.maxZ, second.maxZ);
        if (paving) {
            int slot = pavingSlot(tank, 0);
            int minY = Math.max(1, Math.min(first.minY, second.minY) - 2);
            int maxY = Math.min(world.getHeight() - 2, Math.max(first.maxY, second.maxY) + 1);
            for (int x = minX; x <= maxX && slot >= 0; ++x) {
                for (int z = minZ; z <= maxZ && slot >= 0; ++z) {
                    boolean checkedColumn = false;
                    for (int y = maxY; y >= minY; --y) {
                        if (!first.touchesSurface(x, y, z) && !second.touchesSurface(x, y, z)) continue;
                        if (!checkedColumn) {
                            if (!budget.use()) return;
                            if (!loaded(world, x, y, z)) break;
                            checkedColumn = true;
                        }
                        Block surface = world.getBlock(x, y, z);
                        if (surface == Blocks.air) continue;
                        pave(tank, operator, slot, surface, x, y, z);
                        slot = pavingSlot(tank, 0);
                        break;
                    }
                }
            }
            return;
        }
        int minY = Math.max(1, Math.min(first.minY, second.minY));
        int maxY = Math.min(world.getHeight() - 2, Math.max(first.maxY, second.maxY));
        for (int y = maxY; y >= minY; --y) {
            for (int x = minX; x <= maxX; ++x) {
                for (int z = minZ; z <= maxZ; ++z) {
                    if (!first.intersects(x, y, z) && !second.intersects(x, y, z)) continue;
                    if (checked != null) {
                        // Several bucket lips can cross the same voxel in one tick.
                        ChunkPosition cell = new ChunkPosition(x, y, z);
                        Float previousLimit = checked.get(cell);
                        if (previousLimit != null && previousLimit >= tool.hardness) continue;
                        checked.put(cell, tool.hardness);
                    }
                    if (!budget.use()) return;
                    if (!loaded(world, x, y, z)) continue;
                    collect(tank, definition, operator, world.getBlock(x, y, z), x, y, z, tool.hardness);
                }
            }
        }
    }

    private static void collect(MCH_EntityTank tank, MCH_ConstructionDefinition definition, EntityPlayerMP operator,
                                Block block, int x, int y, int z, float maxHardness) {
        World world = tank.worldObj;
        // Limit excavation to plain terrain with no inventory, custom removal, or automatic drops.
        if (!plainTerrain(block) || !definition.materials.contains(block)) return;
        int meta = world.getBlockMetadata(x, y, z);
        float hardness = block.getBlockHardness(world, x, y, z);
        if (Float.isFinite(hardness) && hardness >= 0 && hardness <= maxHardness) {
            excavate(tank, operator, x, y, z, block, meta, null, definition, () -> Excavation.READY);
        }
    }

    static Excavation excavate(MCH_EntityTank tank, EntityPlayerMP operator, int x, int y, int z, Block block, int meta,
                               ItemStack heldItem, MCH_ConstructionDefinition materials, Supplier<Excavation> checkTool) {
        World world = tank.worldObj;
        Excavation access = excavationAccess(tank, operator, x, y, z, block, meta, heldItem);
        if (access != Excavation.READY) return access;
        BlockEvent.BreakEvent event = ForgeHooks.onBlockBreakEvent(world,
                operator.theItemInWorldManager.getGameType(), operator, x, y, z);
        if (event.isCanceled()) return Excavation.PROTECTED;
        try {
            access = excavationAccess(tank, operator, x, y, z, block, meta, heldItem);
            if (access != Excavation.READY) return access;
            CargoInsertion cargo = new CargoInsertion(tank);
            if (world.getGameRules().getGameRuleBooleanValue("doTileDrops")) {
                ArrayList<ItemStack> drops = block.getDrops(world, x, y, z, meta, 0);
                if (materials != null && (drops.isEmpty() || drops.stream().anyMatch(drop -> !isMaterial(materials, drop)))) {
                    return Excavation.UNSUPPORTED_MATERIAL;
                }
                float chance = ForgeEventFactory.fireBlockHarvesting(drops, world, block, x, y, z, meta, 0, 1, false, operator);
                for (ItemStack drop : drops) {
                    if (drop != null && drop.getItem() != null && drop.stackSize > 0 && world.rand.nextFloat() < chance
                            && cargo.add(drop, drop.stackSize) != drop.stackSize) return Excavation.NO_CAPACITY;
                }
            }
            access = excavationAccess(tank, operator, x, y, z, block, meta, heldItem);
            if (access != Excavation.READY) return access;
            if (!cargo.hasSpaceReserved()) return Excavation.NO_CAPACITY;
            Excavation tool = checkTool.get();
            if (tool != Excavation.READY) return tool;
            if (!MCH_VehicleBlockEdit.removeToCargo(world, x, y, z, block, cargo::commit)) return Excavation.WAITING;
            block.dropXpOnBlockBreak(world, x, y, z, event.getExpToDrop());
            return Excavation.REMOVED;
        } finally {
            // Correct Forge's optimistic air packet even when no block was removed.
            if (loaded(world, x, y, z)) world.markBlockForUpdate(x, y, z);
        }
    }

    static Excavation excavationAccess(MCH_EntityTank tank, EntityPlayerMP operator, int x, int y, int z,
                                       Block block, int meta, ItemStack heldItem) {
        World world = tank.worldObj;
        if (!MCH_ConstructionEquipment.canOperate(tank, operator) || operator.playerNetServerHandler == null
                || world.captureBlockSnapshots || world.restoringBlockSnapshots) return Excavation.WAITING;
        if (!world.getGameRules().getGameRuleBooleanValue("mobGriefing")) return Excavation.GRIEFING_DISABLED;
        if (!loaded(world, x, y, z) || world.getBlock(x, y, z) != block
                || world.getBlockMetadata(x, y, z) != meta) return Excavation.NO_CONTACT;
        if (block.hasTileEntity(meta) || world.getTileEntity(x, y, z) != null
                || !canEdit(world, operator, x, y, z, heldItem) || intersectsHull(tank, x, y, z)) return Excavation.PROTECTED;
        return Excavation.READY;
    }

    static boolean intersectsHull(MCH_EntityTank tank, int x, int y, int z) {
        AxisAlignedBB cell = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1);
        if (tank.boundingBox.intersectsWith(cell)) return true;
        for (MCH_BoundingBox box : tank.getCalculatedExtraBoundingBoxes()) {
            if (tank.isPhysicalBoundingBox(box) && box.intersectsWith(cell)) return true;
        }
        return false;
    }

    private static void pave(MCH_EntityTank tank, EntityPlayerMP operator, int slot, Block surface, int x, int y, int z) {
        World world = tank.worldObj;
        ItemStack cargo = tank.getStackInSlot(slot);
        Block road = Block.getBlockFromItem(cargo.getItem());
        int meta = pavingMetadata(cargo);
        int oldMeta = world.getBlockMetadata(x, y, z);
        if (surface == road && oldMeta == meta || !surface.getMaterial().isSolid()
                || surface.getMaterial().isLiquid() || surface.hasTileEntity(oldMeta)
                || !world.isSideSolid(x, y, z, ForgeDirection.UP) || world.getTileEntity(x, y, z) != null
                || !exposedAndSupported(world, x, y, z)) return;
        float hardness = surface.getBlockHardness(world, x, y, z);
        if (!Float.isFinite(hardness) || hardness < 0 || !canEdit(world, operator, x, y, z, cargo)
                || operator.playerNetServerHandler == null) return;
        ItemStack expected = cargo.copy();
        if (!MCH_VehicleBlockEdit.allowUse(world, operator, x, y, z)
                || world.getBlock(x, y, z) != surface || world.getBlockMetadata(x, y, z) != oldMeta
                || ForgeHooks.onBlockBreakEvent(world, operator.theItemInWorldManager.getGameType(), operator, x, y, z).isCanceled()) return;
        // Keep cargo and terrain consistent if a protection listener changes either during an event.
        if (world.getBlock(x, y, z) == surface && world.getBlockMetadata(x, y, z) == oldMeta
                && exposedAndSupported(world, x, y, z) && MCH_VehicleItemSupply.stillAvailable(tank, slot, cargo, expected)
                && MCH_VehicleBlockEdit.replace(world, operator, x, y, z, road, meta, true,
                    () -> road.isSideSolid(world, x, y, z, ForgeDirection.UP)
                            && exposedAndSupported(world, x, y, z)
                            && MCH_VehicleItemSupply.stillAvailable(tank, slot, cargo, expected),
                    () -> {
                        tank.decrStackSize(slot, 1);
                        tank.markDirty();
                    })) {
            world.notifyBlocksOfNeighborChange(x, y, z, surface);
        } else {
            // Forge may have sent an optimistic air update when it dispatched the break event.
            world.markBlockForUpdate(x, y, z);
        }
    }

    private static boolean exposedAndSupported(World world, int x, int y, int z) {
        return world.getBlock(x, y + 1, z) == Blocks.air && world.isSideSolid(x, y - 1, z, ForgeDirection.UP);
    }

    private static int pavingMetadata(ItemStack stack) {
        return stack.getItem().getMetadata(stack.getItemDamage());
    }

    private static int pavingSlot(MCH_EntityTank tank, int start) {
        for (int i = start; i < tank.getSizeInventory(); ++i) {
            ItemStack stack = tank.getStackInSlot(i);
            if (stack == null || stack.stackSize <= 0 || !(stack.getItem() instanceof ItemBlock)) continue;
            Block block = Block.getBlockFromItem(stack.getItem());
            int meta = pavingMetadata(stack);
            if (block.getMaterial() == Material.rock && block.isOpaqueCube() && block.renderAsNormalBlock()
                    && meta >= 0 && meta <= 15 && !block.hasTileEntity(meta)) return i;
        }
        return -1;
    }

    static void publishPavingSupply(MCH_EntityTank tank) {
        int slot = pavingSlot(tank, 0);
        MCH_VehicleItemSupply.PAVING.publish(tank, slot < 0 ? null : tank.getStackInSlot(slot));
    }

    private static void unload(MCH_EntityTank source, MCH_ConstructionDefinition definition, EntityPlayerMP operator,
                               Vec3 tip, boolean bucket) {
        int slot = materialSlot(source, definition);
        unloadCargo(source, operator, tip, slot, bucket, false);
    }

    static void unloadHarvest(MCH_EntityTank source, EntityPlayerMP operator, Vec3 tip) {
        for (int slot = 0; slot < source.getSizeInventory(); ++slot) {
            ItemStack stack = source.getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0) {
                unloadCargo(source, operator, tip, slot, true, true);
                return;
            }
        }
    }

    private static void unloadCargo(MCH_EntityTank source, EntityPlayerMP operator, Vec3 tip,
                                    int slot, boolean useReceiver, boolean harvest) {
        World world = source.worldObj;
        if (world.captureBlockSnapshots || world.restoringBlockSnapshots) return;
        if (slot < 0 || !loaded(world, MathHelper.floor_double(tip.xCoord), MathHelper.floor_double(tip.yCoord),
                MathHelper.floor_double(tip.zCoord))) return;
        ItemStack material = source.getStackInSlot(slot);
        int count = Math.min(material.getMaxStackSize(), material.stackSize);
        MCH_EntityTank receiver = useReceiver ? findReceiver(source, operator, tip) : null;
        if (receiver != null) {
            MCH_ConstructionDefinition destination = receiver.getConstructionEquipment().definition;
            // A lowered dump bed can receive grain as cargo. Buckets retain their material filters.
            if (!harvest && !isMaterial(destination, material)) return;
            CargoInsertion insertion = new CargoInsertion(receiver);
            int moved = insertion.add(material, count);
            if (moved > 0) {
                source.decrStackSize(slot, moved);
                insertion.commit();
                source.markDirty();
            }
            return;
        }

        int x = MathHelper.floor_double(tip.xCoord);
        int y = MathHelper.floor_double(tip.yCoord);
        int z = MathHelper.floor_double(tip.zCoord);
        if (!canEdit(world, operator, x, y, z, material)) return;
        ItemStack dropped = material.copy();
        dropped.stackSize = count;
        EntityItem item = new EntityItem(world, tip.xCoord, tip.yCoord, tip.zCoord, dropped);
        item.motionX = item.motionZ = 0;
        item.motionY = 0;
        item.delayBeforeCanPickup = 10;
        if (world.spawnEntityInWorld(item)) {
            source.decrStackSize(slot, count);
            source.markDirty();
        }
    }

    private static MCH_EntityTank findReceiver(MCH_EntityTank source, EntityPlayerMP operator, Vec3 tip) {
        AxisAlignedBB nearby = AxisAlignedBB.getBoundingBox(tip.xCoord - 3, tip.yCoord - 3, tip.zCoord - 3,
                tip.xCoord + 3, tip.yCoord + 3, tip.zCoord + 3);
        MCH_EntityTank closest = null;
        double best = Double.POSITIVE_INFINITY;
        for (Object entity : source.worldObj.getEntitiesWithinAABB(MCH_EntityTank.class, nearby)) {
            MCH_EntityTank target = (MCH_EntityTank)entity;
            if (target == source || target.isDead || target.isDestroyed() || target.ridingEntity != null
                    || !target.checkTeam(operator) || !target.canPlayerEnterVehicle(operator)) continue;
            MCH_ConstructionEquipment equipment = target.getConstructionEquipment();
            if (equipment == null || equipment.definition.receiver == null) continue;
            MCH_ConstructionDefinition.Tool tool = equipment.definition.primaryTool();
            if (Math.abs(equipment.angle(tool.joint)) > 8.0F) continue;
            Vec3 bed = target.getTransformedPosition(equipment.definition.receiver);
            double height = tip.yCoord - bed.yCoord;
            double dx = bed.xCoord - tip.xCoord, dz = bed.zCoord - tip.zCoord;
            double distance = dx * dx + dz * dz;
            if (height >= -0.15 && height <= 2.75 && distance < 2.25 && distance < best) {
                best = distance;
                closest = target;
            }
        }
        return closest;
    }

    public static boolean loaded(World world, int x, int y, int z) {
        return y > 0 && y < world.getHeight() - 1
                && world.checkChunksExist(x - 2, y - 1, z - 2, x + 2, y + 1, z + 2);
    }

    private static boolean canEdit(World world, EntityPlayerMP player, int x, int y, int z, ItemStack stack) {
        return MCH_VehicleBlockEdit.canEdit(world, player, x, y, z, stack);
    }

    private static boolean plainTerrain(Block block) {
        return block == Blocks.dirt || block == Blocks.grass || block == Blocks.sand || block == Blocks.gravel
                || block == Blocks.stone || block == Blocks.cobblestone || block == Blocks.sandstone;
    }

    private static boolean isMaterial(MCH_ConstructionDefinition definition, ItemStack stack) {
        return stack != null && stack.stackSize > 0 && !stack.hasTagCompound() && stack.getItem() instanceof ItemBlock
                && definition.materials.contains(Block.getBlockFromItem(stack.getItem()));
    }

    private static int materialSlot(MCH_EntityTank tank, MCH_ConstructionDefinition definition) {
        for (int i = 0; i < tank.getSizeInventory(); ++i) {
            if (isMaterial(definition, tank.getStackInSlot(i))) return i;
        }
        return -1;
    }

    public static final class Edge {
        final Vec3 left, right;

        Edge(Vec3 left, Vec3 right) {
            this.left = left;
            this.right = right;
        }

        public Collection<ChunkPosition> sweptColumns(World world, Edge before) {
            if (before == null || before.movementSquared(this) > MAX_SWEEP_SQUARED) before = this;
            Set<ChunkPosition> cells = new LinkedHashSet<>();
            queueHarvestSweep(world, before, this, cells, Integer.MAX_VALUE);
            Map<Long, ChunkPosition> columns = new LinkedHashMap<>();
            for (ChunkPosition cell : cells) {
                // Use one soil search per X/Z column, beginning at the highest touched level.
                columns.put(ChunkCoordIntPair.chunkXZ2Int(cell.chunkPosX, cell.chunkPosZ), cell);
            }
            return columns.values();
        }

        public double movementSquared(Edge other) {
            return Math.max(left.squareDistanceTo(other.left), right.squareDistanceTo(other.right));
        }
    }

    private static final class Triangle {
        final int minX, maxX, minY, maxY, minZ, maxZ;
        private final double minHeight, maxHeight;
        private final double[][] projections = new double[10][5];

        Triangle(Vec3 a, Vec3 b, Vec3 c) {
            minX = floorMin(a.xCoord, b.xCoord, c.xCoord);
            minHeight = Math.min(a.yCoord, Math.min(b.yCoord, c.yCoord));
            minY = MathHelper.floor_double(minHeight);
            minZ = floorMin(a.zCoord, b.zCoord, c.zCoord);
            maxX = floorMax(a.xCoord, b.xCoord, c.xCoord);
            maxHeight = Math.max(a.yCoord, Math.max(b.yCoord, c.yCoord));
            maxY = MathHelper.floor_double(maxHeight);
            maxZ = floorMax(a.zCoord, b.zCoord, c.zCoord);
            Vec3 ab = difference(b, a), bc = difference(c, b), ca = difference(a, c);
            Vec3 normal = ab.crossProduct(bc);
            project(0, normal.xCoord, normal.yCoord, normal.zCoord, a, b, c);
            int index = 1;
            // Other separating axes are the cross products of each triangle edge and voxel axis.
            for (Vec3 e : new Vec3[]{ab, bc, ca}) {
                project(index++, 0, -e.zCoord, e.yCoord, a, b, c);
                project(index++, e.zCoord, 0, -e.xCoord, a, b, c);
                project(index++, -e.yCoord, e.xCoord, 0, a, b, c);
            }
        }

        private void project(int index, double x, double y, double z, Vec3 a, Vec3 b, Vec3 c) {
            double p = x * a.xCoord + y * a.yCoord + z * a.zCoord;
            double q = x * b.xCoord + y * b.yCoord + z * b.zCoord;
            double r = x * c.xCoord + y * c.yCoord + z * c.zCoord;
            double[] axis = projections[index];
            axis[0] = x;
            axis[1] = y;
            axis[2] = z;
            double radius = (Math.abs(x) + Math.abs(y) + Math.abs(z)) * 0.5;
            axis[3] = Math.min(p, Math.min(q, r)) - radius;
            axis[4] = Math.max(p, Math.max(q, r)) + radius;
        }

        boolean intersects(int x, int y, int z) {
            if (x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ) return false;
            for (double[] axis : projections) {
                double center = (x + 0.5) * axis[0] + (y + 0.5) * axis[1] + (z + 0.5) * axis[2];
                if (center < axis[3] || center > axis[4]) return false;
            }
            return true;
        }

        boolean touchesSurface(int x, int y, int z) {
            double surface = y + 1.0;
            if (x < minX || x > maxX || z < minZ || z > maxZ
                    || surface + SCREED_SURFACE_REACH < minHeight || surface - SCREED_SURFACE_REACH > maxHeight) return false;
            for (double[] axis : projections) {
                double center = (x + 0.5) * axis[0] + surface * axis[1] + (z + 0.5) * axis[2];
                double extra = (SCREED_SURFACE_REACH - 0.5) * Math.abs(axis[1]);
                if (center < axis[3] - extra || center > axis[4] + extra) return false;
            }
            return true;
        }

        private static int floorMin(double a, double b, double c) {
            return MathHelper.floor_double(Math.min(a, Math.min(b, c)));
        }

        private static int floorMax(double a, double b, double c) {
            return MathHelper.floor_double(Math.max(a, Math.max(b, c)));
        }

        private static Vec3 difference(Vec3 a, Vec3 b) {
            return Vec3.createVectorHelper(a.xCoord - b.xCoord, a.yCoord - b.yCoord, a.zCoord - b.zCoord);
        }
    }

    public static final class CargoInsertion {
        private final MCH_EntityTank tank;
        private final ItemStack[] slots;
        private final ItemStack[] originals;
        private final boolean[] changed;

        public CargoInsertion(MCH_EntityTank tank) {
            this.tank = tank;
            this.slots = new ItemStack[tank.getSizeInventory()];
            this.originals = new ItemStack[slots.length];
            this.changed = new boolean[slots.length];
            for (int i = 0; i < slots.length; ++i) slots[i] = tank.getStackInSlot(i);
        }

        void takeOne(int slot) {
            take(slot, 1);
        }

        public boolean take(ItemStack ingredient, int count) {
            for (int slot = 0; slot < slots.length && count > 0; ++slot) {
                ItemStack stack = slots[slot];
                if (stack == null || !stack.isItemEqual(ingredient) || stack.hasTagCompound()) continue;
                int taken = Math.min(count, stack.stackSize);
                take(slot, taken);
                count -= taken;
            }
            return count == 0;
        }

        private void take(int slot, int count) {
            ItemStack stack = slots[slot];
            if (!changed[slot]) originals[slot] = stack.copy();
            slots[slot] = stack.stackSize > count ? stack.copy() : null;
            if (slots[slot] != null) slots[slot].stackSize -= count;
            changed[slot] = true;
        }

        public int add(ItemStack stack, int count) {
            int limit = Math.min(tank.getInventoryStackLimit(), stack.getMaxStackSize());
            int remaining = count;
            for (int i = 0; i < slots.length && remaining > 0; ++i) {
                ItemStack current = slots[i];
                if (current == null || !current.isItemEqual(stack) || !ItemStack.areItemStackTagsEqual(current, stack))
                    continue;
                int added = Math.min(limit - current.stackSize, remaining);
                if (added <= 0) continue;
                if (!changed[i]) originals[i] = current.copy();
                slots[i] = current.copy();
                slots[i].stackSize += added;
                changed[i] = true;
                remaining -= added;
            }
            for (int i = 0; i < slots.length && remaining > 0; ++i) {
                if (slots[i] != null) continue;
                int added = Math.min(limit, remaining);
                slots[i] = stack.copy();
                slots[i].stackSize = added;
                changed[i] = true;
                remaining -= added;
            }
            return count - remaining;
        }

        public boolean hasSpaceReserved() {
            for (int i = 0; i < slots.length; ++i) {
                if (changed[i] && !ItemStack.areItemStacksEqual(originals[i], tank.getStackInSlot(i))) return false;
            }
            return true;
        }

        public void commit() {
            for (int i = 0; i < slots.length; ++i) {
                if (changed[i]) tank.setInventorySlotContents(i, slots[i]);
            }
            tank.markDirty();
        }
    }

    private static final class Budget {
        final long tick;
        int remaining = WORK_ATTEMPTS_PER_WORLD_TICK;

        Budget(long tick) {
            this.tick = tick;
        }

        boolean use() {
            if (remaining <= 0) return false;
            --remaining;
            return true;
        }
    }
}
