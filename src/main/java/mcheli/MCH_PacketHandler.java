package mcheli;

import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteStreams;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.uav.MCH_PacketRemoteRequest;
import mcheli.uav.MCH_PacketRemoteStatus;
import mcheli.uav.MCH_RemoteControl;
import mcheli.MCH_CommonPacketHandler;
import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_BaseVehiclePacketHandler;
import mcheli.aircraft.MCH_PacketBaseVehicleLocation;
import mcheli.aircraft.MCH_PacketPlayerControlBase;
import mcheli.block.MCH_DraftingTablePacketHandler;
import mcheli.command.MCH_CommandPacketHandler;
import mcheli.gltd.MCH_GLTDPacketHandler;
import mcheli.helicopter.MCH_HeliPacketHandler;
import mcheli.lweapon.MCH_LightWeaponPacketHandler;
import mcheli.multiplay.MCH_MultiplayPacketHandler;
import mcheli.plane.MCP_PlanePacketHandler;
//import mcheli.sensors.Mk1Eyeball;
import mcheli.ship.MCH_ShipPacketHandler;
import mcheli.tank.MCH_TankPacketHandler;
import mcheli.tool.MCH_ToolPacketHandler;
import mcheli.uav.MCH_UavPacketHandler;
import mcheli.vehicle.MCH_TurretPacketHandler;
import mcheli.wrapper.W_PacketHandler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

public class MCH_PacketHandler extends W_PacketHandler {



   public void onPacket(ByteArrayDataInput data, EntityPlayer entityPlayer) {
      int msgid = this.getMessageId(data);
      if(msgid == mcheli.weapon.MCH_PacketProjectileTrace.ID) {
         if(entityPlayer.worldObj.isRemote && MCH_Config.TestMode.prmBool) {
            mcheli.weapon.MCH_PacketProjectileTrace trace = new mcheli.weapon.MCH_PacketProjectileTrace();
            trace.readData(data);
            MCH_MOD.proxy.receiveProjectileTrace(trace);
         }
         return;
      }
      if(msgid == MCH_PacketRemoteRequest.ID && entityPlayer instanceof EntityPlayerMP) {
         MCH_PacketRemoteRequest request = new MCH_PacketRemoteRequest();
         request.readData(data);
         if(request.action == MCH_PacketRemoteRequest.INPUT) {
            this.onRemoteInput((EntityPlayerMP)entityPlayer, request);
         } else {
            MCH_RemoteControl.request((EntityPlayerMP)entityPlayer, request);
         }
         return;
      }
      if(msgid == MCH_PacketRemoteStatus.ID && entityPlayer.worldObj.isRemote) {
         MCH_PacketRemoteStatus status = new MCH_PacketRemoteStatus();
         status.readData(data);
         MCH_MOD.proxy.receiveRemoteStatus(status);
         return;
      }
      this.dispatch(msgid, data, entityPlayer, false);
   }

   private void onRemoteInput(EntityPlayerMP player, MCH_PacketRemoteRequest request) {
      MCH_EntityBaseVehicle vehicle = MCH_RemoteControl.validateInput(player, request.token);
      if(vehicle == null) return;
      ByteArrayDataInput input = ByteStreams.newDataInput(request.input);
      int id = input.readInt();
      if(!validRemoteInput(id, request.input)) return;
      if(id == MCH_Packet.MSGID_IND_ROTATION) {
         MCH_BaseVehiclePacketHandler.applyRemoteRotation(player, vehicle, input);
         return;
      }

      float yaw = player.rotationYaw;
      float pitch = player.rotationPitch;
      player.rotationYaw = vehicle.lastRiderYaw;
      player.rotationPitch = vehicle.lastRiderPitch;
      try {
         this.dispatch(id, input, player, true);
      } finally {
         player.rotationYaw = yaw;
         player.rotationPitch = pitch;
      }
   }

   public static boolean isRemoteInput(int messageId) {
      switch(messageId) {
      case MCH_Packet.MSGID_HELI_PLAYER_CONTROL:
      case MCH_Packet.MSGID_PLANE_PLAYER_CONTROL:
      case MCH_Packet.MSGID_SHIP_PLAYER_CONTROL:
      case MCH_Packet.MSGID_TANK_PLAYER_CONTROL:
      case MCH_Packet.MSGID_VEHICLE_PLAYER_CONTROL:
      case MCH_Packet.MSGID_IND_ROTATION:
         return true;
      default:
         return false;
      }
   }

