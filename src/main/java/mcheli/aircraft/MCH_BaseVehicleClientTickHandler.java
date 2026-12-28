package mcheli.aircraft;

import mcheli.MCH_ClientKeyBindings;

import mcheli.MCH_ClientTickHandlerBase;
import mcheli.MCH_Config;
import mcheli.MCH_Key;
import mcheli.MCH_Lib;
import mcheli.MCH_ClientCommonTickHandler;
import mcheli.MCH_PacketIndOpenScreen;
import mcheli.network.packets.PacketLockTarget;
import mcheli.plane.MCP_EntityPlane;
import mcheli.plane.MCP_PlaneChaseCamera;
import mcheli.wrapper.W_Network;
import mcheli.wrapper.W_PacketBase;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

public abstract class MCH_BaseVehicleClientTickHandler extends MCH_ClientTickHandlerBase {
   protected boolean isRiding = false;

   protected boolean isBeforeRiding = false;

   public MCH_Key KeyUp;

   public MCH_Key KeyDown;

   public MCH_Key KeyRight;

   public MCH_Key KeyLeft;

   public MCH_Key KeyUseWeapon;

   public MCH_Key KeySwitchWeapon1;

   public MCH_Key KeySwitchWeapon2;

   public MCH_Key KeySwWeaponMode;

   public MCH_Key KeyUnmount;

   public MCH_Key KeyUnmountForce;

   public MCH_Key KeyExtra;

   public MCH_Key KeyFlare;

   public MCH_Key KeyCameraMode;

   public MCH_Key KeyFreeLook;

   public MCH_Key KeyGUI;

   public MCH_Key KeyGearUpDown;

   public MCH_Key KeyPutToRack;

   public MCH_Key KeyDownFromRack;

   public MCH_Key KeyBrake;
   public MCH_Key KeyCurrentWeaponLock;
   public MCH_Key KeyVehicleLock;
   public MCH_Key KeyRadar;

   /**
    * Chaff key
    */
   public MCH_Key KeyChaff;
   /**
    * Maintenance key
    */
   public MCH_Key KeyMaintenance;
   /**
    * APSkey
    */
   public MCH_Key KeyAPS;

   public MCH_BaseVehicleClientTickHandler(Minecraft minecraft, MCH_Config config) {
      super(minecraft);
      updateKeybind(config);
   }

   public void updateKeybind(MCH_Config config) {
      this.KeyUp = new MCH_Key(MCH_ClientKeyBindings.UP.binding);
      this.KeyDown = new MCH_Key(MCH_ClientKeyBindings.DOWN.binding);
      this.KeyRight = new MCH_Key(MCH_ClientKeyBindings.RIGHT.binding);
      this.KeyLeft = new MCH_Key(MCH_ClientKeyBindings.LEFT.binding);
      this.KeyUseWeapon = new MCH_Key(MCH_ClientKeyBindings.FIRE.binding);
      this.KeySwitchWeapon1 = new MCH_Key(MCH_ClientKeyBindings.PREVIOUS.binding);
      this.KeySwitchWeapon2 = new MCH_Key(MCH_ClientKeyBindings.NEXT.binding);
      this.KeySwWeaponMode = new MCH_Key(MCH_ClientKeyBindings.WEAPON_MODE.binding);
      this.KeyUnmount = new MCH_Key(MCH_ClientKeyBindings.EXIT.binding);
      this.KeyUnmountForce = new MCH_Key(super.mc.gameSettings.keyBindSneak);
      this.KeyExtra = new MCH_Key(MCH_ClientKeyBindings.UTILITY.binding);
      this.KeyFlare = new MCH_Key(MCH_ClientKeyBindings.FLARES.binding);
      this.KeyCameraMode = new MCH_Key(MCH_ClientKeyBindings.CAMERA_MODE.binding);
      this.KeyFreeLook = new MCH_Key(MCH_ClientKeyBindings.FREELOOK.binding);
      this.KeyGUI = new MCH_Key(MCH_ClientKeyBindings.INVENTORY.binding);
      this.KeyGearUpDown = new MCH_Key(MCH_ClientKeyBindings.GEAR.binding);
      this.KeyPutToRack = new MCH_Key(MCH_ClientKeyBindings.LOAD_RACK.binding);
      this.KeyDownFromRack = new MCH_Key(MCH_ClientKeyBindings.UNLOAD_RACK.binding);
      this.KeyBrake = new MCH_Key(MCH_ClientKeyBindings.SECONDARY.binding);
      this.KeyCurrentWeaponLock = new MCH_Key(MCH_ClientKeyBindings.TARGET_LOCK.binding);
      this.KeyVehicleLock = new MCH_Key(MCH_ClientKeyBindings.DOOR_LOCK.binding);
      this.KeyRadar = new MCH_Key(MCH_ClientKeyBindings.RADAR.binding);
      //todo here
      this.KeyChaff = new MCH_Key(MCH_ClientKeyBindings.CHAFF.binding);
      this.KeyMaintenance = new MCH_Key(MCH_ClientKeyBindings.MAINTENANCE.binding);
      this.KeyAPS = new MCH_Key(MCH_ClientKeyBindings.PROTECTION.binding);
   }

