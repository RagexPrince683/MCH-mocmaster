package mcheli.weapon;


import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
//import cuchaz.ships.EntityShip;
import mcheli.*;
import mcheli.aircraft.MCH_BaseVehicleBoundingBox;
import mcheli.aircraft.MCH_BoundingBox;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntityHitBox;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.aircraft.MCH_PacketNotifyHitBullet;
import mcheli.aircraft.MCH_VehicleComponent;
import mcheli.chain.MCH_EntityChain;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.mob.MCH_EntityGunner;
import mcheli.particles.MCH_ParticleParam;
import mcheli.particles.MCH_ParticlesUtil;
import mcheli.plane.MCP_EntityPlane;
import mcheli.ship.MCH_EntityShip;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.vehicle.MCH_EntityTurret;
import mcheli.wrapper.W_Entity;
import mcheli.wrapper.W_EntityPlayer;
import mcheli.wrapper.W_MovingObjectPosition;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.*;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.ForgeChunkManager.Ticket;
import net.minecraftforge.common.ForgeChunkManager.Type;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityCloudFX;
import net.minecraft.client.particle.EntityDiggingFX;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import mcheli.vector.Vector3f;
import mcheli.network.packets.PacketLockTarget;
import cpw.mods.fml.client.FMLClientHandler;
import org.lwjgl.opengl.GL11;

import java.util.*;

import static mcheli.MCH_Config.delayrangeloader;
import static mcheli.MCH_Config.bombletloader;

public abstract class MCH_EntityBaseBullet extends W_Entity implements MCH_IChunkLoader {

    public boolean shouldLoadChunksmain = false; // instance field


    public long idleStartTime = -1;
    private long lastTicketRequest = Long.MIN_VALUE;
    private boolean restoreOnNextTick;

    public static final int DATAWT_RESERVE1 = 26;
    public static final int DATAWT_TARGET_ENTITY = 27;
    public static final int DATAWT_MARKER_STAT = 28;
    public static final int DATAWT_NAME = 29;
    public static final int DATAWT_BULLET_MODEL = 30;
    public static final int DATAWT_BOMBLET_FLAG = 31;
    public Entity shootingEntity;
    public Entity shootingAircraft;
    private int countOnUpdate;
    public int explosionPower;
    public int explosionPowerInWater;
    private int power;
    private MCH_ProjectileDamage.Category damageCategory;
    private Map<String, Float> reactiveArmorProtection;
    public double acceleration;
    public double accelerationFactor;
    public Entity targetEntity;
    public int piercing;
    public int delayFuse;
    public int sprinkleTime;
    public byte isBomblet;
    private MCH_WeaponInfo weaponInfo;
    private boolean interceptedByAPS;
    private MCH_BulletModel model;
    public double prevPosX2;
    public double prevPosY2;
    public double prevPosZ2;
    public double prevMotionX;
    public double prevMotionY;
    public double prevMotionZ;
    private Ticket loaderTicket;
    public boolean bomblet;
    public boolean gravitydown;
    public boolean bigdelay;
    public int chemYield = 0;
    public double chemSpeed = 1.25;
    public int chemType = 0;
    private double launchX, launchY, launchZ;
    private boolean launchPositionSet;
    private MCH_PacketProjectileTrace debugTrace;
    private boolean updatingDebugTrace;
    private String savedShooter = "", savedAircraft = "", savedTarget = "";
    private int illuminationLostTicks;
    private long lastIlluminationTick = -100;


    //public int delayrangeloaderint = delayrangeloader;

    //public MCH_ConfigPrm delayrangeloaderconfigsetting = delayrangeloader;

    //private final MCH_Fuze fuze = new MCH_Fuze(this);;

    public int antiFlareTick;
    boolean doingTopAttack = false;
    boolean speedAddedFromAircraft = false;
    //private ForgeChunkManager.Ticket chunkLoaderTicket;
    //private List<ChunkCoordIntPair> loadedChunks = new ArrayList<>();

    //boolean isInRangeToRenderDist2;

    List<ChunkCoordIntPair> bulletLoadedChunks = new ArrayList<>();


    public MCH_EntityBaseBullet(World par1World) {
        super(par1World);
        this.countOnUpdate = 0;
        this.setSize(1.0F, 1.0F);
        super.prevRotationYaw = super.rotationYaw;
        super.prevRotationPitch = super.rotationPitch;
        this.targetEntity = null;
        this.setPower(1);
        this.acceleration = 1.0D;
        this.accelerationFactor = 1.0D;
        this.piercing = 0;
        this.explosionPower = 0;
        this.explosionPowerInWater = 0;
        this.delayFuse = 0;
        this.sprinkleTime = 0;
        this.isBomblet = -1;
        this.weaponInfo = null;
        super.ignoreFrustumCheck = true;
        if (par1World.isRemote) {
            this.model = null;
        }

    }

    //@Override
    //@SideOnly(Side.CLIENT)
    //public boolean isInRangeToRenderDist(double distance){
    //    return true;
    //}
    //already defined ln487 I dont want to mess with it given particles are already laggy as shit

    public MCH_EntityBaseBullet(World par1World, double px, double py, double pz, double mx, double my, double mz, float yaw, float pitch, double acceleration) {
        this(par1World);
        this.setSize(1.0F, 1.0F);
        this.setLocationAndAngles(px, py, pz, yaw, pitch);
        this.setPosition(px, py, pz);
        super.prevRotationYaw = yaw;
        super.prevRotationPitch = pitch;
        super.yOffset = 0.0F;
        acceleration = initialMotionSpeed(acceleration);

        double d = Math.sqrt(mx * mx + my * my + mz * mz);
        super.motionX = mx * acceleration / d;
        super.motionY = my * acceleration / d;
        super.motionZ = mz * acceleration / d;
        this.prevMotionX = super.motionX;
        this.prevMotionY = super.motionY;
        this.prevMotionZ = super.motionZ;
        this.acceleration = acceleration;
    }

    static double initialMotionSpeed(double acceleration) {
        return Math.min(acceleration, 3.9D);
    }

    static double straightFlightStep(MCH_WeaponInfo info) {
        double launch = MCH_WeaponBase.getEffectiveLaunchAcceleration(info, info.acceleration);
        return launch > 4.0D ? launch / 4.0D : 1.0D;
    }

    static boolean appliesSpeedFactor(MCH_WeaponInfo info, int tick) {
        return tick > info.speedFactorStartTick && tick < info.speedFactorEndTick;
    }

    static double horizontalDrag(boolean bomb, boolean dispenser, double acceleration) {
        return bomb || (dispenser && acceleration < 1.0E-4D) ? 0.999D : 1.0D;
    }

    static double gravityInMotionUnits(double gravity, double movementFactor) {
        // Motion is scaled when tracing and moving. Gravity is expressed in world blocks per tick squared.
        return gravity / movementFactor;
    }

    /** One bounded ticket per projectile, with a rolling swept-path footprint. */
    public void init(Ticket ticket) {
        if(worldObj.isRemote || ticket == null) return;
        if(loaderTicket != null || !shouldLoadChunks()
                || MCH_BulletChunkloadLimiter.activeChunkloadingBullets >= chunkLoaderLimit()) {
            if(ticket != loaderTicket) ForgeChunkManager.releaseTicket(ticket);
            return;
        }
        loaderTicket = ticket;
        ticket.bindEntity(this);
        ++MCH_BulletChunkloadLimiter.activeChunkloadingBullets;
        checkAndLoadChunks();
    }

    private static int chunkLoaderLimit() {
        return Math.max(0, Math.min(200, MCH_Config.MaxChunkloadingProjectiles.prmInt));
    }

    public boolean hasChunkTicket() { return loaderTicket != null; }

    public void prepareChunkLoading() {
        if(worldObj.isRemote) return;
        if(loaderTicket != null && !shouldLoadChunks()) clearBulletChunks();
        if(loaderTicket != null || !shouldLoadChunks()) return;
        long now = worldObj.getTotalWorldTime();
        if(lastTicketRequest != Long.MIN_VALUE && now - lastTicketRequest < 20) return;
        lastTicketRequest = now;
        if(MCH_BulletChunkloadLimiter.activeChunkloadingBullets < chunkLoaderLimit())
            init(ForgeChunkManager.requestTicket(MCH_MOD.instance, worldObj, Type.ENTITY));
    }

    public void checkAndLoadChunks() {
        loadChunksInBulletPath(getChunkX(), getChunkZ(), motionX * accelerationFactor, motionZ * accelerationFactor);
    }

    public void loadNeighboringChunks(int chunkX, int chunkZ) { checkAndLoadChunks(); }

    public void loadChunksInBulletPath(int currentChunkX, int currentChunkZ, double dx, double dz) {
        if(worldObj.isRemote || loaderTicket == null || isDead) return;
        int minX = (MathHelper.floor_double(Math.min(posX, posX + dx) - 1) >> 4) - 1;
        int maxX = (MathHelper.floor_double(Math.max(posX, posX + dx) + 1) >> 4) + 1;
        int minZ = (MathHelper.floor_double(Math.min(posZ, posZ + dz) - 1) >> 4) - 1;
        int maxZ = (MathHelper.floor_double(Math.max(posZ, posZ + dz) + 1) >> 4) + 1;
        int budget = Math.min(loaderTicket.getChunkListDepth(), Math.max(1, Math.min(64, MCH_Config.ProjectileChunkBudget.prmInt)));
        long count = (long)(maxX - minX + 1) * (maxZ - minZ + 1);
        if(!Double.isFinite(dx) || !Double.isFinite(dz) || count > budget || count <= 0) {
            // Never cross terrain whose collision data cannot be made available within the budget.
            setDead();
            return;
        }
        Set<ChunkCoordIntPair> next = new LinkedHashSet<ChunkCoordIntPair>();
        for(int x = minX; x <= maxX; ++x) for(int z = minZ; z <= maxZ; ++z) next.add(new ChunkCoordIntPair(x, z));
        for(ChunkCoordIntPair chunk : bulletLoadedChunks) if(!next.contains(chunk)) ForgeChunkManager.unforceChunk(loaderTicket, chunk);
        for(ChunkCoordIntPair chunk : next) {
            if(!bulletLoadedChunks.contains(chunk)) ForgeChunkManager.forceChunk(loaderTicket, chunk);
            worldObj.getChunkFromChunkCoords(chunk.chunkXPos, chunk.chunkZPos);
        }
        bulletLoadedChunks.clear();
        bulletLoadedChunks.addAll(next);
    }

    public void setLocationAndAngles(double par1, double par3, double par5, float par7, float par8) {
        super.setLocationAndAngles(par1, par3, par5, par7, par8);
        this.prevPosX2 = par1;
        this.prevPosY2 = par3;
        this.prevPosZ2 = par5;
    }

    protected void entityInit() {
        super.entityInit();
        //init(ForgeChunkManager.requestTicket(MCH_MOD.instance, worldObj, Type.ENTITY));
        //fuck you mother blyat cyka causing me so much pain if you did this I SWEARRRR
        this.getDataWatcher().addObject(27, Integer.valueOf(0));
        this.getDataWatcher().addObject(29, String.valueOf(""));
        this.getDataWatcher().addObject(30, String.valueOf(""));
        this.getDataWatcher().addObject(31, Byte.valueOf((byte) 0));
    }

