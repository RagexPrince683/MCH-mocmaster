package mcheli.block;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import mcheli.MCH_DraftingCategory;
import mcheli.MCH_DraftingEra;
import mcheli.aircraft.MCH_BaseVehicleInfoManager;
import mcheli.wrapper.W_Item;
import mcheli.MCH_IRecipeList;
import mcheli.MCH_ItemRecipe;
import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_RenderBaseVehicle;
import mcheli.aircraft.MCH_VehiclePaint;
import mcheli.gui.MCH_GuiSliderVertical;
import mcheli.helicopter.MCH_HeliInfoManager;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.ship.MCH_ShipInfoManager;
import mcheli.tank.MCH_TankInfoManager;
import mcheli.vehicle.MCH_TurretInfoManager;
import mcheli.wrapper.W_GuiContainer;
import mcheli.wrapper.W_KeyBinding;
import mcheli.wrapper.W_McClient;
import mcheli.wrapper.modelloader.W_ModelCustom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import mcheli.item.MCH_ItemInfo;
import mcheli.item.MCH_ItemInfoManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import net.minecraftforge.oredict.OreDictionary;

public class MCH_DraftingTableGui extends W_GuiContainer {
   private GuiTextField searchField;
   private String lastSearch = "";

   private final EntityPlayer thePlayer;
   private static final int BUTTON_FILTER = 200;
   private static final int BUTTON_BACK = 220;
   private static final int COLUMNS = 2;
   private static final int VISIBLE_ROWS = 2;
   private static final String[] TAB_NAMES = {"Helicopters", "Planes", "Turrets", "Tanks", "Items", "Ships"};
   private final List<MCH_IRecipeList> tabs = Arrays.asList(MCH_HeliInfoManager.getInstance(),
         MCP_PlaneInfoManager.getInstance(), MCH_TurretInfoManager.getInstance(), MCH_TankInfoManager.getInstance(),
         MCH_ItemRecipe.getInstance(), MCH_ShipInfoManager.getInstance());
   private final Map<Integer, List<RecipeEntry>> tabEntries = new HashMap<>();
   private final List<GuiButton> filterButtons = new ArrayList<>();
   private final List<GuiButton> selectButtons = new ArrayList<>();
   private final List<GuiButton> browseTabs = new ArrayList<>();
   private int activeTab = RECIPE_ITEM;
   private final int[] selectedFilters = new int[TAB_NAMES.length];
   private final int[][] scrollRows = new int[TAB_NAMES.length][1 +
         Math.max(MCH_DraftingCategory.values().length, MCH_DraftingEra.values().length)];
   private float guiScale = 1.0F;
   private GuiButton paintButton;
   private MCH_GuiSliderVertical listSlider;
   private GuiButton buttonCreate;
   private GuiButton buttonNext;
   private GuiButton buttonPrev;
   private GuiButton buttonNextPage;
   private GuiButton buttonPrevPage;
   private int drawFace;
   private int buttonClickWait;
   public static final int RECIPE_HELI = 0;
   public static final int RECIPE_PLANE = 1;
   public static final int RECIPE_VEHICLE = 2;
   public static final int RECIPE_TANK = 3;
   public static final int RECIPE_ITEM = 4;
   private FilteredRecipeList currentList;
   // The vehicle input slot can select a preview outside the active browser filter.
   private FilteredRecipeList previewList;
   private int previewRotationTab;
   public MCH_CurrentRecipe current;
   public static final int BUTTON_HELI = 10;
   public static final int BUTTON_PLANE = 11;
   public static final int BUTTON_VEHICLE = 12;
   public static final int BUTTON_TANK = 13;
   public static final int BUTTON_ITEM = 14;
   public static final int BUTTON_NEXT = 20;
   public static final int BUTTON_PREV = 21;
   public static final int BUTTON_CREATE = 30;
   public static final int BUTTON_SELECT = 40;
   public static final int BUTTON_NEXT_PAGE = 50;
   public static final int BUTTON_PREV_PAGE = 51;
   public List screenButtonList;
   public int screenId = 0;
   public static final int SCREEN_MAIN = 0;
   public static final int SCREEN_LIST = 1;
   public static final int SCREEN_PAINT = 2;
   private int paintColor = 0xFFFFFF;
   private int paintOpacity = 96;
   private boolean useAsDefault;
   private final List selectedPaintParts = new ArrayList();
   private final List availablePaintParts = new ArrayList();
   private ItemStack lastInputStack;
   private ItemStack lastCamoStack;
   private String selectedCamo = "";
   private int paintPartPage;
   public static float modelZoom = 1.0F;
   public static float modelRotX = 0.0F;
   public static float modelRotY = 0.0F;
   public static float modelPosX = 0.0F;
   public static float modelPosY = 0.0F;


   public MCH_DraftingTableGui(EntityPlayer player, int posX, int posY, int posZ) {
      super(new MCH_DraftingTableGuiContainer(player, posX, posY, posZ));
      this.thePlayer = player;
      super.xSize = 400;
      super.ySize = 260;
      this.screenButtonList = new ArrayList();
      this.drawFace = 0;
      this.buttonClickWait = 0;
      MCH_Lib.DbgLog(player.worldObj, "MCH_DraftingTableGui.MCH_DraftingTableGui", new Object[0]);
   }

   @Override
   public void setWorldAndResolution(Minecraft minecraft, int width, int height) {
      // Keep the original drafting-table artwork and slot coordinates at small scaled resolutions.
      guiScale = Math.min(1.0F, Math.min(width / 408.0F, height / 268.0F));
      super.setWorldAndResolution(minecraft, Math.round(width / guiScale), Math.round(height / guiScale));
   }

