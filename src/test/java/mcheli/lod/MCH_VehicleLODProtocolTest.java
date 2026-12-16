package mcheli.lod;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;
import mcheli.network.packets.PacketVehicleLODSnapshot;
import mcheli.network.packets.PacketVehicleLODUpdate;
import org.junit.Test;
import static org.junit.Assert.*;

public class MCH_VehicleLODProtocolTest {
    @Test public void discoversWatchedButUntrackedAndNeverSeenVehicles() {
        assertTrue(MCH_VehicleLODVisibility.shouldSendSnapshot(true, 350.0D * 350.0D, 2048.0D));
        assertTrue(MCH_VehicleLODVisibility.shouldSendSnapshot(false, 1800.0D * 1800.0D, 2048.0D));
        assertFalse(MCH_VehicleLODVisibility.shouldSendSnapshot(false, 2048.0D * 2048.0D, 2048.0D));
        assertFalse(MCH_VehicleLODVisibility.shouldSendSnapshot(false, Double.NaN, 2048.0D));
        assertFalse(MCH_VehicleLODVisibility.insideHardRange(1.0D, 2048.0D, 1.0D, 2048.0D));
    }

    @Test public void deltaRoundTripPreservesIdentityRemovalAndVisualPose() {
        PacketVehicleLODSnapshot.Entry entry = new PacketVehicleLODSnapshot.Entry();
        entry.uuid = UUID.randomUUID(); entry.entityId = 71; entry.commonUniqueId = "persistent-vehicle";
        entry.dimension = -1; entry.category = 3; entry.typeName = "test_tank"; entry.textureName = "winter";
        entry.x = 30000000.125D; entry.y = 180.0D; entry.z = -1234.5D;
        entry.yaw = 179.0F; entry.pitch = -15.0F; entry.roll = 23.0F; entry.destroyed = true;
        entry.weaponPoses = new PacketVehicleLODSnapshot.WeaponPose[]{new PacketVehicleLODSnapshot.WeaponPose()};
        entry.weaponPoses[0].yaw = 45.0F;
        PacketVehicleLODUpdate packet = new PacketVehicleLODUpdate();
        packet.sequence = 1234567890123L; packet.reset = true;
        packet.removed = Arrays.asList(UUID.randomUUID(), UUID.randomUUID());
        packet.snapshot = new PacketVehicleLODSnapshot(-1, Collections.singletonList(entry.withUpdateTicks(20)));
        ByteBuf data = Unpooled.buffer();
        try {
            packet.encodeInto(null, data);
            PacketVehicleLODUpdate decoded = new PacketVehicleLODUpdate(); decoded.decodeInto(null, data);
            assertEquals(0, data.readableBytes()); assertEquals(packet.sequence, decoded.sequence);
            assertTrue(decoded.reset); assertEquals(packet.removed, decoded.removed);
            PacketVehicleLODSnapshot.Entry actual = decoded.snapshot.entries.get(0);
            assertEquals(entry.uuid, actual.uuid); assertEquals(entry.commonUniqueId, actual.commonUniqueId);
            assertEquals(-1, actual.dimension); assertEquals(entry.x, actual.x, 0.0D); assertEquals(entry.roll, actual.roll, 0.0F);
            assertEquals(20, actual.updateTicks); assertEquals(5, entry.updateTicks); assertTrue(actual.destroyed);
            assertEquals(45.0F, actual.weaponPoses[0].yaw, 0.0F);
        } finally { data.release(); }
    }

    @Test public void heartbeatHasNoVehiclePosePayload() {
        PacketVehicleLODUpdate packet = new PacketVehicleLODUpdate();
        ByteBuf data = Unpooled.buffer();
        try { packet.encodeInto(null, data); assertEquals(17, data.readableBytes()); }
        finally { data.release(); }
    }

