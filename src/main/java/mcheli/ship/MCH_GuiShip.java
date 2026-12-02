package mcheli.ship;

import mcheli.MCH_ClientKeyBindings;
import mcheli.MCH_Key;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Config;
import mcheli.MCH_KeyName;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_BaseVehicleCommonGui;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.gui.MCH_Gui;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public class MCH_GuiShip extends MCH_BaseVehicleCommonGui {

    public MCH_GuiShip(Minecraft minecraft) {
        super(minecraft);
    }

    public boolean isDrawGui(EntityPlayer player) {
        return MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(player) instanceof MCH_EntityShip;
    }

    public void drawGui(EntityPlayer player, boolean isThirdPersonView) {
        MCH_EntityBaseVehicle ac = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(player);
        if(ac instanceof MCH_EntityShip && !ac.isDestroyed()) {
            MCH_EntityShip plane = (MCH_EntityShip)ac;
            int seatID = ac.getSeatIdByEntity(player);
            GL11.glLineWidth((float)MCH_Gui.scaleFactor);
            if(plane.getCameraMode(player) == 1) {
                this.drawNightVisionNoise();
            }

            MCH_Config configuration;
            label50: {
                if(isThirdPersonView) {
                    configuration = MCH_MOD.config;
                    if(!MCH_Config.DisplayHUDThirdPerson.prmBool) {
                        break label50;
                    }
                }

                if(seatID == 0 && plane.getIsGunnerMode(player)) {
                    this.drawHud(ac, player, 1);
                } else {
                    this.drawHud(ac, player, seatID);
                }
            }

            label51: {
                this.drawDebugtInfo(plane);
                if(isThirdPersonView) {
                    configuration = MCH_MOD.config;
                    if(!MCH_Config.DisplayHUDThirdPerson.prmBool) {
                        break label51;
                    }
                }

                if(plane.getTVMissile() != null && (plane.getIsGunnerMode(player) || plane.isUAV())) {
                    this.drawTvMissileNoise(plane, plane.getTVMissile());
                } else {
                    this.drawKeybind(plane, player, seatID);
                }
            }

            this.drawHitBullet(plane, -14101432, seatID);
        }
    }

    public void drawKeybind(MCH_EntityShip plane, EntityPlayer player, int seatID) {
        MCH_Config configuration = MCH_MOD.config;
        if(!MCH_Config.HideKeybind.prmBool) {
            MCH_ShipInfo info = plane.getShipInfo();
            if(info != null) {
                int colorActive = -1342177281;
                int colorInactive = -1349546097;
                int RX = super.centerX + 120;
                int LX = super.centerX - 200;
                this.drawKeyBind(plane, info, player, seatID, RX, LX, colorActive, colorInactive);
                String msg;
                StringBuilder messageBuilder;
                MCH_Config configuration2;
                if(seatID == 0 && info.isEnableGunnerMode) {
                    configuration = MCH_MOD.config;
                    if(!MCH_Key.isKeyDown(MCH_ClientKeyBindings.FREELOOK.binding)) {
                        int c = plane.isHoveringMode()?colorInactive:colorActive;
                        messageBuilder = (new StringBuilder()).append(plane.getIsGunnerMode(player)?"Normal":"Gunner").append(" : ");
                        configuration2 = MCH_MOD.config;
                        msg = messageBuilder.append(MCH_KeyName.getDescOrName(MCH_ClientKeyBindings.VEHICLE_MODE.getKeyCode())).toString();
                        this.drawString(msg, RX, super.centerY - 70, c);
                    }
                }

                if(seatID > 0 && plane.canSwitchGunnerModeOtherSeat(player)) {
                    messageBuilder = (new StringBuilder()).append(plane.getIsGunnerMode(player)?"Normal":"Camera").append(" : ");
                    configuration2 = MCH_MOD.config;
                    msg = messageBuilder.append(MCH_KeyName.getDescOrName(MCH_ClientKeyBindings.VEHICLE_MODE.getKeyCode())).toString();
                    this.drawString(msg, RX, super.centerY - 40, colorActive);
                }

                if(seatID == 0 && info.isEnableVtol) {
                    configuration = MCH_MOD.config;
                    if(!MCH_Key.isKeyDown(MCH_ClientKeyBindings.FREELOOK.binding)) {
                        int stat = plane.getVtolMode();
                        if(stat != 1) {
                            //give the submarine a slow gradual descent gravity for diving.
                            //if(plane.getShipInfo().isSubmarine) {
                            //plane.motionY -= 0.01;
                            //plane.get
                            //}
                            //except this is in the GUI. Do NOT do that here.
                            messageBuilder = (new StringBuilder()).append(stat == 0?"DIVING : ":"Normal : ");
                            configuration2 = MCH_MOD.config;
                            msg = messageBuilder.append(MCH_KeyName.getDescOrName(MCH_ClientKeyBindings.UTILITY.getKeyCode())).toString();
                            this.drawString(msg, RX, super.centerY - 60, colorActive);
                            if(plane.isDiving) {
                                msg = "Ascend : " + MCH_KeyName.getDescOrName(MCH_ClientKeyBindings.ASCEND.getKeyCode());
                                this.drawString(msg, RX, super.centerY - 50, colorActive);
                                msg = "Descend : " + MCH_KeyName.getDescOrName(MCH_ClientKeyBindings.DESCEND.getKeyCode());
                                this.drawString(msg, RX, super.centerY - 40, colorActive);
                            }
                        }
                    }
                }

                if(plane.canEjectSeat(player)) {
                    messageBuilder = (new StringBuilder()).append("Eject seat: ");
                    configuration2 = MCH_MOD.config;
                    msg = messageBuilder.append(MCH_KeyName.getDescOrName(MCH_ClientKeyBindings.SECONDARY.getKeyCode())).toString();
                    this.drawString(msg, RX, super.centerY - 30, colorActive);
                }

                if(plane.getIsGunnerMode(player) && info.cameraZoom > 1) {
                    messageBuilder = (new StringBuilder()).append("Zoom : ");
                    configuration2 = MCH_MOD.config;
                    msg = messageBuilder.append(MCH_KeyName.getDescOrName(MCH_ClientKeyBindings.ZOOM.getKeyCode())).toString();
                    this.drawString(msg, LX, super.centerY - 80, colorActive);
                } else if(seatID == 0) {
                    if(!plane.canFoldWing() && !plane.canUnfoldWing()) {
                        if(plane.canFoldHatch() || plane.canUnfoldHatch()) {
                            messageBuilder = (new StringBuilder()).append("OpenHatch : ");
                            configuration2 = MCH_MOD.config;
                            msg = messageBuilder.append(MCH_KeyName.getDescOrName(MCH_ClientKeyBindings.ZOOM.getKeyCode())).toString();
                            this.drawString(msg, LX, super.centerY - 80, colorActive);
                        }
                    } else {
                        messageBuilder = (new StringBuilder()).append("FoldWing : ");
                        configuration2 = MCH_MOD.config;
                        msg = messageBuilder.append(MCH_KeyName.getDescOrName(MCH_ClientKeyBindings.ZOOM.getKeyCode())).toString();
                        this.drawString(msg, LX, super.centerY - 80, colorActive);
                    }
                }

            }
        }
    }
}