   public void initGui() {
      super.initGui();
      Keyboard.enableRepeatEvents(true);
      rememberScrollRow();
      String query = searchField == null ? "" : searchField.getText();
      boolean focused = searchField != null && searchField.isFocused();

      super.buttonList.clear();
      this.screenButtonList.clear();
      this.screenButtonList.add(new ArrayList());
      this.screenButtonList.add(new ArrayList());
      this.screenButtonList.add(new ArrayList());
      this.browseTabs.clear();
      this.filterButtons.clear();
      this.selectButtons.clear();
      List list = (List) this.screenButtonList.get(SCREEN_MAIN);
      for (int tab = 0; tab < tabs.size(); tab++) {
         list.add(new GuiButton(BUTTON_HELI + tab, guiLeft + 20, guiTop + 20 + tab * 20, 90, 20, TAB_NAMES[tab]));
      }
      this.buttonCreate = new GuiButton(BUTTON_CREATE, guiLeft + 120, guiTop + 89, 50, 20, "Create");
      this.buttonPrev = new GuiButton(BUTTON_PREV, guiLeft + 120, guiTop + 111, 35, 20, "<<");
      this.buttonNext = new GuiButton(BUTTON_NEXT, guiLeft + 155, guiTop + 111, 35, 20, ">>");
      this.buttonPrevPage = new GuiButton(BUTTON_PREV_PAGE, guiLeft + 210, guiTop + 232, 60, 20, "Prev Page");
      this.buttonNextPage = new GuiButton(BUTTON_NEXT_PAGE, guiLeft + 270, guiTop + 232, 60, 20, "Next Page");
      paintButton = new GuiButton(60, guiLeft + 120, guiTop, 70, 20, "Paint...");
      list.addAll(Arrays.asList(buttonCreate, buttonPrev, buttonNext, buttonPrevPage, buttonNextPage, paintButton));

      list = (List) this.screenButtonList.get(SCREEN_LIST);
      for (int tab = 0; tab < tabs.size(); tab++) {
         browseTabs.add(new GuiButton(BUTTON_HELI + tab, guiLeft + 8 + tab * 64, guiTop + 4, 63, 20, TAB_NAMES[tab]));
      }
      list.addAll(browseTabs);
      for (int i = 0; i <= MCH_DraftingCategory.values().length; i++) {
         filterButtons.add(new GuiButton(BUTTON_FILTER + i, guiLeft + 8 + (i % 3) * 128,
               guiTop + 25 + (i / 3) * 14, 127, 14, ""));
      }
      list.addAll(filterButtons);
      for (int i = 0; i < COLUMNS * VISIBLE_ROWS; i++) {
         selectButtons.add(new GuiButton(BUTTON_SELECT + i, guiLeft + cardX(i) + 4,
               guiTop + cardY(i) + 32, 45, 20, "Select"));
      }
      list.addAll(selectButtons);
      this.listSlider = new MCH_GuiSliderVertical(0, guiLeft + 366, guiTop + 119, 20, 136, "", 0, 0, 1, 1);
      list.add(this.listSlider);
      list.add(new GuiButton(BUTTON_BACK, guiLeft + 295, guiTop + 96, 84, 20, "Back"));

      list = (List) this.screenButtonList.get(SCREEN_PAINT);
      list.add(new GuiButton(61, guiLeft + 12, guiTop + 18, 70, 20, "Done"));
      list.add(new GuiButton(62, guiLeft + 12, guiTop + 44, 28, 20, "R-"));
      list.add(new GuiButton(63, guiLeft + 42, guiTop + 44, 28, 20, "R+"));
      list.add(new GuiButton(64, guiLeft + 12, guiTop + 66, 28, 20, "G-"));
      list.add(new GuiButton(65, guiLeft + 42, guiTop + 66, 28, 20, "G+"));
      list.add(new GuiButton(66, guiLeft + 12, guiTop + 88, 28, 20, "B-"));
      list.add(new GuiButton(67, guiLeft + 42, guiTop + 88, 28, 20, "B+"));
      list.add(new GuiButton(68, guiLeft + 12, guiTop + 110, 28, 20, "A-"));
      list.add(new GuiButton(69, guiLeft + 42, guiTop + 110, 28, 20, "A+"));
      list.add(new GuiButton(70, guiLeft + 12, guiTop + 136, 178, 20,
            "Use for every vehicle of this type: " + (useAsDefault ? "ON" : "OFF")));
      list.add(new GuiButton(71, guiLeft + 90, guiTop + 116, 48, 20, "Parts <"));
      list.add(new GuiButton(72, guiLeft + 142, guiTop + 116, 48, 20, "Parts >"));
      for (int i = 0; i < 8; i++) {
         list.add(new GuiButton(100 + i, guiLeft + 90 + i % 2 * 105, guiTop + 18 + i / 2 * 24, 100, 20, ""));
      }
      for (Object group : this.screenButtonList) super.buttonList.addAll((List) group);

      searchField = new GuiTextField(fontRendererObj, guiLeft + 54, guiTop + 101, 223, 12);
      searchField.setMaxStringLength(64);
      searchField.setText(query);
      searchField.setFocused(focused);

      if (currentList == null) {
         if (tabs.get(activeTab).getRecipeListSize() == 0) {
            for (int tab = 0; tab < tabs.size(); tab++) {
               if (tabs.get(tab).getRecipeListSize() == 0) continue;
               activeTab = tab;
               break;
            }
         }
         rebuildList(null, true);
         resetPreviewRotation(activeTab);
      }
      updateListSliderSize(currentList.getRecipeListSize());
      switchScreen(screenId);
      refreshPaintParts();
   }

   private int cardX(int slot) { return 18 + slot % COLUMNS * 172; }

   private int cardY(int slot) { return 120 + slot / COLUMNS * 68; }

