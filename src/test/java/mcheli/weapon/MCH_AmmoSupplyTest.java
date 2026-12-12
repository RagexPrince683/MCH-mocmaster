package mcheli.weapon;

import java.util.List;
import net.minecraft.item.Item;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MCH_AmmoSupplyTest {
    private final Item casing = new Item();
    private final Item payload = new Item();

    @Test
    public void repeatedEntriesNeedTheirCombinedCountBeforeAnythingIsConsumed() {
        MCH_WeaponInfo info = new MCH_WeaponInfo("test");
        addInput(info, "Item", "2, minecraft:iron_ingot", new ItemStack(casing));
        addInput(info, "RoundItem", "2, minecraft:iron_ingot", new ItemStack(casing));
        addInput(info, "Item", "1, minecraft:gunpowder", new ItemStack(payload));
        List<ItemStack> required = MCH_AmmoSupply.getRequiredItems(info);
        assertEquals(2, required.size());
        assertEquals(4, required.get(0).stackSize);

        InventoryBasic cargo = new InventoryBasic("ammo", false, 3);
        cargo.setInventorySlotContents(0, new ItemStack(casing, 3));
        cargo.setInventorySlotContents(1, new ItemStack(payload));
        assertEquals(0, MCH_AmmoSupply.consumePackages(required, cargo, 3, 1, false));
        assertEquals(3, cargo.getStackInSlot(0).stackSize);
        assertEquals(1, cargo.getStackInSlot(1).stackSize);

        cargo.setInventorySlotContents(2, new ItemStack(casing, 2));
        assertEquals(1, MCH_AmmoSupply.consumePackages(required, cargo, 3, 1, false));
        assertNull(cargo.getStackInSlot(0));
        assertNull(cargo.getStackInSlot(1));
        assertEquals(1, cargo.getStackInSlot(2).stackSize);
    }

    @Test
    public void cargoTransfersOnlyCompletePackagesOfTheConfiguredMetadata() {
        MCH_WeaponInfo info = new MCH_WeaponInfo("test");
        addInput(info, "Item", "2, minecraft:dye, 15", new ItemStack(payload, 1, 15));
        addInput(info, "Item", "1, minecraft:iron_ingot", new ItemStack(casing));
        InventoryBasic cargo = new InventoryBasic("ammo", false, 3);
        cargo.setInventorySlotContents(0, new ItemStack(payload, 64, 0));
        cargo.setInventorySlotContents(1, new ItemStack(payload, 5, 15));
        cargo.setInventorySlotContents(2, new ItemStack(casing, 3));

        assertEquals(2, MCH_AmmoSupply.consumePackages(MCH_AmmoSupply.getRequiredItems(info), cargo, 3, 3, false));
        assertEquals(64, cargo.getStackInSlot(0).stackSize);
        assertEquals(1, cargo.getStackInSlot(1).stackSize);
        assertEquals(1, cargo.getStackInSlot(2).stackSize);
    }

    @Test
    public void missingAddonItemInvalidatesTheEntirePackage() {
        MCH_WeaponInfo info = new MCH_WeaponInfo("test");
        addInput(info, "Item", "1, minecraft:iron_ingot", new ItemStack(casing));
        addInput(info, "Item", "1, absentmod:payload", null);
        assertTrue(MCH_AmmoSupply.getRequiredItems(info).isEmpty());
    }

    @Test
    public void replenishmentDoesNotCreditTheLoadedMagazineAgain() {
        MCH_WeaponSet weapon = weapon(new MCH_WeaponInfo("test"));
        weapon.setAmmoNum(4);
        weapon.setRestAllAmmoNum(1);
        weapon.supplyRestAllAmmo();
        assertEquals(4, weapon.getAmmoNum());
        assertEquals(4, weapon.getRestAllAmmoNum());
        weapon.supplyRestAllAmmo();
        assertEquals(6, weapon.getRestAllAmmoNum());
        assertEquals(0, weapon.getSupplyPackagesNeeded());
    }

    @Test
    public void changingOnlyTheSameWeaponsSupplyCostPreservesItsAmmunition() {
        MCH_WeaponInfo previous = new MCH_WeaponInfo("test");
        previous.loadItemData("Item", "3, minecraft:iron_ingot");
        MCH_WeaponSet old = weapon(previous);
        old.setAmmoNum(4);
        old.setRestAllAmmoNum(5);

        MCH_WeaponInfo updated = new MCH_WeaponInfo("test");
        updated.loadItemData("Item", "1, mcheli:ammo_test");
        MCH_WeaponSet replacement = weapon(updated);
        replacement.restoreReloadState(old, new int[]{0});
        assertEquals(4, replacement.getAmmoNum());
        assertEquals(5, replacement.getRestAllAmmoNum());
    }

    private static void addInput(MCH_WeaponInfo info, String key, String value, ItemStack resolved) {
        info.loadItemData(key, value);
        MCH_WeaponInfo.RoundItem round = (MCH_WeaponInfo.RoundItem)info.roundItems.get(info.roundItems.size() - 1);
        round.itemStack = resolved;
    }

    private static MCH_WeaponSet weapon(MCH_WeaponInfo info) {
        info.round = 4;
        info.maxAmmo = 10;
        info.suppliedNum = 3;
        return new MCH_WeaponSet(new MCH_WeaponDummy(null, Vec3.createVectorHelper(0, 0, 0), 0, 0, info.name, info));
    }
}
