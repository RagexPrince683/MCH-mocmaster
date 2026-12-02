package mcheli.gltd;

import mcheli.MCH_ClientKeyBindings;

import mcheli.MCH_ClientTickHandlerBase;
import mcheli.MCH_Config;
import mcheli.MCH_Key;
import mcheli.MCH_Lib;
import mcheli.MCH_ViewEntityDummy;
import mcheli.gltd.MCH_EntityGLTD;
import mcheli.gltd.MCH_PacketGLTDPlayerControl;
import mcheli.wrapper.W_Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.entity.player.EntityPlayer;

public class MCH_ClientGLTDTickHandler extends MCH_ClientTickHandlerBase {

   protected boolean isRiding = false;
   protected boolean isBeforeRiding = false;
   public MCH_Key KeyUseWeapon;
   public MCH_Key KeySwitchWeapon1;
   public MCH_Key KeySwitchWeapon2;
   public MCH_Key KeySwWeaponMode;
   public MCH_Key KeyZoom;
   public MCH_Key KeyCameraMode;
   public MCH_Key KeyUnmount;
   public MCH_Key[] Keys;


   public MCH_ClientGLTDTickHandler(Minecraft minecraft, MCH_Config config) {
      super(minecraft);
      this.updateKeybind(config);
   }

   public void updateKeybind(MCH_Config config) {
      this.KeyUseWeapon = new MCH_Key(MCH_ClientKeyBindings.FIRE.binding);
      this.KeySwitchWeapon1 = new MCH_Key(MCH_ClientKeyBindings.PREVIOUS.binding);
      this.KeySwitchWeapon2 = new MCH_Key(MCH_ClientKeyBindings.NEXT.binding);
      this.KeySwWeaponMode = new MCH_Key(MCH_ClientKeyBindings.WEAPON_MODE.binding);
      this.KeyZoom = new MCH_Key(MCH_ClientKeyBindings.ZOOM.binding);
      this.KeyCameraMode = new MCH_Key(MCH_ClientKeyBindings.CAMERA_MODE.binding);
      this.KeyUnmount = new MCH_Key(MCH_ClientKeyBindings.EXIT.binding);
      this.Keys = new MCH_Key[]{this.KeyUseWeapon, this.KeySwWeaponMode, this.KeySwitchWeapon1, this.KeySwitchWeapon2, this.KeyZoom, this.KeyCameraMode, this.KeyUnmount};
   }

   protected void updateGLTD(EntityPlayer player, MCH_EntityGLTD gltd) {
      if(player.rotationPitch < -70.0F) {
         player.rotationPitch = -70.0F;
      }

      if(player.rotationPitch > 70.0F) {
         player.rotationPitch = 70.0F;
      }

      float yaw = gltd.rotationYaw;
      if(player.rotationYaw < yaw - 70.0F) {
         player.rotationYaw = yaw - 70.0F;
      }

      if(player.rotationYaw > yaw + 70.0F) {
         player.rotationYaw = yaw + 70.0F;
      }

      gltd.camera.rotationYaw = player.rotationYaw;
      gltd.camera.rotationPitch = player.rotationPitch;
   }

   protected void onTick(boolean inGUI) {
      MCH_Key.updateAll(this.Keys);

      this.isBeforeRiding = this.isRiding;
      EntityClientPlayerMP player2 = super.mc.thePlayer;
      MCH_ViewEntityDummy viewEntityDummy2 = null;
      if(player2 != null && player2.ridingEntity instanceof MCH_EntityGLTD) {
         MCH_EntityGLTD gltdEntity = (MCH_EntityGLTD)player2.ridingEntity;
         this.updateGLTD(player2, gltdEntity);
         MCH_Lib.disableFirstPersonItemRender(player2.getCurrentEquippedItem());
         viewEntityDummy2 = MCH_ViewEntityDummy.getInstance(super.mc.theWorld);
         viewEntityDummy2.update(gltdEntity.camera);
         if(!inGUI) {
            this.playerControl(player2, gltdEntity);
         }

         MCH_Lib.setRenderViewEntity(viewEntityDummy2);
         this.isRiding = true;
      } else {
         this.isRiding = false;
      }

      if(this.isBeforeRiding != this.isRiding) {
         if(this.isRiding) {
            if(viewEntityDummy2 != null) {
               viewEntityDummy2.prevPosX = viewEntityDummy2.posX;
               viewEntityDummy2.prevPosY = viewEntityDummy2.posY;
               viewEntityDummy2.prevPosZ = viewEntityDummy2.posZ;
            }
         } else {
            MCH_Lib.enableFirstPersonItemRender();
            MCH_Lib.setRenderViewEntity(player2);
         }
      }

   }

   protected void playerControl(EntityPlayer player, MCH_EntityGLTD gltd) {
      MCH_PacketGLTDPlayerControl pc = new MCH_PacketGLTDPlayerControl();
      boolean send = false;
      if(this.KeyUnmount.isKeyDown()) {
         pc.unmount = true;
         send = true;
      }

      if((!this.KeySwitchWeapon1.isKeyDown() || !this.KeySwitchWeapon2.isKeyDown()) && this.KeyUseWeapon.isKeyPress()) {
         if(gltd.useCurrentWeapon(0, 0)) {
            pc.useWeapon = true;
            send = true;
         } else if(this.KeyUseWeapon.isKeyDown()) {
            playSoundNG();
         }
      }

      float prevZoom = gltd.camera.getCameraZoom();
      if(this.KeyZoom.isKeyPress() && !this.KeySwWeaponMode.isKeyPress()) {
         gltd.zoomCamera(0.1F * gltd.camera.getCameraZoom());
      }

      if(!this.KeyZoom.isKeyPress() && this.KeySwWeaponMode.isKeyPress()) {
         gltd.zoomCamera(-0.1F * gltd.camera.getCameraZoom());
      }

      if(prevZoom != gltd.camera.getCameraZoom()) {
         playSound("zoom", 0.1F, prevZoom < gltd.camera.getCameraZoom()?1.0F:0.85F);
      }

      if(this.KeyCameraMode.isKeyDown()) {
         int beforeMode = gltd.camera.getMode(0);
         gltd.camera.setMode(0, gltd.camera.getMode(0) + 1);
         int mode = gltd.camera.getMode(0);
         if(mode != beforeMode) {
            pc.switchCameraMode = (byte)mode;
            playSoundOK();
            send = true;
         }
      }

      if(send) {
         W_Network.sendToServer(pc);
      }

   }
}