   private void resetPreviewRotation(int tab) {
      previewRotationTab = tab;
      initModelTransform();
      boolean planeOrShip = tab == RECIPE_PLANE || tab == 5;
      modelRotX = planeOrShip ? 90.0F : 180.0F;
      modelRotY = planeOrShip ? 180.0F : 90.0F;
   }

   public static void initModelTransform() {
      modelRotX = 0.0F;
      modelRotY = 0.0F;
      modelPosX = 0.0F;
      modelPosY = 0.0F;
      modelZoom = 1.0F;
   }

   private void rememberScrollRow() {
      if (listSlider != null) {
         scrollRows[activeTab][selectedFilters[activeTab]] = (int) listSlider.getSliderValue();
      }
   }

   private void updateListSliderSize(int listSize) {
      int rows = (listSize + COLUMNS - 1) / COLUMNS;
      int lastRow = Math.max(0, rows - VISIBLE_ROWS);
      listSlider.valueMax = Math.max(1, lastRow);
      listSlider.enabled = lastRow > 0;
      listSlider.setSliderValue(Math.min(lastRow, scrollRows[activeTab][selectedFilters[activeTab]]));
   }

   private int firstVisibleRecipe() {
      return (int) listSlider.getSliderValue() * COLUMNS;
   }

   private void switchScreen(int id) {
      screenId = id;
      for (Object control : super.buttonList) ((GuiButton) control).visible = false;
      for (Object control : (List) screenButtonList.get(id)) ((GuiButton) control).visible = true;
      if (id != SCREEN_LIST) searchField.setFocused(false);
      refreshControls();
   }

   private void refreshControls() {
      boolean list = screenId == SCREEN_LIST;
      for (int i = 0; i < browseTabs.size(); i++) browseTabs.get(i).enabled = i != activeTab;
      String[] labels = activeTab == RECIPE_ITEM
            ? Arrays.stream(MCH_DraftingCategory.values()).map(category -> category.label).toArray(String[]::new)
            : Arrays.stream(MCH_DraftingEra.values()).map(era -> era.label).toArray(String[]::new);
      if (list) {
         for (int i = 0; i < filterButtons.size(); i++) {
            GuiButton button = filterButtons.get(i);
            button.visible = i <= labels.length;
            button.enabled = i != selectedFilters[activeTab];
            if (button.visible) button.displayString = i == 0 ? "All" : labels[i - 1];
         }
         listSlider.visible = listSlider.enabled;
         refreshVisibleRecipes();
      }
      buttonPrevPage.visible = buttonNextPage.visible = screenId == SCREEN_MAIN
            && current != null && current.getDescMaxPage() > 1;
      buttonPrev.enabled = buttonNext.enabled = current != null && previewList.getRecipeListSize() > 1;
      buttonCreate.enabled = canCreate();
      paintButton.enabled = current != null && current.getAcInfo() != null && current.getModel() != null;
   }

   private void refreshVisibleRecipes() {
      int first = firstVisibleRecipe();
      for (int i = 0; i < selectButtons.size(); i++) {
         selectButtons.get(i).visible = first + i < currentList.getRecipeListSize();
      }
   }

   private boolean canCreate() {
      if (current == null) return false;
      MCH_DraftingTableGuiContainer container = (MCH_DraftingTableGuiContainer) inventorySlots;
      if (thePlayer.capabilities.isCreativeMode) return true;
      if (container.getSlot(container.outputSlotIndex).getHasStack()) return false;
      ItemStack input = container.getSlot(container.vehicleInputSlotIndex).getStack();
      if (input != null) return input.getItem() == current.recipe.getRecipeOutput().getItem();
      return container.canCraft(current.recipe);
   }

   private void setCurrentRecipe(FilteredRecipeList list, int index) {
      previewList = list;
      IRecipe recipe = index >= 0 && index < list.getRecipeListSize() ? list.getRecipe(index) : null;
      if (recipe != null && !MCH_ItemRecipe.isValidStack(recipe.getRecipeOutput())) recipe = null;
      if (current != null && current.recipe == recipe && current.index == index) return;
      if (current == null || current.recipe != recipe) {
         modelPosX = modelPosY = 0.0F;
         drawFace = 0;
      }
      current = recipe == null ? null : new MCH_CurrentRecipe(list, index);
      refreshControls();
      refreshPaintParts();
   }

   private void openTab(int tab) {
      if (activeTab != tab) {
         rememberScrollRow();
         activeTab = tab;
         rebuildList(null, false);
         resetPreviewRotation(tab);
      }
      switchScreen(SCREEN_LIST);
   }

   private void rebuildList(IRecipe previous, boolean selectFirst) {
      int filter = selectedFilters[activeTab];
      List<RecipeEntry> matches = new ArrayList<>();
      String query = searchField.getText().trim().toLowerCase(Locale.ROOT);
      int previousIndex = -1;
      for (RecipeEntry entry : tabEntries.computeIfAbsent(activeTab, this::indexTab)) {
         if (filter != 0 && entry.filter != filter) continue;
         if (!entry.searchText.contains(query)) continue;
         if (entry.recipe == previous) previousIndex = matches.size();
         matches.add(entry);
      }
      currentList = new FilteredRecipeList(matches);
      updateListSliderSize(matches.size());
      setCurrentRecipe(currentList, previousIndex >= 0 ? previousIndex : selectFirst ? 0 : -1);
      refreshControls();
   }