    @Test public void deltaPreservesOpenedPanelsIndependentlyOfOtherVehicles() {
        PacketVehicleLODSnapshot.Entry intact = new PacketVehicleLODSnapshot.Entry();
        intact.uuid = UUID.randomUUID();
        intact.typeName = intact.textureName = "test_tank";
        PacketVehicleLODSnapshot.Entry vented = intact.withUpdateTicks(10);
        vented.uuid = UUID.randomUUID();
        vented.openBlowoutPanels = Long.MIN_VALUE | 2L;
        PacketVehicleLODUpdate packet = new PacketVehicleLODUpdate();
        packet.snapshot = new PacketVehicleLODSnapshot(0, Arrays.asList(intact, vented));
        ByteBuf data = Unpooled.buffer();
        try {
            packet.encodeInto(null, data);
            PacketVehicleLODUpdate decoded = new PacketVehicleLODUpdate();
            decoded.decodeInto(null, data);
            assertEquals(0, data.readableBytes());
            assertEquals(0L, decoded.snapshot.entries.get(0).openBlowoutPanels);
            assertEquals(vented.openBlowoutPanels, decoded.snapshot.entries.get(1).openBlowoutPanels);
        } finally { data.release(); }
    }

    @Test(expected = IllegalArgumentException.class) public void rejectsUnboundedRemovalCount() {
        ByteBuf data = Unpooled.buffer();
        try { data.writeLong(1L).writeBoolean(false).writeShort(513); new PacketVehicleLODUpdate().decodeInto(null, data); }
        finally { data.release(); }
    }
    @Test public void largestLegalRecordAndRemovalBatchFitsTransportBudget() {
        PacketVehicleLODSnapshot.Entry entry = new PacketVehicleLODSnapshot.Entry();
        entry.uuid = UUID.randomUUID();
        char[] chars = new char[128]; Arrays.fill(chars, 'x'); String text = new String(chars);
        entry.typeName = entry.textureName = entry.commonUniqueId = text;
        java.util.ArrayList<String> parts = new java.util.ArrayList<String>();
        char[] partChars = new char[42]; Arrays.fill(partChars, '\u4e00'); String partBase = new String(partChars);
        for (int i = 0; i < 64; ++i) parts.add(partBase + String.format("%02d", i));
        entry.paintDesign = new mcheli.aircraft.MCH_VehiclePaint.Design(0x123456, 255, parts, partBase + "cc");
        assertEquals(64, entry.paintDesign.parts.size());
        entry.weaponPoses = new PacketVehicleLODSnapshot.WeaponPose[64];
        for (int i = 0; i < 64; ++i) entry.weaponPoses[i] = new PacketVehicleLODSnapshot.WeaponPose();
        entry.turretParts = new PacketVehicleLODSnapshot.TurretPartPose[128];
        for (int i = 0; i < 128; ++i) entry.turretParts[i] = new PacketVehicleLODSnapshot.TurretPartPose();
        PacketVehicleLODUpdate packet = new PacketVehicleLODUpdate();
        packet.snapshot = new PacketVehicleLODSnapshot(0, Collections.singletonList(entry));
        packet.removed = new java.util.ArrayList<UUID>();
        for (int i = 0; i < 512; ++i) packet.removed.add(UUID.randomUUID());
        ByteBuf data = Unpooled.buffer();
        try {
            packet.encodeInto(null, data);
            System.out.println("Maximum legal single-record/removal payload bytes=" + data.readableBytes());
            assertTrue(data.readableBytes() < 24000);
            PacketVehicleLODUpdate decoded = new PacketVehicleLODUpdate(); decoded.decodeInto(null, data);
            assertEquals(0, data.readableBytes()); assertEquals(64, decoded.snapshot.entries.get(0).weaponPoses.length);
            assertEquals(128, decoded.snapshot.entries.get(0).turretParts.length);
        } finally { data.release(); }
    }

    @Test public void legacySnapshotWireFormatRemainsSelfContained() {
        PacketVehicleLODSnapshot.Entry entry = new PacketVehicleLODSnapshot.Entry();
        entry.uuid = UUID.randomUUID(); entry.typeName = "ah-64"; entry.textureName = "ah-64";
        entry.destroyed = true; entry.updateTicks = 80;
        ByteBuf data = Unpooled.buffer();
        try {
            new PacketVehicleLODSnapshot(0, Collections.singletonList(entry)).encodeInto(null, data);
            data.writeInt(0x12345678);
            PacketVehicleLODSnapshot decoded = new PacketVehicleLODSnapshot(); decoded.decodeInto(null, data);
            assertEquals(0x12345678, data.readInt());
            assertEquals(5, decoded.entries.get(0).updateTicks); assertFalse(decoded.entries.get(0).destroyed);
        } finally { data.release(); }
    }

}
