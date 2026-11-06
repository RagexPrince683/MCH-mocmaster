package mcheli.lod;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import mcheli.network.packets.PacketSensorRequest;
import mcheli.network.packets.PacketSensorResult;
import mcheli.weapon.MCH_TargetGeometry;
import org.junit.Test;
import static org.junit.Assert.*;

public class MCH_ExtendedTargetingTest {
    @Test public void acquisitionUsesPhysicalBoundsWithoutIncreasingWeaponRange() {
        assertTrue(MCH_TargetGeometry.withinCone(0,0,350,0,0,1,800,10,2));
        assertFalse(MCH_TargetGeometry.withinCone(0,0,350,0,0,1,300,10,2));
        assertTrue(MCH_TargetGeometry.withinCone(18,0,100,0,0,1,800,10,2));
        assertFalse(MCH_TargetGeometry.withinCone(30,0,100,0,0,1,800,10,2));
        assertFalse(MCH_TargetGeometry.withinCone(0,0,-350,0,0,1,800,10,2));
    }
    @Test public void lockIdentitySurvivesTheOptionalPacketTail() {
        UUID id=UUID.randomUUID();
        PacketSensorRequest request=new PacketSensorRequest(2,43); request.targetUuid=id;
        PacketSensorResult result=new PacketSensorResult();
        result.action=2; result.targetId=123; result.targetUuid=id; result.count=20; result.countMax=20;
        result.x=29999999.125; result.y=150.75; result.z=-2345.5;
        ByteBuf data=Unpooled.buffer();
        try {
            request.encodeInto(null,data); PacketSensorRequest decoded=new PacketSensorRequest(); decoded.decodeInto(null,data);
            assertEquals(id,decoded.targetUuid); assertEquals(0,data.readableBytes());
            data.clear(); result.encodeInto(null,data);
            PacketSensorResult answer=new PacketSensorResult(); answer.decodeInto(null,data);
            assertEquals(id,answer.targetUuid); assertEquals(123,answer.targetId); assertEquals(result.x,answer.x,0);
            assertEquals(result.countMax,answer.count); assertEquals(0,data.readableBytes());
        } finally { data.release(); }
    }

    @Test public void oldSensorPacketsRemainReadableWithoutIdentityTail() {
        ByteBuf data=Unpooled.buffer();
        try {
            new PacketSensorRequest(2,1).encodeInto(null,data);
            PacketSensorRequest request=new PacketSensorRequest(); request.decodeInto(null,data); assertNull(request.targetUuid);
            data.clear(); new PacketSensorResult().encodeInto(null,data);
            PacketSensorResult result=new PacketSensorResult(); result.decodeInto(null,data); assertNull(result.targetUuid);
        } finally { data.release(); }
    }

    @Test public void dhEstimatesRequireFiniteForwardBoundedCoordinates() {
        assertTrue(MCH_TargetGeometry.acceptsEstimate(0,-600,800,0,-0.6,0.8,1000));
        assertFalse(MCH_TargetGeometry.acceptsEstimate(0,-600,800,0,-0.6,0.8,999));
        assertFalse(MCH_TargetGeometry.acceptsEstimate(5,-600,800,0,-0.6,0.8,1200));
        assertFalse(MCH_TargetGeometry.acceptsEstimate(0,0,-1000,0,0,1,8192));
        assertFalse(MCH_TargetGeometry.acceptsEstimate(Double.NaN,0,1,0,0,1,8192));
        assertFalse(MCH_TargetGeometry.acceptsEstimate(0,0,Double.POSITIVE_INFINITY,0,0,1,8192));
    }

    @Test public void worldProjectionPreservesBearingBeyondVanillaFarPlane() {
        float[] identity=new float[]{1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1};
        float[] perspective=new float[]{1,0,0,0,0,1,0,0,0,0,-1,-1,0,0,-2,0};
        double[] near=MCH_TargetGeometry.project(10,20,-100,identity,perspective);
        double[] far=MCH_TargetGeometry.project(400,800,-4000,identity,perspective);
        assertArrayEquals(new double[]{0.55,0.4},near,1e-9); assertArrayEquals(near,far,1e-9);
        assertNull(MCH_TargetGeometry.project(0,0,100,identity,perspective));
        assertTrue(MCH_TargetGeometry.outsideView(0,0,100,2,identity,perspective));
        assertTrue(MCH_TargetGeometry.outsideView(500,0,-100,2,identity,perspective));
        assertFalse(MCH_TargetGeometry.outsideView(0,0,-4000,2,identity,perspective));
        assertFalse(MCH_TargetGeometry.outsideView(101,0,-100,4,identity,perspective));
        // Camera translation changes bearing without modifying the stored world point.
        identity[12]=-10;
        assertArrayEquals(new double[]{0.5,0.4},MCH_TargetGeometry.project(10,20,-100,identity,perspective),1e-9);
    }

    @Test public void depthCoordinatesUseTheCapturedProjectionAndCameraForBothDepthConventions() {
        float[] camera=new float[]{1,0,0,0,0,1,0,0,0,0,1,0,-10,-20,-30,1};
        float[] perspective=new float[]{1,0,0,0,0,1,0,0,0,0,-1,-1,0,0,-2,0};
        assertArrayEquals(new double[]{10,20,-970},MCH_TargetGeometry.unproject(0.999,false,camera,perspective),1e-7);
        float[] reverse=new float[]{1,0,0,0,0,1,0,0,0,0,0,-1,0,0,1,0};
        assertArrayEquals(new double[]{10,20,-970},MCH_TargetGeometry.unproject(0.001,true,camera,reverse),1e-7);
        assertNull(MCH_TargetGeometry.unproject(0.5,false,camera,new float[16]));
    }

    @Test public void physicalGeometryIsNeverEnlargedToMeetDetectionThreshold() {
        assertTrue(MCH_VehicleLODVisibility.isSubpixel(0.2,0.75));
        assertFalse(MCH_VehicleLODVisibility.isSubpixel(1.1,64));
        assertFalse(MCH_VehicleLODVisibility.isSubpixel(0.5,0.35));
        for(double range : new double[]{80,150,200,350,1024,2000,4000})
            assertTrue(MCH_VehicleLODVisibility.insideHardRange(0,0,range,4096));
        assertFalse(MCH_VehicleLODVisibility.insideHardRange(0,0,4096,4096));
    }
}
