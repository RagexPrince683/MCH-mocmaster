package mcheli.aircraft;

import com.google.common.io.ByteArrayDataInput;
import java.io.DataOutputStream;
import java.io.IOException;
import mcheli.MCH_Packet;

public abstract class MCH_PacketPlayerControlBase extends MCH_Packet {

   public static final int OPTIC_CAMERA_FLAG = 1 << 14;
   public byte isUnmount = 0;
   public byte switchMode = -1;
   public byte switchCameraMode = 0;
   public int opticCameraId = -1;
   public byte switchWeapon = -1;
   public byte useFlareType = 0;
   public boolean useWeapon = false;
   public int useWeaponOption1 = 0;
   public int useWeaponOption2 = 0;
   public double useWeaponPosX = 0.0D;
   public double useWeaponPosY = 0.0D;
   public double useWeaponPosZ = 0.0D;
   public boolean throttleUp = false;
   public boolean throttleDown = false;
   public boolean moveLeft = false;
   public boolean moveRight = false;
   public boolean openGui;
   public byte switchHatch = 0;
   public byte switchFreeLook = 0;
   public byte switchGear = 0;
   public boolean ejectSeat = false;
   public byte putDownRack = 0;
   public boolean switchSearchLight = false;
   public boolean useBrake = false;
   public boolean useChaff = false;
   public boolean useMaintenance = false;
   public boolean useAPS = false;
   public boolean toggleVehicleAccessLock = false;
   public boolean toggleRadar = false;
   public int dismountMountEntityId = -1;
   public int dismountParentEntityId = -1;
   public int dismountSeatId = -1;

   public void readData(ByteArrayDataInput data) {
      try {
         short e = data.readShort();
         this.useWeapon = this.getBit(e, 0);
         this.throttleUp = this.getBit(e, 1);
         this.throttleDown = this.getBit(e, 2);
         this.moveLeft = this.getBit(e, 3);
         this.moveRight = this.getBit(e, 4);
         this.switchSearchLight = this.getBit(e, 5);
         this.ejectSeat = this.getBit(e, 6);
         this.openGui = this.getBit(e, 7);
         this.useBrake = this.getBit(e, 8);
         this.useChaff = this.getBit(e, 9);
         this.useMaintenance = this.getBit(e, 10);
         this.useAPS = this.getBit(e, 11);
         this.toggleVehicleAccessLock = this.getBit(e, 12);
         this.toggleRadar = this.getBit(e, 13);
         boolean hasOpticCamera = (e & OPTIC_CAMERA_FLAG) != 0;
         e = (short)data.readByte();
         this.putDownRack = (byte)(e >> 6 & 3);
         this.isUnmount = (byte)(e >> 4 & 3);
         this.useFlareType = (byte)(e >> 0 & 15);
         this.switchMode = data.readByte();
         this.switchWeapon = data.readByte();
         if(this.useWeapon) {
            this.useWeaponOption1 = data.readInt();
            this.useWeaponOption2 = data.readInt();
            this.useWeaponPosX = data.readDouble();
            this.useWeaponPosY = data.readDouble();
            this.useWeaponPosZ = data.readDouble();
         }

         e = (short)data.readByte();
         this.switchCameraMode = (byte)(e >> 6 & 3);
         this.switchHatch = (byte)(e >> 4 & 3);
         this.switchFreeLook = (byte)(e >> 2 & 3);
         this.switchGear = (byte)(e >> 0 & 3);
         this.dismountMountEntityId = data.readInt();
         this.dismountParentEntityId = data.readInt();
         this.dismountSeatId = data.readInt();
         this.opticCameraId = hasOpticCamera ? data.readInt() : -1;
      } catch (Exception exception) {
         exception.printStackTrace();
      }

   }

   public void writeData(DataOutputStream dos) {
      try {
         byte e = 0;
         short e1 = this.setBit(e, 0, this.useWeapon);
         e1 = this.setBit(e1, 1, this.throttleUp);
         e1 = this.setBit(e1, 2, this.throttleDown);
         e1 = this.setBit(e1, 3, this.moveLeft);
         e1 = this.setBit(e1, 4, this.moveRight);
         e1 = this.setBit(e1, 5, this.switchSearchLight);
         e1 = this.setBit(e1, 6, this.ejectSeat);
         e1 = this.setBit(e1, 7, this.openGui);
         e1 = this.setBit(e1, 8, this.useBrake);
         e1 = this.setBit(e1, 9, this.useChaff);
         e1 = this.setBit(e1, 10, this.useMaintenance);
         e1 = this.setBit(e1, 11, this.useAPS);
         e1 = this.setBit(e1, 12, this.toggleVehicleAccessLock);
         e1 = this.setBit(e1, 13, this.toggleRadar);
         if(this.opticCameraId >= 0) e1 |= OPTIC_CAMERA_FLAG;
         dos.writeShort(e1);
         e1 = (short)((byte)((this.putDownRack & 3) << 6 | (this.isUnmount & 3) << 4 | this.useFlareType & 15));
         dos.writeByte(e1);
         dos.writeByte(this.switchMode);
         dos.writeByte(this.switchWeapon);
         if(this.useWeapon) {
            dos.writeInt(this.useWeaponOption1);
            dos.writeInt(this.useWeaponOption2);
            dos.writeDouble(this.useWeaponPosX);
            dos.writeDouble(this.useWeaponPosY);
            dos.writeDouble(this.useWeaponPosZ);
         }

         e1 = (short)((byte)((this.switchCameraMode & 3) << 6 | (this.switchHatch & 3) << 4 | (this.switchFreeLook & 3) << 2 | (this.switchGear & 3) << 0));
         dos.writeByte(e1);
         dos.writeInt(this.dismountMountEntityId);
         dos.writeInt(this.dismountParentEntityId);
         dos.writeInt(this.dismountSeatId);
         if(this.opticCameraId >= 0) dos.writeInt(this.opticCameraId);
      } catch (IOException oException) {
         oException.printStackTrace();
      }

   }
}
