package mcheli;

import cpw.mods.fml.common.registry.GameRegistry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_BaseVehicleInfoManager;
import mcheli.compat.MCH_MaterialCompat;
import mcheli.helicopter.MCH_HeliInfoManager;
import mcheli.item.MCH_ItemInfo;
import mcheli.item.MCH_ItemInfoManager;
import mcheli.metallurgy.MCH_Metallurgy;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.ship.MCH_ShipInfoManager;
import mcheli.tank.MCH_TankInfoManager;
import mcheli.throwable.MCH_ThrowableInfo;
import mcheli.throwable.MCH_ThrowableInfoManager;
import mcheli.vehicle.MCH_TurretInfoManager;
import mcheli.wrapper.W_Block;
import mcheli.wrapper.W_Item;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Registers the recipes used by the drafting table and, where allowed, the crafting grid. */
public class MCH_ItemRecipe implements MCH_IRecipeList {
   private static final Logger LOGGER = LogManager.getLogger("MCHeli");
   private static final MCH_ItemRecipe INSTANCE = new MCH_ItemRecipe();
   private static final List<IRecipe> ITEM_RECIPES = new ArrayList<>();
   private static final Map<Item, MCH_DraftingCategory> COMMON_CATEGORIES = new IdentityHashMap<>();
   private static final Map<IRecipe, String> DRAFTING_KEYS = new IdentityHashMap<>();
   private static final Map<IRecipe, Integer> ORE_RECIPE_WIDTHS = new IdentityHashMap<>();

   public static MCH_ItemRecipe getInstance() {
      return INSTANCE;
   }

   public static List<MCH_IRecipeList> draftingLists() {
      return Arrays.asList(INSTANCE, MCH_HeliInfoManager.getInstance(), MCP_PlaneInfoManager.getInstance(),
            MCH_TurretInfoManager.getInstance(), MCH_TankInfoManager.getInstance(), MCH_ShipInfoManager.getInstance());
   }

   @Override
   public int getRecipeListSize() {
      return ITEM_RECIPES.size();
   }

   @Override
   public IRecipe getRecipe(int index) {
      return ITEM_RECIPES.get(index);
   }

   public static MCH_DraftingCategory getCategory(Item item) {
      MCH_DraftingCategory category = COMMON_CATEGORIES.get(item);
      if (category != null) return category;
      MCH_ItemInfo custom = MCH_ItemInfoManager.get(item);
      if (custom != null && custom.draftingCategory != null) return custom.draftingCategory;
      MCH_ThrowableInfo throwable = MCH_ThrowableInfoManager.get(item);
      return throwable != null && throwable.draftingCategory != null
            ? throwable.draftingCategory : MCH_DraftingCategory.MISCELLANEOUS;
   }

   public static String getDraftingKey(IRecipe recipe) {
      return DRAFTING_KEYS.get(recipe);
   }

   public static IRecipe findDraftingRecipe(Item output, String key) {
      for (MCH_IRecipeList list : draftingLists()) {
         for (int index = 0; index < list.getRecipeListSize(); index++) {
            IRecipe recipe = list.getRecipe(index);
            ItemStack result = recipe.getRecipeOutput();
            if (result.getItem() != output) continue;
            // Older clients send only the item. Keep their default metadata-zero lookup.
            if (key == null ? result.getItemDamage() == 0 : key.equals(getDraftingKey(recipe))) return recipe;
         }
      }
      return null;
   }

   private static void addCommon(Item item, MCH_DraftingCategory category, MCH_ConfigPrm recipe) {
      addCommon(item, category, recipe.prmString);
   }

   private static void addCommon(Item item, MCH_DraftingCategory category, String data) {
      String id = item == null ? "unregistered item" : W_Item.getNameForItem(item);
      IRecipe recipe = register(item, data, true, true, "MCHeli configuration for " + id);
      if (recipe != null) {
         DRAFTING_KEYS.put(recipe, "config/" + id);
         ITEM_RECIPES.add(recipe);
         COMMON_CATEGORIES.put(item, category);
      }
   }

