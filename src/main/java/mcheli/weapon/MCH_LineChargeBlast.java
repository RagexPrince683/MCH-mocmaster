package mcheli.weapon;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.registry.GameRegistry;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import mcheli.MCH_Config;
import mcheli.MCH_Explosion;
import mcheli.MCH_MOD;
import mcheli.landmine.MCH_Landmines;
import mcheli.network.packets.PacketLineChargeEffect;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;

final class MCH_LineChargeBlast extends MCH_Explosion {
    private static final double SECTION_LENGTH = 4.0D;
    private static final String[] HBM_LANDMINES = {
        "tile.mine_ap", "tile.mine_he", "tile.mine_shrap", "tile.mine_fat", "tile.mine_naval"
    };

    private final List<Entity> targets = new ArrayList<>();
    private final Entity operator;
    private final Vec3 pathStart;
    private final double directionX, directionZ;
    private final double lowerBound, upperBound;

    private MCH_LineChargeBlast(MCH_EntityLineCharge charge, Entity operator, Vec3 point, MCH_WeaponInfo info,
                               float blockStrength, Vec3 pathStart, double directionX, double directionZ,
                               double lowerBound, double upperBound) {
        super(charge.worldObj, charge, operator, point.xCoord, point.yCoord, point.zCoord, info.explosion);
        this.operator = operator;
        this.pathStart = pathStart;
        this.directionX = directionX;
        this.directionZ = directionZ;
        this.lowerBound = lowerBound;
        this.upperBound = upperBound;
        isPlaySound = false;
        isDestroyBlock = blockStrength > 0.0F;
        isSmoking = isDestroyBlock;
        explosionSizeBlock = blockStrength;
        damageFactor = info.damageFactor;
    }

    static void detonate(MCH_EntityLineCharge charge, Entity operator, MCH_WeaponInfo info, List<Vec3> path,
                         double directionX, double directionZ) {
        World world = charge.worldObj;
        EntityPlayerMP player = operator instanceof EntityPlayerMP ? (EntityPlayerMP) operator : null;
        boolean canChangeTerrain = MCH_Config.Explosion_DestroyBlock.prmBool
                && world.getGameRules().getGameRuleBooleanValue("mobGriefing")
                && player != null && player.worldObj == world && !player.isDead && player.playerNetServerHandler != null;

        Set<Block> mineBlocks = getMineBlocks(info);
        float blockStrength = canChangeTerrain ? info.explosionBlock : 0.0F;
        double length = (path.size() - 1) * MCH_EntityLineCharge.SAMPLE_INTERVAL;
        int sections = Math.max(1, (int) Math.ceil(length / SECTION_LENGTH));
        double sectionLength = length / sections;
        List<MCH_LineChargeBlast> blasts = new ArrayList<>(sections);
        List<Vec3> effects = new ArrayList<>(sections);
        AxisAlignedBB bounds = null;
        for (int i = 0; i < sections; ++i) {
            Vec3 point = path.get((int) Math.round((i + 0.5D) * (path.size() - 1) / sections));
            if (!isLoaded(world, point)) continue;
            double lower = i == 0 ? Double.NEGATIVE_INFINITY : i * sectionLength;
            double upper = i == sections - 1 ? Double.POSITIVE_INFINITY : (i + 1) * sectionLength;
            MCH_LineChargeBlast blast = new MCH_LineChargeBlast(charge, operator, point, info,
                    blockStrength, path.get(0), directionX, directionZ, lower, upper);
            if (ForgeEventFactory.onExplosionStart(world, blast)) continue;
            blasts.add(blast);
            effects.add(point);
            if (bounds == null) {
                bounds = AxisAlignedBB.getBoundingBox(point.xCoord, point.yCoord, point.zCoord, point.xCoord, point.yCoord, point.zCoord);
            } else {
                bounds.minX = Math.min(bounds.minX, point.xCoord);
                bounds.minY = Math.min(bounds.minY, point.yCoord);
                bounds.minZ = Math.min(bounds.minZ, point.zCoord);
                bounds.maxX = Math.max(bounds.maxX, point.xCoord);
                bounds.maxY = Math.max(bounds.maxY, point.yCoord);
                bounds.maxZ = Math.max(bounds.maxZ, point.zCoord);
            }
        }
        if (blasts.isEmpty()) return;

        if (canChangeTerrain && info.lineChargeWidth > 0 && (info.lineChargeRemoveMines || info.lineChargeRemovePressurePlates)) {
            clearMines(world, player, info, mineBlocks, path, directionX, directionZ, blasts);
        }

        if (info.explosion > 0) {
            double radius = 2.0D * info.explosion;
            for (Object candidate : world.getEntitiesWithinAABBExcludingEntity(charge, bounds.expand(radius, radius, radius))) {
                Entity target = (Entity) candidate;
                MCH_LineChargeBlast closest = null;
                double closestSq = radius * radius;
                for (MCH_LineChargeBlast blast : blasts) {
                    double distanceSq = target.getDistanceSq(blast.explosionX, blast.explosionY, blast.explosionZ);
                    if (distanceSq < closestSq) {
                        closest = blast;
                        closestSq = distanceSq;
                    }
                }
                if (closest != null && closest.hasLoadedRayTo(target.boundingBox)) closest.targets.add(target);
            }
        }

        // Resolve all damage on this tick before any ordinary block destruction changes the blast paths.
        for (MCH_LineChargeBlast blast : blasts) {
            if (info.explosion > 0 || blockStrength > 0) blast.doExplosionA();
        }
        if (blockStrength > 0) {
            Set<ChunkPosition> processed = new HashSet<>();
            for (MCH_LineChargeBlast blast : blasts) {
                for (Object entry : blast.affectedBlockPositions) {
                    ChunkPosition pos = (ChunkPosition) entry;
                    int x = pos.chunkPosX;
                    int y = pos.chunkPosY;
                    int z = pos.chunkPosZ;
                    if (!blast.canAffectBlock(x, y, z) || !loadedNeighbors(world, x, y, z) || !processed.add(pos)) continue;
                    Block block = world.getBlock(x, y, z);
                    if (block != Blocks.air && !mineBlocks.contains(block) && !isPressurePlate(block)
                            && canBreak(world, player, block, x, y, z)) {
                        blast.destroyExplosionBlock(block, x, y, z);
                    }
                }
            }
        }

        Vec3 center = effects.get(effects.size() / 2);
        double reach = 0.0D;
        for (Vec3 effect : effects) reach = Math.max(reach, center.squareDistanceTo(effect));
        MCH_MOD.getPacketHandler().sendToAllAround(new PacketLineChargeEffect(charge.getEntityId(), effects, info),
                center.xCoord, center.yCoord, center.zCoord, (float) (PacketLineChargeEffect.VIEW_DISTANCE + Math.sqrt(reach)),
                world.provider.dimensionId);
        if (!info.lineChargeDetonationSound.isEmpty()) {
            world.playSoundEffect(center.xCoord, center.yCoord, center.zCoord, info.lineChargeDetonationSound, 6.0F, 1.0F);
        }
    }

