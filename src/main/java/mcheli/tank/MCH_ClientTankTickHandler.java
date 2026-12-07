package mcheli.tank;

import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.MCH_ClientKeyBindings;

import mcheli.MCH_Config;
import mcheli.MCH_Key;
import mcheli.MCH_Lib;
import mcheli.MCH_ViewEntityDummy;
import mcheli.aircraft.MCH_BaseVehicleClientTickHandler;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.aircraft.MCH_SeatInfo;
import mcheli.tank.MCH_EntityTank;
import mcheli.tank.MCH_TankPacketPlayerControl;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.wrapper.W_Network;
import mcheli.wrapper.W_Reflection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.entity.player.EntityPlayer;

public class MCH_ClientTankTickHandler extends MCH_BaseVehicleClientTickHandler {

   public MCH_Key KeySwitchMode;
   public MCH_Key KeyZoom;
   public MCH_Key[] Keys;
   private MCH_EntityTank carGuiReleasedTank;
   final MCH_ConstructionClientControls constructionControls;
   private final MCH_Key neutralEquipmentKey = new MCH_Key(0);


   public MCH_ClientTankTickHandler(Minecraft minecraft, MCH_Config config) {
      super(minecraft, config);
      this.constructionControls = new MCH_ConstructionClientControls(minecraft);
      this.updateKeybind(config);
   }

   public void updateKeybind(MCH_Config config) {
      super.updateKeybind(config);
      this.KeySwitchMode = new MCH_Key(MCH_ClientKeyBindings.VEHICLE_MODE.binding);
      this.KeyZoom = new MCH_Key(MCH_ClientKeyBindings.ZOOM.binding);
      this.Keys = new MCH_Key[]{super.KeyUp, super.KeyDown, super.KeyRight, super.KeyLeft, this.KeySwitchMode, super.KeyUseWeapon, super.KeyCurrentWeaponLock, super.KeyVehicleLock, super.KeyRadar, super.KeySwWeaponMode, super.KeySwitchWeapon1, super.KeySwitchWeapon2, this.KeyZoom, super.KeyCameraMode, super.KeyUnmount, super.KeyUnmountForce, super.KeyFlare, super.KeyChaff, super.KeyMaintenance,super.KeyAPS, super.KeyExtra, super.KeyFreeLook, super.KeyGUI, super.KeyGearUpDown, super.KeyBrake, super.KeyPutToRack, super.KeyDownFromRack};
   }

   protected void update(EntityPlayer player, MCH_EntityTank tank) {
      if(tank.getIsGunnerMode(player)) {
         MCH_SeatInfo seatInfo = tank.getSeatInfo(player);
         if(seatInfo != null) {
            setRotLimitPitch(seatInfo.minPitch, seatInfo.maxPitch, player);
         }
      }

      tank.updateRadar(10);
      MCH_ConstructionEquipment equipment = tank.getConstructionEquipment();
      float cabYaw = equipment != null && equipment.hasCab() && tank.getControlOperator() == player
            && tank.isAlwaysCameraView() ? equipment.cabYaw() : 0.0F;
      tank.updateCameraRotate(player.rotationYaw + cabYaw, player.rotationPitch);
   }