   private static void registerCommonItemRecipes() {
      GameRegistry.addRecipe(new MCH_RecipeFuel());
      addCommon(MCH_MOD.itemFuel, MCH_DraftingCategory.FUEL_SUPPLIES, MCH_Config.ItemRecipe_Fuel);
      if (COMMON_CATEGORIES.containsKey(MCH_MOD.itemFuel)) {
         IRecipe emptyCan = new ShapedOreRecipe(new ItemStack(MCH_MOD.itemFuel, 1, 600),
               "I I", "III", 'I', Items.iron_ingot);
         GameRegistry.addRecipe(emptyCan);
         ORE_RECIPE_WIDTHS.put(emptyCan, 3);
         DRAFTING_KEYS.put(emptyCan, "fuel/empty");
         ITEM_RECIPES.add(emptyCan);
      }
      MCH_DraftingCategory tools = MCH_DraftingCategory.TOOLS_EQUIPMENT;
      addCommon(MCH_MOD.itemGLTD, tools, MCH_Config.ItemRecipe_GLTD);
      addCommon(MCH_MOD.itemChain, tools, MCH_Config.ItemRecipe_Chain);
      addCommon(MCH_MOD.itemParachute, tools, MCH_Config.ItemRecipe_Parachute);
      addCommon(MCH_MOD.itemContainer, MCH_DraftingCategory.FUEL_SUPPLIES, MCH_Config.ItemRecipe_Container);
      for (int i = 0; i < MCH_MOD.itemUavStation.length; i++) {
         addCommon(MCH_MOD.itemUavStation[i], tools, MCH_Config.ItemRecipe_UavStation[i]);
      }
      addCommon(MCH_MOD.itemWrench, tools, MCH_Config.ItemRecipe_Wrench);
      addCommon(MCH_MOD.itemRangeFinder, tools, MCH_Config.ItemRecipe_RangeFinder);
      GameRegistry.addRecipe(new MCH_RecipeReloadRangeFinder());
      if (MCH_Config.EnableHandheld.prmBool) {
         MCH_DraftingCategory missiles = MCH_DraftingCategory.ROCKETS_MISSILES;
         addCommon(MCH_MOD.itemStinger, tools, MCH_Config.ItemRecipe_Stinger);
         addCommon(MCH_MOD.itemStingerBullet, missiles, "2," + MCH_Config.ItemRecipe_StingerMissile.prmString);
         addCommon(MCH_MOD.itemJavelin, tools, MCH_Config.ItemRecipe_Javelin);
         addCommon(MCH_MOD.itemJavelinBullet, missiles, "2," + MCH_Config.ItemRecipe_JavelinMissile.prmString);
         addCommon(MCH_MOD.itemRpg, tools, MCH_Config.ItemRecipe_Rpg);
         addCommon(MCH_MOD.itemRpgBullet, missiles, "2," + MCH_Config.ItemRecipe_RpgMissile.prmString);
      }
      addCommon(W_Item.getItemFromBlock(MCH_MOD.blockDraftingTable), tools, MCH_Config.ItemRecipe_DraftingTable);
   }

   // Item registration and Ore Dictionary provider selection finish before postInit calls this.
   public static void registerItemRecipe() {
      ITEM_RECIPES.clear();
      COMMON_CATEGORIES.clear();
      ORE_RECIPE_WIDTHS.clear();
      DRAFTING_KEYS.clear();
      registerCommonItemRecipes();

      for (MCH_IRecipeList list : draftingLists()) {
         if (!(list instanceof MCH_BaseVehicleInfoManager)) continue;
         MCH_BaseVehicleInfoManager manager = (MCH_BaseVehicleInfoManager) list;
         for (Object value : manager.getMap().values()) {
            MCH_BaseVehicleInfo info = (MCH_BaseVehicleInfo) value;
            for (int index = 0; index < info.recipeString.size(); index++) {
               String text = (String) info.recipeString.get(index);
               String source = info.getDirectoryName() + "/" + info.name + ".txt";
               IRecipe recipe = registerDefinition(info.getItem(), text, info.isShapedRecipe, true, source, index);
               if (recipe != null) {
                  info.recipe.add(recipe);
                  manager.addRecipe(recipe, info.recipe.size(), info.name, text);
               }
            }
            info.recipeString = null;
         }
      }
      for (Object value : MCH_ThrowableInfoManager.getValues()) {
         MCH_ThrowableInfo info = (MCH_ThrowableInfo) value;
         for (int index = 0; index < info.recipeString.size(); index++) {
            IRecipe recipe = registerDefinition(info.item, (String) info.recipeString.get(index), info.isShapedRecipe,
                  true, "throwable/" + info.name + ".txt", index);
            if (recipe != null) {
               info.recipe.add(recipe);
               ITEM_RECIPES.add(recipe);
            }
         }
         info.recipeString = null;
      }
      for (Object value : MCH_ItemInfoManager.getValues()) {
         MCH_ItemInfo info = (MCH_ItemInfo) value;
         MCH_ThrowableInfo throwable = MCH_ThrowableInfoManager.get(info.name);
         Item output = throwable == null ? info.item : throwable.item;
         for (int index = 0; index < info.recipeString.size(); index++) {
            IRecipe recipe = registerDefinition(output, (String) info.recipeString.get(index), info.isShapedRecipe,
                  !info.draftingTableOnly, info.recipeSource, index);
            if (recipe != null) {
               info.recipe.add(recipe);
               ITEM_RECIPES.add(recipe);
            }
         }
         info.recipeString = null;
      }
   }