    public void setName(String s) {
        if (s != null && !s.isEmpty()) {
            this.weaponInfo = MCH_WeaponInfoManager.get(s);
            if (this.weaponInfo != null) {
                if (!super.worldObj.isRemote) {
                    this.getDataWatcher().updateObject(29, String.valueOf(s));
                }

                this.onSetWeasponInfo();
            }
        }

    }

    public String getName() {
        return this.getDataWatcher().getWatchableObjectString(29);
    }

    public MCH_WeaponInfo getInfo() {
        return this.weaponInfo;
    }

    public MCH_ProjectileDamage.Category getDamageCategory() {
        if (this.damageCategory != null) return this.damageCategory;
        return this.weaponInfo != null ? this.weaponInfo.getDamageCategory() : MCH_ProjectileDamage.Category.LEGACY;
    }

    public void onSetWeasponInfo() {

        this.gravitydown = this.getInfo().gravity < 0.0F;

        if(this.getInfo().bomblet >= (float)MCH_Config.bombletloader.prmInt && this.sprinkleTime <= 0) { //default parameter for bombletloader is 10
            this.bomblet = true;
            //this.getInfo().bombletSTime
        } else {
            this.bomblet = false;
        }

        if(this.getInfo().delay < (float)MCH_Config.delayrangeloader.prmInt) { //todone implement config setting here
            //default parameter for delayrangeloader is 5
            //< delayrangeloaderconfigsetting
            this.bigdelay = false;
        } else {
            this.bigdelay = true;
        }

        if (!super.worldObj.isRemote) {
            this.isBomblet = 0;
        }

        if (this.getInfo().bomblet > 0) {
            this.sprinkleTime = this.getInfo().bombletSTime;
        }

        this.piercing = this.getInfo().piercing;
        if (this instanceof MCH_EntityBullet || (this instanceof MCH_EntityRocket && this.isBomblet == 0)) {
            double step = straightFlightStep(this.getInfo());
            if (step > 1.0D) this.accelerationFactor = step;
        }

    }
    //todone add a gravity check here

    public void setDead() {
        clearBulletChunks();
        super.setDead();
        if (this.vehicleContacts != null && !this.resolvingVehicleContacts) {
            this.resolvingVehicleContacts = true;
            try {
                this.finishVehicleContacts(null);
            } finally {
                this.resolvingVehicleContacts = false;
            }
        }
        if (!this.updatingDebugTrace) this.publishDebugTrace();
    }

    public boolean canBeInterceptedByAPS() {
        return !interceptedByAPS && !isDead && isBomblet == 0 && getInfo() != null
                && getInfo().isAPSInterceptableByDefault();
    }

    public boolean canBeInterceptedByAPS(MCH_EntityBaseVehicle vehicle) {
        return canBeInterceptedByAPS() && terminalVehicleImpact == null && !hasHitEntity(vehicle);
    }

    public boolean isInterceptedByAPS() { return interceptedByAPS; }

    public boolean interceptByAPS() {
        if (worldObj.isRemote || !canBeInterceptedByAPS()) return false;
        interceptedByAPS = true;
        setTargetEntity(null);
        setDead();
        return true;
    }

    public void setBomblet() {
        this.isBomblet = 1;
        this.sprinkleTime = 0;
        super.dataWatcher.updateObject(31, Byte.valueOf((byte) 1));
    }

    public byte getBomblet() {
        return super.dataWatcher.getWatchableObjectByte(31);
    }

    public void setTargetEntity(Entity entity) {
        this.targetEntity = entity;
        this.savedTarget = "";
        if (!super.worldObj.isRemote) {
            if (entity != null) {
                this.getDataWatcher().updateObject(27, Integer.valueOf(W_Entity.getEntityId(entity)));
            } else {
                this.getDataWatcher().updateObject(27, Integer.valueOf(0));
            }
        }

    }

    public void refreshIllumination(Entity entity) {
        if(entity == null) { lastIlluminationTick = worldObj.getTotalWorldTime() - 11; return; }
        setTargetEntity(entity);
        lastIlluminationTick = worldObj.getTotalWorldTime();
        illuminationLostTicks = 0;
    }

    private void restoreReferences() {
        Entity shooter = MCH_TargetingServer.loadedEntity(worldObj, savedShooter);
        Entity aircraft = MCH_TargetingServer.loadedEntity(worldObj, savedAircraft);
        Entity target = MCH_TargetingServer.loadedEntity(worldObj, savedTarget);
        if(shooter != null) { shootingEntity = shooter; savedShooter = ""; }
        if(aircraft != null) { shootingAircraft = aircraft; savedAircraft = ""; }
        if(target != null) { setTargetEntity(target); savedTarget = ""; }
    }

    protected String getShootingOperatorId() {
        return shootingEntity != null ? shootingEntity.getUniqueID().toString() : savedShooter;
    }

    protected String getShootingVehicleId() {
        return shootingAircraft != null ? shootingAircraft.getUniqueID().toString() : savedAircraft;
    }

    public boolean wasFiredBy(MCH_EntityBaseVehicle vehicle) {
        return shootingAircraft == vehicle || (shootingAircraft != null
                ? vehicle.getUniqueID().equals(shootingAircraft.getUniqueID())
                : !savedAircraft.isEmpty() && savedAircraft.equals(vehicle.getUniqueID().toString()));
    }

    public void clientSetTargetEntity(Entity entity) {
        if(super.worldObj.isRemote) {
            this.targetEntity = entity;
            if(entity != null) {
                MCH_MOD.getPacketHandler().sendToServer(new PacketLockTarget(entity.getEntityId(), this.getEntityId()));
            } else {
                MCH_MOD.getPacketHandler().sendToServer(new PacketLockTarget(0, this.getEntityId()));
            }
        }

    }

    public int getTargetEntityID() {
        return this.targetEntity != null ? W_Entity.getEntityId(this.targetEntity) : this.getDataWatcher().getWatchableObjectInt(27);
    }

    public MCH_BulletModel getBulletModel() {
        if (this.getInfo() == null) {
            return null;
        } else if (this.isBomblet < 0) {
            return null;
        } else {
            if (this.model == null) {
                if (this.isBomblet == 1) {
                    this.model = this.getInfo().bombletModel;
                } else {
                    this.model = this.getInfo().bulletModel;
                }

                if (this.model == null) {
                    this.model = this.getDefaultBulletModel();
                }
            }

            return this.model;
        }
    }

    public abstract MCH_BulletModel getDefaultBulletModel();

    public void sprinkleBomblet() {
    }

    public void spawnExplosionParticle(String name, int num, float size) {
        if (super.worldObj.isRemote) {
            if (name.isEmpty() || num < 1 || num > 50) {
                return;
            }

            double x = (super.posX - super.prevPosX) / (double) num;
            double y = (super.posY - super.prevPosY) / (double) num;
            double z = (super.posZ - super.prevPosZ) / (double) num;
            double x2 = (super.prevPosX - this.prevPosX2) / (double) num;
            double y2 = (super.prevPosY - this.prevPosY2) / (double) num;
            double z2 = (super.prevPosZ - this.prevPosZ2) / (double) num;

            //if (this.shouldRenderRocketTrail() && name != "rocket") {
            //   double calculatedValue = 40;
            //   //x -= super.motionX * (double)calculatedValue;
            //   //y -= super.motionY * (double)calculatedValue;
            //   //z -= super.motionZ * (double)calculatedValue;
            //}

            int i;
            if (name.equals("explode")) {
                for (i = 0; i < num; ++i) {
                    MCH_ParticleParam prm = new MCH_ParticleParam(super.worldObj, "smoke", (super.prevPosX + x * (double) i + this.prevPosX2 + x2 * (double) i) / 2.0D, (super.prevPosY + y * (double) i + this.prevPosY2 + y2 * (double) i) / 2.0D, (super.prevPosZ + z * (double) i + this.prevPosZ2 + z2 * (double) i) / 2.0D);
                    prm.size = size + super.rand.nextFloat();
                    MCH_ParticlesUtil.spawnParticle(prm);
                }
            } else {
                for (i = 0; i < num; ++i) {
                    MCH_ParticlesUtil.DEF_spawnParticle(name, (super.prevPosX + x * (double) i + this.prevPosX2 + x2 * (double) i) / 2.0D, (super.prevPosY + y * (double) i + this.prevPosY2 + y2 * (double) i) / 2.0D, (super.prevPosZ + z * (double) i + this.prevPosZ2 + z2 * (double) i) / 2.0D, 0.0D, 0.0D, 0.0D, 50.0F);
                }
            }
        }

    }

    public void DEF_spawnParticle(String name, int num, float size) {
        if (super.worldObj.isRemote) {
            if (name.isEmpty() || num < 1 || num > 50) {
                return;
            }

            double x = (super.posX - super.prevPosX) / (double) num;
            double y = (super.posY - super.prevPosY) / (double) num;
            double z = (super.posZ - super.prevPosZ) / (double) num;
            double x2 = (super.prevPosX - this.prevPosX2) / (double) num;
            double y2 = (super.prevPosY - this.prevPosY2) / (double) num;
            double z2 = (super.prevPosZ - this.prevPosZ2) / (double) num;

            for (int i = 0; i < num; ++i) {
                MCH_ParticlesUtil.DEF_spawnParticle(name, (super.prevPosX + x * (double) i + this.prevPosX2 + x2 * (double) i) / 2.0D, (super.prevPosY + y * (double) i + this.prevPosY2 + y2 * (double) i) / 2.0D, (super.prevPosZ + z * (double) i + this.prevPosZ2 + z2 * (double) i) / 2.0D, 0.0D, 0.0D, 0.0D, 150.0F);
            }
        }

    }





    public int getCountOnUpdate() {
        return this.countOnUpdate;
    }

    public void clearCountOnUpdate() {
        this.countOnUpdate = 0;
    }

    @SideOnly(Side.CLIENT)
    public boolean isInRangeToRenderDist(double par1) {
        double d1 = super.boundingBox.getAverageEdgeLength() * 4.0D;
        d1 *= 64.0D;
        return par1 < d1 * d1;
    }

    public void setParameterFromWeapon(MCH_WeaponBase w, Entity entity, Entity user) {
        this.explosionPower = w.explosionPower;
        this.explosionPowerInWater = w.explosionPowerInWater;
        this.setPower(w.power);
        this.damageCategory = w.getInfo() != null ? w.getInfo().getDamageCategory() : MCH_ProjectileDamage.Category.LEGACY;
        this.chemYield = w.chemYield;
        this.chemSpeed = w.chemSpeed;
        this.chemType = w.chemType;
        this.piercing = w.piercing;
        this.shootingAircraft = entity;
        this.shootingEntity = user;
    }

    public void setParameterFromWeapon(MCH_EntityBaseBullet b, Entity entity, Entity user) {
        this.explosionPower = b.explosionPower;
        this.chemYield = b.chemYield;
        this.chemSpeed = b.chemSpeed;
        this.chemType = b.chemType;
        this.explosionPowerInWater = b.explosionPowerInWater;
        this.setPower(b.getPower());
        this.damageCategory = b.getDamageCategory();
        this.piercing = b.piercing;
        this.shootingAircraft = entity;
        this.shootingEntity = user;
    }

