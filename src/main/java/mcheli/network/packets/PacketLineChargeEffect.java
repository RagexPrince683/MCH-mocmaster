package mcheli.network.packets;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import java.util.List;
import mcheli.MCH_MOD;
import mcheli.network.PacketBase;
import mcheli.weapon.MCH_EntityLineCharge;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public final class PacketLineChargeEffect extends PacketBase {
    private int chargeId;
    private double[] positions;
    private float strength;

    public PacketLineChargeEffect() {}

    public PacketLineChargeEffect(int chargeId, List<Vec3> sections, float strength) {
        this.chargeId = chargeId;
        this.positions = new double[sections.size() * 3];
        for (int i = 0; i < sections.size(); ++i) {
            Vec3 point = sections.get(i);
            positions[i * 3] = point.xCoord;
            positions[i * 3 + 1] = point.yCoord;
            positions[i * 3 + 2] = point.zCoord;
        }
        this.strength = strength;
    }

    @Override
    public void encodeInto(ChannelHandlerContext ctx, ByteBuf data) {
        data.writeInt(chargeId).writeByte(positions.length / 3).writeFloat(strength);
        for (double coordinate : positions) data.writeDouble(coordinate);
    }

    @Override
    public void decodeInto(ChannelHandlerContext ctx, ByteBuf data) {
        chargeId = data.readInt();
        int count = data.readUnsignedByte();
        strength = data.readFloat();
        if (count <= 0 || count > 64 || data.readableBytes() != count * 3 * Double.BYTES) {
            throw new IllegalArgumentException("Invalid line charge effect length");
        }
        positions = new double[count * 3];
        for (int i = 0; i < positions.length; ++i) positions[i] = data.readDouble();
    }

    @Override
    public void handleServerSide(EntityPlayerMP player) {}

    @Override
    public void handleClientSide(EntityPlayer player) {
        if (player == null) return;
        World world = player.worldObj;
        MCH_MOD.proxy.scheduleClientTask(() -> {
            if (player.worldObj != world || player.isDead) return;
            Entity charge = world.getEntityByID(chargeId);
            if (charge instanceof MCH_EntityLineCharge) charge.setDead();
            for (int i = 0; i < positions.length; i += 3) {
                double x = positions[i];
                double y = positions[i + 1];
                double z = positions[i + 2];
                if (player.getDistanceSq(x, y, z) <= 40000.0D) {
                    world.spawnParticle("largeexplode", x, y, z, 0.4D + strength * 0.06D, 0.0D, 0.0D);
                    world.spawnParticle("largesmoke", x, y + 0.15D, z, 0.0D, 0.08D, 0.0D);
                }
            }
        });
    }
}
