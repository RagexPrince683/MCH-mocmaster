package mcheli.aircraft;

import cpw.mods.fml.common.eventhandler.Event.Result;
import java.util.function.BooleanSupplier;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/** Shared Forge protection and placement transaction for vehicle terrain tools. */
public final class MCH_VehicleBlockEdit {
    private static final int UP = ForgeDirection.UP.ordinal();

    private MCH_VehicleBlockEdit() {}

    public static boolean canEdit(World world, EntityPlayer player, int x, int y, int z, ItemStack stack) {
        return world.canMineBlock(player, x, y, z) && player.canPlayerEdit(x, y, z, UP, stack);
    }

    public static boolean allowUse(World world, EntityPlayer player, int x, int y, int z) {
        PlayerInteractEvent event = ForgeEventFactory.onPlayerInteract(player,
                PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK, x, y, z, UP, world);
        return !event.isCanceled() && event.useItem != Result.DENY && event.useBlock != Result.DENY;
    }

    public static boolean replantCrop(World world, EntityPlayer player, int x, int y, int z, Block crop, int meta,
                                      int plantingMeta, BooleanSupplier valid, BooleanSupplier immature, Runnable commit) {
        if (world.isRemote || world.captureBlockSnapshots || world.restoringBlockSnapshots
                || world.getBlock(x, y, z) != crop || world.getBlockMetadata(x, y, z) != meta
                || !valid.getAsBoolean() || !write(world, x, y, z, crop, Blocks.air, 0, true)) return false;
        boolean accepted = false;
        try {
            accepted = world.getBlock(x, y, z) == Blocks.air && valid.getAsBoolean()
                    && crop.canPlaceBlockAt(world, x, y, z)
                    && world.getBlock(x, y, z) == Blocks.air
                    && replace(world, player, x, y, z, crop, plantingMeta, true,
                            () -> valid.getAsBoolean() && immature.getAsBoolean(), commit);
        } finally {
            if (!accepted && world.getBlock(x, y, z) == Blocks.air) {
                write(world, x, y, z, Blocks.air, crop, meta, true);
            }
        }
        return accepted;
    }

    public static boolean replace(World world, EntityPlayer player, int x, int y, int z, Block block, int meta,
                                  boolean suppressDrops, BooleanSupplier valid, Runnable commit) {
        if (world.isRemote || world.captureBlockSnapshots || world.restoringBlockSnapshots) return false;
        BlockSnapshot original = BlockSnapshot.getBlockSnapshot(world, x, y, z);
        Block old = original.getReplacedBlock();
        if (!write(world, x, y, z, old, block, meta, suppressDrops)) return false;
        boolean accepted = false;
        try {
            accepted = !ForgeEventFactory.onPlayerBlockPlace(player, original, ForgeDirection.UP).isCanceled()
                    && world.getBlock(x, y, z) == block && world.getBlockMetadata(x, y, z) == meta
                    && valid.getAsBoolean();
            if (accepted) commit.run();
        } finally {
            if (!accepted && world.getBlock(x, y, z) == block) {
                write(world, x, y, z, block, old, original.meta, true);
            }
            world.markBlockForUpdate(x, y, z);
        }
        return accepted;
    }

    /** Removes an already authorized block, diverting its drops to a reserved cargo transaction. */
    public static boolean removeToCargo(World world, int x, int y, int z, Block block, Runnable commit) {
        if (world.isRemote || world.captureBlockSnapshots || world.restoringBlockSnapshots
                || !write(world, x, y, z, block, Blocks.air, 0, true)) return false;
        commit.run();
        world.notifyBlocksOfNeighborChange(x, y, z, block);
        return true;
    }

    private static boolean write(World world, int x, int y, int z, Block old, Block block, int meta, boolean suppressDrops) {
        if (old == block) return world.setBlockMetadataWithNotify(x, y, z, meta, 0);
        boolean restoring = world.restoringBlockSnapshots;
        world.restoringBlockSnapshots = restoring || suppressDrops;
        try {
            // Forge disables block stack drops and EntityItem spawning while restoring snapshots.
            return world.setBlock(x, y, z, block, meta, 0);
        } finally {
            world.restoringBlockSnapshots = restoring;
        }
    }
}
