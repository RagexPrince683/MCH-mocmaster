package mcheli.weapon;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.List;


public class MCH_LaserGuidanceSystem implements MCH_IGuidanceSystem {

    public World worldObj;
    public Entity user;
    public double targetPosX;
    public double targetPosY;
    public double targetPosZ;
    public boolean targeting = false;
    @SideOnly(Side.CLIENT)
    public MCH_EntityLockBox lockBox;
    public boolean hasLaserGuidancePod = true;

    @Override
    public double getLockPosX() {
        return targetPosX;
    }

    @Override
    public double getLockPosY() {
        return targetPosY;
    }

    @Override
    public double getLockPosZ() {
        return targetPosZ;
    }

    @Override
    public void update() {
        if(worldObj == null || user == null || !targeting) return;
        MCH_SightTrace.Result trace = trace(user, hasLaserGuidancePod, range);
        validTarget = trace.hit != null;
        if(!validTarget) return;
        targetPosX = trace.hit.hitVec.xCoord;
        targetPosY = trace.hit.hitVec.yCoord;
        targetPosZ = trace.hit.hitVec.zCoord;
        if(worldObj.isRemote) updateMarker();
    }

    public double range = 1500.0D;
    public boolean validTarget;
    public long lastDesignationTick;

    public static MCH_SightTrace.Result trace(Entity user, boolean pod, double range) {
        MCH_EntityBaseVehicle vehicle = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(user);
        Entity aim = !pod && vehicle != null ? vehicle : user;
        Vec3 origin = MCH_SightTrace.sensor(user);
        return MCH_SightTrace.range(user.worldObj, user, origin, MCH_SightTrace.end(origin, aim.rotationYaw, aim.rotationPitch, range));
    }

    @SideOnly(Side.CLIENT)
    private void updateMarker() {
        if(lockBox == null || lockBox.isDead) {
            lockBox = new MCH_EntityLockBox(worldObj);
            worldObj.spawnEntityInWorld(lockBox);
        }
        lockBox.setPosition(targetPosX, targetPosY, targetPosZ);
    }
}