    private static void clearMines(World world, EntityPlayerMP player, MCH_WeaponInfo info, Set<Block> mines,
                                   List<Vec3> path, double directionX, double directionZ, List<MCH_LineChargeBlast> blasts) {
        Vec3 start = path.get(0);
        Vec3 end = path.get(path.size() - 1);
        double length = (path.size() - 1) * MCH_EntityLineCharge.SAMPLE_INTERVAL;
        double radius = info.lineChargeWidth / 2.0D;
        int minX = MathHelper.floor_double(Math.min(start.xCoord, end.xCoord) - radius);
        int maxX = MathHelper.floor_double(Math.max(start.xCoord, end.xCoord) + radius);
        int minZ = MathHelper.floor_double(Math.min(start.zCoord, end.zCoord) - radius);
        int maxZ = MathHelper.floor_double(Math.max(start.zCoord, end.zCoord) + radius);
        for (int x = minX; x <= maxX; ++x) {
            for (int z = minZ; z <= maxZ; ++z) {
                double dx = x + 0.5D - start.xCoord;
                double dz = z + 0.5D - start.zCoord;
                double along = Math.max(0.0D, Math.min(length, dx * directionX + dz * directionZ));
                double lateralX = dx - along * directionX;
                double lateralZ = dz - along * directionZ;
                if (lateralX * lateralX + lateralZ * lateralZ > radius * radius) continue;
                if (!insideApprovedSection(blasts, x, z)) continue;
                Vec3 point = path.get((int) Math.round(along / MCH_EntityLineCharge.SAMPLE_INTERVAL));
                int surface = MathHelper.floor_double(point.yCoord);
                for (int y = Math.max(0, surface - 1); y <= Math.min(world.getHeight() - 1, surface + 1); ++y) {
                    if (!loadedNeighbors(world, x, y, z)) continue;
                    Block block = world.getBlock(x, y, z);
                    boolean remove = isPressurePlate(block) ? info.lineChargeRemovePressurePlates
                            : info.lineChargeRemoveMines && (MCH_Landmines.isLandmine(block) || mines.contains(block));
                    if (remove && canBreak(world, player, block, x, y, z)) {
                        // Ordinary replacement runs breakBlock and tile cleanup, without the player's
                        // destruction callback or an explosion callback that can activate a mine.
                        world.setBlockToAir(x, y, z);
                    }
                }
            }
        }
    }

