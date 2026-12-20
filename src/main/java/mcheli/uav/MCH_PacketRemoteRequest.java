package mcheli.uav;

import com.google.common.io.ByteArrayDataInput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.UUID;
import mcheli.MCH_Packet;

public final class MCH_PacketRemoteRequest extends MCH_Packet {
    public static final int ID = 537133073;
    public static final int LIST = 0, START = 1, END = 2, HEARTBEAT = 3, INPUT = 4, DEPLOY = 5;
    public int action;
    public boolean onboard;
    public int entityId;
    public int controllerSlot, droneSlot, droneItemId;
    public UUID uuid;
    public long token;
    public float yaw, pitch;
    public byte[] input;

    public MCH_PacketRemoteRequest() {}

    public MCH_PacketRemoteRequest(int action, boolean onboard) {
        this.action = action;
        this.onboard = onboard;
    }

    @Override
    public int getMessageID() {
        return ID;
    }

    @Override
    public void readData(ByteArrayDataInput data) {
        action = data.readUnsignedByte();
        switch (action) {
            case LIST:
                onboard = data.readBoolean();
                break;
            case START:
                onboard = data.readBoolean();
                entityId = data.readInt();
                uuid = new UUID(data.readLong(), data.readLong());
                break;
            case DEPLOY:
                controllerSlot = data.readUnsignedByte();
                droneSlot = data.readUnsignedByte();
                droneItemId = data.readInt();
                if (data.readBoolean()) uuid = new UUID(data.readLong(), data.readLong());
                break;
            case END:
                token = data.readLong();
                break;
            case HEARTBEAT:
                token = data.readLong();
                yaw = data.readFloat();
                pitch = data.readFloat();
                break;
            case INPUT:
                token = data.readLong();
                int length = data.readUnsignedByte();
                if (length < 4 || length > 128) throw new IllegalArgumentException("Invalid remote vehicle input length");
                input = new byte[length];
                data.readFully(input);
                break;
            default:
                throw new IllegalArgumentException("Unknown remote vehicle request");
        }
    }

    @Override
    public void writeData(DataOutputStream data) {
        try {
            data.writeByte(action);
            switch (action) {
                case LIST:
                    data.writeBoolean(onboard);
                    break;
                case START:
                    data.writeBoolean(onboard);
                    data.writeInt(entityId);
                    data.writeLong(uuid.getMostSignificantBits());
                    data.writeLong(uuid.getLeastSignificantBits());
                    break;
                case DEPLOY:
                    data.writeByte(controllerSlot);
                    data.writeByte(droneSlot);
                    data.writeInt(droneItemId);
                    data.writeBoolean(uuid != null);
                    if (uuid != null) {
                        data.writeLong(uuid.getMostSignificantBits());
                        data.writeLong(uuid.getLeastSignificantBits());
                    }
                    break;
                case END:
                    data.writeLong(token);
                    break;
                case HEARTBEAT:
                    data.writeLong(token);
                    data.writeFloat(yaw);
                    data.writeFloat(pitch);
                    break;
                case INPUT:
                    data.writeLong(token);
                    data.writeByte(input.length);
                    data.write(input);
                    break;
                default:
                    throw new IllegalArgumentException("Unknown remote vehicle request");
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
