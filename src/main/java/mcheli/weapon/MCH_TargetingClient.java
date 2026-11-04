package mcheli.weapon;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Config;
import mcheli.MCH_MOD;
import mcheli.compat.MCH_DistantTerrainRange;
import mcheli.network.packets.PacketSensorRequest;
import mcheli.network.packets.PacketSensorResult;
import mcheli.tool.rangefinder.MCH_ItemRangeFinder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Client presentation and input for the existing sensors; no synthetic target entities. */
@SideOnly(Side.CLIENT)
public final class MCH_TargetingClient {
    public static final KeyBinding LASER_RANGE = new KeyBinding("key.mcheli.laserRange", 0, "key.categories.mcheli");
    private static World world;
    private static EntityPlayer operator;
    private static Object connection;
    private static int serial;
    private static long lastRange = -100, lastLock = -100, lastEstimate = -100;
    private static MCH_WeaponGuidanceSystem pendingSeeker;
    private static MCH_WeaponBase elevationWeapon;
    private static int elevationSerial;
    private static float elevationYaw, elevationPitch;
    private static final java.util.LinkedHashMap<Integer, MCH_WeaponGuidanceSystem> LOCK_REQUESTS = new java.util.LinkedHashMap<Integer, MCH_WeaponGuidanceSystem>();
    private static PacketSensorResult reading;
    private static long readingTick;
    private static final int[] accepted = new int[4];
    private MCH_TargetingClient() {}

    public static void register() { ClientRegistry.registerKeyBinding(LASER_RANGE); }

    private static void context(EntityPlayer player) {
        Object current = Minecraft.getMinecraft().getNetHandler();
        if(world != player.worldObj || operator != player || connection != current) {
            world = player.worldObj; operator = player; connection = current; reading = null; pendingSeeker = null;
            lastRange = lastLock = lastEstimate = -100;
            LOCK_REQUESTS.clear(); elevationWeapon = null; elevationSerial = 0;
            java.util.Arrays.fill(accepted, 0);
        }
    }

    public static void tick(Minecraft minecraft) {
        EntityPlayer player = minecraft.thePlayer;
        if(player == null || minecraft.theWorld == null) { world = null; operator = null; connection = null; reading = null; return; }
        context(player);
        if(minecraft.currentScreen != null) { while(LASER_RANGE.isPressed()) {} return; }
        long tick = world.getTotalWorldTime();
        if(MCH_ItemRangeFinder.isUsingScope(player) && tick - lastRange >= 5) {
            lastRange = tick;
            requestRange(player, MCH_TargetingServer.RANGE, tick - lastEstimate >= 20);
        }
        if(LASER_RANGE.isPressed()) {
            MCH_WeaponBase selected = MCH_TargetingServer.weapon(player);
            if(selected != null && tick - lastRange >= 5) {
                lastRange = tick;
                requestRange(player, MCH_TargetingServer.ELEVATION, true);
            }
        }
    }

    private static void requestRange(EntityPlayer player, int action, boolean estimate) {
        final World requestWorld = player.worldObj;
        final MCH_WeaponBase requestWeapon = action == MCH_TargetingServer.ELEVATION ? MCH_TargetingServer.weapon(player) : null;
        final Object requestConnection = connection;
        final Vec3 origin = action == MCH_TargetingServer.RANGE ? MCH_SightTrace.eye(player) : MCH_SightTrace.sensor(player);
        final float yaw = player.rotationYaw, pitch = player.rotationPitch;
        final int range = (int)Math.max(1, Math.min(8192, MCH_Config.RangeFinderMaxRange.prmDouble));
        if(action == MCH_TargetingServer.RANGE) send(new PacketSensorRequest(action, ++serial));
        if(!estimate) return;
        lastEstimate = world.getTotalWorldTime();
        MCH_DistantTerrainRange.estimate(world, origin, MCH_SightTrace.direction(yaw, pitch), range, position -> {
            Minecraft minecraft = Minecraft.getMinecraft();
            if(minecraft.thePlayer != player || player.worldObj != requestWorld || minecraft.getNetHandler() != requestConnection
                    || Math.abs(net.minecraft.util.MathHelper.wrapAngleTo180_float(player.rotationYaw - yaw)) > 1
                    || Math.abs(player.rotationPitch - pitch) > 1) return;
            Vec3 currentOrigin = action == MCH_TargetingServer.RANGE ? MCH_SightTrace.eye(player) : MCH_SightTrace.sensor(player);
            if(origin.squareDistanceTo(currentOrigin) > 1) return;
            if(action == MCH_TargetingServer.RANGE && position == null) return;
            PacketSensorRequest request = new PacketSensorRequest(action, ++serial);
            if(position != null) { request.estimatedPosition = true; request.x = position.xCoord; request.y = position.yCoord; request.z = position.zCoord; }
            if(action == MCH_TargetingServer.ELEVATION) {
                if(MCH_TargetingServer.weapon(player) != requestWeapon) return;
                elevationWeapon = requestWeapon; elevationSerial = request.serial;
                elevationYaw = player.rotationYaw; elevationPitch = player.rotationPitch;
            }
            send(request);
        });
    }