   private static IRecipe registerDefinition(Item item, String data, boolean shaped, boolean global,
         String source, int index) {
      String key = source + "#" + (index + 1);
      IRecipe recipe = register(item, data, shaped, global, key);
      if (recipe != null) DRAFTING_KEYS.put(recipe, key);
      return recipe;
   }

   public static boolean isValidStack(ItemStack stack) {
      return stack != null && stack.stackSize > 0 && isRegistered(stack.getItem());
   }

   private static boolean isRegistered(Item item) {
      return item != null && (item == null ? null : W_Item.getNameForItem(item)) != null;
   }

   public static List<?> getInputs(IRecipe recipe) {
      if (recipe instanceof ShapedRecipes) return Arrays.asList(((ShapedRecipes) recipe).recipeItems);
      if (recipe instanceof ShapelessRecipes) return ((ShapelessRecipes) recipe).recipeItems;
      if (recipe instanceof ShapedOreRecipe) return Arrays.asList(((ShapedOreRecipe) recipe).getInput());
      if (recipe instanceof ShapelessOreRecipe) return ((ShapelessOreRecipe) recipe).getInput();
      return Collections.emptyList();
   }

   public static int getGridWidth(IRecipe recipe) {
      if (recipe instanceof ShapedRecipes) return ((ShapedRecipes) recipe).recipeWidth;
      Integer width = ORE_RECIPE_WIDTHS.get(recipe);
      return width == null ? 3 : width;
   }

   public static List<ItemStack> getIngredientChoices(Object input) {
      if (input instanceof ItemStack) {
         ItemStack stack = (ItemStack) input;
         return isValidStack(stack) ? Collections.singletonList(stack) : Collections.emptyList();
      }
      List<ItemStack> choices = new ArrayList<>();
      if (input instanceof List) {
         for (Object choice : (List<?>) input) {
            if (choice instanceof ItemStack && isValidStack((ItemStack) choice)) choices.add((ItemStack) choice);
         }
      }
      return choices;
   }

   public static IRecipe addRecipe(Item item, String data) {
      return addShapedRecipe(item, data);
   }

   public static IRecipe addRecipe(Item item, String data, boolean isShaped) {
      return register(item, data, isShaped, true, String.valueOf(W_Item.getNameForItem(item)));
   }

   public static IRecipe addShapedRecipe(Item item, String data) {
      return addRecipe(item, data, true);
   }

   public static IRecipe addShapelessRecipe(Item item, String data) {
      return addRecipe(item, data, false);
   }

   private static IRecipe register(Item item, String data, boolean shaped, boolean global, String source) {
      if (MCH_Metallurgy.isCastOnly(item) || !MCH_MaterialCompat.allowOutput(item)) return null;
      // An empty config recipe disables the entry.
      if (data.trim().isEmpty()) return null;
      try {
         if (!isRegistered(item)) throw new IllegalArgumentException("output item is missing or unregistered");
         IRecipe recipe = shaped ? parseShaped(item, data, global) : parseShapeless(item, data);
         if (!isValidStack(recipe.getRecipeOutput())) throw new IllegalArgumentException("invalid output stack");
         boolean hasIngredients = false;
         for (Object input : getInputs(recipe)) {
            if (input == null) continue;
            if (getIngredientChoices(input).isEmpty()) {
               throw new IllegalArgumentException("ingredient has no registered item variants");
            }
            hasIngredients = true;
         }
         if (!hasIngredients) throw new IllegalArgumentException("recipe has no ingredients");
         if (global) GameRegistry.addRecipe(recipe);
         return recipe;
      } catch (IllegalArgumentException invalid) {
         LOGGER.warn("Skipping drafting recipe from {} [{}]: {}", source, data, invalid.getMessage());
         return null;
      }
   }

