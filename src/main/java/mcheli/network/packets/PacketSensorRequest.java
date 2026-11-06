package mcheli.network.packets;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import mcheli.network.PacketBase;
import mcheli.weapon.MCH_TargetingServer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

/** Requests a sensor operation, never an entity lock or a trusted world-space origin. */
public class PacketSensorRequest extends PacketBase {
    public int action, serial;
    public boolean estimatedPosition;
    public double x, y, z;
    public java.util.UUID targetUuid;
    public PacketSensorRequest() {}
    public PacketSensorRequest(int action, int serial) { this.action = action; this.serial = serial; }
    public void encodeInto(ChannelHandlerContext ctx, ByteBuf out) {
        out.writeByte(action); out.writeInt(serial); out.writeBoolean(estimatedPosition);
        if(estimatedPosition) { out.writeDouble(x); out.writeDouble(y); out.writeDouble(z); }
        if(action == MCH_TargetingServer.LOCK && targetUuid != null) {
            out.writeLong(targetUuid.getMostSignificantBits()); out.writeLong(targetUuid.getLeastSignificantBits());
        }
    }
    public void decodeInto(ChannelHandlerContext ctx, ByteBuf in) {
        action = in.readUnsignedByte(); serial = in.readInt(); estimatedPosition = in.readBoolean();
        if(estimatedPosition) { x = in.readDouble(); y = in.readDouble(); z = in.readDouble(); }
        if(action == MCH_TargetingServer.LOCK && in.readableBytes() >= 16) targetUuid = new java.util.UUID(in.readLong(), in.readLong());
    }
    public void handleServerSide(EntityPlayerMP player) { MCH_TargetingServer.enqueue(player, this); }
    public void handleClientSide(EntityPlayer player) {}
}