    private static void send(PacketSensorRequest request) { MCH_MOD.getPacketHandler().sendToServer(request); }

    public static void requestLock(Entity user, MCH_WeaponGuidanceSystem seeker) {
        if(!(user instanceof EntityPlayer)) return;
        context((EntityPlayer)user);
        long tick = world.getTotalWorldTime();
        if(pendingSeeker != seeker) { lastLock = -100; pendingSeeker = seeker; }
        if(tick - lastLock >= 5) {
            lastLock = tick;
            PacketSensorRequest request = new PacketSensorRequest(MCH_TargetingServer.LOCK, ++serial);
            LOCK_REQUESTS.put(request.serial, seeker);
            while(LOCK_REQUESTS.size() > 32) LOCK_REQUESTS.remove(LOCK_REQUESTS.keySet().iterator().next());
            send(request);
        }
    }

    public static void accept(EntityPlayer player, PacketSensorResult result) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if(player == null || minecraft.thePlayer != player || world != player.worldObj || operator != player
                || connection != minecraft.getNetHandler() || result.dimension != player.dimension
                || result.action < 1 || result.action > 3 || result.serial < accepted[result.action]) return;
        accepted[result.action] = result.serial;
        if(result.action == MCH_TargetingServer.LOCK) {
            MCH_WeaponGuidanceSystem requested = LOCK_REQUESTS.remove(result.serial);
            if(requested != null && requested == pendingSeeker && MCH_TargetingServer.weapon(player) == pendingSeeker.weapon)
                pendingSeeker.applyServerLock(result.targetId, result.count, result.countMax, result.x, result.y, result.z);
        } else {
            if(result.action == MCH_TargetingServer.ELEVATION && (result.serial != elevationSerial
                    || MCH_TargetingServer.weapon(player) != elevationWeapon
                    || Math.abs(net.minecraft.util.MathHelper.wrapAngleTo180_float(player.rotationYaw - elevationYaw)) > 1
                    || Math.abs(player.rotationPitch - elevationPitch) > 1)) return;
            reading = result; readingTick = world.getTotalWorldTime();
            if(result.action == MCH_TargetingServer.ELEVATION && Float.isFinite(result.elevation)
                    && MCH_TargetingServer.weapon(player) == elevationWeapon) {
                player.rotationPitch = result.elevation;
                player.prevRotationPitch = result.elevation;
            }
        }
    }

    public static PacketSensorResult reading() {
        return world != null && reading != null && world.getTotalWorldTime() - readingTick <= 20 ? reading : null;
    }

    public static String status(EntityPlayer player) {
        MCH_WeaponBase weapon = MCH_TargetingServer.weapon(player);
        if(weapon instanceof MCH_WeaponEntitySeeker) {
            MCH_WeaponGuidanceSystem seeker = ((MCH_WeaponEntitySeeker)weapon).guidanceSystem;
            if(seeker.hasRemoteTarget()) {
                double range = Math.sqrt(MCH_SightTrace.sensor(player).squareDistanceTo(Vec3.createVectorHelper(seeker.getLockPosX(), seeker.getLockPosY(), seeker.getLockPosZ())));
                return String.format(java.util.Locale.ROOT, "%s %.1f m  %d/%d", seeker.isLockComplete() ? "LOCK" : "ACQUIRING", range, seeker.getLockCount(), seeker.getLockCountMax());
            }
        }
        PacketSensorResult result = reading();
        if(result == null || result.action != MCH_TargetingServer.ELEVATION) return "";
        if(result.quality == 0) return "LASER: NO RETURN";
        return String.format(java.util.Locale.ROOT, "LASER %s%.1f m  %s", result.quality == 2 ? "~" : "", result.range,
                Float.isFinite(result.elevation) ? "ELEVATION SET" : "RANGE ONLY");
    }
}