    private static boolean insideApprovedSection(List<MCH_LineChargeBlast> blasts, int x, int z) {
        for (MCH_LineChargeBlast blast : blasts) {
            if (blast.canAffectBlock(x, 0, z)) return true;
        }
        return false;
    }

    private static boolean canBreak(World world, EntityPlayerMP player, Block block, int x, int y, int z) {
        return world.canMineBlock(player, x, y, z)
                && player.canPlayerEdit(x, y, z, 1, player.getHeldItem())
                && !ForgeHooks.onBlockBreakEvent(world, player.theItemInWorldManager.getGameType(), player, x, y, z).isCanceled()
                && world.getBlock(x, y, z) == block;
    }

    private static Set<Block> getMineBlocks(MCH_WeaponInfo info) {
        Set<Block> blocks = new HashSet<>();
        if (Loader.isModLoaded("hbm")) {
            // HBM 1.7.10 ModBlocks registers Landmine instances with getUnlocalizedName().
            for (String name : HBM_LANDMINES) {
                Block block = GameRegistry.findBlock("hbm", name);
                if (block != null && block != Blocks.air) blocks.add(block);
            }
        }
        for (String id : info.lineChargeMineBlocks) {
            int separator = id.indexOf(':');
            String mod = id.substring(0, separator);
            if (Loader.isModLoaded(mod)) {
                Block block = GameRegistry.findBlock(mod, id.substring(separator + 1));
                if (block != null && block != Blocks.air) blocks.add(block);
            }
        }
        return blocks;
    }

    private static boolean isPressurePlate(Block block) {
        return block == Blocks.wooden_pressure_plate || block == Blocks.stone_pressure_plate
                || block == Blocks.light_weighted_pressure_plate || block == Blocks.heavy_weighted_pressure_plate;
    }

    private static boolean isLoaded(World world, Vec3 point) {
        return world.blockExists(MathHelper.floor_double(point.xCoord), MathHelper.floor_double(point.yCoord),
                MathHelper.floor_double(point.zCoord));
    }

    private static boolean loadedNeighbors(World world, int x, int y, int z) {
        return world.checkChunksExist(x - 1, y, z - 1, x + 1, y, z + 1);
    }

    private double columnDistance(int x, int z) {
        return (x + 0.5D - pathStart.xCoord) * directionX + (z + 0.5D - pathStart.zCoord) * directionZ;
    }

    private boolean hasLoadedRayTo(AxisAlignedBB box) {
        return world.checkChunksExist(MathHelper.floor_double(Math.min(box.minX, explosionX)), 0,
                MathHelper.floor_double(Math.min(box.minZ, explosionZ)), MathHelper.floor_double(Math.max(box.maxX, explosionX)),
                0, MathHelper.floor_double(Math.max(box.maxZ, explosionZ)));
    }

    @Override
    protected boolean shouldTraceBlocks() {
        return explosionSizeBlock > 0;
    }

    @Override
    protected boolean canTraceBlock(int x, int y, int z) {
        // A voxel can straddle its slice boundary. Include its resistance, but only assign it to one blast.
        double along = columnDistance(x, z);
        return along >= lowerBound - 0.75D && along < upperBound + 0.75D && world.blockExists(x, y, z);
    }

    @Override
    protected boolean canAffectBlock(int x, int y, int z) {
        double along = columnDistance(x, z);
        return along >= lowerBound && along < upperBound;
    }

    @Override
    protected List<Entity> getExplosionEntities(AxisAlignedBB bounds) {
        ForgeEventFactory.onExplosionDetonate(world, this, targets, explosionSize);
        return targets;
    }

    @Override
    public EntityLivingBase getExplosivePlacedBy() {
        return operator instanceof EntityLivingBase ? (EntityLivingBase) operator : null;
    }
}