    public void setMotion(double targetX, double targetY, double targetZ) {
        double d6 = (double) Math.sqrt(targetX * targetX + targetY * targetY + targetZ * targetZ);
        super.motionX = targetX * this.acceleration / d6;
        super.motionY = targetY * this.acceleration / d6;
        super.motionZ = targetZ * this.acceleration / d6;
    }

    public void guidanceToTarget(double targetPosX, double targetPosY, double targetPosZ) {
        this.guidanceToTarget(targetPosX, targetPosY, targetPosZ, 1.0F);
    }

    public void guidanceToTarget(double targetPosX, double targetPosY, double targetPosZ, float accelerationFactor) {
        if (isHomingExpired()) {
            return;
        }

        // Calculate the difference between the target position and the current entity position
        double tx = targetPosX - super.posX;  // Difference between target X coordinate and current entity X coordinate
        double ty = targetPosY - super.posY;  // Difference between target Y coordinate and current entity Y coordinate
        double tz = targetPosZ - super.posZ;  // Difference between target Z coordinate and current entity Z coordinate

        // Calculate the distance between the target and the current entity
        double d = Math.sqrt(tx * tx + ty * ty + tz * tz);

        if(d < 1.0E-9D) return;

        // Calculate the acceleration component on each axis
        double mx = tx * this.acceleration / d;  // Acceleration component on X axis
        double my = ty * this.acceleration / d;  // Acceleration component on Y axis
        double mz = tz * this.acceleration / d;  // Acceleration component on Z axis

        // Calculate the missile's movement direction
        Vector3f missileDirection = new Vector3f((float)super.motionX, (float)super.motionY, (float)super.motionZ);

        // Calculate the target direction (from missile to target)
        Vector3f targetDirection = new Vector3f((float)tx, (float)ty, (float)tz);

        // Calculate the angle between the missile movement direction and the target direction (in radians)
        double angle = Math.abs(Vector3f.angle(missileDirection, targetDirection));

        // Set the maximum allowed angle threshold (in radians)
        double maxAllowedAngle = Math.toRadians(getInfo().maxDegreeOfMissile);  // This value can be adjusted as needed, 10 degrees is an example

        // If the angle exceeds the maximum allowed value, release lock
        if (angle > maxAllowedAngle && !doingTopAttack) {
            setTargetEntity(null);
            return;
        }

        // Calculate the target's velocity vector
        Vector3f targetVelocity = targetEntity == null ? new Vector3f(0, 0, 0) : new Vector3f(targetEntity.motionX, targetEntity.motionY, targetEntity.motionZ);
        double velocityAngle = Math.toDegrees(Math.abs(Vector3f.angle(missileDirection, targetVelocity)));
        if (velocityAngle > getInfo().pdHDNMaxDegree) {
            setTargetEntity(null);
            return;
        }

        if(this instanceof MCH_EntityAAMissile
                && MCH_WeaponGuidanceSystem.getTargetDomain(targetEntity, weaponInfo.lockMinHeight)
                != MCH_WeaponGuidanceSystem.TargetDomain.AIR) {
            setTargetEntity(null);
            return;
        }

        // Use a smooth weighted average to update the current entity's motion speed
        super.motionX = super.motionX + (mx - super.motionX) * getInfo().turningFactor;  // Smooth transition of X-axis velocity
        super.motionY = super.motionY + (my - super.motionY) * getInfo().turningFactor;  // Smooth transition of Y-axis velocity
        super.motionZ = super.motionZ + (mz - super.motionZ) * getInfo().turningFactor;  // Smooth transition of Z-axis velocity

        // Calculate the entity's rotation angle toward the target (Yaw direction)
        double a = (float)Math.atan2(super.motionZ, super.motionX);  // Calculate horizontal angle (Yaw)
        super.rotationYaw = (float)(a * 180.0D / 3.141592653589793D) - 90.0F;  // Convert to degrees and set entity rotation Yaw

        // Calculate the entity's pitch angle (Pitch direction)
        double r = Math.sqrt(super.motionX * super.motionX + super.motionZ * super.motionZ);  // Calculate horizontal speed magnitude
        super.rotationPitch = -((float)(Math.atan2(super.motionY, r) * 180.0D / 3.141592653589793D));  // Calculate and set Pitch angle
    }

    protected boolean isHomingExpired() {
        return getInfo().tickEndHoming > 0 && ticksExisted > getInfo().tickEndHoming;
    }

    public boolean checkValid() {
        if(getInfo() == null || !Double.isFinite(posX) || !Double.isFinite(posY) || !Double.isFinite(posZ)
                || !Double.isFinite(motionX) || !Double.isFinite(motionY) || !Double.isFinite(motionZ)) return false;
        if(!launchPositionSet) { launchX = posX; launchY = posY; launchZ = posZ; launchPositionSet = true; }
        double dx = posX - launchX, dz = posZ - launchZ;
        return dx * dx + dz * dz < getInfo().maxTravelDistance * getInfo().maxTravelDistance;
    }

    protected double getLaunchY() { return launchPositionSet ? launchY : posY; }

    public double getGuidanceDistance(double legacyRange) {
        return getInfo() != null && getInfo().maxGuidanceDistance > 0 ? getInfo().maxGuidanceDistance : legacyRange;
    }

    public float getGravity() {
        return this.getInfo() != null ? this.getInfo().gravity : 0.0F;
    }

    public float getGravityInWater() {
        return this.getInfo() != null ? this.getInfo().gravityInWater : 0.0F;
    }

    @Override
    public void onUpdate() {
        if (this.isDead) return;
        if (!worldObj.isRemote && MCH_Config.TestMode.prmBool
                && this.shootingEntity instanceof net.minecraft.entity.player.EntityPlayerMP && !this.launchPositionSet) {
            Vec3 spawn = Vec3.createVectorHelper(posX, posY, posZ);
            Vec3 direction = Vec3.createVectorHelper(motionX, motionY, motionZ).normalize();
            if (MCH_SightTrace.finite(spawn) && MCH_SightTrace.finite(direction)) {
                this.debugTrace = new MCH_PacketProjectileTrace();
                this.debugTrace.projectileId = this.getEntityId();
                this.debugTrace.dimension = this.dimension;
                this.debugTrace.weapon = this.getName();
                this.debugTrace.spawn = spawn;
                this.debugTrace.direction = direction;
                this.debugTrace.point(spawn);
            }
        }
        if (!MCH_Config.TestMode.prmBool) this.debugTrace = null;
        this.updatingDebugTrace = this.debugTrace != null;
        try {
            this.updateProjectile();
        } finally {
            this.updatingDebugTrace = false;
            if (this.debugTrace != null) {
                if (!this.isDead) this.debugTrace.point(Vec3.createVectorHelper(posX, posY, posZ));
                if (this.isDead || this.countOnUpdate % 10 == 0) this.publishDebugTrace();
            }
        }
    }

    private void publishDebugTrace() {
        if (this.debugTrace == null || !MCH_Config.TestMode.prmBool
                || !(this.shootingEntity instanceof net.minecraft.entity.player.EntityPlayerMP)) return;
        if (this.isDead && "in flight".equals(this.debugTrace.outcome)) {
            this.debugTrace.outcome = this.interceptedByAPS ? "intercepted by APS" : "removed";
        }
        this.debugTrace.publish((net.minecraft.entity.player.EntityPlayerMP)this.shootingEntity);
        if (this.isDead) this.debugTrace = null;
    }

    private void traceOutcome(String reason) {
        if (this.debugTrace != null) this.debugTrace.outcome = reason;
    }

    public boolean hasDebugTrace() { return this.debugTrace != null && MCH_Config.TestMode.prmBool; }

    public void traceDamage(String report) {
        if (this.hasDebugTrace()) this.debugTrace.report(report);
    }

    private void updateProjectile() {

        if(isDead) return;
        if(!worldObj.isRemote && (restoreOnNextTick || ticksExisted % 20 == 0)) { restoreReferences(); restoreOnNextTick = false; }
        if(!launchPositionSet) {
            launchX = posX; launchY = posY; launchZ = posZ; launchPositionSet = true;
        }
        prepareChunkLoading();
        if(isDead) return;
        if(!worldObj.isRemote) {
            if (getInfo() != null && shootingAircraft instanceof MCH_EntityBaseVehicle && !speedAddedFromAircraft && getInfo().speedDependsAircraft) {
                MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle) shootingAircraft;
                double s = Math.sqrt(ac.motionX * ac.motionX + ac.motionY * ac.motionY + ac.motionZ * ac.motionZ);
                acceleration += s;
                double d = Math.sqrt(motionX * motionX + motionY * motionY + motionZ * motionZ);
                if(d < 1.0E-9D) { setDead(); return; }
                super.motionX = motionX * acceleration / d;
                super.motionY = motionY * acceleration / d;
                super.motionZ = motionZ * acceleration / d;
                speedAddedFromAircraft = true;
            }
        }



        if (super.worldObj.isRemote && this.countOnUpdate == 0) {
            int f3 = this.getTargetEntityID();
            if (f3 > 0) {
                this.setTargetEntity(super.worldObj.getEntityByID(f3));
            }
        }

        if(!worldObj.isRemote && getInfo() != null && ticksExisted >= getInfo().maxProjectileTicks) {
            this.traceOutcome("maximum projectile lifetime");
            setDead(); return;
        }
        if(!worldObj.isRemote && getInfo() != null && getInfo().passiveRadar) {
            Entity illuminated = MCH_TargetingServer.illuminatedTarget(this);
            if(illuminated != null) { setTargetEntity(illuminated); illuminationLostTicks = 0; }
            else if(worldObj.getTotalWorldTime() - lastIlluminationTick > 10 && ++illuminationLostTicks > getInfo().passiveRadarLockOutCount) setTargetEntity(null);
        }
        if (this.prevMotionX != super.motionX || this.prevMotionY != super.motionY || this.prevMotionZ != super.motionZ) {
            double motionX2 = (double) ((float) Math.atan2(super.motionZ, super.motionX));
            super.rotationYaw = (float) (motionX2 * 180.0D / 3.141592653589793D) - 90.0F;
            double r = Math.sqrt(super.motionX * super.motionX + super.motionZ * super.motionZ);
            super.rotationPitch = -((float) (Math.atan2(super.motionY, r) * 180.0D / 3.141592653589793D));
        }

        this.prevMotionX = super.motionX;
        this.prevMotionY = super.motionY;
        this.prevMotionZ = super.motionZ;
        ++this.countOnUpdate;
        if (this.countOnUpdate > 10000000) {
            this.clearCountOnUpdate();
        }

        this.prevPosX2 = super.prevPosX;
        this.prevPosY2 = super.prevPosY;
        this.prevPosZ2 = super.prevPosZ;
        super.onUpdate();

        if (this.getInfo() == null) {
            if (this.countOnUpdate >= 2) {
                MCH_Lib.Log((Entity) this, "##### MCH_EntityBaseBullet onUpdate() Weapon info null %d, %s, Name=%s",
                        new Object[]{Integer.valueOf(W_Entity.getEntityId(this)), this.getEntityName(), this.getName()});
                System.out.println("ENTITY IS NULL!!!");
                this.setDead();
                return;
            }

            this.setName(this.getName());
            if (this.getInfo() == null) {
                return;
            }
        }

