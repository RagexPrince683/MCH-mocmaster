package mcheli.aircraft;

import mcheli.MCH_ClientKeyBindings;

import mcheli.MCH_ClientTickHandlerBase;
import mcheli.MCH_Config;
import mcheli.MCH_Key;
import mcheli.MCH_Lib;
import mcheli.MCH_ClientCommonTickHandler;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.aircraft.MCH_PacketSeatPlayerControl;
import mcheli.wrapper.W_Network;
import mcheli.wrapper.W_Reflection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;

public class MCH_ClientSeatTickHandler extends MCH_ClientTickHandlerBase {

   protected boolean isRiding = false;
   protected boolean isBeforeRiding = false;
   public MCH_Key KeySwitchNextSeat;
   public MCH_Key KeySwitchPrevSeat;
   public MCH_Key KeyParachuting;
   public MCH_Key KeyHeliEject;
   public MCH_Key KeyFreeLook;
   public MCH_Key KeyUnmountForce;
   public MCH_Key[] Keys;


   public MCH_ClientSeatTickHandler(Minecraft minecraft, MCH_Config config) {
      super(minecraft);
      this.updateKeybind(config);
   }

   public void updateKeybind(MCH_Config config) {
      this.KeySwitchNextSeat = new MCH_Key(MCH_ClientKeyBindings.UTILITY.binding);
      this.KeySwitchPrevSeat = new MCH_Key(MCH_ClientKeyBindings.INVENTORY.binding);
      this.KeyParachuting = new MCH_Key(MCH_ClientKeyBindings.SECONDARY.binding);
      this.KeyHeliEject = new MCH_Key(MCH_ClientKeyBindings.HELI_EJECT.binding);
      this.KeyUnmountForce = new MCH_Key(super.mc.gameSettings.keyBindSneak);
      this.KeyFreeLook = new MCH_Key(MCH_ClientKeyBindings.FREELOOK.binding);
      this.Keys = new MCH_Key[]{this.KeySwitchNextSeat, this.KeySwitchPrevSeat, this.KeyParachuting, this.KeyUnmountForce, this.KeyFreeLook};
   }

   protected void onTick(boolean inGUI) {
      MCH_Key.updateAll(this.Keys);
      this.isBeforeRiding = this.isRiding;
      EntityClientPlayerMP entityClientPlayerMP = super.mc.thePlayer;
      MCH_EntityBaseVehicle ac = null;
      if(entityClientPlayerMP != null && mcheli.uav.MCH_RemoteControl.target(entityClientPlayerMP) == null && entityClientPlayerMP.ridingEntity instanceof MCH_EntitySeat) {
         MCH_EntitySeat seat = (MCH_EntitySeat)entityClientPlayerMP.ridingEntity;
         if(seat.getParent() == null || seat.getParent().getAcInfo() == null) {
            return;
         }

         ac = seat.getParent();
         if(!inGUI && !ac.isDestroyed()) {
            this.playerControl(entityClientPlayerMP, seat, ac);
         }

         this.isRiding = true;
      } else {
         this.isRiding = false;
      }

      if (this.isBeforeRiding != this.isRiding) {
         if (this.isRiding) {
            W_Reflection.setThirdPersonDistance(ac.thirdPersonDist);
         } else {
            if (entityClientPlayerMP == null || !(entityClientPlayerMP.ridingEntity instanceof MCH_EntityBaseVehicle))
               W_Reflection.restoreDefaultThirdPersonDistance();
            MCH_Lib.setRenderViewEntity(entityClientPlayerMP);
         }
      }
   }

   private void playerControlInGUI(EntityPlayer player, MCH_EntitySeat seat, MCH_EntityBaseVehicle ac) {}

   private void playerControl(EntityPlayer player, MCH_EntitySeat seat, MCH_EntityBaseVehicle ac) {
      MCH_PacketSeatPlayerControl pc = new MCH_PacketSeatPlayerControl();
      boolean send = false;
      if(MCH_ClientCommonTickHandler.instance.consumeDismountRequest(player)) {
         pc.isUnmount = true;
         MCH_ClientCommonTickHandler.instance.populateDismountContext(pc);
         send = true;
      }
      if(this.KeyFreeLook.isKeyDown() && ac.canSwitchGunnerFreeLook(player)) {
         ac.switchGunnerFreeLookMode();
      }

      if(this.KeyParachuting.isKeyDown() || this.KeyHeliEject.isKeyDown()) {
         if(ac.canParachuting(player)) {
            pc.parachuting = true;
            send = true;
         } else if(ac.canRepelling(player)) {
            pc.parachuting = true;
            send = true;
         } else {
            playSoundNG();
         }
      }

      if(send) {
         W_Network.sendToServer(pc);
      }

   }
}
