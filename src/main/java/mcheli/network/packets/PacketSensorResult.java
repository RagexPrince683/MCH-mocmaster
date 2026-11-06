package mcheli.network.packets;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import mcheli.MCH_MOD;
import mcheli.network.PacketBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

/** One selected target, delivered only to the operating player. */
public class PacketSensorResult extends PacketBase {
    public int action, serial, dimension, targetId, count, countMax, quality;
    public double x, y, z, range;
    public float elevation = Float.NaN;
    public java.util.UUID targetUuid;
    public PacketSensorResult() {}
    public void encodeInto(ChannelHandlerContext ctx, ByteBuf out) {
        out.writeByte(action); out.writeInt(serial); out.writeInt(dimension); out.writeInt(targetId);
        out.writeInt(count); out.writeInt(countMax); out.writeByte(quality);
        out.writeDouble(x); out.writeDouble(y); out.writeDouble(z); out.writeDouble(range); out.writeFloat(elevation);
        if(targetUuid != null) { out.writeLong(targetUuid.getMostSignificantBits()); out.writeLong(targetUuid.getLeastSignificantBits()); }
    }
    public void decodeInto(ChannelHandlerContext ctx, ByteBuf in) {
        action = in.readUnsignedByte(); serial = in.readInt(); dimension = in.readInt(); targetId = in.readInt();
        count = in.readInt(); countMax = in.readInt(); quality = in.readUnsignedByte();
        x = in.readDouble(); y = in.readDouble(); z = in.readDouble(); range = in.readDouble(); elevation = in.readFloat();
        if(in.readableBytes() >= 16) targetUuid = new java.util.UUID(in.readLong(), in.readLong());
    }
    public void handleServerSide(EntityPlayerMP player) {}
    public void handleClientSide(final EntityPlayer player) {
        MCH_MOD.proxy.scheduleClientTask(new Runnable() {
            public void run() { mcheli.weapon.MCH_TargetingClient.accept(player, PacketSensorResult.this); }
        });
    }
}
