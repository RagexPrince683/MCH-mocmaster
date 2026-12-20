package mcheli.gui;

import com.google.common.io.ByteArrayDataInput;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import mcheli.MCH_Packet;
import mcheli.aircraft.MCH_VehicleWorkshop;
import mcheli.aircraft.MCH_MilitaryAttachment;
import mcheli.wrapper.W_Network;
import net.minecraft.entity.player.EntityPlayer;

/** An edit for the active workshop window, identified by stable livery name. */
public final class MCH_PacketWorkshopApply extends MCH_Packet {
   public static final int ID = 536875064;
   private int window;
   private int vehicle;
   private int throttle;
   private int civilianEdits;
   private String livery;
   private String attachment = MCH_MilitaryAttachment.KEEP;

   public static void send(int window, int vehicle, String livery, int throttle) {
      send(window, vehicle, livery, throttle, mcheli.tank.MCH_CivilianWorkshop.MASK);
   }

   public static void send(int window, int vehicle, String livery, int throttle, int civilianEdits) {
      send(window, vehicle, livery, throttle, civilianEdits, MCH_MilitaryAttachment.KEEP);
   }

   public static void send(int window, int vehicle, String livery, int throttle, int civilianEdits, String attachment) {
      MCH_PacketWorkshopApply packet = new MCH_PacketWorkshopApply();
      packet.window = window;
      packet.vehicle = vehicle;
      packet.livery = livery;
      packet.throttle = throttle;
      packet.civilianEdits = civilianEdits;
      packet.attachment = attachment;
      W_Network.sendToServer(packet);
   }

   public static void handle(EntityPlayer player, ByteArrayDataInput data) {
      if(player.worldObj.isRemote || !(player.openContainer instanceof MCH_ContainerVehicleWorkshop)) return;
      MCH_ContainerVehicleWorkshop container = (MCH_ContainerVehicleWorkshop)player.openContainer;
      MCH_PacketWorkshopApply packet = new MCH_PacketWorkshopApply();
      packet.readData(data);
      if(packet.window == container.windowId && packet.vehicle == container.vehicle.getEntityId()
            && packet.livery.length() <= MCH_VehicleWorkshop.MAX_LIVERY_LENGTH && packet.attachment.length() <= 40) {
         container.apply(player, packet.livery, packet.throttle, packet.civilianEdits, packet.attachment);
      }
   }

   @Override
   public void readData(ByteArrayDataInput data) {
      this.window = data.readInt();
      this.vehicle = data.readInt();
      this.throttle = data.readByte();
      this.livery = data.readUTF();
      this.civilianEdits = mcheli.tank.MCH_CivilianWorkshop.MASK;
      try {
         this.civilianEdits = data.readUnsignedShort();
         this.attachment = data.readUTF();
      } catch(IllegalStateException failure) {
         // Earlier workshop clients end the request after the livery name.
         if(!(failure.getCause() instanceof EOFException)) throw failure;
      }
   }

   @Override
   public void writeData(DataOutputStream data) {
      try {
         data.writeInt(this.window);
         data.writeInt(this.vehicle);
         data.writeByte(this.throttle);
         data.writeUTF(this.livery);
         data.writeShort(this.civilianEdits);
         data.writeUTF(this.attachment);
      } catch(IOException failure) {
         throw new IllegalStateException("Could not write workshop edit", failure);
      }
   }

   @Override
   public int getMessageID() {
      return ID;
   }
}
