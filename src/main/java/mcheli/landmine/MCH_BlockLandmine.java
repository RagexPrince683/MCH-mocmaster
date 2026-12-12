package mcheli.landmine;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Explosion;
import mcheli.tank.MCH_EntityTank;
import mcheli.vehicle.MCH_EntityTurret;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.util.ForgeDirection;

public final class MCH_BlockLandmine extends BlockContainer {
    final MCH_LandmineType type;
    final int armTicks;
    private final boolean antiTank;
    private final float triggerRadius, triggerHeight, blast, terrainBlast, burstHeight;

    MCH_BlockLandmine(MCH_LandmineType type, Configuration config) {
        super(Material.circuits);
        this.type = type;
        String id = type.registryName;
        setBlockName("mcheli:" + id);
        setBlockTextureName("mcheli:mines/" + id);
        setHardness(0.4F);
        setStepSound(soundTypeMetal);
        setBlockBounds(0.5F - type.halfWidth, 0, 0.5F - type.halfDepth,
                0.5F + type.halfWidth, type.height, 0.5F + type.halfDepth);
        antiTank = config.getBoolean("antiTank", id, type.antiTank, "Triggers on MCHeli ground vehicles or minecarts. Otherwise triggers on living entities on foot.");
        armTicks = config.getInt("armTicks", id, type.armTicks, 0, 1200, "Game ticks after placement before contact can trigger the mine.");
        triggerRadius = config.getFloat("triggerRadius", id, type.triggerRadius, 0.05F, 0.5F, "Horizontal half-width of the trigger in blocks.");
        triggerHeight = config.getFloat("triggerHeight", id, type.triggerHeight, 0.05F, 1, "Trigger height above the block base.");
        blast = config.getFloat("entityBlast", id, type.blast, 0.1F, 12, "MCHeli entity explosion strength.");
        terrainBlast = config.getFloat("terrainBlast", id, type.terrainBlast, 0, 8, "MCHeli terrain explosion strength, subject to the server's explosion settings.");
        burstHeight = config.getFloat("burstHeight", id, type.burstHeight, 0.05F, 1, "Height of the explosion above the block base.");
    }

    @Override public TileEntity createNewTileEntity(World world, int metadata) { return new MCH_TileLandmine(); }
    @Override public int getRenderType() { return -1; }
    @Override public boolean isOpaqueCube() { return false; }
    @Override public boolean renderAsNormalBlock() { return false; }
    @Override public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) { return null; }

    @SideOnly(Side.CLIENT)
    @Override public String getItemIconName() { return "mcheli:mines/" + type.registryName; }

    private boolean hasSupport(World world, int x, int y, int z) {
        return y > 0 && world.isSideSolid(x, y - 1, z, ForgeDirection.UP, false);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        if (y <= 0 || y >= world.getHeight() || !world.blockExists(x, y, z) || !hasSupport(world, x, y, z)) return false;
        Block previous = world.getBlock(x, y, z);
        return !previous.getMaterial().isSolid() && !previous.getMaterial().isLiquid()
                && !previous.hasTileEntity(world.getBlockMetadata(x, y, z)) && world.getTileEntity(x, y, z) == null
                && previous.isReplaceable(world, x, y, z);
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        if (!world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof MCH_TileLandmine) ((MCH_TileLandmine) tile).placed(this, "", "");
        }
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        if (world.isRemote || placer == null) return;
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof MCH_TileLandmine) ((MCH_TileLandmine) tile).placed(this, placer.getUniqueID().toString(), "");
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!world.isRemote && !hasSupport(world, x, y, z) && world.setBlockToAir(x, y, z))
            dropBlockAsItem(world, x, y, z, 0, 0);
    }

    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        if (world.isRemote || entity.isDead || entity.ridingEntity != null || !isTrigger(entity)) return;
        AxisAlignedBB trigger = AxisAlignedBB.getBoundingBox(x + 0.5 - triggerRadius, y - 0.01, z + 0.5 - triggerRadius,
                x + 0.5 + triggerRadius, y + triggerHeight, z + 0.5 + triggerRadius);
        if (!entity.boundingBox.intersectsWith(trigger)) return;
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof MCH_TileLandmine) || !((MCH_TileLandmine) tile).isArmed()) return;

        Entity operator = ((MCH_TileLandmine) tile).getOperator();
        if (world.setBlockToAir(x, y, z))
            MCH_Explosion.newExplosion(world, null, operator, x + 0.5, y + burstHeight, z + 0.5,
                    blast, terrainBlast, true, true, false, terrainBlast > 0, 0);
    }

    private boolean isTrigger(Entity entity) {
        if (antiTank) {
            if (entity instanceof MCH_EntityTank || entity instanceof EntityMinecart) return true;
            if (!(entity instanceof MCH_EntityTurret)) return false;
            MCH_EntityTurret turret = (MCH_EntityTurret) entity;
            return turret.getTurretInfo() != null && turret.getTurretInfo().isEnableMove;
        }
        return entity instanceof EntityLivingBase && ((EntityLivingBase) entity).isEntityAlive()
                && (!(entity instanceof EntityPlayer) || !((EntityPlayer) entity).capabilities.disableDamage);
    }
}
