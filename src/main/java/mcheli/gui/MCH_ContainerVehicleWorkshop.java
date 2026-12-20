package mcheli.gui;

import mcheli.aircraft.MCH_EntityBaseVehicle;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;

public final class MCH_ContainerVehicleWorkshop extends Container {
   private static final int APPLY_RESULT = 0;
   public static final int APPLIED = 1;
   public static final int REJECTED = 2;

   public final MCH_EntityBaseVehicle vehicle;
   private int result;

   public MCH_ContainerVehicleWorkshop(MCH_EntityBaseVehicle vehicle) {
      this.vehicle = vehicle;
   }

   @Override
   public boolean canInteractWith(EntityPlayer player) {
      return this.vehicle.canUseWorkshop(player);
   }

   public void apply(EntityPlayer player, String livery, int throttle, int civilianEdits, String attachment) {
      int result = this.vehicle.applyWorkshopChanges(player, livery, throttle, civilianEdits, attachment) ? APPLIED : REJECTED;
      for(Object crafter : this.crafters) {
         ((ICrafting)crafter).sendProgressBarUpdate(this, APPLY_RESULT, result);
      }
   }

   @Override
   public void updateProgressBar(int id, int value) {
      if(id == APPLY_RESULT) this.result = value;
   }

   public int takeResult() {
      int value = this.result;
      this.result = 0;
      return value;
   }
}