   private List<RecipeEntry> indexTab(int tab) {
      List<RecipeEntry> entries = new ArrayList<>();
      MCH_IRecipeList list = tabs.get(tab);
      for (int i = 0; i < list.getRecipeListSize(); i++) {
         IRecipe recipe = list.getRecipe(i);
         if (recipe == null || !MCH_ItemRecipe.isValidStack(recipe.getRecipeOutput())) continue;
         ItemStack output = recipe.getRecipeOutput();
         int filter;
         if (tab == RECIPE_ITEM) {
            filter = MCH_ItemRecipe.getCategory(output.getItem()).ordinal() + 1;
         } else {
            mcheli.aircraft.MCH_BaseVehicleInfo info = ((MCH_BaseVehicleInfoManager) list).getAcInfoFromItem(output.getItem());
            MCH_DraftingEra era = info == null ? MCH_DraftingEra.UNCLASSIFIED
                  : info.draftingEra != null ? info.draftingEra
                  : "C".equals(info.category) ? MCH_DraftingEra.UNCLASSIFIED : MCH_DraftingEra.fromServiceYear(info.techYear);
            filter = era.ordinal() + 1;
         }
         entries.add(new RecipeEntry(recipe, output.getDisplayName(), W_Item.getNameForItem(output.getItem()), filter));
      }
      entries.sort(Comparator.comparing((RecipeEntry entry) -> entry.name, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(entry -> entry.id).thenComparingInt(entry -> entry.recipe.getRecipeOutput().getItemDamage()));
      return entries;
   }

   private static final class RecipeEntry {
      final IRecipe recipe;
      final String name;
      final String id;
      final String searchText;
      final int filter;

      RecipeEntry(IRecipe recipe, String name, String id, int filter) {
         this.recipe = recipe;
         this.name = name;
         this.id = id;
         this.filter = filter;
         this.searchText = (name + " " + id).toLowerCase(Locale.ROOT);
      }
   }

   private static final class FilteredRecipeList implements MCH_IRecipeList {
      final List<RecipeEntry> entries;
      FilteredRecipeList(List<RecipeEntry> entries) { this.entries = entries; }
      public int getRecipeListSize() { return entries.size(); }
      public IRecipe getRecipe(int index) { return entries.get(index).recipe; }
   }

   public void updateScreen() {
      super.updateScreen();
      MCH_DraftingTableGuiContainer container = (MCH_DraftingTableGuiContainer)super.inventorySlots;
      ItemStack input = container.getSlot(container.vehicleInputSlotIndex).getStack();
      if(input != this.lastInputStack) {
         this.lastInputStack = input;
         if(input != null) {
            selectRecipeForItem(input);
            MCH_VehiclePaint.Design saved = MCH_VehiclePaint.read(input);
            if(saved != null) {
               this.paintColor = saved.color;
               this.paintOpacity = saved.opacity;
               this.selectedPaintParts.clear();
               this.selectedPaintParts.addAll(saved.parts);
               this.selectedCamo = saved.camo;
            } else {
               this.selectedCamo = "";
            }
         }
         refreshPaintParts();
      }
      ItemStack camo = container.getSlot(container.camoInputSlotIndex).getStack();
      if(camo != this.lastCamoStack) {
         this.lastCamoStack = camo;
         MCH_ItemInfo info = camo == null ? null : MCH_ItemInfoManager.get(camo.getItem());
         if(info != null && info.textureOverlay) this.selectedCamo = info.name;
      }
      buttonCreate.enabled = canCreate();
      searchField.updateCursorCounter();
      if(this.buttonClickWait > 0) {
         --this.buttonClickWait;
      }

   }

   public void onGuiClosed() {
      super.onGuiClosed();
      MCH_Lib.DbgLog(this.thePlayer.worldObj, "MCH_DraftingTableGui.onGuiClosed", new Object[0]);
   }

   protected void actionPerformed(GuiButton button) {
      super.actionPerformed(button);
      if (!button.enabled) return;
      if (button.id >= BUTTON_HELI && button.id < BUTTON_HELI + tabs.size()) {
         openTab(button.id - BUTTON_HELI);
         return;
      }
      if (button.id >= BUTTON_FILTER && button.id < BUTTON_FILTER + filterButtons.size()) {
         if (screenId != SCREEN_LIST || !button.visible) return;
         rememberScrollRow();
         selectedFilters[activeTab] = button.id - BUTTON_FILTER;
         rebuildList(current == null ? null : current.recipe, false);
         return;
      }
      if (button.id == BUTTON_BACK) {
         switchScreen(SCREEN_MAIN);
         return;
      }
      if (button.id >= BUTTON_SELECT && button.id < BUTTON_SELECT + selectButtons.size()) {
         int index = firstVisibleRecipe() + button.id - BUTTON_SELECT;
         if (index < currentList.getRecipeListSize()) {
            if (previewRotationTab != activeTab) resetPreviewRotation(activeTab);
            setCurrentRecipe(currentList, index);
            switchScreen(SCREEN_MAIN);
         }
         return;
      }
      if (buttonClickWait > 0) return;
      buttonClickWait = 3;
      switch (button.id) {
            case BUTTON_NEXT:
            case BUTTON_PREV:
               if (current == null || previewList.getRecipeListSize() == 0) break;
               int page = current.isCurrentPageTexture() ? 0 : current.getDescCurrentPage();
               int count = previewList.getRecipeListSize();
               setCurrentRecipe(previewList, Math.floorMod(current.index + (button.id == BUTTON_NEXT ? 1 : -1), count));
               if (current != null) current.setDescCurrentPage(page);
               break;
            case BUTTON_CREATE:
               if (current != null && canCreate()) {
                  MCH_DraftingTableCreatePacket.send(current.recipe, getPaintDesign(), useAsDefault);
               }
               break;
            case 60:
               refreshPaintParts();
               switchScreen(SCREEN_PAINT);
               break;
            case 61:
               this.switchScreen(SCREEN_MAIN);
               break;
            case 62: adjustColor(16, 0, 0); break;
            case 63: adjustColor(-16, 0, 0); break;
            case 64: adjustColor(0, 16, 0); break;
            case 65: adjustColor(0, -16, 0); break;
            case 66: adjustColor(0, 0, 16); break;
            case 67: adjustColor(0, 0, -16); break;
            case 68: this.paintOpacity = Math.max(0, this.paintOpacity - 16); break;
            case 69: this.paintOpacity = Math.min(255, this.paintOpacity + 16); break;
            case 70:
               this.useAsDefault = !this.useAsDefault;
               button.displayString = "Use for every vehicle of this type: " + (this.useAsDefault ? "ON" : "OFF");
               break;
            case 71: this.paintPartPage = Math.max(0, this.paintPartPage - 1); refreshPaintButtons(); break;
            case 72:
               if((this.paintPartPage + 1) * 8 < this.availablePaintParts.size()) ++this.paintPartPage;
               refreshPaintButtons();
               break;
            case 50:
               if(this.current != null) {
                  this.current.switchNextPage();
               }
               break;
            case 51:
               if(this.current != null) {
                  this.current.switchPrevPage();
               }
               break;
            case 100: case 101: case 102: case 103: case 104: case 105: case 106: case 107:
               int partIndex = this.paintPartPage * 8 + button.id - 100;
               if(partIndex < this.availablePaintParts.size()) {
                  String part = (String)this.availablePaintParts.get(partIndex);
                  if(this.selectedPaintParts.contains(part)) this.selectedPaintParts.remove(part);
                  else this.selectedPaintParts.add(part);
                  refreshPaintButtons();
               }
      }
   }

   @Override
   protected void keyTyped(char key, int code) {
      if (code == Keyboard.KEY_ESCAPE) {
         if (screenId == SCREEN_MAIN) mc.thePlayer.closeScreen();
         else switchScreen(SCREEN_MAIN);
         return;
      }
      if (screenId == SCREEN_LIST && searchField.textboxKeyTyped(key, code)) {
         String query = searchField.getText();
         if (!query.equals(lastSearch)) {
            lastSearch = query;
            rememberScrollRow();
            rebuildList(current == null ? null : current.recipe, false);
         }
         return;
      }
      if (code == W_KeyBinding.getKeyCode(mc.gameSettings.keyBindInventory)) {
         if (screenId == SCREEN_MAIN) mc.thePlayer.closeScreen();
         else switchScreen(SCREEN_MAIN);
      } else if (screenId == SCREEN_MAIN) {
         if (code == Keyboard.KEY_RIGHT) actionPerformed(buttonNext);
         if (code == Keyboard.KEY_LEFT) actionPerformed(buttonPrev);
      } else if (screenId == SCREEN_LIST) {
         if (code == Keyboard.KEY_UP) listSlider.scrollDown(1.0F);
         if (code == Keyboard.KEY_DOWN) listSlider.scrollUp(1.0F);
      }
   }

   @Override
   protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
      super.mouseClicked(mouseX, mouseY, mouseButton);
      if (screenId == SCREEN_LIST) searchField.mouseClicked(mouseX, mouseY, mouseButton);
   }

