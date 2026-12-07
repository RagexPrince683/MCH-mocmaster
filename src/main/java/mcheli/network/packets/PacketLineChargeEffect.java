package mcheli.network.packets;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import java.util.List;
import mcheli.MCH_MOD;
import mcheli.network.PacketBase;
import mcheli.particles.MCH_LineChargeEffects;
import mcheli.weapon.MCH_EntityLineCharge;
import mcheli.weapon.MCH_WeaponInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public final class PacketLineChargeEffect extends PacketBase {
    public static final double VIEW_DISTANCE = 200.0D;
    private int chargeId;
    private double[] positions;
    private float fireballSize;
    private float smokeSize;
    private int smokeDensity;

    public PacketLineChargeEffect() {}

    public PacketLineChargeEffect(int chargeId, List<Vec3> sections, MCH_WeaponInfo info) {
        this.chargeId = chargeId;
        this.positions = new double[sections.size() * 3];
        for (int i = 0; i < sections.size(); ++i) {
            Vec3 point = sections.get(i);
            positions[i * 3] = point.xCoord;
            positions[i * 3 + 1] = point.yCoord;
            positions[i * 3 + 2] = point.zCoord;
        }
        this.fireballSize = info.lineChargeFireballSize;
        this.smokeSize = info.lineChargeSmokeSize;
        this.smokeDensity = info.lineChargeSmokeDensity;
    }

    @Override
    public void encodeInto(ChannelHandlerContext ctx, ByteBuf data) {
        data.writeInt(chargeId).writeByte(positions.length / 3).writeFloat(fireballSize).writeFloat(smokeSize).writeByte(smokeDensity);
        for (double coordinate : positions) data.writeDouble(coordinate);
    }

    @Override
    public void decodeInto(ChannelHandlerContext ctx, ByteBuf data) {
        chargeId = data.readInt();
        int count = data.readUnsignedByte();
        fireballSize = data.readFloat();
        smokeSize = data.readFloat();
        smokeDensity = data.readUnsignedByte();
        if (count <= 0 || count > 64 || data.readableBytes() != count * 3 * Double.BYTES
                || !(fireballSize >= 5.0F && fireballSize <= 14.0F) || !(smokeSize >= 6.0F && smokeSize <= 18.0F)
                || smokeDensity > 4) {
            throw new IllegalArgumentException("Invalid line charge effect");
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
            if (player.worldObj != world) return;
            Entity charge = world.getEntityByID(chargeId);
            if (charge instanceof MCH_EntityLineCharge) charge.setDead();
            MCH_LineChargeEffects.spawn(world, chargeId, positions, fireballSize, smokeSize, smokeDensity);
        });
    }
}
