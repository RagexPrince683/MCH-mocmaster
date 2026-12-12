package mcheli.tool;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_VehicleComponent;
import mcheli.gui.MCH_Gui;
import mcheli.tool.MCH_ItemWrench;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MovingObjectPosition;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public class MCH_GuiWrench extends MCH_Gui {

   public MCH_GuiWrench(Minecraft minecraft) {
      super(minecraft);
   }

   public void initGui() {
      super.initGui();
   }

   public boolean doesGuiPauseGame() {
      return false;
   }

   public boolean isDrawGui(EntityPlayer player) {
      return player != null && player.worldObj != null && player.getCurrentEquippedItem() != null && player.getCurrentEquippedItem().getItem() instanceof MCH_ItemWrench;
   }

   public void drawGui(EntityPlayer player, boolean isThirdPersonView) {
      if(!isThirdPersonView) {
         GL11.glLineWidth((float)MCH_Gui.scaleFactor);
         if(this.isDrawGui(player)) {
            GL11.glDisable(3042);
            MovingObjectPosition target = ((MCH_ItemWrench)player.getCurrentEquippedItem().getItem()).getRepairTarget(player);
            if(target != null) {
               MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle)target.entityHit;
               MCH_VehicleComponent component = ac.getComponentAtHit(target);
               int hp = component != null ? component.getHP() : ac.getHP();
               int maxHP = component != null ? component.getMaxHP() : ac.getMaxHP();
               if(maxHP <= 0) return;
               int color = (double)hp / maxHP > 0.3D ? -14101432 : -2161656;
               this.drawHP(color, -15433180, hp, maxHP);
               if(component != null) {
                  this.drawCenteredString(component.getId(), super.centerX, super.centerY + 30, color);
               }
            }

         }
      }
   }

   void drawHP(int color, int colorBG, int hp, int hpmax) {
      int posX = super.centerX;
      int posY = super.centerY + 20;
      boolean WID = true;
      boolean INV = true;
      drawRect(posX - 20, posY + 20 + 1, posX - 20 + 40, posY + 20 + 1 + 1 + 3 + 1, colorBG);
      if(hp > hpmax) {
         hp = hpmax;
      }

      float hpp = (float)hp / (float)hpmax;
      drawRect(posX - 20 + 1, posY + 20 + 1 + 1, posX - 20 + 1 + (int)(38.0D * (double)hpp), posY + 20 + 1 + 1 + 3, color);
      int hppn = (int)(hpp * 100.0F);
      if(hp < hpmax && hppn >= 100) {
         hppn = 99;
      }

      this.drawCenteredString(String.format("%d %%", new Object[]{Integer.valueOf(hppn)}), posX, posY + 30, color);
   }
}