   protected void mouseClickMove(int mouseX, int mouseY, int mouseButton, long heldTime) {
      if(this.getScreenId() != SCREEN_PAINT) {
         super.mouseClickMove(mouseX, mouseY, mouseButton, heldTime);
      }
   }

   protected boolean checkHotbarKeys(int keyCode) {
      return this.getScreenId() != SCREEN_PAINT && super.checkHotbarKeys(keyCode);
   }

   protected void drawGuiContainerForegroundLayer(int mx, int my) {
      super.drawGuiContainerForegroundLayer(mx, my);
      GL11.glEnable(3042);
      int i;
      int r;
      if(this.getScreenId() == 0) {
         ArrayList index = new ArrayList();
         if(this.current != null) {
            if(this.current.isCurrentPageTexture()) {
               GL11.glColor4d(1.0D, 1.0D, 1.0D, 1.0D);
               super.mc.getTextureManager().bindTexture(this.current.getCurrentPageTexture());
               this.drawDescriptionTexture(210, 20, 170, 190);
            } else if(this.current.isCurrentPageAcInfo()) {
               i = -9491968;

               for(r = 0; r < this.current.infoItem.size(); ++r) {
                  super.fontRendererObj.drawString((String)this.current.infoItem.get(r), 210, 40 + 10 * r, -9491968);
                  String c = (String)this.current.infoData.get(r);
                  if(!c.isEmpty()) {
                     super.fontRendererObj.drawString(c, 280, 40 + 10 * r, -9491968);
                  }
               }
            } else {
               W_McClient.MOD_bindTexture("textures/gui/drafting_table.png");
               this.drawTexturedModalRect(340, 215, 45, 15, 400, 60, 90, 30);
               if(mx >= 350 && mx <= 400 && my >= 214 && my <= 230) {
                  boolean isValid = Mouse.isButtonDown(0);
                  boolean isValid2 = Mouse.isButtonDown(1);
                  boolean isValid3 = Mouse.isButtonDown(2);
                  index.add((isValid?EnumChatFormatting.AQUA:"") + "Mouse left button drag : Rotation model");
                  index.add((isValid2?EnumChatFormatting.AQUA:"") + "Mouse right button drag : Zoom model");
                  index.add((isValid3?EnumChatFormatting.AQUA:"") + "Mouse middle button drag : Move model");
               }
            }
         }

         if (current != null) {
            String name = fontRendererObj.trimStringToWidth(current.displayName, 193);
            if (!name.equals(current.displayName)) name = fontRendererObj.trimStringToWidth(current.displayName, 181) + "...";
            drawString(name, 198, 7, -1);
            this.drawItemRecipe(this.current.recipe, 121, 34);
         } else {
            drawString("Choose a recipe from a category.", 120, 22, -1);
         }
         if(index.size() > 0) {
            this.drawHoveringText(index, mx - 30, my - 0, super.fontRendererObj);
         }
      }

      if (screenId == SCREEN_LIST) {
         drawString("Search", 12, 103, -1);
         FilteredRecipeList list = currentList;
         if (list.entries.isEmpty()) drawCenteredString("No recipes match this filter.", 200, 152, -1);
         int first = firstVisibleRecipe();
         for (int slot = 0; slot < COLUMNS * VISIBLE_ROWS && first + slot < list.entries.size(); slot++) {
            RecipeEntry entry = list.entries.get(first + slot);
            int x = cardX(slot);
            int y = cardY(slot);
            String name = fontRendererObj.trimStringToWidth(entry.name, 154);
            if (!name.equals(entry.name)) name = fontRendererObj.trimStringToWidth(entry.name, 140) + "...";
            drawString(name, x, y, -1);
            GL11.glColor4f(1, 1, 1, 1);
            W_McClient.MOD_bindTexture("textures/gui/drafting_table.png");
            this.drawTexturedModalRect(x + 54, y + 13, 400, 0, 75, 54);
            drawItemRecipe(entry.recipe, x + 55, y + 14);
         }
      }
      if(this.getScreenId() == SCREEN_PAINT) {
         super.fontRendererObj.drawString(String.format("#%06X  opacity %d%%", this.paintColor,
                 this.paintOpacity * 100 / 255), 12, 166, -1);
         super.fontRendererObj.drawString("Painted model parts", 90, 6, -1);
      }
      if(this.getScreenId() == SCREEN_MAIN) {
         super.fontRendererObj.drawString("Output", 198, 94, -1);
         super.fontRendererObj.drawString("Vehicle paint input", 198, 116, -1);
         super.fontRendererObj.drawString("Vehicle Camo Skin", 290, 116, -1);
      }

   }

