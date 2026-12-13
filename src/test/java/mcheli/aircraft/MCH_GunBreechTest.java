package mcheli.aircraft;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MCH_GunBreechTest {
   @Test
   public void cyclingUsesCurrentHealthAndTheLastShotInterval() {
      MCH_VehicleComponent breech = breech("main", 24);
      breech.recordBreechShot(100, -20);
      assertTrue(breech.canCycleBreech(100));

      breech.setHP(15);
      assertEquals(12, breech.getBreechCyclePenalty());
      assertFalse(breech.canCycleBreech(131));
      assertTrue(breech.canCycleBreech(132));

      breech.setHP(25);
      assertEquals(4, breech.getBreechCyclePenalty());
      assertTrue(breech.canCycleBreech(124));
      breech.setHP(30);
      assertTrue(breech.canCycleBreech(100));
   }

   @Test
   public void destructionAndWrenchRecoveryStayLocalToOneMechanism() {
      MCH_VehicleComponent left = breech("left", 18);
      MCH_VehicleComponent right = breech("right", 18);
      left.recordBreechShot(100, 8);
      left.setHP(0);
      assertFalse(left.canCycleBreech(1000));
      assertTrue(right.canCycleBreech(100));

      left.setHP(left.getWrenchHP());
      assertEquals(MCH_VehicleComponent.State.DAMAGED, left.getState());
      assertTrue(left.canCycleBreech(100));
      left.recordBreechShot(100, 8);
      assertFalse(left.canCycleBreech(119));
      assertTrue(left.canCycleBreech(120));
   }

   @Test(expected = IllegalArgumentException.class)
   public void rejectsCyclePenaltyOnOtherComponentTypes() {
      MCH_VehicleComponent.Definition.parse("optic, optic, 30, 1, 10, 20");
   }

   private static MCH_VehicleComponent breech(String id, int delay) {
      return new MCH_VehicleComponent(MCH_VehicleComponent.Definition.parse(id + ", breech, 30, 1, 10, " + delay), 30);
   }
}
