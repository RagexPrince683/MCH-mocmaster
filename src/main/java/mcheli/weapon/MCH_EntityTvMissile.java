package mcheli.weapon;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.vector.Vector3f;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.List;

import static mcheli.weapon.MCH_WeaponASMissile.rayTraceAllBlocks;

public class MCH_EntityTvMissile extends MCH_EntityBaseBullet {

    public boolean isSpawnParticle = true;

    //public static boolean isTVMissile = true;

    public double targetPosX;
    public double targetPosY;
    public double targetPosZ;

    public MCH_EntityTvMissile(World par1World) {
        super(par1World);
    }

    public MCH_EntityTvMissile(World par1World, double posX, double posY, double posZ, double targetX, double targetY, double targetZ, float yaw, float pitch, double acceleration) {
        super(par1World, posX, posY, posZ, targetX, targetY, targetZ, yaw, pitch, acceleration);
    }

    public void setMotion(double targetX, double targetY, double targetZ) {
        double d6 = Math.sqrt(targetX * targetX + targetY * targetY + targetZ * targetZ);
        if(d6 < 1.0E-9D) return;
        super.motionX = targetX * this.acceleration / d6;
        super.motionY = targetY * this.acceleration / d6;
        super.motionZ = targetZ * this.acceleration / d6;
    }

    public void onUpdate() {
        super.onUpdate();
        if(isDead) return;
        this.onUpdateBomblet();
        if (this.isSpawnParticle && this.getInfo() != null && !this.getInfo().disableSmoke) {
            this.spawnExplosionParticle(this.getInfo().trajectoryParticleName, 3, 5.0F * this.getInfo().smokeSize * 0.5F);
        }

        if (!worldObj.isRemote && super.shootingEntity != null) {
            Entity source = shootingAircraft != null ? shootingAircraft : shootingEntity;
            double x = super.posX - source.posX;
            double y = super.posY - source.posY;
            double z = super.posZ - source.posZ;
            if (x * x + y * y + z * z > getGuidanceDistance(1200) * getGuidanceDistance(1200)) {
                this.setDead();
            }

            if (!super.worldObj.isRemote && !super.isDead) {
                this.onUpdateMotion();
            }
        }

    }

    public void onUpdateMotion() {
        Entity e = super.shootingEntity;

        //Wire guidance
        if (!getInfo().laserGuidance) {
            if (e != null && !e.isDead) {
                MCH_EntityBaseVehicle ac = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(e);
                if (ac != null && ac.getTVMissile() == this) {
                    int aim = mcheli.compat.MCH_GroundVehicleApi.operatorAim(e);
                    float yaw = aim == mcheli.compat.MCH_GroundVehicleApi.NO_AIM ? e.rotationYaw
                            : mcheli.compat.MCH_GroundVehicleApi.aimYaw(aim);
                    float pitch = aim == mcheli.compat.MCH_GroundVehicleApi.NO_AIM ? e.rotationPitch
                            : mcheli.compat.MCH_GroundVehicleApi.aimPitch(aim);
                    double tX = -MathHelper.sin(yaw / 180.0F * 3.1415927F) * MathHelper.cos(pitch / 180.0F * 3.1415927F);
                    double tZ = MathHelper.cos(yaw / 180.0F * 3.1415927F) * MathHelper.cos(pitch / 180.0F * 3.1415927F);
                    double tY = -MathHelper.sin(pitch / 180.0F * 3.1415927F);
                    this.setMotion(tX, tY, tZ);
                    this.setRotation(yaw, pitch);
                }
            }
        }

        //Laser guidance
        else {

            MCH_EntityBaseVehicle ac = MCH_EntityBaseVehicle.getAircraft_RiddenOrControl(e);
            if(ac != null && ac.getCurrentWeapon(e).getCurrentWeapon() instanceof MCH_WeaponTvMissile) {
                MCH_WeaponTvMissile weaponTvMissile = (MCH_WeaponTvMissile) ac.getCurrentWeapon(e).getCurrentWeapon();
                if(weaponTvMissile.guidanceSystem != null && !weaponTvMissile.guidanceSystem.targeting) {
                    return;
                }
            }

            if(ac == null || !(ac.getCurrentWeapon(e).getCurrentWeapon() instanceof MCH_WeaponTvMissile)) return;
            MCH_LaserGuidanceSystem laser = ((MCH_WeaponTvMissile)ac.getCurrentWeapon(e).getCurrentWeapon()).guidanceSystem;
            if(laser == null || !laser.targeting || worldObj.getTotalWorldTime() - laser.lastDesignationTick > 10) return;
            laser.user = e;
            laser.update();
            if(!laser.validTarget) return;
            targetPosX = laser.targetPosX; targetPosY = laser.targetPosY; targetPosZ = laser.targetPosZ;

            onLaserGuide();
        }
    }