   protected void handleMouseClick(Slot p_146984_1_, int p_146984_2_, int p_146984_3_, int p_146984_4_) {
      if(this.getScreenId() == SCREEN_MAIN) {
         super.handleMouseClick(p_146984_1_, p_146984_2_, p_146984_3_, p_146984_4_);
      }

   }

   private int getScreenId() {
      return this.screenId;
   }

   public void drawItemRecipe(IRecipe recipe, int x, int y) {
      if (recipe == null || !MCH_ItemRecipe.isValidStack(recipe.getRecipeOutput())) return;
      int width = MCH_ItemRecipe.getGridWidth(recipe);
      List<?> inputs = MCH_ItemRecipe.getInputs(recipe);
      for (int index = 0; index < inputs.size(); index++) {
         List<ItemStack> choices = MCH_ItemRecipe.getIngredientChoices(inputs.get(index));
         if (choices.isEmpty()) continue;
         ItemStack stack = choices.get(0);
         if (stack.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
            stack = stack.copy();
            stack.setItemDamage(0);
         }
         drawItemStack(stack, x + index % width * 18, y + index / width * 18);
      }
      drawItemStack(recipe.getRecipeOutput(), x + 57, y + 18);
   }

   public void handleMouseInput() {
      super.handleMouseInput();
      int dx = Mouse.getEventDX();
      int dy = Mouse.getEventDY();
      if ((screenId == SCREEN_MAIN && current != null && current.isCurrentPageModel()
            || screenId == SCREEN_PAINT) && Mouse.getX() > mc.displayWidth / 2) {
         if(Mouse.isButtonDown(0) && (dx != 0 || dy != 0)) {
            modelRotX = (float)((double)modelRotX - (double)dy / 2.0D);
            modelRotY = (float)((double)modelRotY - (double)dx / 2.0D);
            if(modelRotX > 360.0F) {
               modelRotX -= 360.0F;
            }

            if(modelRotX < -360.0F) {
               modelRotX += 360.0F;
            }

            if(modelRotY > 360.0F) {
               modelRotY -= 360.0F;
            }

            if(modelRotY < -360.0F) {
               modelRotY += 360.0F;
            }
         }

         if(Mouse.isButtonDown(2) && (dx != 0 || dy != 0)) {
            modelPosX = (float)((double)modelPosX + (double)dx / 2.0D);
            modelPosY = (float)((double)modelPosY - (double)dy / 2.0D);
            if(modelRotX > 1000.0F) {
               modelRotX = 1000.0F;
            }

            if(modelRotX < -1000.0F) {
               modelRotX = -1000.0F;
            }

            if(modelRotY > 1000.0F) {
               modelRotY = 1000.0F;
            }

            if(modelRotY < -1000.0F) {
               modelRotY = -1000.0F;
            }
         }

         if(Mouse.isButtonDown(1) && dy != 0) {
            modelZoom = (float)((double)modelZoom + (double)dy / 100.0D);
            if((double)modelZoom < 0.1D) {
               modelZoom = 0.1F;
            }

            if(modelZoom > 10.0F) {
               modelZoom = 10.0F;
            }
         }
      }

      int wheel = Mouse.getEventDWheel();
      if(wheel != 0) {
         if(this.getScreenId() == 1) {
            if(wheel > 0) {
               this.listSlider.scrollDown(1.0F);
            } else if(wheel < 0) {
               this.listSlider.scrollUp(1.0F);
            }
         } else if(this.getScreenId() == 0) {
            if(wheel > 0) {
               this.actionPerformed(this.buttonPrev);
            } else if(wheel < 0) {
               this.actionPerformed(this.buttonNext);
            }
         }
      }

   }

