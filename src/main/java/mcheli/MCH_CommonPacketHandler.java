package mcheli;

import com.google.common.io.ByteArrayDataInput;
import mcheli.MCH_Config;
import mcheli.MCH_Explosion;
import mcheli.MCH_Lib;
import mcheli.MCH_MOD;
import mcheli.MCH_PacketEffectExplosion;
import mcheli.MCH_PacketIndOpenScreen;
import mcheli.MCH_PacketNotifyLock;
import mcheli.MCH_PacketNotifyServerSettings;
import mcheli.MCH_ServerSettings;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.gui.MCH_GuiCommonHandler;
import mcheli.lweapon.MCH_ClientLightWeaponTickHandler;
import mcheli.wrapper.W_Reflection;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

//explosions, server settings, lock status, open gui
public class MCH_CommonPacketHandler {

   public static void onPacketEffectExplosion(EntityPlayer player, ByteArrayDataInput data) {
      if(player.worldObj.isRemote) {
         MCH_PacketEffectExplosion pkt = new MCH_PacketEffectExplosion();
         pkt.readData(data);
         Object exploder = null;
         if(player.getDistanceSq(pkt.prm.posX, pkt.prm.posY, pkt.prm.posZ) <= 40000.0D) {
            if(!pkt.prm.inWater) {
               MCH_Config configuration = MCH_MOD.config;
               if(!MCH_Config.DefaultExplosionParticle.prmBool) {
                  MCH_Explosion.effectExplosion(player.worldObj, (Entity)exploder, pkt.prm.posX, pkt.prm.posY, pkt.prm.posZ, pkt.prm.size, pkt.prm.isSmoking);
               } else {
                  MCH_Explosion.DEF_effectExplosion(player.worldObj, (Entity)exploder, pkt.prm.posX, pkt.prm.posY, pkt.prm.posZ, pkt.prm.size, pkt.prm.isSmoking);
               }
            } else {
               MCH_Explosion.effectExplosionInWater(player.worldObj, (Entity)exploder, pkt.prm.posX, pkt.prm.posY, pkt.prm.posZ, pkt.prm.size, pkt.prm.isSmoking);
            }
         }

      }
   }

   public static void onPacketIndOpenScreen(EntityPlayer player, ByteArrayDataInput data) {
      if(!player.worldObj.isRemote) {
         MCH_PacketIndOpenScreen pkt = new MCH_PacketIndOpenScreen();
         pkt.readData(data);
         if(pkt.guiID == MCH_GuiCommonHandler.GUIID_INVENTORY) {
            MCH_EntityBaseVehicle ac = MCH_EntityBaseVehicle.getVehicleForInventory(player);
            if(ac != null && !ac.isDestroyed() && ac.isUseableByPlayer(player)) {
               ac.openInventory(player);
            }
         } else {
            player.openGui(MCH_MOD.instance, pkt.guiID, player.worldObj, (int)player.posX, (int)player.posY, (int)player.posZ);
         }

      }
   }

   public static void onPacketNotifyServerSettings(EntityPlayer player, ByteArrayDataInput data) {
      if(player.worldObj.isRemote) {
         MCH_Lib.DbgLog(false, "onPacketNotifyServerSettings:" + player, new Object[0]);
         MCH_PacketNotifyServerSettings pkt = new MCH_PacketNotifyServerSettings();
         pkt.readData(data);
         if(!pkt.enableCamDistChange) {
            W_Reflection.setThirdPersonDistance(4.0F);
         }

         MCH_ServerSettings.enableCamDistChange = pkt.enableCamDistChange;
         MCH_ServerSettings.enableEntityMarker = pkt.enableEntityMarker;
         MCH_ServerSettings.enablePVP = pkt.enablePVP;
         MCH_ServerSettings.stingerLockRange = pkt.stingerLockRange;
         MCH_ServerSettings.enableDebugBoundingBox = pkt.enableDebugBoundingBox;
         MCH_ServerSettings.enableTechTiers = pkt.enableTechTiers;
         MCH_ServerSettings.unlockedTechTierHalfSteps = pkt.unlockedTechTierHalfSteps;
         MCH_ServerSettings.techTierMaximumYears = pkt.techTierMaximumYears.clone();
         mcheli.tech.MCH_TechTierManager.acceptClientState(pkt.enableTechTiers,
                 pkt.unlockedTechTierHalfSteps, pkt.techTierMaximumYears);
         MCH_ClientLightWeaponTickHandler.lockRange = MCH_ServerSettings.stingerLockRange;
      }
   }

   public static void onPacketNotifyLock(EntityPlayer player, ByteArrayDataInput data) {
      MCH_PacketNotifyLock pkt = new MCH_PacketNotifyLock();
      pkt.readData(data);
      if(!player.worldObj.isRemote) {
         if(pkt.entityID >= 0) {
            Entity target = player.worldObj.getEntityByID(pkt.entityID);
            if(target != null) {
               MCH_EntityBaseVehicle ac = null;
               if(target instanceof MCH_EntityBaseVehicle) {
                  ac = (MCH_EntityBaseVehicle)target;
               } else if(target instanceof MCH_EntitySeat) {
                  ac = ((MCH_EntitySeat)target).getParent();
               } else {
                  ac = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(target);
               }

               if(ac != null && ac.canNotifyLock() && !ac.isDestroyed()) {
                  for(int i = 0; i < 2; ++i) {
                     Entity entity = ac.getEntityBySeatId(i);
                     if(entity instanceof EntityPlayerMP) {
                        MCH_PacketNotifyLock.sendToPlayer((EntityPlayerMP)entity);
                     }
                  }
               }
            }
         }
      } else {
         MCH_MOD.proxy.clientLocked();
      }

   }
}
