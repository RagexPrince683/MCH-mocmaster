package mcheli.landmine;

import cpw.mods.fml.common.registry.GameRegistry;
import mcheli.aircraft.MCH_VehicleBlockEdit;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.common.config.Configuration;

public final class MCH_ItemNavalMine extends Item {
    final boolean submerged;
    final int armTicks;
    final float triggerRange, entityBlast, terrainBlast;
    final boolean triggerBoats;
    private static MCH_ItemNavalMine floatingMine;
    private static MCH_ItemNavalMine submergedMine;

    private MCH_ItemNavalMine(boolean submerged, Configuration config, CreativeTabs tab) {
        this.submerged = submerged;
        String id = submerged ? "mine_naval_submerged" : "mine_naval_floating";
        setUnlocalizedName("mcheli:" + id);
        setTextureName("mcheli:mines/" + getModelType().registryName);
        setCreativeTab(tab);
        armTicks = config.getInt("armTicks", id, 40, 0, 1200, "Game ticks after placement before the mine can trigger.");
        triggerRange = config.getFloat("triggerRange", id, submerged ? 2 : 0, 0, 8,
                "Expand the mine's contact box by this many blocks on each side. Zero requires contact.");
        triggerBoats = config.getBoolean("triggerBoats", id, true, "Allow vanilla boats to trigger this mine in addition to MCHeli ships.");
        entityBlast = config.getFloat("entityBlast", id, 4, 0.1F, 12, "MCHeli entity explosion strength.");
        terrainBlast = config.getFloat("terrainBlast", id, 0, 0, 8, "MCHeli terrain explosion strength, subject to server explosion settings.");
        GameRegistry.registerItem(this, id);
    }

    static void register(Configuration config, CreativeTabs tab) {
        floatingMine = new MCH_ItemNavalMine(false, config, tab);
        submergedMine = new MCH_ItemNavalMine(true, config, tab);
    }

    static MCH_ItemNavalMine getVariant(boolean submerged) {
        return submerged ? submergedMine : floatingMine;
    }

    MCH_LandmineType getModelType() {
        return submerged ? MCH_LandmineType.TM_62M : MCH_LandmineType.AT2;
    }

    static boolean isSourceWater(World world, int x, int y, int z) {
        return y >= 0 && y < world.getHeight() && world.blockExists(x, y, z)
                && world.getBlock(x, y, z).getMaterial() == Material.water
                && world.getBlockMetadata(x, y, z) == 0;
    }

    boolean canAnchor(World world, int x, int y, int z) {
        return isSourceWater(world, x, y, z) && y + 1 < world.getHeight()
                && (submerged ? isSourceWater(world, x, y + 1, z) : world.isAirBlock(x, y + 1, z));
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        MovingObjectPosition hit = getMovingObjectPositionFromPlayer(world, player, true);
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) return stack;
        int x = hit.blockX;
        int y = hit.blockY;
        int z = hit.blockZ;
        if (!isSourceWater(world, x, y, z)) return stack;
        if (submerged && !isSourceWater(world, x, y + 1, z)) --y;
        if (world.isRemote || !canAnchor(world, x, y, z)
                || !MCH_VehicleBlockEdit.canEdit(world, player, x, y, z, stack)
                || !MCH_VehicleBlockEdit.allowUse(world, player, x, y, z)
                || !canAnchor(world, x, y, z)) return stack;

        MCH_EntityNavalMine mine = new MCH_EntityNavalMine(world, this, player, x, y, z);
        if (world.getEntitiesWithinAABBExcludingEntity(mine, mine.boundingBox).isEmpty()
                && world.spawnEntityInWorld(mine) && !player.capabilities.isCreativeMode) {
            --stack.stackSize;
        }
        return stack;
    }
}
