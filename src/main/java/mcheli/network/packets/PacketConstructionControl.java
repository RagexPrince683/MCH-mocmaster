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
    public static final int FULL_INPUT = 127;
    private static final int MAX_PENDING_PLAYERS = 256;
    private static final long MAILBOX_LIFETIME_NS = 2_000_000_000L;
    private static final Map<EntityPlayerMP, PacketConstructionControl> PENDING = new WeakHashMap<>();

    private int tankId, joint, direction, action;
    private byte[] motion;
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

    public PacketConstructionControl(int tankId, byte[] motion, int action, long remoteToken) {
        this.tankId = tankId;
        this.motion = motion.clone();
        this.action = action;
        this.remoteToken = remoteToken;
    }

    @Override
    public void encodeInto(ChannelHandlerContext context, ByteBuf data) {
        data.writeInt(tankId);
        if (motion == null) {
            data.writeByte(joint).writeByte(direction).writeByte(action);
        } else {
            data.writeByte(action).writeBytes(motion);
        }
        if (remoteToken != 0L) data.writeLong(remoteToken);
    }

    @Override
    public void decodeInto(ChannelHandlerContext context, ByteBuf data) {
        valid = false;
        motion = null;
        remoteToken = 0L;
        int size = data.readableBytes();
        if (size == 7 || size == 15) {
            tankId = data.readInt();
            joint = data.readUnsignedByte();
            direction = data.readByte();
            action = data.readUnsignedByte();
            if (size == 15) remoteToken = data.readLong();
            valid = joint < MCH_ConstructionDefinition.MAX_JOINTS && direction >= -1 && direction <= 1;
        } else if (size == 5 + MCH_ConstructionDefinition.MAX_JOINTS
                || size == 13 + MCH_ConstructionDefinition.MAX_JOINTS) {
            tankId = data.readInt();
            action = data.readUnsignedByte();
            motion = new byte[MCH_ConstructionDefinition.MAX_JOINTS];
            data.readBytes(motion);
            if (size == 13 + MCH_ConstructionDefinition.MAX_JOINTS) remoteToken = data.readLong();
            for (byte input : motion) if (input < -FULL_INPUT) return;
            valid = true;
        }
        valid &= action <= MCH_ConstructionEquipment.TRANSPORT;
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

    /** Resolves the work target from the server-side seat, weapon and chain state. */
    public static void poll(MCH_EntityTank tank) {
        if (!(tank.getControlOperator() instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP)tank.getControlOperator();
        PacketConstructionControl input;
        synchronized (PENDING) {
            input = PENDING.remove(player);
        }
        if (input == null || input.receivedWorld != tank.worldObj
                || System.nanoTime() - input.receivedAt >= MAILBOX_LIFETIME_NS) return;
        MCH_EntityTank target = tank.getConstructionControlTarget(player);
        if (input.tankId != target.getEntityId()) return;
        if (input.remoteToken != 0L ? MCH_RemoteControl.validateInput(player, input.remoteToken) != tank
                : player.ridingEntity != tank) return;
        MCH_ConstructionEquipment equipment = target.getConstructionEquipment();
        if (equipment == null) return;
        if (input.motion == null) {
            equipment.acceptInput(target, player, input.joint, input.direction, input.action);
        } else {
            equipment.acceptInput(target, player, input.motion, input.action);
        }
    }

    @Override
    public void handleClientSide(EntityPlayer player) {}
}
