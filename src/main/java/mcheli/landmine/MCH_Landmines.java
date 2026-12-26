package mcheli.landmine;

import cpw.mods.fml.common.registry.GameRegistry;
import java.io.File;
import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.config.Configuration;

public final class MCH_Landmines {
    private MCH_Landmines() {}

    public static boolean hasBuiltInName(String name) {
        for (MCH_LandmineType type : MCH_LandmineType.values()) {
            if (type.registryName.equals(name)) return true;
        }
        return false;
    }

    public static boolean isLandmine(Block block) {
        return block instanceof MCH_BlockLandmine;
    }

    public static MCH_BlockLandmine fromItem(Item item) {
        Block block = item == null ? null : Block.getBlockFromItem(item);
        return isLandmine(block) ? (MCH_BlockLandmine) block : null;
    }

    static MCH_BlockLandmine byName(String name) {
        Block block = GameRegistry.findBlock("mcheli", name);
        return isLandmine(block) ? (MCH_BlockLandmine) block : null;
    }

    public static void register(File configFile, CreativeTabs tab) {
        Configuration config = new Configuration(configFile);
        config.load();
        for (MCH_LandmineType type : MCH_LandmineType.values()) {
            Block mine = new MCH_BlockLandmine(type, config).setCreativeTab(tab);
            GameRegistry.registerBlock(mine, MCH_ItemLandmine.class, type.registryName);
        }
        GameRegistry.registerTileEntity(MCH_TileLandmine.class, "mcheli:landmine");
        MCH_ItemNavalMine.register(config, tab);
        if (config.hasChanged()) config.save();
    }

    public static void registerRecipes() {
        recipe(MCH_LandmineType.PFM_1S, 4, Items.paper, Items.slime_ball);
        recipe(MCH_LandmineType.PMN_4, 2, Items.leather, Items.iron_ingot);
        recipe(MCH_LandmineType.M67, 2, Items.paper, Items.gold_nugget);
        recipe(MCH_LandmineType.POM_2, 2, Items.string, Items.iron_ingot);
        recipe(MCH_LandmineType.S_MINE_35, 1, Items.flint, Blocks.iron_bars);
        recipe(MCH_LandmineType.PTM_1, 3, Items.clay_ball, Items.iron_ingot);
        recipe(MCH_LandmineType.M70, 2, Items.gold_ingot, Items.iron_ingot);
        recipe(MCH_LandmineType.AT2, 2, Items.quartz, Items.iron_ingot);
        recipe(MCH_LandmineType.TM_62M, 1, Items.comparator, Blocks.iron_block);
        recipe(MCH_LandmineType.TELLERMINE_43, 1, Blocks.stone_pressure_plate, Items.iron_ingot);
    }

    private static void recipe(MCH_LandmineType type, int count, Object trim, Object casing) {
        GameRegistry.addShapelessRecipe(new ItemStack(byName(type.registryName), count), Items.redstone, trim, casing);
    }
}
