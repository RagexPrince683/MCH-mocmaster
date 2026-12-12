package mcheli.landmine;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public final class MCH_ItemLandmine extends ItemBlock {
    public MCH_ItemLandmine(Block block) { super(block); }

    @Override
    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, int x, int y, int z,
                                int side, float hitX, float hitY, float hitZ, int metadata) {
        if (!field_150939_a.canPlaceBlockAt(world, x, y, z)) return false;
        if (world.isRemote) return true;
        return player != null && world.canMineBlock(player, x, y, z)
                && super.placeBlockAt(stack, player, world, x, y, z, side, hitX, hitY, hitZ, metadata);
    }
}
