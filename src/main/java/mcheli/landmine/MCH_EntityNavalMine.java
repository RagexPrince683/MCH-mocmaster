package mcheli.landmine;

import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import io.netty.buffer.ByteBuf;
import mcheli.MCH_Explosion;
import mcheli.aircraft.MCH_VehicleBlockEdit;
import mcheli.ship.MCH_EntityShip;
import mcheli.weapon.MCH_TargetingServer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

public final class MCH_EntityNavalMine extends Entity implements IEntityAdditionalSpawnData {
    private boolean submerged;
    private String operator = "";
    private long armedAt;

    public MCH_EntityNavalMine(World world) {
        super(world);
        setSize(.64F, .38F);
    }

    MCH_EntityNavalMine(World world, MCH_ItemNavalMine item, EntityPlayer player, int x, int y, int z) {
        this(world);
        submerged = item.submerged;
        operator = player.getUniqueID().toString();
        armedAt = world.getTotalWorldTime() + item.armTicks;
        setPosition(x + .5, y + (submerged ? .25 : .80), z + .5);
    }

    @Override protected void entityInit() {}
    @Override protected boolean canTriggerWalking() { return false; }
    @Override public boolean canBeCollidedWith() { return !isDead; }

    MCH_LandmineType getModelType() {
        return MCH_ItemNavalMine.getVariant(submerged).getModelType();
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (worldObj.isRemote || isDead || worldObj.getTotalWorldTime() < armedAt) return;
        MCH_ItemNavalMine item = MCH_ItemNavalMine.getVariant(submerged);
        if (!item.canAnchor(worldObj, MathHelper.floor_double(posX), MathHelper.floor_double(posY),
                MathHelper.floor_double(posZ))) return;

        double range = item.triggerRange;
        AxisAlignedBB trigger = boundingBox.expand(range, range, range);
        for (Object candidate : worldObj.getEntitiesWithinAABBExcludingEntity(this, trigger)) {
            Entity target = (Entity) candidate;
            if (!canTrigger(target, item, trigger)) continue;
            // Consume the entity before running explosion callbacks or sending effects.
            setDead();
            Entity owner = MCH_TargetingServer.loadedEntity(worldObj, operator);
            MCH_Explosion.newExplosionInWater(worldObj, this, owner, posX, posY, posZ,
                    item.entityBlast, item.terrainBlast, true, true, false, item.terrainBlast > 0, 0, null);
            return;
        }
    }

    private boolean canTrigger(Entity target, MCH_ItemNavalMine item, AxisAlignedBB trigger) {
        if (target.isDead || target.ridingEntity != null) return false;
        if (target instanceof MCH_EntityShip) {
            MCH_EntityShip ship = (MCH_EntityShip) target;
            return ship.getAcInfo() != null && !ship.isDestroyed() && ship.getBoundingBox().intersectsWith(trigger);
        }
        return item.triggerBoats && target instanceof EntityBoat;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float damage) {
        if (isDead || !(damage > 0) || isEntityInvulnerable()) return false;
        if (worldObj.isRemote) return true;
        if (!source.isExplosion()) {
            if (!(source.getEntity() instanceof EntityPlayer)) return false;
            EntityPlayer player = (EntityPlayer) source.getEntity();
            ItemStack stack = new ItemStack(MCH_ItemNavalMine.getVariant(submerged));
            if (!MCH_VehicleBlockEdit.canEdit(worldObj, player, MathHelper.floor_double(posX),
                    MathHelper.floor_double(posY), MathHelper.floor_double(posZ), stack)) return false;
            if (!player.capabilities.isCreativeMode && worldObj.getGameRules().getGameRuleBooleanValue("doTileDrops"))
                entityDropItem(stack, 0);
        }
        setDead();
        return true;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        submerged = tag.getBoolean("Submerged");
        operator = tag.getString("Operator");
        armedAt = tag.getLong("ArmedAt");
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setBoolean("Submerged", submerged);
        tag.setString("Operator", operator);
        tag.setLong("ArmedAt", armedAt);
    }

    @Override public void writeSpawnData(ByteBuf buffer) { buffer.writeBoolean(submerged); }
    @Override public void readSpawnData(ByteBuf buffer) { submerged = buffer.readBoolean(); }
}
