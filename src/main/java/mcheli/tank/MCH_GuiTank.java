package mcheli.tank;

import mcheli.MCH_ClientKeyBindings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Config;
import mcheli.MCH_KeyName;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_BaseVehicleCommonGui;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_VehicleComponent;
import mcheli.gui.MCH_Gui;
import mcheli.tank.MCH_EntityTank;
import mcheli.tank.MCH_TankInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.StatCollector;
import org.lwjgl.opengl.GL11;
import mcheli.hud.layout.MCH_HudLayoutManager;

@SideOnly(Side.CLIENT)
public class MCH_GuiTank extends MCH_BaseVehicleCommonGui {
   private final MCH_ConstructionClientControls constructionControls;

   public MCH_GuiTank(Minecraft minecraft, MCH_ClientTankTickHandler tankTick) {
      super(minecraft);
      this.constructionControls = tankTick.constructionControls;
   }

   public boolean isDrawGui(EntityPlayer player) {
      return MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(player) instanceof MCH_EntityTank;
   }

   public void drawGui(EntityPlayer player, boolean isThirdPersonView) {
      MCH_EntityBaseVehicle ac = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(player);
      if(ac instanceof MCH_EntityTank && !ac.isDestroyed()) {
         MCH_EntityTank tank = (MCH_EntityTank)ac;
         int seatID = ac.getSeatIdByEntity(player);
         GL11.glLineWidth((float)MCH_Gui.scaleFactor);
         if(tank.getCameraMode(player) == 1) {
            this.drawNightVisionNoise();
         }

         boolean constructionHud = (!isThirdPersonView || MCH_Config.DisplayHUDThirdPerson.prmBool)
               && this.constructionControls.drawHud(player, tank, super.width, super.height, super.smoothCamPartialTicks);
         MCH_Config configuration;
         label36: {
            if(isThirdPersonView) {
               configuration = MCH_MOD.config;
               if(!MCH_Config.DisplayHUDThirdPerson.prmBool) {
                  break label36;
               }
            }

            if (!constructionHud) this.drawHud(ac, player, seatID);
         }

         label43: {
            this.drawDebugtInfo(tank);
            if(isThirdPersonView) {
               configuration = MCH_MOD.config;
               if(!MCH_Config.DisplayHUDThirdPerson.prmBool) {
                  break label43;
               }
            }

            if(tank.getTVMissile() != null && (tank.getIsGunnerMode(player) || tank.isUAV())) {
               this.drawTvMissileNoise(tank, tank.getTVMissile());
            } else if (!constructionHud) {
               MCH_HudLayoutManager.renderBuiltin("tank", "tank.keybinds", () -> this.drawKeybind(tank, player, seatID));
            }
         }

         if(tank.hasTrackHealth() && (!isThirdPersonView || MCH_Config.DisplayHUDThirdPerson.prmBool)) {
            this.drawTankTrackHp(tank);
         }
         if((seatID == 0 || tank.getControlOperator() == player)
               && (!isThirdPersonView || MCH_Config.DisplayHUDThirdPerson.prmBool)) {
            this.drawPowertrain(tank, constructionHud);
         }

         this.drawHitBullet(tank, -14101432, seatID);
         MCH_GuiWheelDiagnostics.draw(super.mc, super.width, super.height);
      }
   }

   private void drawPowertrain(MCH_EntityTank tank, boolean constructionHud) {
      MCH_GroundPowertrain powertrain = tank.getGroundPowertrain();
      if(powertrain == null) return;
      int rows = powertrain.engines.size() + tank.getTankInfo().engineRadiators.size();
      int y = constructionHud ? Math.max(6, this.height - 26 - rows * 10) : 6;
      for(MCH_GroundPowertrain.Engine engine : powertrain.engines.values()) {
         MCH_VehicleComponent component = tank.getComponent(engine.definition.id);
         boolean hot = engine.isOverheating();
         String status = StatCollector.translateToLocalFormatted("mcheli.hud.engine.temperature", engine.displayTemperature());
         if(hot) status += "  " + StatCollector.translateToLocal("mcheli.hud.engine.overheating");
         this.drawPowertrainComponent(component, status, hot, y, constructionHud);
         y += 10;
      }
      for(String id : tank.getTankInfo().engineRadiators) {
         this.drawPowertrainComponent(tank.getComponent(id), "", false, y, constructionHud);
         y += 10;
      }
   }