        if (super.worldObj.isRemote && this.isBomblet < 0) {
            this.isBomblet = this.getBomblet();
        }

        if (!super.worldObj.isRemote) {
            if (super.posY < 256 && !super.worldObj.blockExists(MathHelper.floor_double(posX), MathHelper.floor_double(posY), MathHelper.floor_double(posZ))) {
                this.traceOutcome("position outside the loaded world");
                this.setDead();
                return;
            }

            if (!this.checkValid()) {
                this.traceOutcome("invalid projectile or outside firing range");
                this.setDead();
                System.out.println("entity is not valid");
                return;
            }

            if (this.delayFuse > 0 && --this.delayFuse == 0) {
                this.onUpdateTimeout();
                this.traceOutcome("impact fuse expired");
                this.setDead();
                return;
            }

            if(this.getInfo().timeFuse > 0 && this.getCountOnUpdate() > this.getInfo().timeFuse) {
                this.onUpdateTimeout();
                this.traceOutcome("time fuse expired");
                this.setDead();
                return;
            }

            if(this.getInfo().explosionAltitude > 0 && MCH_Lib.getBlockIdY(this, 3, -this.getInfo().explosionAltitude) != 0) {
                MovingObjectPosition movingObjectPosition = new MovingObjectPosition((int)super.posX, (int)super.posY, (int)super.posZ, 0,
                        Vec3.createVectorHelper(super.posX, super.posY, super.posZ));
                this.onImpact(movingObjectPosition, 1.0F);
            }
        }

        // Apply gravity effects based on whether it's in water
        if(!this.isInWater()) {
            if(appliesSpeedFactor(getInfo(), ticksExisted)) {
                // Calculates current total speed
                double currentSpeed = Math.sqrt(
                        motionX * motionX +
                                motionY * motionY +
                                motionZ * motionZ
                );

                if(currentSpeed > 0) { // Avoids division by zero
                    // Gets unit vector in velocity direction
                    double dirX = motionX / currentSpeed;
                    double dirY = motionY / currentSpeed;
                    double dirZ = motionZ / currentSpeed;

                    // Adds fixed increment along velocity direction
                    motionX += dirX * getInfo().speedFactor;
                    motionY += dirY * getInfo().speedFactor;
                    motionZ += dirZ * getInfo().speedFactor;
                    acceleration += getInfo().speedFactor;
                }
            }
            super.motionY += gravityInMotionUnits(this.getGravity(), this.accelerationFactor);
        } else {
            super.motionY += gravityInMotionUnits(this.getGravityInWater(), this.accelerationFactor);
        }

        if(!worldObj.isRemote) {
            if(loaderTicket != null) checkAndLoadChunks();
            if(isDead) return;
            Vec3 start = Vec3.createVectorHelper(posX, posY, posZ);
            Vec3 end = start.addVector(motionX * accelerationFactor, motionY * accelerationFactor, motionZ * accelerationFactor);
            if(!worldObj.getChunkProvider().chunkExists(MathHelper.floor_double(end.xCoord) >> 4, MathHelper.floor_double(end.zCoord) >> 4)) {
                this.traceOutcome("destination chunk unavailable");
                setDead(); return;
            }
        }
        boolean stoppedAtContact = this.getInfo().delayFuse > 0 && this.updateDelayedBlockContact();
        if (this.getInfo().delayFuse <= 0) {
            this.onUpdateCollided();
        }
        if(isDead) return;

        // Apply bullet's motion
        if (!stoppedAtContact) {
            super.posX += super.motionX * this.accelerationFactor;
            super.posY += super.motionY * this.accelerationFactor;
            super.posZ += super.motionZ * this.accelerationFactor;
        }

        if (super.worldObj.isRemote) {
            this.updateSplash();
        }

        // Handle water particles if in water
        if (this.isInWater()) {
            float motionX3 = 0.25F;
            super.worldObj.spawnParticle("bubble", super.posX - super.motionX * (double) motionX3,
                    super.posY - super.motionY * (double) motionX3,
                    super.posZ - super.motionZ * (double) motionX3,
                    super.motionX, super.motionY, super.motionZ);
        }

