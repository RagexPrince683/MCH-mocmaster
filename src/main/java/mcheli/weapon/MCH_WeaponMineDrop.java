package mcheli.weapon;

import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.landmine.MCH_BlockLandmine;
import mcheli.landmine.MCH_EntityFallingLandmine;
import mcheli.landmine.MCH_Landmines;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Releases one native landmine from the configured vehicle mount. */
public final class MCH_WeaponMineDrop extends MCH_WeaponBase {
    public static final String TYPE = "minedrop";

    public MCH_WeaponMineDrop(World world, Vec3 pos, float yaw, float pitch, String name, MCH_WeaponInfo info) {
        super(world, pos, yaw, pitch, name, info);
    }

    @Override
    public boolean use(MCH_WeaponParam prm) {
        if (!(prm.entity instanceof MCH_EntityBaseVehicle)) return false;
        prm.setPosition(prm.entity.posX, prm.entity.posY, prm.entity.posZ);
        return super.use(prm);
    }

    @Override
    public boolean shot(MCH_WeaponParam prm) {
        if (!(prm.entity instanceof MCH_EntityBaseVehicle)) return false;
        MCH_BlockLandmine mine = MCH_Landmines.fromItem(MCH_WeaponInfoManager.resolveDispenseItem(getInfo()));
        if (mine == null) return false;
        if (worldObj.isRemote) return true;

        String operator = prm.user == null ? "" : prm.user.getUniqueID().toString();
        if (!MCH_EntityFallingLandmine.deploy(worldObj, mine, prm.posX, prm.posY, prm.posZ,
                prm.entity.motionX, Math.min(0, prm.entity.motionY), prm.entity.motionZ,
                operator, prm.entity.getUniqueID().toString(), prm.user instanceof EntityPlayer)) return false;
        if (!getInfo().soundFileName.isEmpty() && !getInfo().soundFileName.equals("none")) playSound(prm.entity);
        return true;
    }
}