   private void drawPowertrainComponent(MCH_VehicleComponent component, String status, boolean hot, int y,
         boolean alignRight) {
      String line = StatCollector.translateToLocalFormatted("mcheli.hud.engine.health",
            component.getDisplayName(), component.getHP(), component.getMaxHP());
      if(component.getHP() == 0) line += "  " + StatCollector.translateToLocal("mcheli.hud.engine.destroyed");
      if(!status.isEmpty()) line += "  " + status;
      int color = component.getHP() == 0 ? 0xFFF16C61 : hot || component.getHealthFraction() <= 0.3D ? 0xFFFFBD69 : 0xFFE4EAE6;
      int x = alignRight ? Math.max(6, this.width - this.mc.fontRenderer.getStringWidth(line) - 6) : 6;
      this.drawString(line, x, y, color);
   }

   private void drawTankTrackHp(MCH_EntityTank tank) {
      int x = Math.max(4, super.centerX - 140);
      int y = Math.min(super.centerY + 24, super.height - 87);
      for(MCH_EntityTank.TrackSide side : MCH_EntityTank.TrackSide.values()) {
         int max = tank.getTrackMaxHP(side);
         if(max <= 0) continue;
         int hp = tank.getTrackHP(side);
         int color = (double)hp / max > 0.3D ? -14101432 : -2161656;
         String condition = hp == 0 ? " (Destroyed)" : "";
         this.drawString(String.format("%s: %d / %d HP%s", side.label, hp, max, condition), x, y, color);
         y += 10;
      }
   }

   public void drawDebugtInfo(MCH_EntityTank ac) {
      MCH_Config configuration = MCH_MOD.config;
      if(MCH_Config.EnableMCHLibDebugLog.prmBool) {
         int LX = super.centerX - 100;
         super.drawDebugtInfo(ac);
      }

   }

   public void drawKeybind(MCH_EntityTank tank, EntityPlayer player, int seatID) {
      MCH_Config configuration = MCH_MOD.config;
      if(!MCH_Config.HideKeybind.prmBool) {
         MCH_TankInfo info = tank.getTankInfo();
         if(info != null) {
            int colorActive = -1342177281;
            int colorInactive = -1349546097;
            int RX = super.centerX + 120;
            int LX = super.centerX - 200;
            this.drawKeyBind(tank, info, player, seatID, RX, LX, colorActive, colorInactive);
            String msg;
            StringBuilder messageBuilder;
            MCH_Config configuration2;
            if(seatID == 0 && tank.hasBrake()) {
               messageBuilder = (new StringBuilder()).append("Brake : ");
               configuration2 = MCH_MOD.config;
               msg = messageBuilder.append(MCH_KeyName.getDescOrName(MCH_ClientKeyBindings.SECONDARY.getKeyCode())).toString();
               this.drawString(msg, RX, super.centerY - 30, colorActive);
            }

            if(seatID > 0 && tank.canSwitchGunnerModeOtherSeat(player)) {
               messageBuilder = (new StringBuilder()).append(tank.getIsGunnerMode(player)?"Normal":"Camera").append(" : ");
               configuration2 = MCH_MOD.config;
               msg = messageBuilder.append(MCH_KeyName.getDescOrName(MCH_ClientKeyBindings.VEHICLE_MODE.getKeyCode())).toString();
               this.drawString(msg, RX, super.centerY - 40, colorActive);
            }

            if(tank.getIsGunnerMode(player) && info.cameraZoom > 1) {
               messageBuilder = (new StringBuilder()).append("Zoom : ");
               configuration2 = MCH_MOD.config;
               msg = messageBuilder.append(MCH_KeyName.getDescOrName(MCH_ClientKeyBindings.ZOOM.getKeyCode())).toString();
               this.drawString(msg, LX, super.centerY - 80, colorActive);
            } else if(seatID == 0 && (tank.canFoldHatch() || tank.canUnfoldHatch())) {
               messageBuilder = (new StringBuilder()).append("OpenHatch : ");
               configuration2 = MCH_MOD.config;
               msg = messageBuilder.append(MCH_KeyName.getDescOrName(MCH_ClientKeyBindings.ZOOM.getKeyCode())).toString();
               this.drawString(msg, LX, super.centerY - 80, colorActive);
            }

         }
      }
   }
}