   protected void onTick(boolean inGUI) {
      this.constructionControls.pollKeys(this.Keys);
      MCH_Key.updateAll(this.Keys);

      super.isBeforeRiding = super.isRiding;
      EntityClientPlayerMP player2 = super.mc.thePlayer;
      MCH_EntityTank aircraftEntity = null;
      boolean isMounted = true;
      if(player2 != null) {
         MCH_EntityBaseVehicle remote = mcheli.uav.MCH_RemoteControl.target(player2);
         if(remote != null) {
            aircraftEntity = remote instanceof MCH_EntityTank ? (MCH_EntityTank)remote : null;
         } else if(player2.ridingEntity instanceof MCH_EntityTank) {
            aircraftEntity = (MCH_EntityTank)player2.ridingEntity;
         } else if(player2.ridingEntity instanceof MCH_EntitySeat) {
            MCH_EntitySeat seatEntity = (MCH_EntitySeat)player2.ridingEntity;
            if(seatEntity.getParent() instanceof MCH_EntityTank) {
               isMounted = false;
               aircraftEntity = (MCH_EntityTank)seatEntity.getParent();
            }
         } else if(player2.ridingEntity instanceof MCH_EntityUavStation) {
            MCH_EntityUavStation uavStationEntity = (MCH_EntityUavStation)player2.ridingEntity;
            if(uavStationEntity.getControlAircract() instanceof MCH_EntityTank) {
               aircraftEntity = (MCH_EntityTank)uavStationEntity.getControlAircract();
            }
         }
      }

      if(aircraftEntity != null && aircraftEntity.getAcInfo() != null) {
         this.update(player2, aircraftEntity);
         MCH_ViewEntityDummy viewEntityDummy2 = MCH_ViewEntityDummy.getInstance(super.mc.theWorld);
         viewEntityDummy2.update(aircraftEntity.camera);
         if(!inGUI) {
            if(!aircraftEntity.isDestroyed()) {
               this.playerControl(player2, aircraftEntity, isMounted);
            } else {
               this.constructionControls.reset();
            }
         } else {
            this.playerControlInGUI(player2, aircraftEntity, isMounted);
         }

         boolean hideHand = true;
         if((!isMounted || !aircraftEntity.isAlwaysCameraView()) && !aircraftEntity.getIsGunnerMode(player2) && aircraftEntity.getCameraId() <= 0) {
            MCH_Lib.setRenderViewEntity(player2);
            if(!isMounted && aircraftEntity.getCurrentWeaponID(player2) < 0) {
               hideHand = false;
            }
         } else {
            MCH_Lib.setRenderViewEntity(viewEntityDummy2);
         }

         if(hideHand) {
            MCH_Lib.disableFirstPersonItemRender(player2.getCurrentEquippedItem());
         }

         super.isRiding = true;
      } else {
         super.isRiding = false;
         this.carGuiReleasedTank = null;
         this.constructionControls.reset();
      }

      if (!this.isBeforeRiding && this.isRiding && aircraftEntity != null) {
         W_Reflection.setThirdPersonDistance(aircraftEntity.thirdPersonDist);
         MCH_ViewEntityDummy.getInstance(super.mc.theWorld).setPosition(aircraftEntity.posX, aircraftEntity.posY + 0.5D, aircraftEntity.posZ);
      } else if (this.isBeforeRiding && !this.isRiding) {
         W_Reflection.restoreDefaultThirdPersonDistance();
         MCH_Lib.enableFirstPersonItemRender();
         MCH_Lib.setRenderViewEntity(player2);
         W_Reflection.setCameraRoll(0.0F);
      }

   }

   public boolean captureConstructionMouse(EntityPlayer player, int dx, int dy) {
      return this.constructionControls.captureMouse(player, dx, dy);
   }

   protected void playerControlInGUI(EntityPlayer player, MCH_EntityTank tank, boolean isPilot) {
      this.constructionControls.release(tank);
      if(tank.hasCarDrivetrain() && isPilot && tank.isPilot(player)) {
         // The shared GUI hook is empty; explicitly release car controls on entering a GUI.
         tank.throttleUp = tank.throttleDown = tank.moveLeft = tank.moveRight = false;
         if(this.carGuiReleasedTank != tank || player.ticksExisted % 100 == 0) {
            W_Network.sendToServer(new MCH_TankPacketPlayerControl());
            this.carGuiReleasedTank = tank;
         }
         return;
      }
      this.commonPlayerControlInGUI(player, tank, isPilot, new MCH_TankPacketPlayerControl());
   }

