package mcheli.aircraft;

import net.minecraft.nbt.NBTTagCompound;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MCH_ProtectedAmmoCompartmentTest {
   @Test
   public void nbtKeepsBurningAndSpentCompartmentsDistinct() {
      NBTTagCompound oldSave = new NBTTagCompound();
      MCH_VehicleComponentHealth health = new MCH_VehicleComponentHealth();
      health.read(oldSave);
      assertFalse(health.isCompartmentVented("bustle"));

      NBTTagCompound saved = new NBTTagCompound();
      NBTTagCompound savedFires = new NBTTagCompound();
      savedFires.setInteger("bustle", 57);
      savedFires.setInteger("reserve", 0);
      saved.setTag("MCH_AmmoCompartments", savedFires);
      assertTrue(MCH_VehicleComponentHealth.hasSavedHealth(saved));
      health.read(saved);

      assertTrue(health.isCompartmentVented("bustle"));
      assertTrue(health.isCompartmentBurning("bustle"));
      assertTrue(health.isCompartmentVented("reserve"));
      assertFalse(health.isCompartmentBurning("reserve"));

      NBTTagCompound roundTrip = new NBTTagCompound();
      health.write(roundTrip);
      assertEquals(savedFires, roundTrip.getCompoundTag("MCH_AmmoCompartments"));
   }
}
