package mcheli.weapon;

import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_PacketNotifyAmmoNum;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public final class MCH_WeaponLineCharge extends MCH_WeaponBase {
    public static final String TYPE = "linecharge";

    public MCH_WeaponLineCharge(World world, Vec3 pos, float yaw, float pitch, String name, MCH_WeaponInfo info) {
        super(world, pos, yaw, pitch, name, info);
    }

    @Override
    public boolean use(MCH_WeaponParam prm) {
        if (!(prm.entity instanceof MCH_EntityBaseVehicle)) return false;
        // The vehicle control packet carries a client position for legacy weapons. Use the live mount.
        prm.setPosition(prm.entity.posX, prm.entity.posY, prm.entity.posZ);
        return super.use(prm);
    }

    @Override
    public boolean shot(MCH_WeaponParam prm) {
        if (!(prm.entity instanceof MCH_EntityBaseVehicle)) return false;
        MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle) prm.entity;
        int weaponId = vehicle.getCurrentWeaponID(prm.user);
        if (weaponId < 0) return false;
        double surface = MCH_EntityLineCharge.findLaunchSurface(worldObj, prm);
        if (worldObj.isRemote) return Double.isFinite(surface);

        MCH_EntityLineCharge charge = Double.isFinite(surface)
                ? new MCH_EntityLineCharge(vehicle, weaponId, prm, getInfo(), surface) : null;
        if (charge == null || !worldObj.spawnEntityInWorld(charge)) {
            if (prm.user instanceof EntityPlayerMP && ((EntityPlayerMP) prm.user).playerNetServerHandler != null) {
                MCH_PacketNotifyAmmoNum.sendAmmoNum(vehicle, (EntityPlayerMP) prm.user, weaponId);
            }
            return false;
        }
        prm.lineCharge = charge;
        if (!getInfo().soundFileName.isEmpty() && !getInfo().soundFileName.equals("none")) playSound(prm.entity);
        return true;
    }
}
