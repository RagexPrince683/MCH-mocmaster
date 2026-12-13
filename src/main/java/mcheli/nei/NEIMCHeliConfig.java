package mcheli.nei;

import codechicken.nei.api.API;
import codechicken.nei.api.IConfigureNEI;
import codechicken.nei.recipe.TemplateRecipeHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Config;
import mcheli.MCH_MOD;
import net.minecraft.item.ItemStack;

/**
 * Optional client entry point discovered by NEI's config scanner. MCHeli never references this
 * package, so neither a server nor a client without NEI has to load NEI classes.
 */
@SideOnly(Side.CLIENT)
public class NEIMCHeliConfig implements IConfigureNEI {

    @Override
    public void loadConfig() {
        register(new MCH_DraftingTableRecipeHandler(), new ItemStack(MCH_MOD.blockDraftingTable));
        if (MCH_Config.EnableNEIHandler.prmBool) {
            MCH_VehicleAmmoRecipeHandler handler = new MCH_VehicleAmmoRecipeHandler();
            API.registerRecipeHandler(handler);
            API.registerUsageHandler(handler);
        }
        registerMetallurgy(false);
        registerMetallurgy(true);
    }

    private void registerMetallurgy(boolean casting) {
        register(new MCH_MetallurgyRecipeHandler(casting), new ItemStack(casting
            ? mcheli.metallurgy.MCH_Metallurgy.foundry : mcheli.metallurgy.MCH_Metallurgy.blastFurnace));
    }

    private void register(TemplateRecipeHandler handler, ItemStack station) {
        API.registerRecipeHandler(handler);
        API.registerUsageHandler(handler);
        try {
            API.addRecipeCatalyst(station, handler.getOverlayIdentifier());
        } catch (NoSuchMethodError legacyNEI) {
            // Older NEI builds lack catalyst icons. Recipe and usage handlers are already registered.
        }
    }

    @Override
    public String getName() {
        return "MCHeli Overdrive";
    }

    @Override
    public String getVersion() {
        return MCH_MOD.VER;
    }
}