   private static boolean validRemoteInput(int id, byte[] payload) {
      int length;
      switch(id) {
      case MCH_Packet.MSGID_IND_ROTATION: return payload.length == 21;
      case MCH_Packet.MSGID_TANK_PLAYER_CONTROL: length = 23; break;
      case MCH_Packet.MSGID_PLANE_PLAYER_CONTROL:
      case MCH_Packet.MSGID_SHIP_PLAYER_CONTROL: length = 24; break;
      case MCH_Packet.MSGID_HELI_PLAYER_CONTROL:
      case MCH_Packet.MSGID_VEHICLE_PLAYER_CONTROL: length = 27; break;
      default: return false;
      }
      if(payload.length < 6) return false;
      if((payload[5] & 1) != 0) length += id == MCH_Packet.MSGID_VEHICLE_PLAYER_CONTROL ? 40 : 32;
      if(((payload[4] & 0xFF) << 8 & MCH_PacketPlayerControlBase.OPTIC_CAMERA_FLAG) != 0) length += Integer.BYTES;
      return payload.length == length;
   }

   private void dispatch(int msgid, ByteArrayDataInput data, EntityPlayer entityPlayer, boolean remote) {
      if(!remote && !entityPlayer.worldObj.isRemote && MCH_RemoteControl.target(entityPlayer) != null
            && (isVehicleControlPacket(msgid) || isRemoteInput(msgid))) return;
      if(!entityPlayer.worldObj.isRemote && isVehicleControlPacket(msgid)) {
         mcheli.aircraft.MCH_EntityBaseVehicle vehicle =
                 mcheli.aircraft.MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(entityPlayer);
         if(vehicle != null && !mcheli.tech.MCH_TechTierManager.isUnlocked(
                 vehicle.getAcInfo(), entityPlayer, entityPlayer.worldObj)) {
            mcheli.tech.MCH_TechTierManager.notifyLocked(entityPlayer, vehicle.getAcInfo());
            return;
         }
      }
      switch(msgid) {
      case 0:
      default:
         MCH_Lib.DbgLog(entityPlayer.worldObj, "MCH_PacketHandler.onPacket invalid MSGID=0x%X(%d)", new Object[]{Integer.valueOf(msgid), Integer.valueOf(msgid)});
         break;
      case 268437520:
         MCH_CommonPacketHandler.onPacketEffectExplosion(entityPlayer, data);
         break;
      case 268437568:
         MCH_CommonPacketHandler.onPacketNotifyServerSettings(entityPlayer, data);
         break;
      case 268437761:
         MCH_MultiplayPacketHandler.onPacket_NotifySpotedEntity(entityPlayer, data);
         break;
      case 268437762:
         MCH_MultiplayPacketHandler.onPacket_NotifyMarkPoint(entityPlayer, data);
         break;
      case 268438032:
         MCH_MultiplayPacketHandler.onPacket_IndClient(entityPlayer, data);
         break;
      case 268438272:
         MCH_CommandPacketHandler.onPacketTitle(entityPlayer, data);
         break;
      case 268439569:
         MCH_BaseVehiclePacketHandler.onPacketSeatListResponse(entityPlayer, data);
         break;
      case 268439600:
         MCH_BaseVehiclePacketHandler.onPacketNotifyTVMissileEntity(entityPlayer, data);
         break;
      case 268439601:
         MCH_BaseVehiclePacketHandler.onPacketNotifyWeaponID(entityPlayer, data);
         break;
      case 268439602:
         MCH_BaseVehiclePacketHandler.onPacketNotifyHitBullet(entityPlayer, data);
         break;
      case 268439604:
         MCH_BaseVehiclePacketHandler.onPacketNotifyAmmoNum(entityPlayer, data);
         break;
      case 268439632:
         MCH_BaseVehiclePacketHandler.onPacketOnMountEntity(entityPlayer, data);
         break;
      case 268439649:
         MCH_BaseVehiclePacketHandler.onPacketStatusResponse(entityPlayer, data);
         break;
      case 268439650:
         MCH_TankPacketHandler.onPacket_TurretPop(entityPlayer, data);
         break;
      case 536872992:
         MCH_CommonPacketHandler.onPacketIndOpenScreen(entityPlayer, data);
         break;
      case 536873088:
         MCH_MultiplayPacketHandler.onPacket_Command(entityPlayer, data);
         break;
      case 536873216:
         MCH_ToolPacketHandler.onPacket_IndSpotEntity(entityPlayer, data);
         break;
      case 536873472:
         MCH_MultiplayPacketHandler.onPacket_LargeData(entityPlayer, data);
         break;
      case 536873473:
         MCH_MultiplayPacketHandler.onPacket_ModList(entityPlayer, data);
         break;
      case 536873729:
         MCH_CommandPacketHandler.onPacketSave(entityPlayer, data);
         break;
      case 536873984:
         MCH_CommonPacketHandler.onPacketNotifyLock(entityPlayer, data);
         break;
      case 536875024:
         MCH_BaseVehiclePacketHandler.onPacketSeatListRequest(entityPlayer, data);
         break;
      case 536875040:
         MCH_BaseVehiclePacketHandler.onPacket_PlayerControl(entityPlayer, data);
         break;
      case 536875059:
         MCH_BaseVehiclePacketHandler.onPacketIndReload(entityPlayer, data);
         break;
      case 536875061:
         MCH_BaseVehiclePacketHandler.onPacketIndNotifyAmmoNum(entityPlayer, data);
         break;
      case 536875062:
         MCH_BaseVehiclePacketHandler.onPacketIndRotation(entityPlayer, data);
         break;
      case 536875063:
         MCH_BaseVehiclePacketHandler.onPacketNotifyInfoReloaded(entityPlayer, data);
         break;
      case mcheli.gui.MCH_PacketWorkshopApply.ID:
         mcheli.gui.MCH_PacketWorkshopApply.handle(entityPlayer, data);
         break;
      case 536875072:
         MCH_BaseVehiclePacketHandler.onPacket_ClientSetting(entityPlayer, data);
         break;
      case 536875104:
         MCH_BaseVehiclePacketHandler.onPacketStatusRequest(entityPlayer, data);
         break;
      case 536879120:
         MCH_HeliPacketHandler.onPacket_PlayerControl(entityPlayer, data);
         break;
      case 536887312:
         MCH_GLTDPacketHandler.onPacket_GLTDPlayerControl(entityPlayer, data);
         break;
      case 536903696:
         MCP_PlanePacketHandler.onPacket_PlayerControl(entityPlayer, data);
         break;
      case 536903698:
         //System.out.println("onpacketplayercontrol for the worst shit ever");
         MCH_ShipPacketHandler.onPacket_PlayerControl(entityPlayer, data);
         break;
      case 536936464:
         MCH_LightWeaponPacketHandler.onPacket_PlayerControl(entityPlayer, data);
         break;
      case 537002000:
         MCH_TurretPacketHandler.onPacket_PlayerControl(entityPlayer, data);
         break;
      case 537133072:
         MCH_UavPacketHandler.onPacketUavStatus(entityPlayer, data);
         break;
      case 537395216:
         MCH_DraftingTablePacketHandler.onPacketCreate(entityPlayer, data);
         break;
      case 537919504:
         MCH_TankPacketHandler.onPacket_PlayerControl(entityPlayer, data);
         break;
      case 536875026:
         //System.out.println("pre onpacketaircraftlocation");
         // Base vehicle location packet
         MCH_BaseVehiclePacketHandler.onPacketAircraftLocation(entityPlayer, data);
         //System.out.println("onpacketaircraftlocation");
         break;

      }

   }



   protected int getMessageId(ByteArrayDataInput data) {
      try {
         return data.readInt();
      } catch (Exception exception) {
         exception.printStackTrace();
         return 0;
      }
   }

   private static boolean isVehicleControlPacket(int msgid) {
      switch(msgid) {
      case MCH_Packet.MSGID_SEAT_PLAYER_CONTROL:
      case MCH_Packet.MSGID_HELI_PLAYER_CONTROL:
      case MCH_Packet.MSGID_PLANE_PLAYER_CONTROL:
      case MCH_Packet.MSGID_SHIP_PLAYER_CONTROL:
      case MCH_Packet.MSGID_TANK_PLAYER_CONTROL:
      case MCH_Packet.MSGID_VEHICLE_PLAYER_CONTROL:
      case MCH_Packet.MSGID_UAV_STATUS:
         return true;
      default:
         return false;
      }
   }
}
