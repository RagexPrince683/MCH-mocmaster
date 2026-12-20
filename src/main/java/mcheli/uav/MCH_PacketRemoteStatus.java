package mcheli.uav;

import com.google.common.io.ByteArrayDataInput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import mcheli.MCH_Packet;

public final class MCH_PacketRemoteStatus extends MCH_Packet {
    public static final int ID = 268697617;
    public static final int MAX_VEHICLES = 16;
    public static final int PANEL = 0, CONNECTED = 1, DISCONNECTED = 2, DEPLOY_FAILED = 3, FIBER_LINK = 4;
    public int state;
    public long token;
    public String message;
    public List<Vehicle> vehicles;
    int fiberDimension, fiberControllerId, fiberDroneId, fiberRemaining;

    public static MCH_PacketRemoteStatus panel(String message, List<Vehicle> vehicles) {
        MCH_PacketRemoteStatus packet = new MCH_PacketRemoteStatus();
        packet.state = PANEL;
        packet.message = message;
        packet.vehicles = vehicles;
        return packet;
    }

    public static MCH_PacketRemoteStatus connected(long token, Vehicle vehicle) {
        MCH_PacketRemoteStatus packet = panel("Connected", Collections.singletonList(vehicle));
        packet.state = CONNECTED;
        packet.token = token;
        return packet;
    }

    public static MCH_PacketRemoteStatus disconnected(long token, String message) {
        MCH_PacketRemoteStatus packet = panel(message, Collections.emptyList());
        packet.state = DISCONNECTED;
        packet.token = token;
        return packet;
    }

    static MCH_PacketRemoteStatus deployFailed(String message) {
        MCH_PacketRemoteStatus packet = panel(message, Collections.emptyList());
        packet.state = DEPLOY_FAILED;
        return packet;
    }

    static MCH_PacketRemoteStatus fiberLink(long token, int dimension, int controllerId, int droneId, int remaining) {
        MCH_PacketRemoteStatus packet = new MCH_PacketRemoteStatus();
        packet.state = FIBER_LINK;
        packet.token = token;
        packet.fiberDimension = dimension;
        packet.fiberControllerId = controllerId;
        packet.fiberDroneId = droneId;
        packet.fiberRemaining = remaining;
        return packet;
    }

    @Override
    public int getMessageID() {
        return ID;
    }

    @Override
    public void readData(ByteArrayDataInput data) {
        state = data.readUnsignedByte();
        token = data.readLong();
        if (state == FIBER_LINK) {
            fiberDimension = data.readInt();
            fiberControllerId = data.readInt();
            fiberDroneId = data.readInt();
            fiberRemaining = data.readShort();
            if (token == 0L || fiberRemaining < -1 || fiberRemaining > 128) {
                throw new IllegalArgumentException("Invalid fiber link status");
            }
            return;
        }
        message = data.readUTF();
        int count = data.readUnsignedByte();
        if (count > MAX_VEHICLES || state > DEPLOY_FAILED || (state == CONNECTED && (count != 1 || token == 0L))) {
            throw new IllegalArgumentException("Invalid remote vehicle status");
        }
        vehicles = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            vehicles.add(new Vehicle(data.readInt(), new UUID(data.readLong(), data.readLong()), data.readUTF(), data.readUTF(),
                    data.readInt(), data.readInt(), data.readInt(), data.readInt(), data.readUTF(), data.readUTF()));
        }
    }

    @Override
    public void writeData(DataOutputStream data) {
        try {
            data.writeByte(state);
            data.writeLong(token);
            if (state == FIBER_LINK) {
                data.writeInt(fiberDimension);
                data.writeInt(fiberControllerId);
                data.writeInt(fiberDroneId);
                data.writeShort(fiberRemaining);
                return;
            }
            data.writeUTF(message);
            data.writeByte(vehicles.size());
            for (Vehicle vehicle : vehicles) {
                data.writeInt(vehicle.entityId);
                data.writeLong(vehicle.uuid.getMostSignificantBits());
                data.writeLong(vehicle.uuid.getLeastSignificantBits());
                data.writeUTF(vehicle.commonId);
                data.writeUTF(vehicle.name);
                data.writeInt(vehicle.hp);
                data.writeInt(vehicle.maxHp);
                data.writeInt(vehicle.fuel);
                data.writeInt(vehicle.maxFuel);
                data.writeUTF(vehicle.status);
                data.writeUTF(vehicle.modes);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static final class Vehicle {
        public final int entityId, hp, maxHp, fuel, maxFuel;
        public final UUID uuid;
        public final String commonId, name, status, modes;

        Vehicle(int entityId, UUID uuid, String commonId, String name, int hp, int maxHp, int fuel, int maxFuel, String status, String modes) {
            this.entityId = entityId;
            this.uuid = uuid;
            this.commonId = commonId;
            this.name = name;
            this.hp = hp;
            this.maxHp = maxHp;
            this.fuel = fuel;
            this.maxFuel = maxFuel;
            this.status = status;
            this.modes = modes;
        }
    }
}
