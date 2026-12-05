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
    private static final int MAX_PENDING_PLAYERS = 256;
    private static final long MAILBOX_LIFETIME_NS = 2_000_000_000L;
    private static final Map<EntityPlayerMP, PacketConstructionControl> PENDING = new WeakHashMap<>();

    private int tankId, joint, direction, action;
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

    @Override
    public void encodeInto(ChannelHandlerContext context, ByteBuf data) {
        data.writeInt(tankId).writeByte(joint).writeByte(direction).writeByte(action);
    }

    @Override
    public void decodeInto(ChannelHandlerContext context, ByteBuf data) {
        if (data.readableBytes() != 7) return;
        tankId = data.readInt();
        joint = data.readUnsignedByte();
        direction = data.readByte();
        action = data.readUnsignedByte();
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

    /** Resolves the work target from the server-side seat, weapon and chain state. */
    public static void poll(MCH_EntityTank tank) {
        if (!(tank.getRiddenByEntity() instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP)tank.getRiddenByEntity();
        PacketConstructionControl input;
        synchronized (PENDING) {
            input = PENDING.remove(player);
        }
        if (input == null || input.receivedWorld != tank.worldObj
                || System.nanoTime() - input.receivedAt >= MAILBOX_LIFETIME_NS) return;
        MCH_EntityTank target = tank.getConstructionControlTarget(player);
        if (input.tankId != target.getEntityId()) return;
        MCH_ConstructionEquipment equipment = target.getConstructionEquipment();
        if (equipment != null) equipment.acceptInput(target, player, input.joint, input.direction, input.action);
    }

    @Override
    public void handleClientSide(EntityPlayer player) {}
}