        this.setPosition(super.posX, super.posY, super.posZ);
    }




    public void updateSplash() {
        if (this.getInfo() != null) {
            if (this.getInfo().power > 0) {
                if (!W_WorldFunc.isBlockWater(super.worldObj, (int) (super.prevPosX + 0.5D), (int) (super.prevPosY + 0.5D), (int) (super.prevPosZ + 0.5D)) && W_WorldFunc.isBlockWater(super.worldObj, (int) (super.posX + 0.5D), (int) (super.posY + 0.5D), (int) (super.posZ + 0.5D))) {
                    double x = super.posX - super.prevPosX;
                    double y = super.posY - super.prevPosY;
                    double z = super.posZ - super.prevPosZ;
                    double d = Math.sqrt(x * x + y * y + z * z);
                    if (d <= 0.15D) {
                        return;
                    }

                    x /= d;
                    y /= d;
                    z /= d;
                    double px = super.prevPosX;
                    double py = super.prevPosY;
                    double pz = super.prevPosZ;

                    for (int i = 0; (double) i <= d; ++i) {
                        px += x;
                        py += y;
                        pz += z;
                        if (W_WorldFunc.isBlockWater(super.worldObj, (int) (px + 0.5D), (int) (py + 0.5D), (int) (pz + 0.5D))) {
                            float pwr = this.getInfo().power < 20 ? (float) this.getInfo().power : 20.0F;
                            int n = super.rand.nextInt(1 + (int) pwr / 3) + (int) pwr / 2 + 1;
                            pwr *= 0.03F;

                            for (int j = 0; j < n; ++j) {
                                MCH_ParticleParam prm = new MCH_ParticleParam(super.worldObj, "splash", px, py + 0.5D, pz, (double) pwr * (super.rand.nextDouble() - 0.5D) * 0.3D, (double) pwr * (super.rand.nextDouble() * 0.5D + 0.5D) * 1.8D, (double) pwr * (super.rand.nextDouble() - 0.5D) * 0.3D, pwr * 5.0F);
                                MCH_ParticlesUtil.spawnParticle(prm);
                            }

                            return;
                        }
                    }
                }

            }
        }
    }

    public void onUpdateTimeout() {
        if (interceptedByAPS) return;
        if (this.isInWater()) {
            if (this.explosionPowerInWater > 0) {
                this.newExplosion(super.posX, super.posY, super.posZ, (float) this.explosionPowerInWater, (float) this.explosionPowerInWater, true);
            }
        } else if (this.explosionPower > 0) {
            this.newExplosion(super.posX, super.posY, super.posZ, (float) this.explosionPower, (float) this.getInfo().explosionBlock, false);
        } else if (this.explosionPower < 0) {
            this.playExplosionSound();
        }

    }

    public void onUpdateBomblet() {
        if (!super.worldObj.isRemote && this.sprinkleTime > 0 && !super.isDead) {
            --this.sprinkleTime;
            if (this.sprinkleTime == 0) {
                //  if (this.isTVGuided) {
                //
                //  }
                for (int i = 0; i < this.getInfo().bomblet; ++i) {
                    this.sprinkleBomblet();
                }
                //todo if the z alignment doesn't work make this logic more sound by ensuring that the bomblet variable is even defined
                //System.out.println("set dead BOMBLET EDITION");
                this.setDead();
            }
        }

    }

    public void boundBullet(int sideHit) {
        switch (sideHit) {
            case 0:
                if (super.motionY > 0.0D) {
                    super.motionY = -super.motionY * (double) this.getInfo().bound;
                }
                break;
            case 1:
                if (super.motionY < 0.0D) {
                    super.motionY = -super.motionY * (double) this.getInfo().bound;
                }
                break;
            case 2:
                if (super.motionZ > 0.0D) {
                    super.motionZ = -super.motionZ * (double) this.getInfo().bound;
                }
                break;
            case 3:
                if (super.motionZ < 0.0D) {
                    super.motionZ = -super.motionZ * (double) this.getInfo().bound;
                }
                break;
            case 4:
                if (super.motionX > 0.0D) {
                    super.motionX = -super.motionX * (double) this.getInfo().bound;
                }
                break;
            case 5:
                if (super.motionX < 0.0D) {
                    super.motionX = -super.motionX * (double) this.getInfo().bound;
                }
        }

    }

    private boolean updateDelayedBlockContact() {
        if (interceptedByAPS) return false;
        Vec3 start = Vec3.createVectorHelper(posX, posY, posZ);
        Vec3 end = start.addVector(motionX * accelerationFactor, motionY * accelerationFactor, motionZ * accelerationFactor);
        MCH_SightTrace.Result path = MCH_SightTrace.projectile(worldObj, start, end,
                worldObj.isRemote ? null : this::breakCover);
        if (path.hit == null) {
            if (!path.complete && !worldObj.isRemote) {
                this.traceOutcome("block trace incomplete");
                setDead();
                return true;
            }
            return false;
        }

        Vec3 contact = path.hit.hitVec;
        int side = path.hit.sideHit;
        if (this.debugTrace != null) this.debugTrace.contact(contact);
        this.boundBullet(side);
        if (this.delayFuse == 0) this.delayFuse = this.getInfo().delayFuse;
        // Finish this tick at the struck face so a non-bouncing round can settle there.
        double clearance = 1.0E-5D;
        this.setPosition(contact.xCoord + Facing.offsetsXForSide[side] * clearance,
                contact.yCoord + Facing.offsetsYForSide[side] * clearance,
                contact.zCoord + Facing.offsetsZForSide[side] * clearance);
        return true;
    }

    protected void onUpdateCollided() {
        if (interceptedByAPS) return;
        double mx = super.motionX * this.accelerationFactor;
        double my = super.motionY * this.accelerationFactor;
        double mz = super.motionZ * this.accelerationFactor;
        Vec3 start = Vec3.createVectorHelper(posX, posY, posZ);
        Vec3 end = start.addVector(mx, my, mz);
        if (!MCH_SightTrace.finite(start) || !MCH_SightTrace.finite(end)
                || start.squareDistanceTo(end) > MCH_SightTrace.MAX_RANGE * MCH_SightTrace.MAX_RANGE) {
            this.traceOutcome("invalid movement segment");
            if (!worldObj.isRemote) setDead();
            return;
        }
        if (worldObj.isRemote) {
            MCH_SightTrace.Result path = MCH_SightTrace.projectile(worldObj, start, end, null);
            if (path.hit == null) return;
            boolean piercing = getInfo().piercing > 0;
            List<MovingObjectPosition> hits = this.collectEntityHits(start, path.end, piercing);
            if (hits.stream().noneMatch(hit -> !isReactiveArmorHit(hit)
                    && (!piercing || getComponentHit(hit) == null))) {
                this.onImpact(path.hit, 1.0F);
            }
            return;
        }

        List<MovingObjectPosition> hits = this.collectEntityHits(start, end, this.piercing > 0);
        hits.sort(Comparator.comparingDouble((MovingObjectPosition hit) -> start.squareDistanceTo(MCH_BaseVehicleBoundingBox.projectileOrderPoint(hit)))
                .thenComparingInt(MCH_EntityBaseBullet::contactPriority));
        if (this.vehicleContacts != null) {
            for (VehicleContacts contacts : this.vehicleContacts.values()) contacts.pending.clear();
        }
        for (MovingObjectPosition hit : hits) {
            if (!(hit.entityHit instanceof MCH_EntityBaseVehicle) || isReactiveArmorHit(hit)) continue;
            MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle)hit.entityHit;
            MCH_BoundingBox part = getComponentHit(hit);
            if (part == null && !vehicle.hasLiveProjectileModules()) continue;
            if (this.vehicleContacts == null) this.vehicleContacts = new LinkedHashMap<>();
            VehicleContacts contacts = this.vehicleContacts.computeIfAbsent(vehicle, target -> new VehicleContacts());
            if (part != null) contacts.pending.add(hit);
        }
        ListIterator<MovingObjectPosition> pending = hits.listIterator();
        Vec3 continuation = null;
        this.terminalInterrupted = false;
        this.resolvingVehicleContacts = true;
        try {
            MCH_SightTrace.Result path = MCH_SightTrace.visitProjectileBlocks(worldObj, start, end, block -> {
                if (!this.resolveEntityHits(pending, start, start.squareDistanceTo(block.hitVec))) return false;
                if (this.debugTrace != null) this.debugTrace.contact(block.hitVec);
                if (MCH_SightTrace.passesProjectileCover(worldObj, block, this::breakCover)) return true;
                if (this.terminalVehicleImpact != null) return false;
                boolean canPierce = this.piercing > 0;
                this.onImpact(block, 1.0F);
                return canPierce && !this.isDead && !this.interceptedByAPS;
            });
            if (path.hit == null) {
                this.resolveEntityHits(pending, start, path.complete ? Double.POSITIVE_INFINITY : start.squareDistanceTo(path.end));
                if (!path.complete && !this.isDead && this.terminalVehicleImpact == null) {
                    this.traceOutcome("block trace incomplete");
                    setDead();
                }
                if (path.complete && !this.isDead && !this.terminalInterrupted) continuation = end;
            }
        } finally {
            try {
                this.finishVehicleContacts(continuation);
            } finally {
                this.resolvingVehicleContacts = false;
            }
        }
    }

    private void finishVehicleContacts(Vec3 continuation) {
        if (this.vehicleContacts == null) return;
        MovingObjectPosition completedImpact = null;
        Iterator<Map.Entry<MCH_EntityBaseVehicle, VehicleContacts>> entries = this.vehicleContacts.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<MCH_EntityBaseVehicle, VehicleContacts> entry = entries.next();
            MCH_EntityBaseVehicle vehicle = entry.getKey();
            VehicleContacts contacts = entry.getValue();
            boolean terminal = this.terminalVehicleImpact != null && this.terminalVehicleImpact.entityHit == vehicle;
            if (contacts.finishCatastrophe == null && (terminal || contacts.finishDestruction != null)
                    && Boolean.TRUE.equals(contacts.passedArmor) && continuation != null
                    && vehicle.hasLiveProjectileModules() && vehicle.containsProjectile(continuation)) {
                if (contacts.finishDestruction != null) vehicle.keepPendingProjectileDestruction();
                continue;
            }
            entries.remove();
            if (contacts.finishCatastrophe != null) contacts.finishCatastrophe.run();
            else if (contacts.finishDestruction != null) contacts.finishDestruction.run();
            if (MCH_Config.TestMode.prmBool && (contacts.finishCatastrophe != null || contacts.finishDestruction != null)) {
                vehicle.recordProjectileDestruction(this);
            }
            if (terminal) completedImpact = this.terminalVehicleImpact;
        }
        if (this.vehicleContacts.isEmpty()) this.vehicleContacts = null;
        if (completedImpact != null) this.terminalVehicleImpact = null;
        if (completedImpact != null && !this.isDead) {
            this.impactSplashExclusion = (MCH_EntityBaseVehicle)completedImpact.entityHit;
            try {
                this.traceOutcome("internal contacts resolved");
                this.completeServerSideImpact(completedImpact, 1.0F);
            } finally {
                this.impactSplashExclusion = null;
            }
        }
    }

    private static final class VehicleContacts {
        final Set<MovingObjectPosition> pending = new LinkedHashSet<>();
        Boolean passedArmor;
        Runnable finishDestruction;
        Runnable finishCatastrophe;

        void deferCatastrophe(Runnable completion) {
            if (this.finishCatastrophe == null) this.finishCatastrophe = completion;
        }

        void deferDestruction(Runnable completion) {
            if (this.finishDestruction == null) this.finishDestruction = completion;
        }
    }

    private Map<MCH_EntityBaseVehicle, VehicleContacts> vehicleContacts;
    private MovingObjectPosition terminalVehicleImpact;
    private boolean terminalInterrupted;
    private boolean resolvingVehicleContacts;
    private Set<String> armorStoppedVehicles;

    private VehicleContacts getVehicleContacts(Entity entity) {
        return this.vehicleContacts == null ? null : this.vehicleContacts.get(entity);
    }

    private boolean breakCover(MovingObjectPosition hit) {
        return shootingEntity != null && W_WorldFunc.destroyBlock(worldObj, hit.blockX, hit.blockY, hit.blockZ, true);
    }

    private List<MovingObjectPosition> collectEntityHits(Vec3 start, Vec3 end, boolean piercing) {
        List<MovingObjectPosition> hits = new ArrayList<>();
        AxisAlignedBB sweep = this.boundingBox.addCoord(end.xCoord - start.xCoord,
                end.yCoord - start.yCoord, end.zCoord - start.zCoord).expand(21.0D, 21.0D, 21.0D);
        for (Object candidate : this.worldObj.getEntitiesWithinAABBExcludingEntity(this, sweep)) {
            Entity entity = (Entity) candidate;
            if (entity.isDead || !this.canBeCollidedEntity(entity)) continue;
            boolean finishingPenetration = this.terminalVehicleImpact != null && this.terminalVehicleImpact.entityHit == entity;
            boolean hasComponents = entity instanceof MCH_EntityBaseVehicle && ((MCH_EntityBaseVehicle)entity).hasProjectileComponents();
            if (entity.boundingBox instanceof MCH_BaseVehicleBoundingBox && (piercing || hasComponents || finishingPenetration)) {
                MCH_BaseVehicleBoundingBox bounds = (MCH_BaseVehicleBoundingBox)entity.boundingBox;
                if(!piercing) bounds = (MCH_BaseVehicleBoundingBox)bounds.expand(0.3D, 0.3D, 0.3D);
                bounds.collectProjectileHits(start, end, hits, piercing || finishingPenetration, this.getDamageCategory());
            } else {
                AxisAlignedBB bounds = entity.boundingBox.expand(0.3D, 0.3D, 0.3D);
                MovingObjectPosition hit = bounds.calculateIntercept(start, end);
                if (hit != null) hits.add(MCH_BaseVehicleBoundingBox.entityHit(entity, hit.hitVec, hit));
            }
        }
        return hits;
    }

    private static MCH_BoundingBox getComponentHit(MovingObjectPosition hit) {
        if (!(hit.entityHit instanceof MCH_EntityBaseVehicle)) return null;
        MCH_BoundingBox box = MCH_BaseVehicleBoundingBox.getHitBox(hit, (MCH_EntityBaseVehicle) hit.entityHit);
        return box != null && box.componentId != null ? box : null;
    }

    private static int contactPriority(MovingObjectPosition hit) {
        MCH_BoundingBox box = getComponentHit(hit);
        if (box == null) return 2;
        MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle)hit.entityHit;
        if (vehicle.isReactiveArmor(box.componentId)) return 0;
        MCH_VehicleComponent component = vehicle.getComponent(box.componentId);
        return component != null && component.getType() == MCH_VehicleComponent.Type.TRACK ? 1 : 3;
    }

    private static boolean isReactiveArmorHit(MovingObjectPosition hit) {
        MCH_BoundingBox component = getComponentHit(hit);
        return component != null && ((MCH_EntityBaseVehicle)hit.entityHit).isReactiveArmor(component.componentId);
    }

    public float getReactiveArmorProtection(MCH_EntityBaseVehicle vehicle) {
        return this.reactiveArmorProtection == null ? 0.0F
                : this.reactiveArmorProtection.getOrDefault(vehicle.getUniqueID().toString(), 0.0F);
    }

    private boolean resolveEntityHits(ListIterator<MovingObjectPosition> pending, Vec3 start, double limit) {
        while (pending.hasNext()) {
            MovingObjectPosition hit = pending.next();
            Vec3 contact = MCH_BaseVehicleBoundingBox.projectileOrderPoint(hit);
            if (start.squareDistanceTo(contact) >= limit) {
                pending.previous();
                return true;
            }
            if (hit.entityHit.isDead) continue;
            MCH_BoundingBox component = getComponentHit(hit);
            VehicleContacts contacts = this.getVehicleContacts(hit.entityHit);
            boolean moduleContact = contacts != null && contacts.pending.remove(hit);
            if (this.terminalVehicleImpact != null) {
                if (hit.entityHit != this.terminalVehicleImpact.entityHit) {
                    this.terminalInterrupted = true;
                    return false;
                }
                if (!moduleContact) continue;
            }
            boolean reactive = false;
            if (component != null) {
                MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle) hit.entityHit;
                reactive = vehicle.isReactiveArmor(component.componentId);
                String contactId = vehicle.getUniqueID() + ":" + component.componentId;
                // Several boxes can describe one bank. Report the bank's first contact once.
                if (reactive && this.hitComponentIds.contains(contactId)) continue;
                if (reactive && this.hasHitEntity(vehicle)) {
                    this.hitComponentIds.add(contactId);
                    vehicle.rejectReactiveArmor(this, component.componentId, "behind struck armor");
                    continue;
                }
                if (!vehicle.isProjectileComponentActive(component.componentId)) {
                    if (MCH_Config.TestMode.prmBool && !vehicle.isDestroyed()) {
                        if (reactive) vehicle.rejectReactiveArmor(this, component.componentId, "bank spent");
                        else vehicle.rejectProjectileComponent(this.directDamageSource(), component.componentId, "component destroyed");
                    }
                    continue;
                }
                if (!reactive && (contacts != null && Boolean.FALSE.equals(contacts.passedArmor)
                        || this.armorStoppedVehicles != null && this.armorStoppedVehicles.contains(vehicle.getUniqueID().toString()))) {
                    if (MCH_Config.TestMode.prmBool) {
                        vehicle.rejectProjectileComponent(this.directDamageSource(), component.componentId, "armor or damage rules stopped projectile");
                    }
                    continue;
                }
                if (!this.hitComponentIds.add(contactId)) continue;
            } else if (this.hasHitEntity(hit.entityHit)) {
                continue;
            }
            if (hit.entityHit instanceof MCH_EntityBaseVehicle) {
                MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle)hit.entityHit;
                if (vehicle.aps != null && vehicle.aps.interceptBeforeImpact(this, start, contact)) return false;
            }
            boolean canPierce = this.piercing > 0;
            if (!canPierce && component == null && MCH_Config.TestMode.prmBool && hit.entityHit instanceof MCH_EntityBaseVehicle) {
                this.traceScreenedReactiveArmor((MCH_EntityBaseVehicle)hit.entityHit, pending, start, limit);
            }
            this.onImpact(hit, 1.0F);
            if (this.isDead || this.interceptedByAPS) return false;
            if (!reactive && !canPierce && this.terminalVehicleImpact == null) return false;
        }
        return true;
    }

    private void traceScreenedReactiveArmor(MCH_EntityBaseVehicle vehicle, ListIterator<MovingObjectPosition> pending,
                                            Vec3 start, double limit) {
        if (vehicle.getAcInfo() == null || !vehicle.getAcInfo().hasReactiveArmor()
                || vehicle.hasDebugReactiveArmorContact(this)) return;
        int resume = pending.nextIndex();
        try {
            while (pending.hasNext()) {
                MovingObjectPosition hit = pending.next();
                if (start.squareDistanceTo(MCH_BaseVehicleBoundingBox.projectileOrderPoint(hit)) >= limit) return;
                if (hit.entityHit != vehicle || !isReactiveArmorHit(hit)) continue;
                MCH_BoundingBox bank = getComponentHit(hit);
                vehicle.rejectReactiveArmor(this, bank.componentId, "behind struck armor");
                return;
            }
        } finally {
            while (pending.nextIndex() > resume) pending.previous();
        }
    }


    public boolean canBeCollidedEntity(Entity entity) {
        if (entity instanceof MCH_EntityChain) {
            return false;
        } else if (!entity.canBeCollidedWith()) {
            return false;
        } else {
            if (entity instanceof MCH_EntityBaseBullet) {
                if (super.worldObj.isRemote) {
                    return false;
                }

                MCH_EntityBaseBullet iteratedValueIndex = (MCH_EntityBaseBullet) entity;
                if (W_Entity.isEqual(iteratedValueIndex.shootingAircraft, this.shootingAircraft)) {
                    return false;
                }

                if (W_Entity.isEqual(iteratedValueIndex.shootingEntity, this.shootingEntity)) {
                    return false;
                }
            }
            //if(entity instanceof EntityShip) {
            //EntityShip ship = (EntityShip)entity;
            //if(W_Entity.isEqual(entity, this.shootingEntity)){return false;}
            //if(W_Entity.isEqual(entity, this.shootingAircraft)){return false;}

            //if(ship.getCollider().getAllColliding(super.boundingBox).size() == 0){
				/*if(ship.getCollider().getCollidingBoxes(this).size() == 0) {

					//System.out.println("Yote");
					return false;
				}else {
					//System.out.println("Yeet");
					return true;
				}*/
            //		if(!ship.getCollider().isColliding(this.boundingBox)) {
            //		return false;
            //	}
            //	System.out.println("colliding " + this.shootingEntity + " " + entity);
            //}
            if (entity instanceof MCH_EntitySeat) {
                return false;
            } else if (entity instanceof MCH_EntityHitBox) {
                return false;
            } else if (W_Entity.isEqual(entity, this.shootingEntity)) {
                return false;
            } else {
                if (this.shootingAircraft instanceof MCH_EntityBaseVehicle) {
                    if (W_Entity.isEqual(entity, this.shootingAircraft)) {
                        return false;
                    }

                    if (((MCH_EntityBaseVehicle) this.shootingAircraft).isMountedEntity(entity)) {
                        return false;
                    }
                }

                MCH_Config result = MCH_MOD.config;
                Iterator iteratedValueIndex1 = MCH_Config.IgnoreBulletHitList.iterator();

                String s;
                do {
                    if (!iteratedValueIndex1.hasNext()) {
                        return true;
                    }

                    s = (String) iteratedValueIndex1.next();
                } while (entity.getClass().getName().toLowerCase().indexOf(s.toLowerCase()) < 0);

                return false;
            }
        }
    }

    public void notifyHitBullet() {
        if (this.shootingAircraft instanceof MCH_EntityBaseVehicle && W_EntityPlayer.isPlayer(this.shootingEntity)) {
            MCH_PacketNotifyHitBullet.send((MCH_EntityBaseVehicle) this.shootingAircraft, (EntityPlayer) this.shootingEntity);
        }

        if (W_EntityPlayer.isPlayer(this.shootingEntity)) {
            MCH_PacketNotifyHitBullet.send((MCH_EntityBaseVehicle) null, (EntityPlayer) this.shootingEntity);
        }

    }


    public void onImpact(MovingObjectPosition hit, float damageFactor) {
        if (interceptedByAPS) return;
        if (this.debugTrace != null) {
            this.debugTrace.contact(MCH_BaseVehicleBoundingBox.projectileOrderPoint(hit));
            if (hit.entityHit instanceof MCH_EntityBaseVehicle) {
                MCH_BoundingBox box = MCH_BaseVehicleBoundingBox.getHitBox(hit, (MCH_EntityBaseVehicle)hit.entityHit);
                if (box != null) this.debugTrace.box(box.getCorners());
            }
        }

        //shouldn't we clear chunks here?

        //todo shouldLoadChunks() check here
        //handled already in handleserversideimpact

        if (!worldObj.isRemote) { // Server-side logic
            MCH_EntityBaseVehicle previousExclusion = this.impactSplashExclusion;
            try {
                MCH_BoundingBox component = getComponentHit(hit);
                if (component != null) {
                    MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle) hit.entityHit;
                    DamageSource source = this.directDamageSource();
                    float damage = this.directImpactDamage(vehicle, source, damageFactor);
                    if (vehicle.isReactiveArmor(component.componentId)) {
                        float protection = vehicle.activateReactiveArmor(this, source, component.componentId, hit.hitVec, damage);
                        if (protection > 0.0F) {
                            if (this.reactiveArmorProtection == null) this.reactiveArmorProtection = new HashMap<>();
                            this.reactiveArmorProtection.merge(vehicle.getUniqueID().toString(), protection, Float::sum);
                        }
                        return;
                    }
                    VehicleContacts contacts = this.getVehicleContacts(vehicle);
                    boolean penetrating = contacts != null && Boolean.TRUE.equals(contacts.passedArmor);
                    if (vehicle.attackProjectileComponent(source, damage, component, hit.hitVec, penetrating,
                            contacts == null ? null : contacts::deferDestruction, contacts == null ? null : contacts::deferCatastrophe)) {
                        this.notifyHitBullet();
                    }
                    if (this.piercing > 0 || this.terminalVehicleImpact != null) return;
                    this.impactSplashExclusion = vehicle;
                }
                handleServerSideImpact(hit, damageFactor, component != null);
                if(this.getInfo().chemYield > 0) {
                    System.out.println("chem yield detected");
                    MCH_HBMUtil.ExplosionChaos_spawnChlorine(super.worldObj, posX, posY + 0.5, posZ, this.getInfo().chemYield, this.getInfo().chemSpeed, this.getInfo().chemType);
                }
            } catch (Exception e) {
                MCH_Lib.Log(this, "Error in onImpact: %s", e.getMessage());
                e.printStackTrace();
            } finally {
                this.impactSplashExclusion = previousExclusion;
            }
        } else if (shouldHandleTileHit(hit)) {
            handleTileHit(hit);
        }
    }

    private void handleServerSideImpact(MovingObjectPosition hit, float damageFactor, boolean componentHit) {
        if (interceptedByAPS) return;
        if (!componentHit && hit.entityHit != null) {
            MCH_EntityBaseVehicle vehicle = hit.entityHit instanceof MCH_EntityBaseVehicle
                    ? (MCH_EntityBaseVehicle) hit.entityHit : null;
            int previousDamage = vehicle == null ? 0 : vehicle.getDamageTaken();
            processEntityImpact(hit, damageFactor);
            VehicleContacts contacts = this.getVehicleContacts(vehicle);
            if (vehicle != null && (vehicle.getDamageTaken() > previousDamage || this.getReactiveArmorProtection(vehicle) > 0.0F)) {
                this.impactSplashExclusion = vehicle;
            }
            if (this.piercing == 0 && contacts != null && Boolean.TRUE.equals(contacts.passedArmor)) {
                // Keep a terminal penetrator inside this target until its internal contacts are resolved.
                this.terminalVehicleImpact = hit;
                return;
            }
        }
        this.completeServerSideImpact(hit, damageFactor);
    }

    private void completeServerSideImpact(MovingObjectPosition hit, float damageFactor) {
        if (this.interceptedByAPS) return;
        if(this instanceof MCH_EntityBomb) {
            ((MCH_EntityBomb)this).onCCIPCalibrationImpact(hit);
        }

        float explosionPower = this.explosionPower * damageFactor;
        float waterExplosionPower = this.explosionPowerInWater * damageFactor;

        if (piercing > 0) {
            if (hit.entityHit != null) {
                this.makePiercingExplosion(hit, explosionPower);
                return;
            }
            if (!shouldBlockStopPiercing(hit)) {
                handlePiercingBlock(hit, explosionPower, waterExplosionPower);
                return;
            }
            piercing = 0;
        }
        handleRegularHit(hit, explosionPower, waterExplosionPower);
        if (this.debugTrace != null) {
            boolean stopped = hit.entityHit != null && this.armorStoppedVehicles != null
                    && this.armorStoppedVehicles.contains(hit.entityHit.getUniqueID().toString());
            if ("in flight".equals(this.debugTrace.outcome)) this.traceOutcome(stopped ? "armor stopped projectile"
                    : hit.entityHit == null ? "block impact" : "terminal entity impact");
        }
        finalizeImpact();
    }

    private boolean shouldBlockStopPiercing(MovingObjectPosition hit) {
        if (!W_MovingObjectPosition.isHitTypeTile(hit)) {
            return false;
        }

        int x = hit.blockX;
        int y = hit.blockY;
        int z = hit.blockZ;
        Block block = worldObj.getBlock(x, y, z);
        if (block == null || worldObj.isAirBlock(x, y, z)) {
            return false;
        }

        Entity resistanceSource = shootingEntity != null ? shootingEntity : this;
        boolean stop = MCH_SightTrace.stopsPiercing(worldObj, hit, resistanceSource, posX, posY, posZ);

        if (MCH_Config.DebugPiercingBlocks.prmBool) {
            float hardness = block.getBlockHardness(worldObj, x, y, z);
            float blastResistance = block.getExplosionResistance(resistanceSource, worldObj, x, y, z, posX, posY, posZ);
            Object blockName = Block.blockRegistry.getNameForObject(block);
            MCH_Lib.Log(this,
                    "Piercing block check: weapon=%s block=%s metadata=%d coordinates=(%d,%d,%d) hardness=%.2f blastResistance=%.2f piercing=%d result=%s",
                    getName(), String.valueOf(blockName), Integer.valueOf(worldObj.getBlockMetadata(x, y, z)),
                    Integer.valueOf(x), Integer.valueOf(y), Integer.valueOf(z), Float.valueOf(hardness),
                    Float.valueOf(blastResistance), Integer.valueOf(piercing), stop ? "STOP" : "PASS");
        }

        return stop;
    }

    @SideOnly(Side.CLIENT)
    public void spawnBlockPar(MovingObjectPosition raytraceResult, int xTile, int yTile, int zTile) {
        int num = getInfo().flakParticlesCrack + rand.nextInt(3);
        float scale = 1.0F;
        for (int i = 0; i < num; i++) {
            EntityDiggingFX fx = (new EntityDiggingFX(this.worldObj,
                    raytraceResult.hitVec.xCoord + (rand.nextFloat() - 0.5D) * width,
                    raytraceResult.hitVec.yCoord + 0.1D,
                    raytraceResult.hitVec.zCoord + (rand.nextFloat() - 0.5D) * width,
                    0, 0, 0, worldObj.getBlock(xTile, yTile, zTile),
                    this.worldObj.getBlockMetadata(xTile, yTile, zTile))).applyRenderColor(this.worldObj.getBlockMetadata(xTile, yTile, zTile));
            fx.motionX += getInfo().flakParticlesDiff / 2 * rand.nextGaussian();
            fx.motionZ += getInfo().flakParticlesDiff / 2 * rand.nextGaussian();
            fx.motionY += getInfo().flakParticlesDiff * Math.abs(rand.nextGaussian());
            fx.multipleParticleScaleBy(scale);
            Minecraft.getMinecraft().effectRenderer.addEffect(fx);
        }
    }

    private void processEntityImpact(MovingObjectPosition hit, float damageFactor) {

        onImpactEntity(hit.entityHit, damageFactor, hit);

        //resetEntityMotion(hit.entityHit);
        MCH_EntityUtils.resetMotionIfNotMCHVehicle(hit.entityHit);
    }

    private void handlePiercingBlock(MovingObjectPosition hit, float explosionPower, float waterExplosionPower) {
        // Non-explosive rounds spend their remaining budget on penetrable terrain.
        piercing = explosionPower > 0.0F ? piercing - 1 : 0;
        if (piercing == 0) handleRegularHit(hit, explosionPower, waterExplosionPower);
        this.makePiercingExplosion(hit, explosionPower);
    }

    private void makePiercingExplosion(MovingObjectPosition hit, float explosionPower) {
        if (explosionPower > 0.0F) {
            newExplosion(hit.hitVec.xCoord, hit.hitVec.yCoord, hit.hitVec.zCoord, 1.0F, 1.0F, false);
        }
    }

    private void handleRegularHit(MovingObjectPosition hit, float explosionPower, float waterExplosionPower) {
        try {
            if (shouldCreateFAExplosion()) {
                newFAExplosion(posX, posY, posZ, explosionPower, getInfo().explosionBlock);
            } else if (explosionPower > 0.0F) {
                newExplosion(hit.hitVec.xCoord, hit.hitVec.yCoord, hit.hitVec.zCoord, explosionPower, getInfo().explosionBlock, false);
            } else if (explosionPower < 0.0F) {
                playExplosionSound();
            }
        } catch (Throwable t) {
            MCH_Lib.Log(this, "Error creating explosion: %s", t.getMessage());
            t.printStackTrace();
        }
    }

    private void finalizeImpact() {
        if (!super.isDead) {
            setDead();
            System.out.println("Impact detected, entity set to dead.");
            //todone do another chunk load then clear and add checks

        }
    }


    public void clearBulletChunks() {
        if(!worldObj.isRemote && loaderTicket != null) {
            ForgeChunkManager.releaseTicket(loaderTicket);
            forgetBulletChunksOnWorldUnload();
        }
    }

    /** Forge has already cleared world tickets before the normal unload event. */
    public void forgetBulletChunksOnWorldUnload() {
        if(!worldObj.isRemote && loaderTicket != null) {
            loaderTicket = null;
            bulletLoadedChunks.clear();
            MCH_BulletChunkloadLimiter.activeChunkloadingBullets = Math.max(0, MCH_BulletChunkloadLimiter.activeChunkloadingBullets - 1);
        }
    }

    // Utility methods
    private int getChunkX() { return (int) Math.floor(posX / 16.0); }
    private int getChunkZ() { return (int) Math.floor(posZ / 16.0); }
    public boolean shouldLoadChunks() {
        if(worldObj.isRemote || isDead || interceptedByAPS || getInfo() == null) return false;
        return getInfo().delay >= MCH_Config.delayrangeloader.prmInt
                && (getInfo().enableChunkLoader || (!bomblet && isBomblet != 1 && gravitydown));
    }
    //private boolean shouldClearChunkLoaders() { return !bomblet && gravitydown && bigdelay; }
    private boolean shouldCreateFAExplosion() { return getInfo().isFAE; }
    private boolean shouldHandleTileHit(MovingObjectPosition hit) {
        return getInfo() != null && (getInfo().explosion == 0 || getInfo().modeNum >= 2) && W_MovingObjectPosition.isHitTypeTile(hit);
    }


    private void handleTileHit(MovingObjectPosition hit) {
        float power = getInfo().power;

        for (int i = 0; i < power / 3.0F; i++) {
            MCH_ParticlesUtil.spawnParticleTileCrack(
                    worldObj,
                    hit.blockX,
                    hit.blockY,
                    hit.blockZ,
                    hit.hitVec.xCoord + (rand.nextFloat() - 0.5) * power / 10.0,
                    hit.hitVec.yCoord + 0.1,
                    hit.hitVec.zCoord + (rand.nextFloat() - 0.5) * power / 10.0,
                    -motionX * power / 2.0,
                    power / 2.0F,
                    -motionZ * power / 2.0
            );
        }
    }

    private final Set<Entity> hitEntities = new HashSet<>();
    private final Set<String> hitEntityIds = new HashSet<String>();
    private final Set<String> hitComponentIds = new HashSet<>();
    private MCH_EntityBaseVehicle impactSplashExclusion;

    public boolean excludesImpactSplash(Entity entity) {
        return this.impactSplashExclusion != null && (entity == this.impactSplashExclusion
                || entity instanceof MCH_EntityHitBox && ((MCH_EntityHitBox) entity).parent == this.impactSplashExclusion);
    }

    private boolean hasHitEntity(Entity entity) {
        return hitEntities.contains(entity) || hitEntityIds.contains(entity.getUniqueID().toString());
    }

    private DamageSource directDamageSource() {
        return this.power == 1 ? new MCH_DamageSource("bullet", this) : DamageSource.causeThrownDamage(this, this.shootingEntity);
    }

    private float directImpactDamage(Entity entity, DamageSource source, float factor) {
        float damage = MCH_Config.applyDamageVsEntity(entity, source, this.getPower() * factor);
        return damage * (this.getInfo() != null ? this.getInfo().getDamageFactor(entity) : 1.0F);
    }

    public void onImpactEntity(Entity entity, float damageFactor) {
        onImpactEntity(entity, damageFactor, null);
    }

    private void onImpactEntity(Entity entity, float damageFactor, MovingObjectPosition impact) {
        if (interceptedByAPS || this.hasHitEntity(entity)) return;
        hitEntities.add(entity);
        boolean liveImpact = this.piercing > 0 || !entity.isDead;
        MCH_Lib.DbgLog(super.worldObj, "MCH_EntityBaseBullet.onImpactEntity:Damage=%d:" + entity.getClass(), new Object[]{Integer.valueOf(this.getPower())});
        MCH_Lib.applyEntityHurtResistantTimeConfig(entity);
        DamageSource source = this.directDamageSource();
        applyImpactDamage(entity, source, this.directImpactDamage(entity, source, damageFactor), impact);
        if (liveImpact) {
            if (this.piercing > 0) --this.piercing;
        } else {
            if (this instanceof MCH_EntityBullet && entity instanceof EntityVillager && this.shootingEntity != null && this.shootingEntity.ridingEntity instanceof MCH_EntitySeat) {
                MCH_Achievement.addStat(this.shootingEntity, MCH_Achievement.aintWarHell, 1);
            }
            this.notifyHitBullet();
        }
    }

    private void applyImpactDamage(Entity entity, DamageSource source, float damage, MovingObjectPosition impact) {
        if(entity instanceof MCH_EntityBaseVehicle && impact != null) {
            MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle)entity;
            VehicleContacts contacts = this.getVehicleContacts(entity);
            boolean debug = MCH_Config.TestMode.prmBool;
            String eraReport = debug ? vehicle.getDebugProjectileImpact() : "";
            boolean passed = (contacts != null || debug)
                    && vehicle.permitsProjectilePenetration(source, damage, impact);
            float remaining = debug ? vehicle.getProjectileHullDamage(source, damage, impact) : 0.0F;
            if (contacts != null) {
                contacts.passedArmor = passed;
                if (!passed) {
                    if (this.armorStoppedVehicles == null) this.armorStoppedVehicles = new HashSet<>();
                    this.armorStoppedVehicles.add(vehicle.getUniqueID().toString());
                    if (MCH_Config.TestMode.prmBool && !contacts.pending.isEmpty()) {
                        MCH_BoundingBox blocked = getComponentHit(contacts.pending.iterator().next());
                        if (blocked != null) vehicle.rejectProjectileComponent(source, blocked.componentId, "armor or damage rules stopped projectile");
                    }
                }
            }
            int before = vehicle.getHP();
            boolean applied = vehicle.attackProjectileHull(source, damage, impact,
                    contacts == null ? null : contacts::deferDestruction);
            if (debug) {
                vehicle.recordReactiveArmorBacking(this, eraReport, remaining, passed);
                MCH_BoundingBox box = MCH_BaseVehicleBoundingBox.getHitBox(impact, vehicle);
                String region = box == null ? "primary" : String.format(java.util.Locale.ROOT,
                        "%s box %.2f,%.2f,%.2f", box.getAssembly(), box.offsetX, box.offsetY, box.offsetZ);
                this.traceDamage(String.format(java.util.Locale.ROOT,
                        "%s | %s | %s incoming damage %.1f | remaining damage after armor %.1f | HP %d > %d | penetration=%s | damage applied=%s | wreck=%s",
                        vehicle.getDebugTargetName(), region, this.getDamageCategory(), damage,
                        remaining, before, vehicle.getHP(),
                        passed, applied, vehicle.isDestroyed()));
            }
        } else {
            entity.attackEntityFrom(source, damage);
        }
    }

    public void newFAExplosion(double x, double y, double z, float exp, float expBlock) {
        if (interceptedByAPS) return;
        MCH_Explosion.ExplosionResult result = MCH_Explosion.newExplosion(super.worldObj, this, this.shootingEntity, x, y, z, exp, expBlock, true, true, this.getInfo().flaming, false, 15);
        if (result != null && result.hitEntity) {
            this.notifyHitBullet();
        }

    }

    public void newExplosion(double x, double y, double z, float exp, float expBlock, boolean inWater) {
        if (interceptedByAPS) return;
        MCH_Explosion.ExplosionResult result;
        if(!inWater) {
            if (this.getInfo().explosionType.equals("hbmNT_Bomb")) {
                int hbmExplosionPower = this.explosionPower;

                Object explosionNTInstance = MCH_HBMUtil.ExplosionNT_instance_init(super.worldObj, null, x, y, z, expBlock);
                if (explosionNTInstance != null) {
                    MCH_HBMUtil.ExplosionNT_instance_addAttrib(explosionNTInstance, "NOHURT");
                    MCH_HBMUtil.ExplosionNT_instance_overrideResolutionAndExplode(explosionNTInstance, 64);
                }
                MCH_HBMUtil.ExplosionCreator_composeEffectStandard(worldObj, x + 0.5, y + 1, z + 0.5, (int) expBlock);
                result = MCH_Explosion.newExplosion(super.worldObj, this, this.shootingEntity, x, y, z, exp, expBlock, this.isBomblet == 1 ? super.rand.nextInt(3) == 0 : true, false, this.getInfo().flaming, false, 0, this.getInfo() != null ? this.getInfo().damageFactor : null);
            } else {
                result = MCH_Explosion.newExplosion(super.worldObj, this, this.shootingEntity, x, y, z, exp, expBlock, this.isBomblet == 1 ? super.rand.nextInt(3) == 0 : true, true, this.getInfo().flaming, true, 0, this.getInfo() != null ? this.getInfo().damageFactor : null);
            }
        } else {
            result = MCH_Explosion.newExplosionInWater(super.worldObj, this, this.shootingEntity, x, y, z, exp, expBlock, this.isBomblet == 1 ? super.rand.nextInt(3) == 0 : true, true, this.getInfo().flaming, true, 0, this.getInfo() != null ? this.getInfo().damageFactor : null);
        }

        if(this.getInfo().nukeYield > 0 && MCH_HBMUtil.areNukesEnabled()) {
            if(!this.getInfo().nukeEffectOnly) {
                worldObj.spawnEntityInWorld((Entity) MCH_HBMUtil.EntityNukeExplosionMK5_statFac(super.worldObj, this.getInfo().nukeYield, this.posX + 0.5, this.posY + 0.5, this.posZ + 0.5));
            }
            MCH_HBMUtil.EntityNukeTorex_statFac(super.worldObj, this.posX + 0.5, this.posY + 0.5, this.posZ + 0.5, (float) this.getInfo().nukeYield);
        }

        //moved to onimpact
        //if(this.getInfo().chemYield > 0) {
        //    System.out.println("chem yield detected");
        //    MCH_HBMUtil.ExplosionChaos_spawnChlorine(super.worldObj, posX, posY + 0.5, posZ, this.getInfo().chemYield, this.getInfo().chemSpeed, this.getInfo().chemType);
        //}

        if (result != null && result.hitEntity) {
            this.notifyHitBullet();
        }

    }

    public void playExplosionSound() {
        //todo xradar explosion noise compatibility here
        MCH_Explosion.playExplosionSound(super.worldObj, super.posX, super.posY, super.posZ);
    }

    public void writeEntityToNBT(NBTTagCompound nbt) {
        nbt.setInteger("MCHProjectileSchema", 1);
        nbt.setString("WeaponName", getName());
        nbt.setInteger("Age", ticksExisted); nbt.setInteger("Updates", countOnUpdate);
        nbt.setDouble("Acceleration", acceleration); nbt.setDouble("AccelerationFactor", accelerationFactor);
        nbt.setInteger("ChemYield", chemYield); nbt.setDouble("ChemSpeed", chemSpeed); nbt.setInteger("ChemType", chemType);
        nbt.setInteger("Power", power); nbt.setInteger("Explosion", explosionPower); nbt.setInteger("WaterExplosion", explosionPowerInWater);
        nbt.setString("DamageCategory", this.getDamageCategory().name());
        nbt.setInteger("Piercing", piercing); nbt.setInteger("DelayFuse", delayFuse); nbt.setInteger("SprinkleTime", sprinkleTime);
        nbt.setByte("Bomblet", isBomblet); nbt.setBoolean("SpeedInherited", speedAddedFromAircraft);
        nbt.setDouble("LaunchY", launchPositionSet ? launchY : posY);
        nbt.setDouble("LaunchX", launchPositionSet ? launchX : posX); nbt.setDouble("LaunchZ", launchPositionSet ? launchZ : posZ);
        nbt.setString("Shooter", getShootingOperatorId());
        nbt.setString("Aircraft", getShootingVehicleId());
        nbt.setString("Target", targetEntity != null ? targetEntity.getUniqueID().toString() : savedTarget);
        nbt.setInteger("AntiFlareTick", antiFlareTick); nbt.setBoolean("TopAttack", doingTopAttack);
        net.minecraft.nbt.NBTTagList hits = new net.minecraft.nbt.NBTTagList();
        for(String id : hitEntityIds) hits.appendTag(new net.minecraft.nbt.NBTTagString(id));
        for(Entity hit : hitEntities) hits.appendTag(new net.minecraft.nbt.NBTTagString(hit.getUniqueID().toString()));
        nbt.setTag("HitEntities", hits);
        if (armorStoppedVehicles != null && !armorStoppedVehicles.isEmpty()) {
            NBTTagList blocked = new NBTTagList();
            for (String id : armorStoppedVehicles) blocked.appendTag(new net.minecraft.nbt.NBTTagString(id));
            nbt.setTag("StoppedByRackArmor", blocked);
        }
        if (!hitComponentIds.isEmpty()) {
            net.minecraft.nbt.NBTTagList components = new net.minecraft.nbt.NBTTagList();
            for (String id : hitComponentIds) components.appendTag(new net.minecraft.nbt.NBTTagString(id));
            nbt.setTag("HitComponentIds", components);
        }
        if (this.reactiveArmorProtection != null) {
            NBTTagCompound protection = new NBTTagCompound();
            for (Map.Entry<String, Float> entry : this.reactiveArmorProtection.entrySet()) {
                protection.setFloat(entry.getKey(), entry.getValue());
            }
            nbt.setTag("ReactiveArmorProtection", protection);
        }
        writeProjectileData(nbt);
    }

    protected void writeProjectileData(NBTTagCompound nbt) {}
    protected void readProjectileData(NBTTagCompound nbt) {}

    public void readEntityFromNBT(NBTTagCompound nbt) {
        // Old saves contain no fuse, damage or guidance state and cannot be resumed safely.
        if(nbt.getInteger("MCHProjectileSchema") != 1) { setDead(); return; }
        setName(nbt.getString("WeaponName"));
        if(getInfo() == null) { setDead(); return; }
        ticksExisted = Math.max(0, nbt.getInteger("Age")); countOnUpdate = Math.max(0, nbt.getInteger("Updates"));
        acceleration = nbt.getDouble("Acceleration"); accelerationFactor = nbt.getDouble("AccelerationFactor");
        chemYield = nbt.getInteger("ChemYield"); chemSpeed = nbt.getDouble("ChemSpeed"); chemType = nbt.getInteger("ChemType");
        power = nbt.getInteger("Power"); explosionPower = nbt.getInteger("Explosion"); explosionPowerInWater = nbt.getInteger("WaterExplosion");
        if (nbt.hasKey("DamageCategory", 8)) {
            try {
                this.damageCategory = MCH_ProjectileDamage.Category.parse(nbt.getString("DamageCategory"));
            } catch (IllegalArgumentException ignored) {
                this.damageCategory = MCH_ProjectileDamage.Category.LEGACY;
            }
        } else {
            this.damageCategory = this.getInfo().getDamageCategory();
        }
        NBTTagCompound protection = nbt.getCompoundTag("ReactiveArmorProtection");
        this.reactiveArmorProtection = null;
        for (Object key : protection.func_150296_c()) {
            String target = (String)key;
            float points = protection.getFloat(target);
            if (!Float.isFinite(points) || points <= 0.0F) continue;
            if (this.reactiveArmorProtection == null) this.reactiveArmorProtection = new HashMap<>();
            this.reactiveArmorProtection.put(target, points);
        }
        piercing = nbt.getInteger("Piercing"); delayFuse = nbt.getInteger("DelayFuse"); sprinkleTime = nbt.getInteger("SprinkleTime");
        isBomblet = nbt.getByte("Bomblet"); dataWatcher.updateObject(31, Byte.valueOf(isBomblet));
        speedAddedFromAircraft = nbt.getBoolean("SpeedInherited");
        launchX = nbt.getDouble("LaunchX"); launchY = nbt.getDouble("LaunchY"); launchZ = nbt.getDouble("LaunchZ"); launchPositionSet = true;
        savedShooter = nbt.getString("Shooter"); savedAircraft = nbt.getString("Aircraft"); savedTarget = nbt.getString("Target");
        antiFlareTick = nbt.getInteger("AntiFlareTick"); doingTopAttack = nbt.getBoolean("TopAttack");
        net.minecraft.nbt.NBTTagList hits = nbt.getTagList("HitEntities", 8);
        for(int i = 0; i < hits.tagCount(); ++i) hitEntityIds.add(hits.getStringTagAt(i));
        net.minecraft.nbt.NBTTagList components = nbt.getTagList("HitComponentIds", 8);
        for(int i = 0; i < components.tagCount(); ++i) hitComponentIds.add(components.getStringTagAt(i));
        NBTTagList blocked = nbt.getTagList("StoppedByRackArmor", 8);
        if (blocked.tagCount() > 0) {
            this.armorStoppedVehicles = new HashSet<>();
            for (int i = 0; i < blocked.tagCount(); ++i) this.armorStoppedVehicles.add(blocked.getStringTagAt(i));
        }
        net.minecraft.nbt.NBTTagList savedTrackHits = nbt.getTagList("HitComponents", 8);
        for (int i = 0; i < savedTrackHits.tagCount(); ++i) {
            String trackHit = savedTrackHits.getStringTagAt(i);
            if (trackHit.endsWith(":6")) {
                hitComponentIds.add(trackHit.substring(0, trackHit.length() - 1) + MCH_VehicleComponent.LEFT_TRACK);
            } else if (trackHit.endsWith(":7")) {
                hitComponentIds.add(trackHit.substring(0, trackHit.length() - 1) + MCH_VehicleComponent.RIGHT_TRACK);
            }
        }
        readProjectileData(nbt);
        restoreOnNextTick = true;
        prevMotionX = motionX; prevMotionY = motionY; prevMotionZ = motionZ;
        if(!checkValid() || accelerationFactor <= 0 || !Double.isFinite(acceleration) || !Double.isFinite(accelerationFactor)) setDead();
    }

    public boolean canBeCollidedWith() {
        return true;
    }

    public float getCollisionBorderSize() {
        return 1.0F;
    }

    public boolean attackEntityFrom(DamageSource ds, float par2) {
        if (this.isEntityInvulnerable()) {
            return false;
        } else if (!super.worldObj.isRemote && par2 > 0.0F && ds.getDamageType().equalsIgnoreCase("thrown")) {
            this.setBeenAttacked();
            MovingObjectPosition m = new MovingObjectPosition((int) (super.posX + 0.5D), (int) (super.posY + 0.5D), (int) (super.posZ + 0.5D), 0, Vec3.createVectorHelper(super.posX + 0.5D, super.posY + 0.5D, super.posZ + 0.5D));
            this.onImpact(m, 1.0F);
            return true;
        } else {
            return false;
        }
    }

    @SideOnly(Side.CLIENT)
    public float getShadowSize() {
        return 0.0F;
    }

    public float getBrightness(float par1) {
        return 1.0F;
    }

    @SideOnly(Side.CLIENT)
    public int getBrightnessForRender(float par1) {
        return 15728880;
    }

    public int getPower() {
        return this.power;
    }

    public void setPower(int power) {
        this.power = power;
    }
}
// public boolean shouldRenderRocketTrail() {
//    return true;
// }
//}
