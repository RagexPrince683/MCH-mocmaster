package mcheli.weapon;

import net.minecraft.util.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MCH_WeaponGroupTest {
    @Test
    public void switchingToFasterAmmoKeepsTheFiredRoundsDelay() {
        MCH_WeaponSet fired = weapon("ap", " MainGun ");
        MCH_WeaponSet alternate = weapon("he", "maingun");
        fired.countWait = -178;

        alternate.applyGroupCooldown(fired);
        alternate.onSwitchWeapon(true, false);

        assertEquals(-178, alternate.countWait);
        tick(alternate, 177);
        assertFalse(alternate.canUse());
        tick(alternate, 1);
        assertTrue(alternate.canUse());
    }

    @Test
    public void reloadBlocksOtherAmmoWithoutRefillingItsMagazine() {
        MCH_WeaponSet fired = weapon("ap", "maingun");
        MCH_WeaponSet alternate = weapon("he", "maingun");
        fired.countWait = 5;
        fired.countReloadWait = 12;
        alternate.setAmmoNum(1);
        alternate.setRestAllAmmoNum(5);
        alternate.countReloadWait = 3;

        alternate.applyGroupCooldown(fired);
        alternate.onSwitchWeapon(false, false);

        assertEquals(3, alternate.countReloadWait);
        assertEquals(12, alternate.getReloadWait());
        tick(alternate, 11);
        assertFalse(alternate.canUse());
        assertEquals(2, alternate.getAmmoNum());
        assertEquals(4, alternate.getRestAllAmmoNum());
        tick(alternate, 1);
        assertTrue(alternate.canUse());
        assertEquals(2, alternate.getAmmoNum());
        assertEquals(4, alternate.getRestAllAmmoNum());
    }

    @Test
    public void independentStationsStayReady() {
        MCH_WeaponSet fired = weapon("port", "maingun_port");
        MCH_WeaponSet starboard = weapon("starboard", "maingun_starboard");
        MCH_WeaponSet machineGun = weapon("coax", "");
        fired.countWait = 78;
        fired.countReloadWait = 58;

        starboard.applyGroupCooldown(fired);
        machineGun.applyGroupCooldown(fired);

        assertTrue(starboard.canUse());
        assertTrue(machineGun.canUse());
    }

    @Test
    public void fractionalExplosionUsesSupportedIntegerStrength() {
        MCH_WeaponInfo info = new MCH_WeaponInfo("he");

        info.loadItemData("explosion", "0.75");

        assertEquals(1, info.explosion);
    }

    @Test
    public void groupedZeroDelayGunCannotFireAgainInTheSameTick() {
        MCH_WeaponSet fired = weapon("ap", "maingun");
        MCH_WeaponSet alternate = weapon("he", "maingun");

        alternate.applyGroupCooldown(fired);
        fired.applyGroupCooldown(fired);

        assertFalse(fired.canUse());
        assertFalse(alternate.canUse());
        tick(alternate, 1);
        assertTrue(alternate.canUse());
    }

    private static MCH_WeaponSet weapon(String id, String group) {
        MCH_WeaponInfo info = new MCH_WeaponInfo(id);
        info.loadItemData("group", group);
        info.round = 2;
        info.maxAmmo = 10;
        return new MCH_WeaponSet(new MCH_WeaponDummy(null, Vec3.createVectorHelper(0, 0, 0), 0, 0, id, info));
    }

    private static void tick(MCH_WeaponSet weapon, int ticks) {
        for (int i = 0; i < ticks; ++i) {
            weapon.update(null, false, false);
        }
    }
}
