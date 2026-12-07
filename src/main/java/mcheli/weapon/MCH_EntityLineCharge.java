package mcheli.weapon;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import io.netty.buffer.ByteBuf;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.wrapper.W_Entity;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public final class MCH_EntityLineCharge extends W_Entity implements IEntityAdditionalSpawnData {
    static final double SAMPLE_INTERVAL = 0.25D;
    static final int SETTLE_TICKS = 12;
    private static final int SETTLED_TICKS = 10;
    private static final double SURFACE_CLEARANCE = 0.22D;
    private static final double HEIGHT_SCALE = 128.0D;
    private static final int PATH = 16;
    private static final int SETTLE_PROGRESS = 17;

    private final List<Vec3> path = new ArrayList<>();
    private MCH_EntityBaseVehicle vehicle;
    private MCH_WeaponSet weaponSet;
    private Entity operator;
    private MCH_WeaponInfo info;
    private int vehicleId;
    private int weaponId;
    private int muzzleIndex;
    private int maxDistance;
    private float deploymentSpeed;
    private double launchX, launchY, launchZ;
    private double directionX, directionZ;
    private double distance;
    private int settleTicks;
    private String receivedPath = "";
    private double renderedDistance, previousRenderedDistance;
    private float renderedSettle, previousRenderedSettle;
    private Vec3 renderedMuzzle, previousRenderedMuzzle;

    public MCH_EntityLineCharge(World world) {
        super(world);
        setSize(0.25F, 0.25F);
        ignoreFrustumCheck = true;
    }

    MCH_EntityLineCharge(MCH_EntityBaseVehicle vehicle, int weaponId, MCH_WeaponParam prm, MCH_WeaponInfo info, double surface) {
        this(vehicle.worldObj);
        this.vehicle = vehicle;
        this.vehicleId = vehicle.getEntityId();
        this.weaponId = weaponId;
        this.weaponSet = vehicle.getWeapon(weaponId);
        this.muzzleIndex = weaponSet.getCurrentWeaponIndex();
        this.operator = prm.user;
        this.info = info;
        this.maxDistance = info.lineChargeDistance;
        this.deploymentSpeed = info.lineChargeSpeed;
        setLaunch(prm.posX, prm.posY, prm.posZ, prm.rotYaw, prm.rotPitch);
        path.add(groundPoint(0.0D, surface));
        publishPath();
    }

    private void setLaunch(double x, double y, double z, float yaw, float pitch) {
        launchX = x;
        launchY = y;
        launchZ = z;
        rotationYaw = yaw;
        rotationPitch = pitch;
        double radians = Math.toRadians(yaw);
        directionX = -Math.sin(radians);
        directionZ = Math.cos(radians);
        setPosition(x, y, z);
        previousRenderedMuzzle = renderedMuzzle = Vec3.createVectorHelper(x, y, z);
    }

    static double findLaunchSurface(World world, MCH_WeaponParam prm) {
        return findSurface(world, prm.posX, prm.posZ, prm.posY, 16);
    }

    private static double findSurface(World world, double x, double z, double top, int depth) {
        int bx = MathHelper.floor_double(x);
        int bz = MathHelper.floor_double(z);
        if (!world.blockExists(bx, 0, bz)) return Double.NaN;
        int highest = Math.min(world.getHeight() - 1, MathHelper.floor_double(top));
        int lowest = Math.max(0, highest - depth);
        for (int y = highest; y >= lowest; --y) {
            AxisAlignedBB box = world.getBlock(bx, y, bz).getCollisionBoundingBoxFromPool(world, bx, y, bz);
            if (box != null && x >= box.minX && x <= box.maxX && z >= box.minZ && z <= box.maxZ) {
                return box.maxY + SURFACE_CLEARANCE;
            }
        }
        return Double.NaN;
    }

    private Vec3 groundPoint(double along, double y) {
        return Vec3.createVectorHelper(launchX + along * directionX, y, launchZ + along * directionZ);
    }

    @Override
    protected void entityInit() {
        getDataWatcher().addObject(PATH, "");
        getDataWatcher().addObject(SETTLE_PROGRESS, Integer.valueOf(0));
    }

    @Override
    public void onUpdate() {
        if (isDead) return;
        if (worldObj.isRemote) {
            updateRenderPath();
            previousRenderedMuzzle = renderedMuzzle;
            Entity source = worldObj.getEntityByID(vehicleId);
            if (source instanceof MCH_EntityBaseVehicle) {
                MCH_WeaponSet set = ((MCH_EntityBaseVehicle) source).getWeapon(weaponId);
                if (set != weaponSet && set.getFirstWeapon() instanceof MCH_WeaponLineCharge) {
                    weaponSet = set;
                    set.trackLineCharge(this);
                }
                MCH_WeaponBase muzzle = set.getWeapon(muzzleIndex);
                if (muzzle instanceof MCH_WeaponLineCharge) {
                    Vec3 offset = muzzle.getShotPos(source);
                    renderedMuzzle = offset.addVector(source.posX, source.posY, source.posZ);
                }
            }
            return;
        }

        if (info == null || vehicle.isDead || vehicle.isDestroyed() || vehicle.getWeapon(weaponId) != weaponSet
                || worldObj.getEntityByID(vehicleId) != vehicle) {
            setDead();
            return;
        }

        if (settleTicks > 0) {
            if (++settleTicks >= SETTLE_TICKS + SETTLED_TICKS) {
                // Retire first so callbacks from explosions and block changes cannot detonate it again.
                setDead();
                int leadIn = (int) (info.lineChargeLeadIn / SAMPLE_INTERVAL);
                int armedSamples = path.size() - 1 - leadIn;
                if (armedSamples * SAMPLE_INTERVAL >= info.lineChargeMinimumLength && isClearOfLauncher(leadIn)) {
                    MCH_LineChargeBlast.detonate(this, operator, info, path.subList(leadIn, path.size()), directionX, directionZ);
                }
            } else if (settleTicks <= SETTLE_TICKS) {
                getDataWatcher().updateObject(SETTLE_PROGRESS, Integer.valueOf(settleTicks));
            }
            return;
        }

        distance = Math.min(maxDistance, distance + deploymentSpeed);
        int previousSize = path.size();
        while (path.size() * SAMPLE_INTERVAL <= distance) {
            double along = path.size() * SAMPLE_INTERVAL;
            Vec3 last = path.get(path.size() - 1);
            Vec3 next = groundPoint(along, 0.0D);
            double surface = findSurface(worldObj, next.xCoord, next.zCoord, last.yCoord + 2.0D, 14);
            if (!Double.isFinite(surface) || surface - last.yCoord > 1.55D || last.yCoord - surface > 4.0D) {
                if (path.size() == 1) {
                    setDead();
                    return;
                }
                beginSettling();
                break;
            }
            path.add(groundPoint(along, surface));
        }
        if (path.size() != previousSize) publishPath();
        if (distance >= maxDistance && settleTicks == 0) beginSettling();
    }

    private boolean isClearOfLauncher(int firstArmedSample) {
        if (info.lineChargeLauncherClearance <= 0.0F) return true;
        double blastReach = Math.max(2.0D * info.explosion,
                Math.max(info.explosionBlock * 1.3D / 0.75D, info.lineChargeWidth / 2.0D));
        // Leave room for the hull and plow even when the driver moves after launch.
        double clearance = blastReach + info.lineChargeLauncherClearance;
        for (int i = firstArmedSample; i < path.size(); ++i) {
            Vec3 point = path.get(i);
            double dx = point.xCoord - vehicle.posX;
            double dz = point.zCoord - vehicle.posZ;
            if (dx * dx + dz * dz < clearance * clearance) return false;
        }
        return true;
    }

    private void beginSettling() {
        settleTicks = 1;
        getDataWatcher().updateObject(SETTLE_PROGRESS, Integer.valueOf(settleTicks));
    }

    private void publishPath() {
        // Horizontal coordinates are implicit. Two bytes per height keep tracking snapshots bounded.
        ByteBuffer heights = ByteBuffer.allocate(path.size() * Short.BYTES);
        for (Vec3 point : path) heights.putShort((short) Math.round(point.yCoord * HEIGHT_SCALE));
        getDataWatcher().updateObject(PATH, Base64.getEncoder().encodeToString(heights.array()));
    }

    private void updateRenderPath() {
        String profile = getDataWatcher().getWatchableObjectString(PATH);
        if (!profile.equals(receivedPath)) {
            ByteBuffer heights = ByteBuffer.wrap(Base64.getDecoder().decode(profile));
            while (heights.remaining() >= Short.BYTES) {
                int index = heights.position() / Short.BYTES;
                double height = (heights.getShort() & 0xffff) / HEIGHT_SCALE;
                if (index >= path.size()) path.add(groundPoint(index * SAMPLE_INTERVAL, height));
            }
            receivedPath = profile;
        }

        previousRenderedDistance = renderedDistance;
        previousRenderedSettle = renderedSettle;
        if (info != null && !path.isEmpty()) {
            renderedDistance = Math.min((path.size() - 1) * SAMPLE_INTERVAL, renderedDistance + deploymentSpeed);
            renderedSettle = Math.min(getDataWatcher().getWatchableObjectInt(SETTLE_PROGRESS), renderedSettle + 1.0F);
        }
    }

    MCH_WeaponInfo getWeaponInfo() {
        return info;
    }

    List<Vec3> getRenderPath() {
        return path;
    }

    double getRenderDistance(float partialTick) {
        return previousRenderedDistance + (renderedDistance - previousRenderedDistance) * partialTick;
    }

    float getLiftFraction(float partialTick) {
        return 1.0F - (previousRenderedSettle + (renderedSettle - previousRenderedSettle) * partialTick) / SETTLE_TICKS;
    }

    Vec3 getRenderMuzzle(float partialTick) {
        return previousRenderedMuzzle.addVector((renderedMuzzle.xCoord - previousRenderedMuzzle.xCoord) * partialTick,
                (renderedMuzzle.yCoord - previousRenderedMuzzle.yCoord) * partialTick,
                (renderedMuzzle.zCoord - previousRenderedMuzzle.zCoord) * partialTick);
    }

    int getMaxDistance() {
        return maxDistance;
    }

    @Override
    public boolean isInRangeToRenderDist(double distanceSq) {
        return distanceSq < 256.0D * 256.0D;
    }

    @Override
    public void writeSpawnData(ByteBuf buffer) {
        buffer.writeDouble(launchX).writeDouble(launchY).writeDouble(launchZ);
        buffer.writeFloat(rotationYaw).writeFloat(rotationPitch);
        buffer.writeInt(vehicleId).writeInt(weaponId).writeInt(muzzleIndex);
        buffer.writeInt(maxDistance).writeFloat(deploymentSpeed);
        ByteBufUtils.writeUTF8String(buffer, info.name);
    }

    @Override
    public void readSpawnData(ByteBuf buffer) {
        setLaunch(buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readFloat(), buffer.readFloat());
        vehicleId = buffer.readInt();
        weaponId = buffer.readInt();
        muzzleIndex = buffer.readInt();
        maxDistance = buffer.readInt();
        deploymentSpeed = buffer.readFloat();
        info = MCH_WeaponInfoManager.get(ByteBufUtils.readUTF8String(buffer));
        // Forge applies the current watcher snapshot before calling readSpawnData.
        updateRenderPath();
        previousRenderedDistance = renderedDistance = Math.max(0, path.size() - 1) * SAMPLE_INTERVAL;
        previousRenderedSettle = renderedSettle = getDataWatcher().getWatchableObjectInt(SETTLE_PROGRESS);
    }

    @Override
    public boolean writeToNBTOptional(NBTTagCompound tag) {
        // In-flight charges are canceled when their chunk or world unloads.
        return false;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        setDead();
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {}
}
