package mcheli.aircraft;

import com.google.common.io.ByteStreams;
import java.util.Arrays;
import java.util.List;
import mcheli.tank.MCH_TankPacketPlayerControl;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class MCH_OpticViewTest {
   @Test
   public void cameraAndStationSelectionsResolveToSeparateComponents() {
      List<MCH_OpticView> views = Arrays.asList(
            MCH_OpticView.parse("driver, 0, 1"),
            MCH_OpticView.parse("gunner, 0, 0"),
            MCH_OpticView.parse("commander, 1, *, observe"),
            MCH_OpticView.parse("remote_sight, 1, *, remote_gun"));
      MCH_VehicleComponent gunner = new MCH_VehicleComponent(MCH_VehicleComponent.Definition.parse("gunner, optic, 30"), 30);
      MCH_VehicleComponent driver = new MCH_VehicleComponent(MCH_VehicleComponent.Definition.parse("driver, optic, 20"), 20);

      gunner.setHP(0);
      assertEquals(MCH_VehicleComponent.State.DESTROYED, gunner.getState());
      assertEquals("gunner", MCH_OpticView.resolve(views, 0, 0, null));
      assertEquals("driver", MCH_OpticView.resolve(views, 0, 1, null));
      assertEquals(MCH_VehicleComponent.State.INTACT, driver.getState());
      assertEquals("commander", MCH_OpticView.resolve(views, 1, 0, "observe"));
      assertEquals("remote_sight", MCH_OpticView.resolve(views, 1, 0, "REMOTE_GUN"));
      assertNull(MCH_OpticView.resolve(views, 1, 0, "alternate"));
      assertNull(MCH_OpticView.resolve(views, 2, 0, "remote_gun"));
      gunner.setHP(gunner.getWrenchHP());
      assertEquals(MCH_VehicleComponent.State.DAMAGED, gunner.getState());
   }

   @Test
   public void specificOpticBindingsOverrideSeatDefaults() {
      List<MCH_OpticView> views = Arrays.asList(
            MCH_OpticView.parse("seat_default, 0"),
            MCH_OpticView.parse("camera_default, 0, 1"),
            MCH_OpticView.parse("weapon_default, 0, *, gun"),
            MCH_OpticView.parse("camera_and_weapon, 0, 1, gun"));
      assertEquals("seat_default", MCH_OpticView.resolve(views, 0, 0, null));
      assertEquals("camera_default", MCH_OpticView.resolve(views, 0, 1, null));
      assertEquals("weapon_default", MCH_OpticView.resolve(views, 0, 0, "gun"));
      assertEquals("camera_and_weapon", MCH_OpticView.resolve(views, 0, 1, "gun"));
   }

   @Test
   public void cameraSelectionPacketKeepsLegacyAndSubclassFields() {
      MCH_TankPacketPlayerControl send = new MCH_TankPacketPlayerControl();
      send.switchVtol = 1;
      int legacyLength = send.createData().length;
      assertEquals(-1, receive(send).opticCameraId);

      send.opticCameraId = 0;
      send.switchCameraMode = 3;
      assertEquals(legacyLength + Integer.BYTES, send.createData().length);
      MCH_TankPacketPlayerControl received = receive(send);
      assertEquals(0, received.opticCameraId);
      assertEquals(3, received.switchCameraMode);
      assertEquals(1, received.switchVtol);
   }

   private static MCH_TankPacketPlayerControl receive(MCH_TankPacketPlayerControl send) {
      MCH_TankPacketPlayerControl received = new MCH_TankPacketPlayerControl();
      received.readData(ByteStreams.newDataInput(send.createData(), Integer.BYTES));
      return received;
   }
}
