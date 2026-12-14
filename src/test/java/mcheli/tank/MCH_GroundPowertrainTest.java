package mcheli.tank;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MCH_GroundPowertrainTest {
   @Test
   public void radiatorDamageOnlyRaisesTemperatureInItsCoolingCircuit() {
      MCH_GroundPowertrain.Engine healthy = engine("engine, liquid, 1, radiator");
      MCH_GroundPowertrain.Engine damaged = engine("engine, liquid, 1, radiator");
      MCH_GroundPowertrain.Engine air = engine("engine, air, 1");
      int wear = 0;
      for(int tick = 0; tick < 500; ++tick) {
         assertEquals(0, healthy.advance(1, 1));
         assertEquals(0, air.advance(1, 1));
         wear += damaged.advance(1, 0);
      }
      assertFalse(healthy.isOverheating());
      assertEquals(healthy.displayTemperature(), air.displayTemperature());
      assertTrue(damaged.isOverheating());
      assertTrue(wear > 0);

      int peak = damaged.displayTemperature();
      for(int tick = 0; tick < 240; ++tick) damaged.advance(0, 1);
      assertTrue(damaged.displayTemperature() < peak);
      assertFalse(damaged.isOverheating());
   }

   @Test
   public void excessiveTemperatureUsesDelayThenOneSecondWearIntervals() {
      MCH_GroundPowertrain.Engine engine = new MCH_GroundPowertrain.Engine(
            MCH_GroundPowertrain.Definition.parse("engine, liquid, 1, radiator").withThermal(
                  MCH_GroundPowertrain.Thermal.parse("engine,20,400,0.2,0.25,30,0.7,40,40,3".split(","))));
      for(int tick = 1; tick < 40; ++tick) assertEquals(0, engine.advance(1, 0));
      assertEquals(3, engine.advance(1, 0));
      for(int tick = 1; tick < 20; ++tick) assertEquals(0, engine.advance(1, 0));
      assertEquals(3, engine.advance(1, 0));
   }

   @Test(expected = IllegalArgumentException.class)
   public void airCoolingRejectsRadiatorBindings() {
      MCH_GroundPowertrain.Definition.parse("engine, air, 1, radiator");
   }

   @Test(expected = IllegalArgumentException.class)
   public void liquidCoolingRequiresRadiatorBindings() {
      MCH_GroundPowertrain.Definition.parse("engine, liquid, 1");
   }

   private static MCH_GroundPowertrain.Engine engine(String definition) {
      MCH_GroundPowertrain.Thermal thermal = MCH_GroundPowertrain.Thermal.parse(
            "engine,20,10,0.14,0.25,106,0.65,123,100,3".split(","));
      return new MCH_GroundPowertrain.Engine(MCH_GroundPowertrain.Definition.parse(definition).withThermal(thermal));
   }
}
