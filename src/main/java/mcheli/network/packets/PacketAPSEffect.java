package mcheli.network.packets;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import mcheli.MCH_MOD;
import mcheli.network.PacketBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

public class PacketAPSEffect extends PacketBase {
    private double x, y, z;
    public PacketAPSEffect() {}
    public PacketAPSEffect(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
    public void encodeInto(ChannelHandlerContext ctx, ByteBuf data) { data.writeDouble(x); data.writeDouble(y); data.writeDouble(z); }
    public void decodeInto(ChannelHandlerContext ctx, ByteBuf data) { x = data.readDouble(); y = data.readDouble(); z = data.readDouble(); }
    public void handleServerSide(EntityPlayerMP player) {}
    public void handleClientSide(EntityPlayer player) {
        if (player == null) return;
        World world = player.worldObj;
        MCH_MOD.proxy.scheduleClientTask(() -> {
            if (MCH_MOD.proxy.getClientPlayer() != player || player.worldObj != world) return;
            for (int i = 0; i < 10; ++i) world.spawnParticle("smoke", x, y, z,
                    (world.rand.nextDouble() - 0.5D) * 0.15D,
                    (world.rand.nextDouble() - 0.5D) * 0.15D,
                    (world.rand.nextDouble() - 0.5D) * 0.15D);
        });
    }
}
