package mcheli.network.packets;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import java.util.Map;
import java.util.WeakHashMap;
import mcheli.network.PacketBase;
import mcheli.tank.MCH_ConstructionDefinition;
import mcheli.tank.MCH_ConstructionEquipment;
import mcheli.tank.MCH_EntityTank;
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
    private World receivedWorld;
    private long receivedAt;

    public PacketConstructionControl() {}

    public PacketConstructionControl(int tankId, int joint, int direction, int action) {
        this.tankId = tankId;
        this.joint = joint;
        this.direction = direction;
        this.action = action;
    }

    public PacketConstructionControl(int tankId, byte[] motion, int action) {
        this.tankId = tankId;
        this.motion = motion.clone();
        this.action = action;
    }

    @Override
    public void encodeInto(ChannelHandlerContext context, ByteBuf data) {
        data.writeInt(tankId);
        if (motion == null) {
            data.writeByte(joint).writeByte(direction).writeByte(action);
        } else {
            data.writeByte(action).writeBytes(motion);
        }
    }

    @Override
    public void decodeInto(ChannelHandlerContext context, ByteBuf data) {
        valid = false;
        motion = null;
        int size = data.readableBytes();
        if (size == 7) {
            tankId = data.readInt();
            joint = data.readUnsignedByte();
            direction = data.readByte();
            action = data.readUnsignedByte();
            valid = joint < MCH_ConstructionDefinition.MAX_JOINTS && direction >= -1 && direction <= 1;
        } else if (size == 5 + MCH_ConstructionDefinition.MAX_JOINTS) {
            tankId = data.readInt();
            action = data.readUnsignedByte();
            motion = new byte[MCH_ConstructionDefinition.MAX_JOINTS];
            data.readBytes(motion);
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

    /** Called once per equipped tank tick on the server thread. */
    public static void poll(MCH_EntityTank tank, MCH_ConstructionEquipment equipment) {
        if (!(tank.getRiddenByEntity() instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP)tank.getRiddenByEntity();
        PacketConstructionControl input;
        synchronized (PENDING) {
            input = PENDING.remove(player);
        }
        if (input == null || input.tankId != tank.getEntityId() || input.receivedWorld != tank.worldObj
                || System.nanoTime() - input.receivedAt >= MAILBOX_LIFETIME_NS) return;
        if (input.motion == null) {
            equipment.acceptInput(tank, player, input.joint, input.direction, input.action);
        } else {
            equipment.acceptInput(tank, player, input.motion, input.action);
        }
    }

    @Override
    public void handleClientSide(EntityPlayer player) {}
}
