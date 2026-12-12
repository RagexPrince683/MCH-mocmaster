package mcheli.landmine;

import com.mojang.authlib.GameProfile;
import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import mcheli.aircraft.MCH_VehicleBlockEdit;
import mcheli.weapon.MCH_TargetingServer;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayerFactory;

/** A payload with no source block to remove. Vanilla movement clips its fall to terrain. */
public final class MCH_EntityFallingLandmine extends Entity implements IEntityAdditionalSpawnData {
    private static final GameProfile AUTOMATION = new GameProfile(
            UUID.fromString("6aa510ef-4e37-4c87-bcaa-37c11a22c859"), "[MCHeli Mines]");
    private MCH_BlockLandmine mine;
    private String operator = "";
    private String vehicle = "";
    private boolean playerOperated;
    private int age;
    private int groundTicks;

    public MCH_EntityFallingLandmine(World world) {
        super(world);
        setSize(.2F, .15F);
    }

    public static boolean deploy(World world, MCH_BlockLandmine mine, double x, double y, double z,
                                 double vx, double vy, double vz, String operator, String vehicle, boolean playerOperated) {
        if (world.isRemote || mine == null || y < 0 || !Double.isFinite(y) || !Double.isFinite(x) || !Double.isFinite(z)
                || !Double.isFinite(vx) || !Double.isFinite(vy) || !Double.isFinite(vz)
                || !world.blockExists(MathHelper.floor_double(x), 0, MathHelper.floor_double(z))) return false;
        MCH_EntityFallingLandmine payload = new MCH_EntityFallingLandmine(world);
        payload.mine = mine;
        payload.operator = operator;
        payload.vehicle = vehicle;
        payload.playerOperated = playerOperated;
        payload.setPosition(x, y, z);
        payload.motionX = vx;
        payload.motionY = vy;
        payload.motionZ = vz;
        return world.spawnEntityInWorld(payload);
    }

    MCH_BlockLandmine getMine() { return mine; }
    @Override protected void entityInit() {}
    @Override protected boolean canTriggerWalking() { return false; }

    @SideOnly(Side.CLIENT)
    @Override public boolean isInRangeToRenderDist(double distanceSquared) { return distanceSquared < 64 * 64; }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mine == null) {
            if (!worldObj.isRemote) setDead();
            return;
        }
        motionY -= .04;
        moveEntity(motionX, motionY, motionZ);
        motionX *= .98;
        motionY *= .98;
        motionZ *= .98;
        if (worldObj.isRemote) return;

        ++age;
        if (onGround) {
            ++groundTicks;
            int x = MathHelper.floor_double(posX);
            int y = MathHelper.floor_double(boundingBox.minY + .001);
            int z = MathHelper.floor_double(posZ);
            // A collision with a slab or other partial surface cannot anchor a full grid position.
            if ((groundTicks == 1 || groundTicks % 5 == 0) && Math.abs(boundingBox.minY - y) < .01 && place(x, y, z)) {
                setDead();
                return;
            }
            motionX *= .5;
            motionZ *= .5;
        } else {
            groundTicks = 0;
        }
        if (posY < -1 || age >= 600 || groundTicks >= 20) {
            if (posY >= 0 && posY < worldObj.getHeight() && worldObj.getGameRules().getGameRuleBooleanValue("doTileDrops"))
                entityDropItem(new ItemStack(mine), 0);
            setDead();
        }
    }

    private boolean place(int x, int y, int z) {
        if (!mine.canPlaceBlockAt(worldObj, x, y, z)) return false;
        Entity source = MCH_TargetingServer.loadedEntity(worldObj, operator);
        if (playerOperated && !(source instanceof EntityPlayer)) return false;
        EntityPlayer actor = source instanceof EntityPlayer ? (EntityPlayer) source
                : FakePlayerFactory.get((WorldServer) worldObj, AUTOMATION);
        ItemStack stack = new ItemStack(mine);
        if (!MCH_VehicleBlockEdit.canEdit(worldObj, actor, x, y, z, stack)) return false;
        boolean placed = MCH_VehicleBlockEdit.replace(worldObj, actor, x, y, z, mine, 0, true,
                () -> worldObj.getTileEntity(x, y, z) instanceof MCH_TileLandmine,
                () -> ((MCH_TileLandmine) worldObj.getTileEntity(x, y, z)).placed(mine, operator, vehicle));
        if (placed) worldObj.notifyBlocksOfNeighborChange(x, y, z, mine);
        return placed;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        if (mine != null) tag.setString("Mine", mine.type.registryName);
        tag.setString("Operator", operator);
        tag.setString("Vehicle", vehicle);
        tag.setBoolean("PlayerOperated", playerOperated);
        tag.setInteger("Age", age);
        tag.setInteger("GroundTicks", groundTicks);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        mine = MCH_Landmines.byName(tag.getString("Mine"));
        operator = tag.getString("Operator");
        vehicle = tag.getString("Vehicle");
        playerOperated = tag.getBoolean("PlayerOperated");
        age = tag.getInteger("Age");
        groundTicks = tag.getInteger("GroundTicks");
    }

    @Override
    public void writeSpawnData(ByteBuf buffer) {
        buffer.writeInt(Block.getIdFromBlock(mine));
        buffer.writeFloat((float) motionX);
        buffer.writeFloat((float) motionY);
        buffer.writeFloat((float) motionZ);
    }

    @Override
    public void readSpawnData(ByteBuf buffer) {
        Block block = Block.getBlockById(buffer.readInt());
        if (MCH_Landmines.isLandmine(block)) mine = (MCH_BlockLandmine) block;
        setVelocity(buffer.readFloat(), buffer.readFloat(), buffer.readFloat());
    }
}