   private static IRecipe parseShaped(Item output, String data, boolean global) {
      String[] tokens = data.trim().split("\\s*,\\s*", -1);
      int index = 0;
      int count = isNumber(tokens[0]) ? Math.max(1, Integer.parseInt(tokens[index++])) : 1;
      List<Object> parameters = new ArrayList<>();
      int width = 0;
      while (index < tokens.length && tokens[index].startsWith("\"") && tokens[index].endsWith("\"")
            && tokens[index].length() >= 2) {
         String quoted = tokens[index++];
         String row = quoted.substring(1, quoted.length() - 1).toUpperCase(Locale.ROOT);
         if (width == 0) width = row.length();
         if (width < 1 || width > 3 || width != row.length() || parameters.size() >= 3) {
            throw new IllegalArgumentException("expected a rectangular pattern up to 3 by 3");
         }
         parameters.add(row);
      }
      int height = parameters.size();
      if (height == 0) throw new IllegalArgumentException("missing shaped recipe pattern");
      Object[] keys = new Object[26];
      boolean usesOre = false;
      while (index < tokens.length) {
         String key = tokens[index++].toUpperCase(Locale.ROOT);
         if (key.length() != 1 || index >= tokens.length) throw new IllegalArgumentException("incomplete ingredient mapping");
         char symbol = key.charAt(0);
         int keyIndex = symbolIndex(symbol);
         String name = tokens[index++];
         int damage = index < tokens.length && isNumber(tokens[index]) ? Integer.parseInt(tokens[index++]) : 0;
         Object ingredient = resolveIngredient(name, damage, false);
         keys[keyIndex] = ingredient;
         parameters.add(symbol);
         parameters.add(ingredient);
         usesOre |= ingredient instanceof String;
      }
      ItemStack[] input = new ItemStack[width * height];
      for (int row = 0; row < height; row++) {
         String pattern = (String) parameters.get(row);
         for (int col = 0; col < width; col++) {
            char symbol = pattern.charAt(col);
            if (symbol == ' ') continue;
            Object ingredient = keys[symbolIndex(symbol)];
            if (ingredient == null) throw new IllegalArgumentException("pattern symbol " + symbol + " has no ingredient");
            if (ingredient instanceof ItemStack) input[row * width + col] = ((ItemStack) ingredient).copy();
         }
      }
      ItemStack result = new ItemStack(output, count);
      if (usesOre || !global) {
         IRecipe recipe = new ShapedOreRecipe(result, parameters.toArray());
         ORE_RECIPE_WIDTHS.put(recipe, width);
         return recipe;
      }
      return new ShapedRecipes(width, height, input, result);
   }

   private static int symbolIndex(char symbol) {
      if (symbol < 'A' || symbol > 'Z') throw new IllegalArgumentException("invalid recipe symbol " + symbol);
      return symbol - 'A';
   }

   private static IRecipe parseShapeless(Item output, String data) {
      String[] tokens = data.trim().split("\\s*,\\s*", -1);
      List<Object> inputs = new ArrayList<>();
      boolean usesOre = false;
      for (int index = 0; index < tokens.length; ) {
         String name = tokens[index++];
         int damage = index < tokens.length && isNumber(tokens[index]) ? Integer.parseInt(tokens[index++]) : 0;
         Object ingredient = resolveIngredient(name, damage, true);
         inputs.add(ingredient);
         usesOre |= ingredient instanceof String;
      }
      if (inputs.size() > 9) throw new IllegalArgumentException("shapeless recipe has more than nine ingredients");
      ItemStack result = new ItemStack(output);
      return usesOre ? new ShapelessOreRecipe(result, inputs.toArray()) : getShapelessRecipe(result, inputs.toArray());
   }

   private static Object resolveIngredient(String name, int damage, boolean allowLegacyId) {
      Item item = W_Item.getItemByName(name);
      if (item == null) item = W_Item.getItemByName(name.toLowerCase(Locale.ROOT));
      if (item == null && allowLegacyId && isNumber(name)) {
         int id = Integer.parseInt(name);
         if ((id >= 256 && id <= 511) || (id >= 2256 && id <= 2267)) {
            item = W_Item.getItemById(id);
         } else if (id <= 4095) {
            item = W_Item.getItemFromBlock(W_Block.getBlockById(id));
         } else if (id <= 31999) {
            item = W_Item.getItemById(id + 256);
         }
      }
      if (!isRegistered(item)) throw new IllegalArgumentException("unresolved ingredient " + name);
      ItemStack stack = new ItemStack(item, 1, damage);
      if (MCH_MaterialCompat.isPrivateMaterial(item)) return MCH_MaterialCompat.recipeInput(stack);
      int[] ores = OreDictionary.getOreIDs(stack);
      return ores.length == 0 ? stack : OreDictionary.getOreName(ores[0]);
   }

   public static ShapelessRecipes getShapelessRecipe(ItemStack output, Object... inputs) {
      List<ItemStack> stacks = new ArrayList<>();
      for (Object input : inputs) {
         if (input instanceof ItemStack) stacks.add(((ItemStack) input).copy());
         else if (input instanceof Item) stacks.add(new ItemStack((Item) input));
         else if (input instanceof net.minecraft.block.Block) stacks.add(new ItemStack((net.minecraft.block.Block) input));
         else throw new IllegalArgumentException("invalid shapeless ingredient");
      }
      return new ShapelessRecipes(output, stacks);
   }

   public static boolean isNumber(String text) {
      if (text == null || text.isEmpty()) return false;
      for (int index = 0; index < text.length(); index++) {
         if (text.charAt(index) < '0' || text.charAt(index) > '9') return false;
      }
      return true;
   }
}