   public void drawScreen(int mouseX, int mouseY, float partialTicks) {
      int x = (int) (mouseX / guiScale);
      int y = (int) (mouseY / guiScale);
      GL11.glPushMatrix();
      GL11.glScalef(guiScale, guiScale, 1.0F);
      try {
         GL11.glEnable(3042);
         GL11.glBlendFunc(770, 771);
         GL11.glColor4f(1, 1, 1, 1);
         if (screenId == SCREEN_MAIN) {
            super.drawScreen(x, y, partialTicks);
         } else {
            List inventory = inventorySlots.inventorySlots;
            inventorySlots.inventorySlots = new ArrayList();
            try {
               super.drawScreen(x, y, partialTicks);
            } finally {
               inventorySlots.inventorySlots = inventory;
            }
         }
         if (current != null && ((screenId == SCREEN_MAIN && current.isCurrentPageModel()) || screenId == SCREEN_PAINT)) {
            RenderHelper.enableGUIStandardItemLighting();
            drawModel(partialTicks);
         }
         if (screenId == SCREEN_LIST) {
            searchField.drawTextBox();
            int relativeX = x - guiLeft;
            int relativeY = y - guiTop;
            FilteredRecipeList list = currentList;
            int first = firstVisibleRecipe();
            for (int slot = 0; slot < selectButtons.size() && first + slot < list.entries.size(); slot++) {
               RecipeEntry entry = list.entries.get(first + slot);
               if (relativeY >= cardY(slot) && relativeY < cardY(slot) + 12
                     && relativeX >= cardX(slot) && relativeX < cardX(slot) + 154) {
                  drawHoveringText(Arrays.asList(entry.name), x, y, fontRendererObj);
                  break;
               }
            }
         }
      } finally {
         GL11.glPopMatrix();
      }
   }

   public void drawModel(float partialTicks) {
      W_ModelCustom model = this.current.getModel();
      if(model == null) return;
      double scl = 162.0D / ((double)MathHelper.abs(model.size) < 0.01D?0.01D:(double)model.size);
      super.mc.getTextureManager().bindTexture(this.current.getModelTexture());
      GL11.glPushMatrix();
      double cx = (double)(model.maxX - model.minX) * 0.5D + (double)model.minX;
      double cy = (double)(model.maxY - model.minY) * 0.5D + (double)model.minY;
      double cz = (double)(model.maxZ - model.minZ) * 0.5D + (double)model.minZ;
      if(this.current.modelRot == 0) {
         GL11.glTranslated(cx * scl, cz * scl, 0.0D);
      } else {
         GL11.glTranslated(cz * scl, cy * scl, 0.0D);
      }

      GL11.glTranslated((double)((float)(super.guiLeft + 300) + modelPosX), (double)((float)(super.guiTop + 110) + modelPosY), 550.0D);
      GL11.glRotated((double)modelRotX, 1.0D, 0.0D, 0.0D);
      GL11.glRotated((double)modelRotY, 0.0D, 1.0D, 0.0D);
      GL11.glScaled(scl * (double)modelZoom, scl * (double)modelZoom, -scl * (double)modelZoom);
      GL11.glDisable('\u803a');
      GL11.glDisable(2896);
      GL11.glEnable(3008);
      GL11.glEnable(3042);
      int faceNum = model.getFaceNum();
      if(this.drawFace < faceNum * 2) {
         GL11.glColor4d(0.10000000149011612D, 0.10000000149011612D, 0.10000000149011612D, 1.0D);
         GL11.glDisable(3553);
         GL11.glPolygonMode(1032, 6913);
         float lw = GL11.glGetFloat(2849);
         GL11.glLineWidth(1.0F);
         model.renderAll(this.drawFace - faceNum, this.drawFace);
         MCH_RenderBaseVehicle.renderCrawlerTrack(this.current.getAcInfo(), partialTicks);
         GL11.glLineWidth(lw);
         GL11.glPolygonMode(1032, 6914);
         GL11.glEnable(3553);
      }

      if(this.drawFace >= faceNum) {
         GL11.glColor4d(1.0D, 1.0D, 1.0D, 1.0D);
         model.renderAll(0, this.drawFace - faceNum);
         MCH_RenderBaseVehicle.renderCrawlerTrack(this.current.getAcInfo(), partialTicks);
         MCH_RenderBaseVehicle.beginPaintPreview(this.getPaintDesign());
         MCH_RenderBaseVehicle.renderPaintPreview(model);
         MCH_RenderBaseVehicle.endPaintPreview();
      }

      GL11.glEnable('\u803a');
      GL11.glEnable(2896);
      GL11.glPopMatrix();
      if(this.drawFace < 10000000) {
         this.drawFace = (int)((float)this.drawFace + 20.0F);
      }

   }

   protected void drawGuiContainerBackgroundLayer(float scale, int id, int id2) {
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      float z = super.zLevel;
      super.zLevel = 0.0F;
      W_McClient.MOD_bindTexture("textures/gui/drafting_table.png");
      if(this.getScreenId() == 0) {
         this.drawTexturedModalRect(super.guiLeft, super.guiTop, 0, 0, super.xSize, super.ySize);
         this.drawSlotFrame(MCH_DraftingTableGuiContainer.VEHICLE_INPUT_SLOT_X,
                 MCH_DraftingTableGuiContainer.VEHICLE_INPUT_SLOT_Y);
         this.drawSlotFrame(MCH_DraftingTableGuiContainer.CAMO_INPUT_SLOT_X,
                 MCH_DraftingTableGuiContainer.CAMO_INPUT_SLOT_Y);
      }

      if(this.getScreenId() == 1) {
         this.drawTexturedModalRect(super.guiLeft, super.guiTop, 0, super.ySize, super.xSize, super.ySize);
         refreshVisibleRecipes();
      }

      if(this.getScreenId() == SCREEN_PAINT) {
         this.drawTexturedModalRect(super.guiLeft, super.guiTop, 0, super.ySize, super.xSize, super.ySize);
      }

      super.zLevel = z;
   }

   private void drawSlotFrame(int slotX, int slotY) {
      this.drawTexturedModalRect(super.guiLeft + slotX - 1, super.guiTop + slotY - 1,
              MCH_DraftingTableGuiContainer.OUTPUT_SLOT_X - 1,
              MCH_DraftingTableGuiContainer.OUTPUT_SLOT_Y - 1, 18, 18);
   }

