package mcheli.nei;

import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.TemplateRecipeHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import mcheli.MCH_IRecipeList;
import mcheli.MCH_ItemRecipe;
import mcheli.MCH_MOD;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.oredict.OreDictionary;

/** An NEI view of the same recipes the drafting table uses. */
@SideOnly(Side.CLIENT)
public class MCH_DraftingTableRecipeHandler extends TemplateRecipeHandler {
   @Override public String getRecipeName() {
      return new ItemStack(MCH_MOD.blockDraftingTable).getDisplayName();
   }

   @Override public String getOverlayIdentifier() { return "mcheli.drafting_table"; }

   @Override public String getGuiTexture() { return "mcheli:textures/gui/drafting_table.png"; }

   @Override public int recipiesPerPage() { return 1; }

   @Override public void drawBackground(int recipe) { Gui.drawRect(0, 0, 166, 92, 0xFF303030); }

   @Override public void loadTransferRects() {
      transferRects.add(new RecipeTransferRect(new Rectangle(8, 66, 150, 16), getOverlayIdentifier()));
   }

   @Override public void loadCraftingRecipes(String id, Object... results) {
      if (getOverlayIdentifier().equals(id) || "all".equals(id)) load(null, null);
      else super.loadCraftingRecipes(id, results);
   }

   @Override public void loadCraftingRecipes(ItemStack output) {
      if (output != null && output.getItem() != null) load(output, null);
   }

   @Override public void loadUsageRecipes(ItemStack input) {
      if (input == null || input.getItem() == null) return;
      if (input.getItem() == Item.getItemFromBlock(MCH_MOD.blockDraftingTable)) {
         load(null, null);
      } else {
         load(null, input);
      }
   }

   private void load(ItemStack wanted, ItemStack ingredient) {
      for (MCH_IRecipeList list : MCH_ItemRecipe.draftingLists()) {
         for (int index = 0; index < list.getRecipeListSize(); index++) {
            IRecipe recipe = list.getRecipe(index);
            ItemStack output = recipe.getRecipeOutput();
            if (!MCH_ItemRecipe.isValidStack(output)
                  || wanted != null && !OreDictionary.itemMatches(wanted, output, false)) continue;
            if (ingredient != null && !uses(recipe, ingredient)) continue;
            arecipes.add(new DraftingRecipe(recipe));
         }
      }
   }

   private boolean uses(IRecipe recipe, ItemStack wanted) {
      for (Object input : MCH_ItemRecipe.getInputs(recipe)) {
         for (ItemStack candidate : MCH_ItemRecipe.getIngredientChoices(input)) {
            if (OreDictionary.itemMatches(candidate, wanted, false)) return true;
         }
      }
      return false;
   }

   @Override public void drawExtras(int recipe) {
      Minecraft.getMinecraft().fontRenderer.drawString(getRecipeName(), 8, 69, 0xFFFFFF);
   }

   private final class DraftingRecipe extends CachedRecipe {
      private final List<PositionedStack> inputs = new ArrayList<>();
      private final PositionedStack output;

      DraftingRecipe(IRecipe recipe) {
         int width = MCH_ItemRecipe.getGridWidth(recipe);
         List<?> slots = MCH_ItemRecipe.getInputs(recipe);
         for (int index = 0; index < slots.size(); index++) {
            List<ItemStack> choices = MCH_ItemRecipe.getIngredientChoices(slots.get(index));
            if (choices.isEmpty()) continue;
            List<ItemStack> copies = new ArrayList<>();
            for (ItemStack stack : choices) copies.add(stack.copy());
            PositionedStack position = new PositionedStack(copies, 20 + index % width * 18, 9 + index / width * 18);
            inputs.add(position);
         }
         output = new PositionedStack(recipe.getRecipeOutput().copy(), 116, 27);
      }

      @Override public List<PositionedStack> getIngredients() {
         return getCycledIngredients(cycleticks / 20, inputs);
      }

      @Override public PositionedStack getResult() { return output; }
   }
}
