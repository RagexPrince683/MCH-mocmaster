package mcheli;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.aircraft.MCH_BaseVehicleCommonGui;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_VehicleComponent;
import mcheli.aircraft.MCH_VehicleItemSupply;
import mcheli.gui.MCH_Gui;
import mcheli.tank.MCH_ConstructionEquipment;
import mcheli.tank.MCH_EntityTank;
import mcheli.weapon.MCH_WeaponAgriculture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public class MCH_GuiCommon extends MCH_BaseVehicleCommonGui {

   public int hitCount = 0;


   public MCH_GuiCommon(Minecraft minecraft) {
      super(minecraft);
   }

   public boolean isDrawGui(EntityPlayer player) {
      return true;
   }

   public void drawGui(EntityPlayer player, boolean isThirdPersonView) {
      GL11.glLineWidth((float)MCH_Gui.scaleFactor);
      this.drawHitBullet(this.hitCount, 15, -805306369);
      MCH_EntityBaseVehicle vehicle = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(player);
      MCH_VehicleComponent optic = vehicle == null ? null : vehicle.getActiveOptic(player);
      if(optic != null && optic.getState() != MCH_VehicleComponent.State.INTACT) {
         boolean destroyed = optic.getState() == MCH_VehicleComponent.State.DESTROYED;
         String key = destroyed ? "mcheli.optic.destroyed" : "mcheli.optic.damaged";
         this.drawCenteredString(I18n.format(key, optic.getDisplayName()), this.centerX, this.height / 4,
               destroyed ? 0xFFFF6666 : 0xFFFFCC55);
      }
      if (vehicle != null && !vehicle.isDestroyed()
            && MCH_WeaponAgriculture.usesCargoSeeds(vehicle.getCurrentWeapon(player).getCurrentWeapon())) {
         MCH_VehicleItemSupply supply = MCH_VehicleItemSupply.SEEDS;
         ItemStack stack = supply.getItem(vehicle);
         String status = stack == null ? I18n.format("mcheli.agriculture.hud.missing_seeds")
               : I18n.format("mcheli.agriculture.hud.seeds", stack.getDisplayName(), supply.getCount(vehicle));
         MCH_ConstructionEquipment equipment = vehicle instanceof MCH_EntityTank
               ? ((MCH_EntityTank)vehicle).getConstructionEquipment() : null;
         int offset = equipment != null && equipment.hasPlanter() ? 27 : 57;
         this.drawString(status, 6, this.height - offset, stack == null ? 0xFFFF6666 : 0xFFFFFFFF);
      }
   }

   public void onTick() {
      super.onTick();
      if(this.hitCount > 0) {
         --this.hitCount;
      }

   }

   public void hitBullet() {
      this.hitCount = 15;
   }
}
