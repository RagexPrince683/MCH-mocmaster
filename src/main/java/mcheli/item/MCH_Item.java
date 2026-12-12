package mcheli.item;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.List;
import mcheli.wrapper.W_Item;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

public class MCH_Item extends W_Item {
    private final String description;

    public MCH_Item(int id) {
        this(id, "");
    }

    public MCH_Item(int id, String description) {
        super(id);
        this.description = description;
        this.setMaxStackSize(1);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (!this.description.isEmpty()) tooltip.add(this.description);
    }
}