    public void onLaserGuide() {

        // Gets block at current missile target position


        // If target position has a block and the block is collidable
        {
            double heightOffset = 0.0D;
            double deltaX, deltaY, deltaZ, distance;

            // If missile gravity is 0, executes the following logic
            if ((double) this.getGravity() == 0.0D) {
                // Applies a height offset while update count is less than 10
                if (this.getCountOnUpdate() < 10) {
                    //heightOffset = 20.0D;
                    heightOffset = 0.0D;
                }

                // Calculates difference between target and current missile position
                deltaX = this.targetPosX - super.posX;
                deltaY = this.targetPosY + heightOffset - super.posY;
                deltaZ = this.targetPosZ - super.posZ;

                // Calculates distance from missile to target
                distance = Math.sqrt(deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ);

                if(distance < 1.0E-9D) return;
                double targetMotionX = deltaX * super.acceleration / distance;
                double targetMotionY = deltaY * super.acceleration / distance;
                double targetMotionZ = deltaZ * super.acceleration / distance;
                // Calculates missile velocity components
                super.motionX += (targetMotionX - super.motionX) * getInfo().turningFactor;
                super.motionY += (targetMotionY - super.motionY) * getInfo().turningFactor;
                super.motionZ += (targetMotionZ - super.motionZ) * getInfo().turningFactor;

                // Limits max speed to prevent missile from moving too fast
                double maxSpeed = getInfo().acceleration; // Maximum speed value
                double currentSpeed = Math.sqrt(motionX * motionX + motionY * motionY + motionZ * motionZ);
                if (currentSpeed > maxSpeed) {
                    double scale = maxSpeed / currentSpeed;
                    motionX *= scale;
                    motionY *= scale;
                    motionZ *= scale;
                }

            } else {
                // If missile has gravity, handles with the following logic
                deltaX = this.targetPosX - super.posX;
                deltaY = this.targetPosY - super.posY;
                deltaY *= 0.3D;  // Appropriately scales vertical direction
                deltaZ = this.targetPosZ - super.posZ;

                // Calculates distance between missile and target
                distance = Math.sqrt(deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ);

                // Calculates missile velocity components, ensuring they do not exceed max acceleration
                if(distance < 1.0E-9D) return;
                super.motionX = deltaX * super.acceleration / distance;
                super.motionZ = deltaZ * super.acceleration / distance;
            }
        }

        // Calculates missile orientation (horizontal rotation angle)
        double yawAngle = (float) Math.atan2(super.motionZ, super.motionX);
        super.rotationYaw = (float) (yawAngle * 180.0D / 3.141592653589793D) - 90.0F;

        // Calculates missile orientation (vertical rotation angle)
        double horizontalSpeed = Math.sqrt(super.motionX * super.motionX + super.motionZ * super.motionZ);
        super.rotationPitch = -((float) (Math.atan2(super.motionY, horizontalSpeed) * 180.0D / 3.141592653589793D));
    }



    public void sprinkleBomblet() {
        if (!super.worldObj.isRemote) {
            MCH_EntityRocket e = new MCH_EntityRocket(super.worldObj, super.posX, super.posY, super.posZ, super.motionX, super.motionY, super.motionZ, super.rotationYaw, super.rotationPitch, super.acceleration);
            e.setName(this.getName());
            e.setParameterFromWeapon(this, super.shootingAircraft, super.shootingEntity);
            float MOTION = this.getInfo().bombletDiff;
            float RANDOM = 1.2F;
            e.motionX += ((double) super.rand.nextFloat() - 0.5D) * (double) MOTION;
            e.motionY += ((double) super.rand.nextFloat() - 0.5D) * (double) MOTION;
            e.motionZ += ((double) super.rand.nextFloat() - 0.5D) * (double) MOTION;
            e.setBomblet();
            super.worldObj.spawnEntityInWorld(e);
        }

    }

    public MCH_BulletModel getDefaultBulletModel() {
        return MCH_DefaultBulletModels.ATMissile;
    }



    @Override
    protected void writeProjectileData(net.minecraft.nbt.NBTTagCompound nbt) {
        super.writeProjectileData(nbt);
        nbt.setDouble("MCH_EntityTvMissileX", targetPosX); nbt.setDouble("MCH_EntityTvMissileY", targetPosY); nbt.setDouble("MCH_EntityTvMissileZ", targetPosZ);
    }
    @Override
    protected void readProjectileData(net.minecraft.nbt.NBTTagCompound nbt) {
        super.readProjectileData(nbt);
        targetPosX = nbt.getDouble("MCH_EntityTvMissileX"); targetPosY = nbt.getDouble("MCH_EntityTvMissileY"); targetPosZ = nbt.getDouble("MCH_EntityTvMissileZ");
    }
}
