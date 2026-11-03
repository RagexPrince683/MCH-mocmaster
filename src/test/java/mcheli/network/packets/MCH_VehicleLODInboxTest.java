package mcheli.network.packets;

import java.util.Collections;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public class MCH_VehicleLODInboxTest {
    private static PacketVehicleLODUpdate update(long sequence, UUID id, double x) {
        PacketVehicleLODSnapshot.Entry entry = new PacketVehicleLODSnapshot.Entry();
        entry.uuid = id; entry.x = x; entry.typeName = "ah-64";
        PacketVehicleLODUpdate packet = new PacketVehicleLODUpdate();
        packet.sequence = sequence;
        packet.snapshot = new PacketVehicleLODSnapshot(0, Collections.singletonList(entry));
        return packet;
    }

    @Test public void coalescesLatestPoseAndRemovalsWithoutLosingReset() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        PacketVehicleLODUpdate.Accumulator inbox = new PacketVehicleLODUpdate.Accumulator();
        PacketVehicleLODUpdate first = update(1, a, 10); first.reset = true;
        inbox.add(first); inbox.add(update(2, a, 20)); inbox.add(update(3, b, 30));
        PacketVehicleLODUpdate remove = new PacketVehicleLODUpdate(); remove.sequence = 4;
        remove.removed = Collections.singletonList(a); inbox.add(remove);
        PacketVehicleLODUpdate result = inbox.drain();
        assertTrue(result.reset); assertEquals(4L, result.sequence);
        assertEquals(Collections.singletonList(a), result.removed);
        assertEquals(1, result.snapshot.entries.size());
        assertEquals(b, result.snapshot.entries.get(0).uuid);
        assertEquals(30.0D, result.snapshot.entries.get(0).x, 0.0D);
    }

    @Test public void dimensionResetAndSequenceRejectReplacedPendingState() {
        UUID id = UUID.randomUUID();
        PacketVehicleLODUpdate.Accumulator inbox = new PacketVehicleLODUpdate.Accumulator();
        inbox.add(update(1, UUID.randomUUID(), 1));
        PacketVehicleLODUpdate next = update(3, id, 30); next.snapshot.dimension = -1;
        inbox.add(next); inbox.add(update(2, UUID.randomUUID(), 2));
        PacketVehicleLODUpdate result = inbox.drain();
        assertTrue(result.reset); assertEquals(-1, result.snapshot.dimension);
        assertEquals(1, result.snapshot.entries.size()); assertEquals(id, result.snapshot.entries.get(0).uuid);
    }

    @Test public void stalledClientInboxIsBoundedAndOverflowsByResettingMembership() {
        PacketVehicleLODUpdate.Accumulator inbox = new PacketVehicleLODUpdate.Accumulator();
        UUID same = UUID.randomUUID();
        for (int i = 1; i <= 10000; ++i) inbox.add(update(i, same, i));
        PacketVehicleLODUpdate coalesced = inbox.drain();
        assertEquals(1, coalesced.snapshot.entries.size());
        assertEquals(10000.0D, coalesced.snapshot.entries.get(0).x, 0.0D);
        for (int i = 10001; i <= 11026; ++i) {
            PacketVehicleLODUpdate remove = new PacketVehicleLODUpdate(); remove.sequence = i;
            remove.removed = Collections.singletonList(UUID.randomUUID()); inbox.add(remove);
        }
        for (int i = 11027; i <= 12052; ++i) inbox.add(update(i, UUID.randomUUID(), i));
        PacketVehicleLODUpdate bounded = inbox.drain();
        assertTrue(bounded.reset); assertTrue(bounded.removed.size() <= 512);
        assertTrue(bounded.snapshot.entries.size() <= 512);
    }
}
