package mcheli.weapon;

import mcheli.MCH_BaseInfo;
import mcheli.MCH_Color;
import mcheli.MCH_DamageFactor;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.plane.MCP_EntityPlane;
import mcheli.ship.MCH_EntityShip;
import mcheli.tank.MCH_EntityTank;
import mcheli.vehicle.MCH_EntityTurret;
import mcheli.wrapper.W_Item;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class MCH_WeaponInfo extends MCH_BaseInfo {
    public static Random rand = new Random();
    public final String name;
    public String explosionType;
    public int nukeYield;
    public int chemYield;
    public double chemSpeed;
    public int chemType;
    public boolean nukeEffectOnly;
    public String displayName;
    public String type;
    /** Explicit content override; null selects the type-based native default. */
    public Boolean apsInterceptable;
    public int power;
    private MCH_ProjectileDamage.Category damageCategory = MCH_ProjectileDamage.Category.LEGACY;
    public float acceleration;
    public float accelerationInWater;
    public int explosion;
    public int explosionBlock;
    public int explosionInWater;
    public int explosionAltitude;
    public int delayFuse;
    public float bound;
    public int timeFuse;
    public boolean flaming;
    public MCH_SightType sight;
    public float[] zoom;
    public int delay;
    public int reloadTime;
    public int round;
    public int suppliedNum;
    public int maxAmmo;
    public List roundItems;
    public int soundDelay;
    public float soundVolume;
    public float soundPitch;
    public float soundPitchRandom;
    public int soundPattern;
    public int lockTime;
    public boolean ridableOnly;
    public float proximityFuseDist;
    public int rigidityTime;
    public float accuracy;
    public int bomblet;
    public int bombletSTime;
    public float bombletDiff;
    public int modeNum;
    public int fixMode;
    public int piercing;
    public int heatCount;
    public int maxHeatCount;
    public boolean isFAE;
    public boolean isGuidedTorpedo;
    public float gravity;
    public float gravityInWater;
    private boolean gravitySpecified;
    private boolean gravityInWaterSpecified;
    public float velocityInWater;
    public boolean destruct;
    public String trajectoryParticleName;
    public int trajectoryParticleStartTick;
    public boolean disableSmoke;
    public MCH_Cartridge cartridge;
    public MCH_Color color;
    public MCH_Color colorInWater;
    public String soundFileName;
    public int lineChargeDistance = 48;
    public int lineChargeLeadIn;
    public int lineChargeMinimumLength = 1;
    public float lineChargeLauncherClearance;
    public float lineChargeSpeed = 2.0F;
    public float lineChargeWidth = 4.0F;
    public float lineChargeFireballSize = 8.0F;
    public float lineChargeSmokeSize = 10.0F;
    public int lineChargeSmokeDensity = 3;
    public boolean lineChargeRemoveMines = true;
    public boolean lineChargeRemovePressurePlates = false;
    public final Set<String> lineChargeMineBlocks = new LinkedHashSet<>();
    public String lineChargeTexture = "mcheli:textures/bullets/line_charge.png";
    public String lineChargeDetonationSound = "random.explode";
    public float smokeSize;
    public int smokeNum;
    public int smokeMaxAge;
    public Item dispenseItem;
    /** Complete registry name retained so external items can be resolved after pre-init. */
    public String dispenseItemName;
    /** Deduplicates the unresolved-reference warning for this loaded definition. */
    public boolean dispenseItemWarningLogged;
    public int dispenseDamege;
    public int dispenseRange;
    double mowerWidth, mowerLength;
    Vec3 mowerOutlet;
    final Map<String, Integer> harvestCrops = new HashMap<>();
    boolean harvestOnlyListedCrops;
    boolean harvestReplant = true;
    boolean mowerCollectForage;
    public boolean hydrateFarmland;
    public int recoilBufCount;
    public int recoilBufCountSpeed;
    public float length;
    public float radius;
    public float angle;
    public boolean displayMortarDistance;
    public boolean useGlobalArtilleryRangeModifier = false;
    public boolean fixCameraPitch;
    public float cameraRotationSpeedPitch;
    public int target;
    public int markTime;
    public float recoil;
    public String bulletModelName;
    public MCH_BulletModel bulletModel;
    public String bombletModelName;
    public MCH_BulletModel bombletModel;
    public MCH_DamageFactor damageFactor;
    public String group;
    public List listMuzzleFlash;
    public List listMuzzleFlashSmoke;

    /**
     * Number of generated block breaking particles
     */
    public int flakParticlesCrack = 10;
    /**
     * Number of generated white smoke particles
     */
    public int numParticlesFlak = 3;
    /**
     * Spread of generated block breaking particles, recommended value 0.1 (rifle bullet) ~ 0.6 (anti-tank rifle)
     */
    public float flakParticlesDiff = 0.3F;
    public String hitSound;
    public String hitSoundIron = "hit_metal";
    public float hitSoundRange;
    public boolean hitSoundEnable = false;
    public boolean entityHitSoundEnable = false;
    /**
     * Whether it is an infrared missile, will be affected by flares
     */
    public boolean isHeatSeekerMissile = true;
    /**
     * Whether it is a radar missile, will be affected by chaff
     */
    public boolean isRadarMissile = false;
    // Maximum guidance angle of the missile seeker
    public int maxDegreeOfMissile = 160;
    // Lock release delay, -1 means permanently locked
    public int tickEndHoming = 50;
    /**
     * Maximum lock-on range
     */
    public int maxLockOnRange = 300;
    public boolean extendedRangeTargeting = false;
    public boolean laserRangefinding = true;
    /** Zero inherits MaxLockOnRange. All ranges are world metres. */
    public double maxEngagementRange = 0.0D;
    /** Zero preserves native AA/AT 1850 m and TV 1200 m limits. */
    public double maxGuidanceDistance = 0.0D;
    public double maxTravelDistance = 5820.0D;
    public boolean explicitTravelDistance;
    public int maxProjectileTicks = 12000;
    /**
     * Maximum lock-on angle for airborne radar
     */
    public int maxLockOnAngle = 10;
    /**
     * Pulse-Doppler radar maximum angle, exceeding this angle will break lock (can also be used for rear-aspect IR attack)
     */
    public float pdHDNMaxDegree = 1000f;
    /**
     * Pulse-Doppler radar lock-out interval, after exceeding the maximum angle, the missile loses lock after this many ticks
     */
    public int pdHDNMaxDegreeLockOutCount = 50;
    /**
     * Missile countermeasure resistance duration, -1 means no resistance
     */
    public int antiFlareCount = -1;
    /**
     * Radar missile multipath clutter detection height, if the aircraft is below this height the radar missile will lose lock
     */
    public int lockMinHeight = 25;
    /**
     * Semi-active radar missile requires continuous guidance
     */
    public boolean passiveRadar = false;

    /**
     * Semi-active radar missile lock-out timer after losing guidance
     */
    public int passiveRadarLockOutCount = 20;

    /**
     * Enable laser guidance for TV missiles
     */
    public boolean laserGuidance = false;

    /**
     * Whether it has a laser guidance pod
     */
    public boolean hasLaserGuidancePod = true;

    /**
     * Allow off-axis firing for AA missiles
     */
    public boolean enableOffAxis = true;

    /**
     * Missile maneuver parameter, smaller is smoother, value 1 equals vanilla missile maneuvering, recommended value is 0.1
     */
    public double turningFactor = 0.8;

    /**
     * Enable chunk loader (experimental feature)
     */
    public boolean enableChunkLoader = false;

    /**
     * Active radar missile BVR automatically tracks target after launch
     */
    public boolean activeRadar = false;

    /**
     * Active radar missile scan interval
     */
    public int scanInterval = 20;

    /**
     * Weapon switch cooldown
     */
    public int weaponSwitchCount = 0;

    /**
     * Weapon switch sound effect
     */
    public String weaponSwitchSound = "";

    /**
     * Weapon vertical recoil
     */
    public float recoilPitch = 0.0F;
    /**
     * Weapon horizontal recoil (fixed direction)
     */
    public float recoilYaw = 0.0F;
    /**
     * Weapon random vertical recoil (Recoil 2 + rndRecoil 0.5 == 1.5-2.5 Recoil range)
     */
    public float recoilPitchRange = 0.0F;
    /**
     * Weapon random horizontal recoil
     */
    public float recoilYawRange = 0.0F;
    /**
     * Weapon recoil recovery speed
     */
    public float recoilRecoverFactor = 0.8F;

    /**
     * Speed increase per tick, less than 0 decelerates, greater than 0 accelerates
     */
    public float speedFactor = 0F;
    /**
     * Duration when per-tick speed multiplier starts
     */
    public int speedFactorStartTick = 0;
    /**
     * Duration when per-tick speed multiplier ends
     */
    public int speedFactorEndTick = 0;
    /**
     * Whether speed follows the aircraft, final speed = aircraft speed + bullet speed
     */
    public boolean speedDependsAircraft = false;
    // debug, test
    /**
     * Whether missile entities can be locked
     */
    public boolean canLockMissile = false;
    /**
     * Allow beyond-visual-range targeting
     */
    public boolean enableBVR = false;
    /**
     * Minimum activation distance for beyond-visual-range targeting
     */
    public int minRangeBVR = 300;


    public MCH_WeaponInfo(String name) {
        this.name = name;
        this.displayName = name;
        this.type = "";
        this.apsInterceptable = null;
        this.power = 0;
        this.acceleration = 1.0F;
        this.accelerationInWater = 1.0F;
        this.explosion = 0;
        this.explosionBlock = -1;
        this.explosionInWater = 0;
        this.explosionAltitude = 0;
        this.delayFuse = 0;
        this.timeFuse = 0;
        this.flaming = false;
        this.sight = MCH_SightType.NONE;
        this.zoom = new float[]{1.0F};
        this.delay = 10;
        this.reloadTime = 30;
        this.round = 0;
        this.suppliedNum = 1;
        this.roundItems = new ArrayList();
        this.maxAmmo = 0;
        this.soundDelay = 0;
        this.soundPattern = 0;
        this.soundVolume = 1.0F;
        this.soundPitch = 1.0F;
        this.soundPitchRandom = 0.1F;
        this.lockTime = 30;
        this.ridableOnly = false;
        this.proximityFuseDist = 0.0F;
        this.rigidityTime = 7;
        this.accuracy = 0.0F;
        this.bomblet = 0;
        this.bombletSTime = 10;
        this.bombletDiff = 0.3F;
        this.modeNum = 0;
        this.fixMode = 0;
        this.piercing = 0;
        this.heatCount = 0;
        this.maxHeatCount = 0;
        this.bulletModelName = "";
        this.bombletModelName = "";
        this.bulletModel = null;
        this.bombletModel = null;
        this.isFAE = false;
        this.isGuidedTorpedo = false;
        this.gravity = 0.0F;
        this.gravityInWater = 0.0F;
        this.velocityInWater = 0.999F;
        this.destruct = false;
        this.trajectoryParticleName = "explode";
        this.trajectoryParticleStartTick = 0;
        this.cartridge = null;
        this.disableSmoke = false;
        this.color = new MCH_Color();
        this.colorInWater = new MCH_Color();
        this.soundFileName = name + "_snd";
        this.smokeMaxAge = 100;
        this.smokeNum = 1;
        this.smokeSize = 2.0F;
        this.dispenseItem = null;
        this.dispenseItemName = "";
        this.dispenseDamege = 0;
        this.dispenseRange = 1;
        this.recoilBufCount = 2;
        this.recoilBufCountSpeed = 3;
        this.length = 0.0F;
        this.radius = 200.0F;
        this.target = 1;
        this.recoil = 0.0F;
        this.damageFactor = null;
        this.group = "";
        this.listMuzzleFlash = null;
        this.listMuzzleFlashSmoke = null;
        this.displayMortarDistance = false;
        this.fixCameraPitch = false;
        this.cameraRotationSpeedPitch = 1.0F;
        this.nukeYield = 0;
        this.chemYield = 0;
        this.chemSpeed = 1.25;
        this.chemType = 0;
        this.explosionType = "";
    }

    public void checkData() {
        float defaultGravity = "bomb".equals(this.type) ? -0.02452F : "dispenser".equals(this.type) ? -0.03F : 0.0F;
        if (!this.gravitySpecified) this.gravity = defaultGravity;
        if (!this.gravityInWaterSpecified) this.gravityInWater = defaultGravity;

        if (this.explosionBlock < 0) {
            this.explosionBlock = MCH_WeaponLineCharge.TYPE.equals(this.type) ? 0 : this.explosion;
        }
        if (MCH_WeaponLineCharge.TYPE.equals(this.type)) {
            this.lineChargeLeadIn = Math.min(this.lineChargeLeadIn, this.lineChargeDistance - 1);
            this.lineChargeMinimumLength = Math.min(this.lineChargeMinimumLength, this.lineChargeDistance - this.lineChargeLeadIn);
            this.explosion = Math.min(this.explosion, 8);
            this.explosionBlock = Math.min(this.explosionBlock, 8);
        }

        if (this.fixMode >= this.modeNum) {
            this.fixMode = 0;
        }

        if (MCH_WeaponMower.TYPE.equals(this.type)) {
            if (this.mowerOutlet == null || this.mowerWidth <= 0 || this.mowerLength <= 0
                    || !this.mowerCollectForage && Math.abs(this.mowerOutlet.xCoord) <= this.mowerWidth / 2) {
                throw new IllegalArgumentException("AgriculturalMower requires MowerDeckSize and a MowerOutlet beside the deck");
            }
            this.destruct = false;
        }

        if (MCH_WeaponAgriculture.COMBINED_TYPE.equals(this.type) || MCH_WeaponHarvester.TYPE.equals(this.type)
                || MCH_WeaponMower.TYPE.equals(this.type) || MCH_WeaponAgriculture.isCargoTool(this.type)) {
            this.maxAmmo = 0;
            this.round = 0;
        }

        if (this.round <= 0) {
            this.round = this.maxAmmo;
        }

        if (this.round > this.maxAmmo) {
            this.round = this.maxAmmo;
        }

        if (this.explosion <= 0) {
            this.isFAE = false;
        }

        if (this.delayFuse <= 0) {
            this.bound = 0.0F;
        }

        if (this.isFAE) {
            this.explosionInWater = 0;
        }

        if (this.bomblet > 0 && this.bombletSTime < 1) {
            this.bombletSTime = 1;
        }

        if (this.destruct) {
            this.delay = 1000000;
        }

        this.angle = (float) (Math.atan2((double) this.radius, (double) this.length) * 180.0D / 3.141592653589793D);
    }

    /** Number of movement steps available before either the timed fuse or the lifetime cap. */
    public int getFlightStepLimit() {
        int lifetimeSteps = this.maxProjectileTicks - 1;
        return this.timeFuse > 0 ? Math.min(this.timeFuse, lifetimeSteps) : lifetimeSteps;
    }

    private double targetingRange(String data, double minimum, double maximum) {
        double value = toDouble(data);
        if(!Double.isFinite(value)) throw new IllegalArgumentException("Non-finite targeting range");
        return Math.max(minimum, Math.min(maximum, value));
    }

    public void loadItemData(String item, String data) {
        if (directive(item, "DamageCategory")) {
            this.damageCategory = MCH_ProjectileDamage.Category.parse(data);
            return;
        }
        if (directiveKey(item, "displayname")) {
            this.displayName = data;
        } else if (directiveKey(item, "type")) {
            this.type = data.toLowerCase();
        } else if (directive(item, "MowerCollectForage")) {
            this.mowerCollectForage = this.toBool(data);
        } else if (directive(item, "HarvestOnlyListedCrops")) {
            this.harvestOnlyListedCrops = this.toBool(data);
        } else if (directive(item, "HarvestReplant")) {
            this.harvestReplant = this.toBool(data);
        } else if (directive(item, "MowerDeckSize")) {
            String[] size = this.splitParam(data);
            if (size.length != 2) throw new IllegalArgumentException("MowerDeckSize requires width and length");
            this.mowerWidth = this.targetingRange(size[0], 0.1D, 16.0D);
            this.mowerLength = this.targetingRange(size[1], 0.1D, 4.0D);
        } else if (directive(item, "MowerOutlet")) {
            String[] outlet = this.splitParam(data);
            if (outlet.length != 3) throw new IllegalArgumentException("MowerOutlet requires X, Y and Z offsets");
            this.mowerOutlet = Vec3.createVectorHelper(this.targetingRange(outlet[0], -12, 12),
                    this.targetingRange(outlet[1], -4, 4), this.targetingRange(outlet[2], -6, 6));
        } else if (directive(item, "APSInterceptable")) {
            this.apsInterceptable = Boolean.valueOf(this.toBool(data));
        } else if (directive(item, "LineChargeDistance")) {
            this.lineChargeDistance = this.toInt(data, 1, 128);
        } else if (directive(item, "LineChargeLeadIn")) {
            this.lineChargeLeadIn = this.toInt(data, 0, 127);
        } else if (directive(item, "LineChargeMinimumLength")) {
            this.lineChargeMinimumLength = this.toInt(data, 1, 128);
        } else if (directive(item, "LineChargeLauncherClearance")) {
            this.lineChargeLauncherClearance = (float)this.targetingRange(data, 0.0D, 16.0D);
        } else if (directive(item, "LineChargeSpeed")) {
            this.lineChargeSpeed = (float)this.targetingRange(data, 0.25D, 8.0D);
        } else if (directive(item, "LineChargeWidth")) {
            this.lineChargeWidth = (float)this.targetingRange(data, 0.0D, 16.0D);
        } else if (directive(item, "LineChargeFireballSize")) {
            this.lineChargeFireballSize = (float)this.targetingRange(data, 5.0D, 14.0D);
        } else if (directive(item, "LineChargeSmokeSize")) {
            this.lineChargeSmokeSize = (float)this.targetingRange(data, 6.0D, 18.0D);
        } else if (directive(item, "LineChargeSmokeDensity")) {
            this.lineChargeSmokeDensity = this.toInt(data, 0, 4);
        } else if (directive(item, "LineChargeRemoveMines")) {
            this.lineChargeRemoveMines = this.toBool(data);
        } else if (directive(item, "LineChargeRemovePressurePlates")) {
            this.lineChargeRemovePressurePlates = this.toBool(data);
        } else if (directive(item, "LineChargeMineBlock")) {
            for (String name : data.split(",")) {
                String id = name.trim();
                checkArgument(id.matches("[a-z0-9_.-]+:[A-Za-z0-9_./-]+"), "Invalid block ID: " + id);
                if (id.matches("[a-z0-9_.-]+:[A-Za-z0-9_./-]+")) {
                    this.lineChargeMineBlocks.add(id);
                }
            }
        } else if (directive(item, "LineChargeTexture")) {
            this.lineChargeTexture = data.trim();
        } else if (directive(item, "LineChargeDetonationSound")) {
            this.lineChargeDetonationSound = data.equalsIgnoreCase("none") ? "" : data.trim();
        } else if (directiveKey(item, "group")) {
            this.group = data.toLowerCase().trim();
        } else if (directiveKey(item, "power")) {
            this.power = this.toInt(data);
        } else if (directive(item, "sound")) {
            this.soundFileName = data.toLowerCase().trim();
        } else if (directiveKey(item, "acceleration")) {
            this.acceleration = this.toFloat(data, 0.0F, 100.0F);
        } else if (directiveKey(item, "accelerationinwater")) {
            this.accelerationInWater = this.toFloat(data, 0.0F, 100.0F);
        } else if (directiveKey(item, "gravity")) {
            this.gravity = this.toFloat(data, -50.0F, 50.0F);
            this.gravitySpecified = true;
        } else if (directiveKey(item, "gravityinwater")) {
            this.gravityInWater = this.toFloat(data, -50.0F, 50.0F);
            this.gravityInWaterSpecified = true;
        } else if (directive(item, "VelocityInWater")) {
            this.velocityInWater = this.toFloat(data);
        } else if (directiveKey(item, "explosion")) {
            // Projectile explosion strength is stored as an integer in the runtime.
            this.explosion = Math.round(this.toFloat(data, 0.0F, 50.0F));
        } else if (directive(item, "explosionBlock")) {
            this.explosionBlock = this.toInt(data, 0, 100);
        } else if (directiveKey(item, "explosioninwater")) {
            this.explosionInWater = this.toInt(data, 0, 50);
        } else if (directive(item, "ExplosionAltitude")) {
            this.explosionAltitude = this.toInt(data, 0, 100);
        } else if (directive(item, "TimeFuse")) {
            this.timeFuse = this.toInt(data, 0, 100000);
        } else if (directive(item, "DelayFuse")) {
            this.delayFuse = this.toInt(data, 0, 100000);
        } else if (directive(item, "Bound")) {
            this.bound = this.toFloat(data, 0.0F, 100000.0F);
        } else if (directiveKey(item, "flaming")) {
            this.flaming = this.toBool(data);
        } else if (directive(item, "DisplayMortarDistance")) {
            this.displayMortarDistance = this.toBool(data);
        } else if (directive(item, "UseGlobalArtilleryRangeModifier")) {
            this.useGlobalArtilleryRangeModifier = this.toBool(data);
        } else if (directive(item, "FixCameraPitch")) {
            this.fixCameraPitch = this.toBool(data);
        } else if (directive(item, "CameraRotationSpeedPitch")) {
            this.cameraRotationSpeedPitch = this.toFloat(data, 0.0F, 100.0F);
        } else if (directiveKey(item, "sight")) {
            data = data.toLowerCase();
            if (data.compareTo("movesight") == 0) {
                this.sight = MCH_SightType.ROCKET;
            }

            if (data.compareTo("missilesight") == 0) {
                this.sight = MCH_SightType.LOCK;
            }
        } else {
            String[] s;
            int c;
            if (directive(item, "Zoom")) {
                s = this.splitParam(data);
                if (s.length > 0) {
                    this.zoom = new float[s.length];

                    for (c = 0; c < s.length; ++c) {
                        this.zoom[c] = this.toFloat(s[c], 0.1F, 10.0F);
                    }
                }
            } else if (directiveKey(item, "delay")) {
                this.delay = this.toInt(data, 0, 100000);
            } else if (directive(item, "ExplosionType")) {
                this.explosionType = data;
            } else if (directive(item, "nukeYield")) {
                this.nukeYield = this.toInt(data, 0, 100000);
            } else if (directive(item, "chemYield")) {
                this.chemYield = this.toInt(data, 0, 100000);
            } else if (directive(item, "chemSpeed")) {
                this.chemSpeed = this.toDouble(data);
            } else if (directive(item, "chemType")) {
                this.chemType = this.toInt(data, 0, 3);
            } else if (directive(item, "NukeEffectOnly")) {
                this.nukeEffectOnly = this.toBool(data);
            } else if (directive(item, "MaxDegreeOfMissile")) {
                this.maxDegreeOfMissile = this.toInt(data, 0, 100000);
            } else if (directive(item, "TickEndHoming")) {
                this.tickEndHoming = this.toInt(data, -1, 100000);
            } else if (directive(item, "FlakParticlesCrack")) {
                this.flakParticlesCrack = this.toInt(data, 0, 300);
            } else if (directive(item, "ParticlesFlak")) {
                this.numParticlesFlak = this.toInt(data, 0, 100);
            } else if (directive(item, "FlakParticlesDiff")) {
                this.flakParticlesDiff = this.toFloat(data);
            } else if (directive(item, "IsRadarMissile")) {
                this.isRadarMissile = this.toBool(data);
            } else if (directive(item, "IsHeatSeekerMissile")) {
                this.isHeatSeekerMissile = this.toBool(data);
            } else if (directive(item, "MaxLockOnRange")) {
                this.maxLockOnRange = this.toInt(data, 0, 8192);
            } else if (directive(item, "LaserRangefinding")) {
                this.laserRangefinding = this.toBool(data);
            } else if (directive(item, "ExtendedRangeTargeting")) {
                this.extendedRangeTargeting = this.toBool(data);
            } else if (directive(item, "MaxEngagementRange")) {
                this.maxEngagementRange = targetingRange(data, 0.0D, 8192.0D);
            } else if (directive(item, "MaxGuidanceDistance")) {
                this.maxGuidanceDistance = targetingRange(data, 0.0D, 16384.0D);
            } else if (directive(item, "MaxTravelDistance")) {
                this.maxTravelDistance = targetingRange(data, 1.0D, 65536.0D);
                this.explicitTravelDistance = true;
            } else if (directive(item, "MaxProjectileTicks")) {
                this.maxProjectileTicks = this.toInt(data, 1, 72000);
            } else if (directive(item, "MaxLockOnAngle")) {
                this.maxLockOnAngle = this.toInt(data, 0, 200);
            } else if (directive(item, "PDHDNMaxDegree")) {
                this.pdHDNMaxDegree = this.toFloat(data, -1, 90);
            } else if (directive(item, "PDHDNMaxDegreeLockOutCount")) {
                this.pdHDNMaxDegreeLockOutCount = this.toInt(data, 0, 200);
            } else if (directive(item, "AntiFlareCount")) {
                this.antiFlareCount = this.toInt(data, -1, 200);
            } else if (directive(item, "LockMinHeight")) {
                this.lockMinHeight = this.toInt(data, -1, 100);
            } else if (directive(item, "PassiveRadar")) {
                this.passiveRadar = this.toBool(data);
            } else if (directive(item, "PassiveRadarLockOutCount")) {
                this.passiveRadarLockOutCount = this.toInt(data, 0, 200);
            } else if (directive(item, "LaserGuidance")) {
                this.laserGuidance = this.toBool(data);
            } else if (directive(item, "HasLaserGuidancePod")) {
                this.hasLaserGuidancePod = this.toBool(data);
            } else if (directive(item, "ActiveRadar")) {
                this.activeRadar = this.toBool(data);
            } else if (directive(item, "EnableOffAxis")) {
                this.enableOffAxis = this.toBool(data);
            } else if (directive(item, "TurningFactor")) {
                this.turningFactor = this.toDouble(data);
            } else if (directive(item, "EnableChunkLoader")) {
                this.enableChunkLoader = this.toBool(data);
            } else if (directive(item, "ScanInterval")) {
                this.scanInterval = this.toInt(data, 1, 1200);
            } else if (directive(item, "WeaponSwitchCount")) {
                this.weaponSwitchCount = this.toInt(data);
            } else if (directive(item, "WeaponSwitchSound")) {
                this.weaponSwitchSound = data.toLowerCase().trim();
            } else if (directive(item, "RecoilPitch")) {
                this.recoilPitch = this.toFloat(data);
            } else if (directive(item, "RecoilYaw")) {
                this.recoilYaw = this.toFloat(data);
            } else if (directive(item, "RecoilPitchRange")) {
                this.recoilPitchRange = this.toFloat(data);
            } else if (directive(item, "RecoilYawRange")) {
                this.recoilYawRange = this.toFloat(data);
            } else if (directive(item, "RecoilRecoverFactor")) {
                this.recoilRecoverFactor = this.toFloat(data);
            } else if (directive(item, "SpeedFactor")) {
                this.speedFactor = this.toFloat(data);
            } else if (directive(item, "SpeedFactorStartTick")) {
                this.speedFactorStartTick = this.toInt(data);
            } else if (directive(item, "SpeedFactorEndTick")) {
                this.speedFactorEndTick = this.toInt(data);
            } else if (directive(item, "SpeedDependsAircraft")) {
                this.speedDependsAircraft = this.toBool(data);
            } else if (directive(item, "CanLockMissile")) {
                this.canLockMissile = this.toBool(data);
            } else if (directive(item, "EnableBVR")) {
                this.enableBVR = this.toBool(data);
            } else if (directive(item, "MinRangeBVR")) {
                this.minRangeBVR = this.toInt(data);
            }

            else if (directiveKey(item, "reloadtime")) {
                this.reloadTime = this.toInt(data, 3, 1000);
            } else if (directiveKey(item, "round")) {
                this.round = this.toInt(data, 1, 30000);
            } else if (directive(item, "MaxAmmo")) {
                this.maxAmmo = this.toInt(data, 0, 30000);
            } else if (directive(item, "SuppliedNum")) {
                this.suppliedNum = this.toInt(data, 1, 30000);
            } else if (directive(item, "Item") || directive(item, "RoundItem")) {
                s = data.split("\\s*,\\s*");
                checkArguments(s, 2, 3);
                checkArgument(s.length >= 2 && !s[1].isEmpty() && this.roundItems.size() < 3, "Invalid or excessive ammunition item: " + data);
                if (s.length >= 2 && s[1].length() > 0 && this.roundItems.size() < 3) {
                    c = this.toInt(s[0], 1, 64);
                    if (c > 0) {
                        int className = s.length >= 3 ? this.toInt(s[2], 0, 100000000) : 0;
                        this.roundItems.add(new MCH_WeaponInfo.RoundItem(c, s[1].toLowerCase().trim(), className));
                    }
                }
            } else if (directiveKey(item, "sounddelay")) {
                this.soundDelay = this.toInt(data, 0, 1000);
            } else if (!directiveKey(item, "soundpattern")) {
                if (directiveKey(item, "soundvolume")) {
                    this.soundVolume = this.toFloat(data, 0.0F, 1000.0F);
                } else if (directiveKey(item, "soundpitch")) {
                    this.soundPitch = this.toFloat(data, 0.0F, 1.0F);
                } else if (directive(item, "SoundPitchRandom")) {
                    this.soundPitchRandom = this.toFloat(data, 0.0F, 1.0F);
                } else if (directiveKey(item, "locktime")) {
                    this.lockTime = this.toInt(data, 0, 1000);
                } else if (directive(item, "RidableOnly")) {
                    this.ridableOnly = this.toBool(data);
                } else if (directiveKey(item, "proximityfusedist")) {
                    this.proximityFuseDist = this.toFloat(data, 0.0F, 2000.0F);
                } else if (directive(item, "RigidityTime")) {
                    this.rigidityTime = this.toInt(data, 0, 1000000);
                } else if (directiveKey(item, "accuracy")) {
                    this.accuracy = this.toFloat(data, 0.0F, 1000.0F);
                } else if (directiveKey(item, "bomblet")) {
                    this.bomblet = this.toInt(data, 0, 1000);
                } else if (directiveKey(item, "bombletstime")) {
                    this.bombletSTime = this.toInt(data, 0, 1000);
                } else if (directive(item, "BombletDiff")) {
                    this.bombletDiff = this.toFloat(data, 0.0F, 1000.0F);
                } else if (directive(item, "RecoilBufCount")) {
                    s = this.splitParam(data);
                    checkArguments(s, 1, 2);
                    if (checkingDefinition() && s.length == 2) toInt(s[1]);
                    if (s.length >= 1) {
                        this.recoilBufCount = this.toInt(s[0], 1, 10000);
                    }

                    if (s.length >= 2 && this.recoilBufCount > 2) {
                        this.recoilBufCountSpeed = this.toInt(s[1], 1, 10000) - 1;
                        if (this.recoilBufCountSpeed > this.recoilBufCount / 2) {
                            this.recoilBufCountSpeed = this.recoilBufCount / 2;
                        }
                    }
                } else if (directiveKey(item, "modenum")) {
                    this.modeNum = this.toInt(data, 0, 1000);
                } else if (directive(item, "FixMode")) {
                    this.fixMode = this.toInt(data, 0, 10);
                } else if (directiveKey(item, "piercing")) {
                    this.piercing = this.toInt(data, 0, 100000);
                } else if (directiveKey(item, "heatcount")) {
                    this.heatCount = this.toInt(data, 0, 100000);
                } else if (directiveKey(item, "maxheatcount")) {
                    this.maxHeatCount = this.toInt(data, 0, 100000);
                } else if (directiveKey(item, "modelbullet")) {
                    this.bulletModelName = data.toLowerCase().trim();
                } else if (directive(item, "ModelBomblet")) {
                    this.bombletModelName = data.toLowerCase().trim();
                } else if (directiveKey(item, "fae")) {
                    this.isFAE = this.toBool(data);
                } else if (directiveKey(item, "guidedtorpedo")) {
                    this.isGuidedTorpedo = this.toBool(data);
                } else if (directiveKey(item, "destruct")) {
                    this.destruct = this.toBool(data);
                } else if (directive(item, "AddMuzzleFlash")) {
                    s = this.splitParam(data);
                    checkArguments(s, 7, 7);
                    if (s.length >= 7) {
                        if (this.listMuzzleFlash == null) {
                            this.listMuzzleFlash = new ArrayList();
                        }

                        this.listMuzzleFlash.add(new MCH_WeaponInfo.MuzzleFlash(this.toFloat(s[0]), this.toFloat(s[1]), 0.0F, this.toInt(s[2]), this.toFloat(s[3]) / 255.0F, this.toFloat(s[4]) / 255.0F, this.toFloat(s[5]) / 255.0F, this.toFloat(s[6]) / 255.0F, 1));
                    }
                } else if (directive(item, "AddMuzzleFlashSmoke")) {
                    s = this.splitParam(data);
                    checkArguments(s, 9, 9);
                    if (s.length >= 9) {
                        if (this.listMuzzleFlashSmoke == null) {
                            this.listMuzzleFlashSmoke = new ArrayList();
                        }

                        this.listMuzzleFlashSmoke.add(new MCH_WeaponInfo.MuzzleFlash(this.toFloat(s[0]), this.toFloat(s[2]), this.toFloat(s[3]), this.toInt(s[4]), this.toFloat(s[5]) / 255.0F, this.toFloat(s[6]) / 255.0F, this.toFloat(s[7]) / 255.0F, this.toFloat(s[8]) / 255.0F, this.toInt(s[1], 1, 1000)));
                    }
                } else if (directive(item, "TrajectoryParticle")) {
                    this.trajectoryParticleName = data.toLowerCase().trim();
                    if (this.trajectoryParticleName.equalsIgnoreCase("none")) {
                        this.trajectoryParticleName = "";
                    }
                } else if (directive(item, "TrajectoryParticleStartTick")) {
                    this.trajectoryParticleStartTick = this.toInt(data, 0, 10000);
                } else if (directive(item, "DisableSmoke")) {
                    this.disableSmoke = this.toBool(data);
                } else {
                    float result;
                    if (directive(item, "SetCartridge")) {
                        s = data.split("\\s*,\\s*");
                        checkArguments(s, 1, 7);
                        if (s.length > 0 && s[0].length() > 0) {
                            result = s.length >= 2 ? this.toFloat(s[1]) : 0.0F;
                            float result2 = s.length >= 3 ? this.toFloat(s[2]) : 0.0F;
                            float pt = s.length >= 4 ? this.toFloat(s[3]) : 0.0F;
                            float sc = s.length >= 5 ? this.toFloat(s[4]) : 1.0F;
                            float gr = s.length >= 6 ? this.toFloat(s[5]) : -0.04F;
                            float bo = s.length >= 7 ? this.toFloat(s[6]) : 0.5F;
                            this.cartridge = new MCH_Cartridge(s[0].toLowerCase(), result, result2, pt, bo, gr, sc);
                        }
                    } else if (!directive(item, "BulletColorInWater") && !directive(item, "BulletColor") && !directive(item, "SmokeColor")) {
                        if (directive(item, "SmokeSize")) {
                            this.smokeSize = this.toFloat(data, 0.0F, 100.0F);
                        } else if (directive(item, "SmokeNum")) {
                            this.smokeNum = this.toInt(data, 1, 100);
                        } else if (directive(item, "SmokeMaxAge")) {
                            this.smokeMaxAge = this.toInt(data, 2, 1000);
                        } else if (directive(item, "DispenseItem")) {
                            s = data.split("\\s*,\\s*");
                            checkArguments(s, 1, 2);
                            if (s.length >= 2) {
                                this.dispenseDamege = this.toInt(s[1], 0, 100000000);
                            }

                            if (s.length > 0) {
                                this.dispenseItemName = s[0].toLowerCase().trim();
                                if (this.dispenseItemName.indexOf(':') < 0) {
                                    this.dispenseItemName = "minecraft:" + this.dispenseItemName;
                                }
                                if (!checkingDefinition()) this.resolveDispenseItem();
                            }
                        } else if (directive(item, "DispenseRange")) {
                            this.dispenseRange = this.toInt(data, 1, 100);
                        } else if (directive(item, "HarvestCrop")) {
                            s = data.split("\\s*,\\s*");
                            if (s.length != 2 || !s[0].contains(":")) {
                                throw new IllegalArgumentException("HarvestCrop requires a namespaced block and mature metadata");
                            }
                            int maturity = Integer.parseInt(s[1]);
                            if (maturity < 0 || maturity > 15) {
                                throw new IllegalArgumentException("HarvestCrop metadata must be 0 to 15");
                            }
                            this.harvestCrops.put(s[0], maturity);
                        } else if (directive(item, "HydrateFarmland")) {
                            this.hydrateFarmland = this.toBool(data);
                        } else if (directive(item, "Length")) {
                            this.length = (float) this.toInt(data, 1, 300);
                        } else if (directive(item, "Radius")) {
                            this.radius = (float) this.toInt(data, 1, 1000);
                        } else if (directive(item, "Target")) {
                            if (data.indexOf("block") >= 0) {
                                this.target = 64;
                            } else {
                                this.target = 0;
                                this.target |= data.indexOf("planes") >= 0 ? 32 : 0;
                                this.target |= data.indexOf("helicopters") >= 0 ? 16 : 0;
                                this.target |= data.indexOf("vehicles") >= 0 ? 8 : 0;
                                this.target |= data.indexOf("tanks") >= 0 ? 8 : 0;
                                this.target |= data.indexOf("players") >= 0 ? 4 : 0;
                                this.target |= data.indexOf("monsters") >= 0 ? 2 : 0;
                                this.target |= data.indexOf("others") >= 0 ? 1 : 0;
                                this.target |= data.indexOf("ships") >= 0 ? 128 : 0;
                            }
                        } else if (directive(item, "MarkTime")) {
                            this.markTime = this.toInt(data, 1, 30000) + 1;
                        } else if (directive(item, "Recoil")) {
                            this.recoil = this.toFloat(data, 0.0F, 100.0F);
                        } else if (directive(item, "DamageFactor")) {
                            s = this.splitParam(data);
                            checkArguments(s, 2, 2);
                            if (s.length >= 2) {
                                Class type2 = null;
                                String token = s[0].toLowerCase();
                                if (token.equals("player")) {
                                    type2 = EntityPlayer.class;
                                } else if (token.equals("other") || token.equals("others")) {
                                    type2 = EntityLivingBase.class;
                                } else if (!token.equals("heli") && !token.equals("helicopter")) {
                                    if (token.equals("plane")) {
                                        type2 = MCP_EntityPlane.class;
                                    } else if (token.equals("tank")) {
                                        type2 = MCH_EntityTank.class;
                                    } else if (token.equals("vehicle")) {
                                        type2 = MCH_EntityTurret.class;
                                    } else if (token.equals("ship")) {
                                        type2 = MCH_EntityShip.class;
                                    }
                                } else {
                                    type2 = MCH_EntityHeli.class;
                                }

                                checkArgument(type2 != null, "Unknown damage target: " + token);
                                if (type2 != null) {
                                    if (this.damageFactor == null) {
                                        this.damageFactor = new MCH_DamageFactor();
                                    }

                                    this.damageFactor.add(type2, this.toFloat(s[1], 0.0F, 1000000.0F));
                                }
                            }
                        }
                    } else {
                        s = data.split("\\s*,\\s*");
                        checkArguments(s, 4, 4);
                        if (s.length >= 4) {
                            result = 0.003921569F;
                            MCH_Color color2 = new MCH_Color(0.003921569F * (float) this.toInt(s[0], 0, 255), 0.003921569F * (float) this.toInt(s[1], 0, 255), 0.003921569F * (float) this.toInt(s[2], 0, 255), 0.003921569F * (float) this.toInt(s[3], 0, 255));
                            if (directive(item, "BulletColorInWater")) {
                                this.colorInWater = color2;
                            } else {
                                this.color = color2;
                            }
                        }
                    }
                }
            }
        }

    }

    /** Resolves and caches a DispenseItem through Minecraft's Forge-backed registry. */
    public Item resolveDispenseItem() {
        if (this.dispenseItem == null && this.dispenseItemName != null && !this.dispenseItemName.isEmpty()) {
            this.dispenseItem = W_Item.getItemByName(this.dispenseItemName);
        }
        return this.dispenseItem;
    }

    public boolean isAPSInterceptableByDefault() {
        if (this.apsInterceptable != null) return this.apsInterceptable.booleanValue();
        if (this.bomblet > 0 || this.isGuidedTorpedo) return false;
        return this.type.equalsIgnoreCase("AAMissile") || this.type.equalsIgnoreCase("ASMissile")
                || this.type.equalsIgnoreCase("ATMissile") || this.type.equalsIgnoreCase("TVMissile")
                || this.type.equalsIgnoreCase("Rocket");
    }

    public float getDamageFactor(Entity e) {
        return this.damageFactor != null ? this.damageFactor.getDamageFactor(e) : 1.0F;
    }

    public MCH_ProjectileDamage.Category getDamageCategory() {
        return this.damageCategory;
    }

    public String getWeaponTypeName() {
        if (MCH_WeaponLineCharge.TYPE.equals(this.type)) return "Line Charge";
        return this.type.equalsIgnoreCase("MachineGun1") ? "MachineGun" : (this.type.equalsIgnoreCase("MachineGun2") ? "MachineGun" : (this.type.equalsIgnoreCase("Torpedo") ? "Torpedo" : (this.type.equalsIgnoreCase("CAS") ? "CAS" : (this.type.equalsIgnoreCase("Rocket") ? "Rocket" : (this.type.equalsIgnoreCase("ASMissile") ? "AS Missile" : (this.type.equalsIgnoreCase("AAMissile") ? "AA Missile" : (this.type.equalsIgnoreCase("TVMissile") ? "TV Missile" : (this.type.equalsIgnoreCase("ATMissile") ? "AT Missile" : (this.type.equalsIgnoreCase("Bomb") ? "Bomb" : (this.type.equalsIgnoreCase("MkRocket") ? "Mk Rocket" : (this.type.equalsIgnoreCase("Dummy") ? "Dummy" : (this.type.equalsIgnoreCase("Smoke") ? "Smoke" : (this.type.equalsIgnoreCase("Smoke") ? "Smoke" : (this.type.equalsIgnoreCase("Dispenser") ? "Dispenser" : (this.type.equalsIgnoreCase("TargetingPod") ? "Targeting Pod" : "")))))))))))))));
    }

    public float getRecoilPitch() {
        return this.recoilPitch + (rand.nextFloat() * this.recoilPitchRange);
    }

    public float getRecoilYaw() {
        return this.recoilYaw + ((rand.nextFloat() - 0.5F) * this.recoilYawRange);
    }

    public class RoundItem {

        public final int num;
        public final String itemName;
        public final int damage;
        public ItemStack itemStack;


        public RoundItem(int n, String name, int damage) {
            this.num = n;
            this.itemName = name;
            this.damage = damage;
        }
    }

    public class MuzzleFlash {

        public final float dist;
        public final float size;
        public final float range;
        public final int age;
        public final float a;
        public final float r;
        public final float g;
        public final float b;
        public final int num;


        public MuzzleFlash(float dist, float size, float range, int age, float a, float r, float g, float b, int num) {
            this.dist = dist;
            this.size = size;
            this.range = range;
            this.age = age;
            this.a = a;
            this.r = r;
            this.g = g;
            this.b = b;
            this.num = num;
        }
    }
}