   protected void commonPlayerControlInGUI(EntityPlayer player, MCH_EntityBaseVehicle ac, boolean isPilot, MCH_PacketPlayerControlBase pc) {}

   public boolean commonPlayerControl(EntityPlayer player, MCH_EntityBaseVehicle ac, boolean isPilot, MCH_PacketPlayerControlBase pc) {
      if (this.KeyFreeLook.isKeyPress()) {
         if (this.KeyGUI.isKeyDown() || this.KeyExtra.isKeyDown()) {
            MCH_PacketSeatPlayerControl psc = new MCH_PacketSeatPlayerControl();
            if (isPilot) {
               psc.switchSeat = (byte)(this.KeyGUI.isKeyDown() ? 1 : 2);
            } else {
               ac.keepOnRideRotation = true;
               psc.switchSeat = 3;
            }
            W_Network.sendToServer((W_PacketBase)psc);
            return false;
         }
      } else if (!isPilot && ac.getSeatNum() > 1) {
         MCH_PacketSeatPlayerControl psc = new MCH_PacketSeatPlayerControl();
         if (this.KeyGUI.isKeyDown()) {
            psc.switchSeat = 1;
            W_Network.sendToServer((W_PacketBase)psc);
            return false;
         }
         if (this.KeyExtra.isKeyDown()) {
            psc.switchSeat = 2;
            W_Network.sendToServer((W_PacketBase)psc);
            return false;
         }
      }
      boolean send = false;

      if(player.ridingEntity instanceof MCH_EntityBaseVehicle
            && MCH_ClientCommonTickHandler.instance.consumeDismountRequest(player)) {
         pc.isUnmount = 1;
         MCH_ClientCommonTickHandler.instance.populateDismountContext(pc);
         send = true;
      }

      if (this.KeyCameraMode.isKeyDown())
         if (ac.haveSearchLight()) {
            if (ac.canSwitchSearchLight((Entity)player)) {
               pc.switchSearchLight = true;
               playSoundOK();
               send = true;
            }
         } else if (ac.hasOpticViews() ? ac.canSwitchCameraMode(ac.getSeatIdByEntity(player)) : ac.canSwitchCameraMode()) {
            int beforeMode = ac.getCameraMode(player);
            ac.switchCameraMode(player);
            int mode = ac.getCameraMode(player);
            if (mode != beforeMode) {
               pc.switchCameraMode = (byte)(mode + 1);
               playSoundOK();
               send = true;
            }
         } else {
            playSoundNG();
         }
      if (this.KeyUnmount.isKeyDown() && !ac.isDestroyed() && ac.getSizeInventory() > 0 && !isPilot)
         MCH_PacketIndOpenScreen.send(3);
      if (isPilot) {
         if(this.KeyRadar.isKeyDown()) {
            if(ac.hasRadar()) {
               pc.toggleRadar = true;
               playSoundOK();
               send = true;
            } else {
               playSoundNG();
            }
         }
         if(this.KeyVehicleLock.isKeyDown()) {
            pc.toggleVehicleAccessLock = true;
            send = true;
         }
         if (this.KeyUnmount.isKeyDown()) {
            pc.isUnmount = 2;
            send = true;
         }
         if (this.KeyPutToRack.isKeyDown()) {
            ac.checkRideRack();
            ac.debugVehicleState("CLIENT-RACK-KEY", player);
            ac.debugRackState("CLIENT-RACK-KEY");
            MCH_Lib.DbgLog(player.worldObj,
                    "[MCH-RACK][CLIENT-KEY] action=put_or_ride canRideRack=%s canPutToRack=%s aircraftId=%d aircraftUuid=%s",
                    new Object[]{Boolean.valueOf(ac.canRideRack()), Boolean.valueOf(ac.canPutToRack()),
                            Integer.valueOf(ac.getEntityId()), ac.getUniqueID()});
            if (ac.canRideRack()) {
               pc.putDownRack = 3;
               send = true;
            } else if (ac.canPutToRack()) {
               pc.putDownRack = 1;
               send = true;
            } else {
               // The server owns rack availability. A stale client cache must
               // not suppress the request after carrier chunks are reloaded.
               pc.putDownRack = 3;
               send = true;
               MCH_Lib.DbgLog(player.worldObj,
                       "[MCH-RACK][CLIENT-FALLBACK] reason=no_client_rack_action sendingServerValidation=true aircraftId=%d",
                       new Object[]{Integer.valueOf(ac.getEntityId())});
            }
         } else if (this.KeyDownFromRack.isKeyDown()) {
            ac.debugRackState("CLIENT-DOWN-RACK-KEY");
            if (ac.ridingEntity != null) {
               pc.isUnmount = 3;
               send = true;
            } else if (ac.canDownFromRack()) {
               pc.putDownRack = 2;
               send = true;
            } else {
               MCH_Lib.DbgLog(player.worldObj, "[MCH-RACK][CLIENT-REJECT] reason=no_client_down_rack_action packetNotSent=true aircraftId=%d",
                       new Object[]{Integer.valueOf(ac.getEntityId())});
            }
         }
         if (this.KeyGearUpDown.isKeyDown() && ac.getAcInfo().haveLandingGear())
            if (ac.canFoldLandingGear()) {
               pc.switchGear = 1;
               send = true;
            } else if (ac.canUnfoldLandingGear()) {
               pc.switchGear = 2;
               send = true;
            }
         if (ac.canSwitchFreeLook()) {
            if (MCH_Config.EnableHoldFreelook.prmBool) {
               boolean cameraOnlyPlaneFreelook = ac instanceof MCP_EntityPlane
                     && MCP_PlaneChaseCamera.shouldUseHoldFreelookAsCameraOnly((MCP_EntityPlane)ac, player);
               if(!cameraOnlyPlaneFreelook) {
                  if (this.KeyFreeLook.isKeyDown() && !ac.isFreeLookMode()) {
                     pc.switchFreeLook = 1;
                     send = true;
                  } else if (this.KeyFreeLook.isKeyUp() && ac.isFreeLookMode()) {
                     pc.switchFreeLook = 2;
                     send = true;
                  }
               } else if(ac.isFreeLookMode()) {
                  pc.switchFreeLook = 2;
                  send = true;
               }
            } else if (this.KeyFreeLook.isKeyDown()) {
               pc.switchFreeLook = (byte)(ac.isFreeLookMode() ? 2 : 1);
               send = true;
            }
         }
         if (this.KeyGUI.isKeyDown()) {
            pc.openGui = true;
            send = true;
         }
         if (ac.isRepelling()) {
            pc.throttleDown = ac.throttleDown = false;
            pc.throttleUp = ac.throttleUp = false;
            pc.moveRight = ac.moveRight = false;
            pc.moveLeft = ac.moveLeft = false;
         } else if (ac instanceof mcheli.tank.MCH_EntityTank
               && ((mcheli.tank.MCH_EntityTank)ac).hasCarDrivetrain()) {
            // Preserve both pedal keys while Space holds the independent rear handbrake.
            MCH_Key[] carKeys = { this.KeyUp, this.KeyDown, this.KeyRight, this.KeyLeft, this.KeyBrake };
            for(MCH_Key key : carKeys) send |= key.isKeyDown() || key.isKeyUp();
            pc.throttleUp = ac.throttleUp = this.KeyUp.isKeyPress();
            pc.throttleDown = ac.throttleDown = this.KeyDown.isKeyPress();
            pc.moveRight = ac.moveRight = this.KeyRight.isKeyPress();
            pc.moveLeft = ac.moveLeft = this.KeyLeft.isKeyPress();
            pc.useBrake = this.KeyBrake.isKeyPress();
         } else if (ac.hasBrake() && this.KeyBrake.isKeyPress()) {
            send |= this.KeyBrake.isKeyDown();
            pc.throttleDown = ac.throttleDown = false;
            pc.throttleUp = ac.throttleUp = false;
            double dx = ac.posX - ac.prevPosX;
            double dz = ac.posZ - ac.prevPosZ;
            double dist = dx * dx + dz * dz;
            if (ac instanceof mcheli.tank.MCH_EntityTank || ac.getCurrentThrottle() <= 0.03D && dist < 0.01D) {
               pc.moveRight = ac.moveRight = false;
               pc.moveLeft = ac.moveLeft = false;
            }
            pc.useBrake = true;
         } else {
            send |= this.KeyBrake.isKeyUp();
            MCH_Key[] dKey = { this.KeyUp, this.KeyDown, this.KeyRight, this.KeyLeft };
            for (MCH_Key k : dKey) {
               if (k.isKeyDown() || k.isKeyUp()) {
                  send = true;
                  break;
               }
            }
            pc.throttleDown = ac.throttleDown = this.KeyDown.isKeyPress();
            pc.throttleUp = ac.throttleUp = this.KeyUp.isKeyPress();
            pc.moveRight = ac.moveRight = this.KeyRight.isKeyPress();
            pc.moveLeft = ac.moveLeft = this.KeyLeft.isKeyPress();
         }
      }
      if (!ac.isDestroyed() && this.KeyFlare.isKeyDown()) {
         if (ac.getSeatIdByEntity((Entity) player) <= 1)
            if (ac.canUseFlare() && ac.useFlare(ac.getCurrentFlareType())) {
               pc.useFlareType = (byte) ac.getCurrentFlareType();
               ac.nextFlareType();
               send = true;
            } else {
               playSoundNG();
            }
      }
      if (!ac.isDestroyed() && this.KeyChaff.isKeyDown()) {
         if (ac.getSeatIdByEntity(player) <= 1) {
            if (ac.canUseChaff() && ac.useChaff()) {
               pc.useChaff = true;
               send = true;
            } else {
               playSoundNG();
            }
         }
      }
      if (!ac.isDestroyed() && this.KeyMaintenance.isKeyDown()) {
         if (ac.getSeatIdByEntity(player) <= 1) {
            if (ac.canUseMaintenance() && ac.useMaintenance()) {
               pc.useMaintenance = true;
               send = true;
            } else {
               playSoundNG();
            }
         }
      }
      if (!ac.isDestroyed() && this.KeyAPS.isKeyDown()) {
         if (ac.getSeatIdByEntity(player) <= 1) {
            if (ac.haveAPS()) {
               pc.useAPS = true;
               send = true;
            } else {
               playSoundNG();
            }
         }
      }
      if (!ac.isDestroyed() && !ac.isPilotReloading()) {

         if (this.KeyCurrentWeaponLock.isKeyPress()) {
            ac.currentWeaponLock(player);
            send = true;
         } else {
            ac.currentWeaponUnlock(player);
         }

         if (this.KeySwitchWeapon1.isKeyDown() || this.KeySwitchWeapon2.isKeyDown() || getMouseWheel() != 0) {
            if (getMouseWheel() > 0) {
               pc.switchWeapon = (byte) ac.getNextWeaponID((Entity) player, -1);
            } else {
               pc.switchWeapon = (byte) ac.getNextWeaponID((Entity) player, 1);
            }
            setMouseWheel(0);
            ac.switchWeapon((Entity) player, pc.switchWeapon);
            send = true;
         } else if (this.KeySwWeaponMode.isKeyDown()) {
            ac.switchCurrentWeaponMode((Entity) player);
         } else if (this.KeyUseWeapon.isKeyPress()) {
            if (ac.useCurrentWeapon((Entity) player)) {
               pc.useWeapon = true;
               pc.useWeaponOption1 = ac.getCurrentWeapon((Entity) player).getLastUsedOptionParameter1();
               pc.useWeaponOption2 = ac.getCurrentWeapon((Entity) player).getLastUsedOptionParameter2();
               pc.useWeaponPosX = ac.prevPosX;
               pc.useWeaponPosY = ac.prevPosY;
               pc.useWeaponPosZ = ac.prevPosZ;
               send = true;
            }
         }

      }
      return (send || player.ticksExisted % 100 == 0);
   }
}