   private MCH_VehiclePaint.Design getPaintDesign() {
      return new MCH_VehiclePaint.Design(this.paintColor, this.paintOpacity, this.selectedPaintParts,
              this.selectedCamo);
   }

   private void adjustColor(int redSubtract, int greenSubtract, int blueSubtract) {
      int red = Math.max(0, Math.min(255, (this.paintColor >> 16 & 255) - redSubtract));
      int green = Math.max(0, Math.min(255, (this.paintColor >> 8 & 255) - greenSubtract));
      int blue = Math.max(0, Math.min(255, (this.paintColor & 255) - blueSubtract));
      this.paintColor = red << 16 | green << 8 | blue;
   }

   private void refreshPaintParts() {
      this.availablePaintParts.clear();
      W_ModelCustom model = this.current == null ? null : this.current.getModel();
      if(model != null) {
         for(Object object : model.getPartNames()) {
            String name = (String)object;
            if(name != null && !name.isEmpty() && !this.availablePaintParts.contains(name))
               this.availablePaintParts.add(name);
         }
      }
      this.selectedPaintParts.retainAll(this.availablePaintParts);
      if(this.selectedPaintParts.isEmpty() && this.availablePaintParts.contains("$body")) this.selectedPaintParts.add("$body");
      refreshPaintButtons();
   }

   private void refreshPaintButtons() {
      if(this.screenButtonList.size() <= SCREEN_PAINT) return;
      List buttons = (List)this.screenButtonList.get(SCREEN_PAINT);
      for(int i = 0; i < 8; ++i) {
         GuiButton button = (GuiButton)buttons.get(12 + i);
         int partIndex = this.paintPartPage * 8 + i;
         button.enabled = partIndex < this.availablePaintParts.size();
         button.displayString = button.enabled
                 ? (this.selectedPaintParts.contains(this.availablePaintParts.get(partIndex)) ? "[x] " : "[ ] ") + this.availablePaintParts.get(partIndex)
                 : "";
      }
   }

   private void selectRecipeForItem(ItemStack stack) {
      for (int tab = 0; tab < tabs.size(); tab++) {
         if (tab == RECIPE_ITEM) continue;
         List<RecipeEntry> entries = tabEntries.computeIfAbsent(tab, this::indexTab);
         for (int index = 0; index < entries.size(); index++) {
            if (!entries.get(index).recipe.getRecipeOutput().isItemEqual(stack)) continue;
            setCurrentRecipe(new FilteredRecipeList(entries), index);
            resetPreviewRotation(tab);
            return;
         }
      }
   }

   public void drawTexturedModalRect(int par1, int par2, int par3, int par4, int par5, int par6) {
      float w = 0.001953125F;
      float h = 0.001953125F;
      Tessellator tessellator = Tessellator.instance;
      tessellator.startDrawingQuads();
      tessellator.addVertexWithUV((double)(par1 + 0), (double)(par2 + par6), (double)super.zLevel, (double)((float)(par3 + 0) * w), (double)((float)(par4 + par6) * h));
      tessellator.addVertexWithUV((double)(par1 + par5), (double)(par2 + par6), (double)super.zLevel, (double)((float)(par3 + par5) * w), (double)((float)(par4 + par6) * h));
      tessellator.addVertexWithUV((double)(par1 + par5), (double)(par2 + 0), (double)super.zLevel, (double)((float)(par3 + par5) * w), (double)((float)(par4 + 0) * h));
      tessellator.addVertexWithUV((double)(par1 + 0), (double)(par2 + 0), (double)super.zLevel, (double)((float)(par3 + 0) * w), (double)((float)(par4 + 0) * h));
      tessellator.draw();
   }

   public void drawTexturedModalRect(int dx, int dy, int dw, int dh, int u, int v, int tw, int th) {
      float w = 0.001953125F;
      float h = 0.001953125F;
      Tessellator tessellator = Tessellator.instance;
      tessellator.startDrawingQuads();
      tessellator.addVertexWithUV((double)(dx + 0), (double)(dy + dh), (double)super.zLevel, (double)((float)(u + 0) * w), (double)((float)(v + th) * h));
      tessellator.addVertexWithUV((double)(dx + dw), (double)(dy + dh), (double)super.zLevel, (double)((float)(u + tw) * w), (double)((float)(v + th) * h));
      tessellator.addVertexWithUV((double)(dx + dw), (double)(dy + 0), (double)super.zLevel, (double)((float)(u + tw) * w), (double)((float)(v + 0) * h));
      tessellator.addVertexWithUV((double)(dx + 0), (double)(dy + 0), (double)super.zLevel, (double)((float)(u + 0) * w), (double)((float)(v + 0) * h));
      tessellator.draw();
   }

   private void drawDescriptionTexture(int x, int y, int width, int height) {
      int textureWidth = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
      int textureHeight = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
      if(textureWidth <= 0 || textureHeight <= 0) return;

      // Scale the original 340x380 region proportionally for non-512 textures.
      float sourceWidth = textureWidth * (340.0F / 512.0F);
      float sourceHeight = textureHeight * (380.0F / 512.0F);
      float maxU = sourceWidth / textureWidth;
      float maxV = sourceHeight / textureHeight;
      Tessellator tessellator = Tessellator.instance;
      tessellator.startDrawingQuads();
      tessellator.addVertexWithUV(x, y + height, super.zLevel, 0.0D, maxV);
      tessellator.addVertexWithUV(x + width, y + height, super.zLevel, maxU, maxV);
      tessellator.addVertexWithUV(x + width, y, super.zLevel, maxU, 0.0D);
      tessellator.addVertexWithUV(x, y, super.zLevel, 0.0D, 0.0D);
      tessellator.draw();
   }

}
