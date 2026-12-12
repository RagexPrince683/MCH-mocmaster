package mcheli.landmine;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.weapon.MCH_TargetingServer;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;

public final class MCH_TileLandmine extends TileEntity {
    private String operator = "";
    private String vehicle = "";
    private long armedAt;

    @Override public boolean canUpdate() { return false; }

    @SideOnly(Side.CLIENT)
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB.getBoundingBox(xCoord, yCoord, zCoord, xCoord + 1, yCoord + 1, zCoord + 1);
    }

    void placed(MCH_BlockLandmine block, String operator, String vehicle) {
        this.operator = operator;
        this.vehicle = vehicle;
        armedAt = worldObj.getTotalWorldTime() + block.armTicks;
        markDirty();
    }

    boolean isArmed() { return worldObj.getTotalWorldTime() >= armedAt; }

    Entity getOperator() {
        Entity owner = MCH_TargetingServer.loadedEntity(worldObj, operator);
        return owner != null ? owner : MCH_TargetingServer.loadedEntity(worldObj, vehicle);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        operator = tag.getString("Operator");
        vehicle = tag.getString("Vehicle");
        armedAt = tag.getLong("ArmedAt");
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setString("Operator", operator);
        tag.setString("Vehicle", vehicle);
        tag.setLong("ArmedAt", armedAt);
    }
}