   protected void playerControl(EntityPlayer player, MCH_EntityTank tank, boolean isPilot) {
      this.carGuiReleasedTank = null;
      MCH_TankPacketPlayerControl pc = new MCH_TankPacketPlayerControl();
      boolean constructionPilot = isPilot && tank.isPilot(player)
            && (player.ridingEntity == tank || mcheli.uav.MCH_RemoteControl.target(player) == tank)
            && !player.isDead && !player.isPlayerSleeping() && tank.ridingEntity == null
            && tank.getAgriculturalImplement() == null
            && tank.getConstructionControlTarget(player).getConstructionEquipment() != null;
      boolean operating = constructionPilot && this.constructionControls.update(player, tank);
      if (!constructionPilot) this.constructionControls.reset();
      boolean send = constructionPilot ? this.constructionPlayerControls(player, tank, pc, operating)
            : this.commonPlayerControl(player, tank, isPilot, pc);
      if(tank.getAcInfo().defaultFreelook && pc.switchFreeLook > 0) {
         pc.switchFreeLook = 0;
      }

      if(isPilot) {
         if((!constructionPilot || !this.constructionControls.usesToggleKey(this.KeySwitchMode.getKeyCode()))
               && this.KeySwitchMode.isKeyDown()) {
            if(tank.getIsGunnerMode(player) && tank.canSwitchCameraPos()) {
               pc.switchMode = 0;
               tank.switchGunnerMode(false);
               send = true;
               tank.setCameraId(1);
            } else if(tank.getCameraId() > 0) {
               tank.setCameraId(tank.getCameraId() + 1);
               if(tank.getCameraId() >= tank.getCameraPosNum()) {
                  tank.setCameraId(0);
               }
            } else if(tank.canSwitchGunnerMode()) {
               pc.switchMode = (byte)(tank.getIsGunnerMode(player)?0:1);
               tank.switchGunnerMode(!tank.getIsGunnerMode(player));
               send = true;
               tank.setCameraId(0);
            } else if(tank.canSwitchCameraPos()) {
               tank.setCameraId(1);
            } else {
               playSoundNG();
            }
         }
      } else if(this.KeySwitchMode.isKeyDown()) {
         if(tank.canSwitchGunnerModeOtherSeat(player)) {
            tank.switchGunnerModeOtherSeat(player);
            send = true;
         } else {
            playSoundNG();
         }
      }

      if((!operating || !this.constructionControls.usesZoomKey(this.KeyZoom.getKeyCode())) && this.KeyZoom.isKeyDown()) {
         boolean isUav = tank.isUAV() && !tank.getAcInfo().haveHatch();
         if(!tank.getIsGunnerMode(player) && !isUav) {
            if(isPilot && tank.getAcInfo().haveHatch()) {
               if(tank.canFoldHatch()) {
                  pc.switchHatch = 2;
                  send = true;
               } else if(tank.canUnfoldHatch()) {
                  pc.switchHatch = 1;
                  send = true;
               }
            }
         } else {
            tank.zoomCamera();
            playSound("zoom", 0.5F, 1.0F);
         }
      }

      if(send) {
         W_Network.sendToServer(pc);
      }

   }

   private boolean constructionPlayerControls(EntityPlayer player, MCH_EntityTank tank, MCH_TankPacketPlayerControl pc,
                                              boolean operating) {
      MCH_Key weapon = this.KeyUseWeapon;
      MCH_Key gear = this.KeyGearUpDown;
      MCH_Key mode = this.KeySwWeaponMode;
      MCH_Key select = this.KeySwitchWeapon2;
      if (operating || this.constructionControls.usesToggleKey(mode.getKeyCode())) {
         this.KeySwWeaponMode = this.neutralEquipmentKey;
      }
      if (operating) {
         this.KeyGearUpDown = this.neutralEquipmentKey;
         MCH_ConstructionEquipment equipment = tank.getConstructionControlTarget(player).getConstructionEquipment();
         if (!equipment.hasHarvester() && !equipment.hasPlanter() && !equipment.hasAgriculture()) {
            this.KeyUseWeapon = this.KeySwitchWeapon2 = this.neutralEquipmentKey;
         } else if (equipment.supportsDischarge() && this.constructionControls.usesDischargeKey(select.getKeyCode())) {
            this.KeySwitchWeapon2 = this.neutralEquipmentKey;
         }
      }
      try {
         return this.commonPlayerControl(player, tank, true, pc);
      } finally {
         this.KeyUseWeapon = weapon;
         this.KeyGearUpDown = gear;
         this.KeySwWeaponMode = mode;
         this.KeySwitchWeapon2 = select;
      }
   }
}
