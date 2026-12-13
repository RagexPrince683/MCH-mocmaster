package mcheli.item;

import mcheli.MCH_BaseInfo;
import mcheli.MCH_Color;
import mcheli.MCH_DraftingCategory;
import mcheli.wrapper.W_Item;

import net.minecraftforge.oredict.OreDictionary;
import net.minecraft.item.ItemStack;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

// Addon OreDictionary declarations are retained, except for the audited synthetic resources
// isolated by MCH_MaterialCompat. External materials are accepted through private recipe keys.
public class MCH_ItemInfo extends MCH_BaseInfo {
    public final String name;
    public String displayName;
    public String description = "";
    public String textureName = "";
    public boolean draftingTableOnly;
    public MCH_DraftingCategory draftingCategory;
    public String recipeSource;
    public HashMap displayNameLang;
    public int itemID;
    public W_Item item;
    public List recipeString;
    public List recipe;
    public boolean isShapedRecipe;
    public int stackSize;
    public boolean textureOverlay;

    public List<String> oreDictNames = new ArrayList<String>();


    public MCH_ItemInfo(String name) {
        this.name = name;
        this.recipeSource = "item/" + name + ".txt";
        this.displayName = name;
        this.displayNameLang = new HashMap();
        this.itemID = 0;
        this.item = null;
        this.recipeString = new ArrayList();
        this.recipe = new ArrayList();
        this.isShapedRecipe = true;
        this.stackSize = 1;
        this.textureOverlay = false;
    }

    public void loadItemData(String item, String data) {

        if (item.equalsIgnoreCase("displayname")) {
            this.displayName = data;

        } else if (item.equalsIgnoreCase("Description")) {
            this.description = data;
        } else if (item.equalsIgnoreCase("Texture")) {
            this.textureName = data;
        } else if (item.equalsIgnoreCase("DraftingCategory")) {
            MCH_DraftingCategory category = MCH_DraftingCategory.parse(data, this.recipeSource);
            if (category != null) this.draftingCategory = category;
        } else if (item.equalsIgnoreCase("DraftingTableOnly")) {
            this.draftingTableOnly = this.toBool(data);
        } else if (item.equalsIgnoreCase("adddisplayname")) {
            String[] s = data.split("\\s*,\\s*");
            if (s.length == 2) {
                this.displayNameLang.put(s[0].trim(), s[1].trim());
            }

        } else if (item.equalsIgnoreCase("itemid")) {
            this.itemID = this.toInt(data, 0, '\uffff');

        } else if (item.equalsIgnoreCase("StackSize")) {
            this.stackSize = this.toInt(data, 1, 64);

        } else if (item.equalsIgnoreCase("textureoverlay")) {
            this.textureOverlay = this.toBool(data);
        //OREDICTS
        } else if (item.equalsIgnoreCase("oredict")) {
            this.oreDictNames.add(data.trim());

        } else if (item.equalsIgnoreCase("addoredict")) {
            String[] s = data.split("\\s*,\\s*");
            for (String ore : s) {
                if (!ore.isEmpty()) {
                    this.oreDictNames.add(ore.trim());
                }
            }

        } else if (item.equalsIgnoreCase("addrecipe") || item.equalsIgnoreCase("addshapelessrecipe")) {
            this.isShapedRecipe = item.equalsIgnoreCase("addrecipe");
            this.recipeString.add(data);
        }
    }



}
