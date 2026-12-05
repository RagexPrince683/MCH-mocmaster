package mcheli.network.packets;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import java.util.Map;
import java.util.WeakHashMap;
import mcheli.network.PacketBase;
import mcheli.tank.MCH_ConstructionDefinition;
import mcheli.tank.MCH_ConstructionEquipment;
import mcheli.tank.MCH_EntityTank;
import mcheli.uav.MCH_RemoteControl;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

/** Carries operator input only. The mounted tank and all work coordinates are resolved server-side. */
public final class PacketConstructionControl extends PacketBase {
    private static final int MAX_PENDING_PLAYERS = 256;
    private static final long MAILBOX_LIFETIME_NS = 2_000_000_000L;
    private static final Map<EntityPlayerMP, PacketConstructionControl> PENDING = new WeakHashMap<>();

    private int tankId, joint, direction, action;
    private boolean valid;
    private long remoteToken;
    private World receivedWorld;
    private long receivedAt;

    public PacketConstructionControl() {}

    public PacketConstructionControl(int tankId, int joint, int direction, int action) {
        this(tankId, joint, direction, action, 0L);
    }

    public PacketConstructionControl(int tankId, int joint, int direction, int action, long remoteToken) {
        this.tankId = tankId;
        this.joint = joint;
        this.direction = direction;
        this.action = action;
        this.remoteToken = remoteToken;
    }

    @Override
    public void encodeInto(ChannelHandlerContext context, ByteBuf data) {
        data.writeInt(tankId).writeByte(joint).writeByte(direction).writeByte(action);
        if (remoteToken != 0L) data.writeLong(remoteToken);
    }

    @Override
    public void decodeInto(ChannelHandlerContext context, ByteBuf data) {
        int length = data.readableBytes();
        if (length != 7 && length != 15) return;
        tankId = data.readInt();
        joint = data.readUnsignedByte();
        direction = data.readByte();
        action = data.readUnsignedByte();
        if (length == 15) remoteToken = data.readLong();
        valid = joint < MCH_ConstructionDefinition.MAX_JOINTS && direction >= -1 && direction <= 1
                && action <= MCH_ConstructionEquipment.TRANSPORT;
    }

    @Override
    public void handleServerSide(EntityPlayerMP player) {
        if (!valid || player == null) return;
        receivedWorld = player.worldObj;
        receivedAt = System.nanoTime();
        synchronized (PENDING) {
            if (PENDING.size() >= MAX_PENDING_PLAYERS && !PENDING.containsKey(player)) {
                PENDING.values().removeIf(input -> receivedAt - input.receivedAt >= MAILBOX_LIFETIME_NS);
                if (PENDING.size() >= MAX_PENDING_PLAYERS) return;
            }
            PENDING.put(player, this);
        }
    }

    /** Called once per equipped tank tick on the server thread. */
    public static void poll(MCH_EntityTank tank, MCH_ConstructionEquipment equipment) {
        if (!(tank.getControlOperator() instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP)tank.getControlOperator();
        PacketConstructionControl input;
        synchronized (PENDING) {
            input = PENDING.remove(player);
        }
        if (input == null || input.tankId != tank.getEntityId() || input.receivedWorld != tank.worldObj
                || System.nanoTime() - input.receivedAt >= MAILBOX_LIFETIME_NS) return;
        if (input.remoteToken != 0L ? MCH_RemoteControl.validateInput(player, input.remoteToken) != tank
                : player.ridingEntity != tank) return;
        equipment.acceptInput(tank, player, input.joint, input.direction, input.action);
    }

    @Override
    public void handleClientSide(EntityPlayer player) {}
}
