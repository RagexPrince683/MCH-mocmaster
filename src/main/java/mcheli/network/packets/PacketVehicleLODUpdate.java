package mcheli.network.packets;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import mcheli.MCH_MOD;
import mcheli.network.PacketBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

/** Ordered, bounded deltas. A heartbeat renews membership without resending static poses. */
public final class PacketVehicleLODUpdate extends PacketBase {
    public transient net.minecraft.network.INetHandler connection;
    public long sequence;
    public boolean reset;
    public List<UUID> removed = Collections.emptyList();
    public PacketVehicleLODSnapshot snapshot = new PacketVehicleLODSnapshot();

    @Override
    public void encodeInto(ChannelHandlerContext ctx, ByteBuf data) {
        data.writeLong(sequence);
        data.writeBoolean(reset);
        if (removed.size() > 512) throw new IllegalArgumentException("Too many LOD removals");
        data.writeShort(removed.size());
        for (UUID id : removed) { data.writeLong(id.getMostSignificantBits()); data.writeLong(id.getLeastSignificantBits()); }
        snapshot.encodeInto(ctx, data);
        for (PacketVehicleLODSnapshot.Entry entry : snapshot.entries) {
            data.writeBoolean(entry.destroyed); data.writeShort(entry.updateTicks);
        }
        // Keep legacy snapshots and deltas with intact panels in their original layout.
        int openPanelEntries = 0;
        int detachedEntries = 0;
        int attachedEntries = 0;
        for (PacketVehicleLODSnapshot.Entry entry : snapshot.entries) {
            if (entry.openBlowoutPanels != 0L) ++openPanelEntries;
            if (entry.detachedTurret != null) ++detachedEntries;
            if (entry.militaryAttachment != 0) ++attachedEntries;
        }
        if (openPanelEntries > 0 || detachedEntries > 0 || attachedEntries > 0) {
            data.writeShort(openPanelEntries);
            for (int i = 0; i < snapshot.entries.size(); ++i) {
                long mask = snapshot.entries.get(i).openBlowoutPanels;
                if (mask != 0L) data.writeShort(i).writeLong(mask);
            }
        }
        if (detachedEntries > 0 || attachedEntries > 0) {
            data.writeShort(detachedEntries);
            for (int i = 0; i < snapshot.entries.size(); ++i) {
                mcheli.tank.MCH_PacketTurretPop pose = snapshot.entries.get(i).detachedTurret;
                if (pose == null) continue;
                data.writeShort(i);
                pose.writeLodPose(data);
            }
        }
        if (attachedEntries > 0) {
            data.writeShort(attachedEntries);
            for (int i = 0; i < snapshot.entries.size(); ++i) {
                int attachment = snapshot.entries.get(i).militaryAttachment;
                if(attachment != 0) data.writeShort(i).writeByte(attachment);
            }
        }
    }

    @Override
    public void decodeInto(ChannelHandlerContext ctx, ByteBuf data) {
        sequence = data.readLong();
        reset = data.readBoolean();
        int count = data.readUnsignedShort();
        if (count > 512) throw new IllegalArgumentException("Too many LOD removals");
        removed = new ArrayList<UUID>(count);
        for (int i = 0; i < count; ++i) removed.add(new UUID(data.readLong(), data.readLong()));
        snapshot.decodeInto(ctx, data);
        for (PacketVehicleLODSnapshot.Entry entry : snapshot.entries) {
            entry.destroyed = data.readBoolean();
            entry.updateTicks = Math.max(2, Math.min(160, data.readUnsignedShort()));
        }
        if (data.isReadable()) {
            int openPanelEntries = data.readUnsignedShort();
            if (openPanelEntries > snapshot.entries.size()) throw new IllegalArgumentException("Invalid LOD blowout panel count");
            for (int i = 0; i < openPanelEntries; ++i) {
                int index = data.readUnsignedShort();
                if (index >= snapshot.entries.size()) throw new IllegalArgumentException("Invalid LOD blowout panel index");
                snapshot.entries.get(index).openBlowoutPanels = data.readLong();
            }
        }
        if (data.isReadable()) {
            int detachedEntries = data.readUnsignedShort();
            if (detachedEntries > snapshot.entries.size()) throw new IllegalArgumentException("Invalid LOD detached turret count");
            for (int i = 0; i < detachedEntries; ++i) {
                int index = data.readUnsignedShort();
                if (index >= snapshot.entries.size()) throw new IllegalArgumentException("Invalid LOD detached turret index");
                snapshot.entries.get(index).detachedTurret = mcheli.tank.MCH_PacketTurretPop.readLodPose(data);
            }
        }
        if (data.isReadable()) {
            int attachedEntries = data.readUnsignedShort();
            if (attachedEntries > snapshot.entries.size()) throw new IllegalArgumentException("Invalid LOD attachment count");
            for (int i = 0; i < attachedEntries; ++i) {
                int index = data.readUnsignedShort();
                int attachment = data.readUnsignedByte();
                if (index >= snapshot.entries.size() || attachment > 3) throw new IllegalArgumentException("Invalid LOD attachment");
                snapshot.entries.get(index).militaryAttachment = attachment;
            }
        }
    }


    private static final Object DELIVERY_LOCK = new Object();
    private static Delivery pendingDelivery;
    private static boolean deliveryScheduled;

    /** At most one client task is queued; newer poses replace queued poses by identity. */
    @Override
    public void handleClientSide(final EntityPlayer player) {
        if (player == null) return;
        synchronized (DELIVERY_LOCK) {
            if (pendingDelivery == null || pendingDelivery.player != player
                || pendingDelivery.world != player.worldObj || pendingDelivery.connection != connection) {
                pendingDelivery = new Delivery(player, connection);
            }
            pendingDelivery.updates.add(this);
            if (deliveryScheduled) return;
            deliveryScheduled = true;
        }
        MCH_MOD.proxy.scheduleClientTask(new Runnable() {
            @Override public void run() {
                Delivery delivery;
                synchronized (DELIVERY_LOCK) {
                    delivery = pendingDelivery;
                    pendingDelivery = null;
                    deliveryScheduled = false;
                }
                if (delivery != null && MCH_MOD.proxy.getClientPlayer() == delivery.player
                    && delivery.player.worldObj == delivery.world) {
                    PacketVehicleLODUpdate packet = delivery.updates.drain();
                    packet.connection = delivery.connection;
                    MCH_MOD.proxy.updateVehicleLODDelta(packet);
                }
            }
        });
    }

    private static final class Delivery {
        final EntityPlayer player;
        final net.minecraft.world.World world;
        final net.minecraft.network.INetHandler connection;
        final Accumulator updates = new Accumulator();
        Delivery(EntityPlayer player, net.minecraft.network.INetHandler connection) {
            this.player = player; this.world = player.worldObj; this.connection = connection;
        }
    }

    /** Pure bounded inbox. A pathological membership churn overflow resets instead of retaining stale records. */
    static final class Accumulator {
        private long sequence = Long.MIN_VALUE;
        private int dimension = Integer.MIN_VALUE;
        private boolean reset;
        private final java.util.LinkedHashMap<UUID, PacketVehicleLODSnapshot.Entry> entries =
            new java.util.LinkedHashMap<UUID, PacketVehicleLODSnapshot.Entry>();
        private final java.util.Set<UUID> removed = new java.util.LinkedHashSet<UUID>();

        void add(PacketVehicleLODUpdate packet) {
            if (packet.sequence <= sequence) return;
            if (packet.reset || (dimension != Integer.MIN_VALUE && dimension != packet.snapshot.dimension)) {
                entries.clear(); removed.clear(); reset = true;
            }
            sequence = packet.sequence; dimension = packet.snapshot.dimension;
            for (UUID id : packet.removed) { entries.remove(id); removed.add(id); }
            for (PacketVehicleLODSnapshot.Entry entry : packet.snapshot.entries) {
                removed.remove(entry.uuid); entries.put(entry.uuid, entry);
            }
            if (removed.size() > 512 || entries.size() > 512) {
                reset = true; removed.clear();
                while (entries.size() > 512) entries.remove(entries.keySet().iterator().next());
            }
        }

        PacketVehicleLODUpdate drain() {
            PacketVehicleLODUpdate packet = new PacketVehicleLODUpdate();
            packet.sequence = sequence; packet.reset = reset;
            packet.removed = new ArrayList<UUID>(removed);
            packet.snapshot = new PacketVehicleLODSnapshot(dimension,
                new ArrayList<PacketVehicleLODSnapshot.Entry>(entries.values()));
            return packet;
        }
    }
    @Override public void handleServerSide(EntityPlayerMP player) { }
}
