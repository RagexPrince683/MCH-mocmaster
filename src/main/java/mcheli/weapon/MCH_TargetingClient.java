package mcheli.weapon;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_ClientKeyBindings.PolledBinding;
import mcheli.MCH_Key;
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
    public static final KeyBinding LASER_RANGE = new PolledBinding("key.mcheli.laserRange", 0, "key.categories.mcheli.weapons");
    private static final MCH_Key laserInput = new MCH_Key(LASER_RANGE);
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
    private static Vec3 readingOrigin;
    private static float readingYaw,readingPitch;
    private static double[] screenTarget;
    private static final java.nio.FloatBuffer MATRIX = org.lwjgl.BufferUtils.createFloatBuffer(16);
    private static final int[] accepted = new int[5];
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
        laserInput.update();
        EntityPlayer player = minecraft.thePlayer;
        if(player == null || minecraft.theWorld == null) { world = null; operator = null; connection = null; reading = null; return; }
        context(player);
        if(minecraft.currentScreen != null) return;
        long tick = world.getTotalWorldTime();
        if(MCH_ItemRangeFinder.canUse(player) && MCH_ItemRangeFinder.isUsingScope(player) && tick - lastRange >= 5) {
            lastRange = tick;
            requestRange(player, MCH_TargetingServer.RANGE, tick - lastEstimate >= 20);
        }
        if(laserInput.isKeyDown()) {
            MCH_WeaponBase selected = MCH_TargetingServer.weapon(player);
            if(selected != null && tick - lastRange >= 5) {
                lastRange = tick;
                requestRange(player, MCH_TargetingServer.ELEVATION, true);
            }
        }
    }

    public static void captureTarget(float partial) {
        screenTarget = null;
        Minecraft mc = Minecraft.getMinecraft();
        mcheli.lod.MCH_VehicleLODDhCompat.sampleTerrain(mc,partial);
        mcheli.multiplay.MCH_GuiTargetMarker.addWorldPoint(mcheli.particles.MCH_ParticlesUtil.markPoint,partial);
        if(mc.thePlayer == null || mc.renderViewEntity == null) return;
        MCH_WeaponBase weapon = MCH_TargetingServer.weapon(mc.thePlayer);
        if(!(weapon instanceof MCH_WeaponEntitySeeker)) return;
        MCH_WeaponGuidanceSystem seeker = ((MCH_WeaponEntitySeeker)weapon).guidanceSystem;
        if(!seeker.hasRemoteTarget()) return;
        Entity camera = mc.renderViewEntity;
        double x = seeker.getLockPosX() - (camera.lastTickPosX+(camera.posX-camera.lastTickPosX)*partial);
        double y = seeker.getLockPosY() - (camera.lastTickPosY+(camera.posY-camera.lastTickPosY)*partial);
        double z = seeker.getLockPosZ() - (camera.lastTickPosZ+(camera.posZ-camera.lastTickPosZ)*partial);
        float[] model=new float[16], projection=new float[16];
        MATRIX.clear(); org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_MODELVIEW_MATRIX,MATRIX); MATRIX.get(model);
        MATRIX.clear(); org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_PROJECTION_MATRIX,MATRIX); MATRIX.get(projection);
        screenTarget = MCH_TargetGeometry.project(x,y,z,model,projection);
    }

    public static net.minecraft.util.Vec3 screenTarget() {
        Minecraft mc = Minecraft.getMinecraft();
        return screenTarget == null ? null : Vec3.createVectorHelper(screenTarget[0]*mc.displayWidth, (1-screenTarget[1])*mc.displayHeight,0);
    }

    public static void drawTarget(mcheli.gui.MCH_Gui gui, int width, int height) {
        if(screenTarget == null) return;
        Minecraft mc=Minecraft.getMinecraft();
        MCH_WeaponBase weapon=mc.thePlayer == null ? null : MCH_TargetingServer.weapon(mc.thePlayer);
        if(!(weapon instanceof MCH_WeaponEntitySeeker) || !((MCH_WeaponEntitySeeker)weapon).guidanceSystem.hasRemoteTarget()) return;
        double x=screenTarget[0]*width, y=screenTarget[1]*height;
        if(x<0 || x>width || y<0 || y>height) return;
        int color=((MCH_WeaponEntitySeeker)weapon).guidanceSystem.isLockComplete() ? 0xff00ff00 : 0xffffff00;
        gui.drawLine(new double[]{x-8,y-8,x+8,y-8,x+8,y+8,x-8,y+8,x-8,y-8},color,org.lwjgl.opengl.GL11.GL_LINE_STRIP);
    }

    private static void requestRange(EntityPlayer player, int action, boolean estimate) {
        final World requestWorld = player.worldObj;
        final MCH_WeaponBase requestWeapon = action == MCH_TargetingServer.ELEVATION ? MCH_TargetingServer.weapon(player) : null;
        final Object requestConnection = connection;
        final boolean handheld = action == MCH_TargetingServer.RANGE || action == MCH_TargetingServer.MARK && MCH_ItemRangeFinder.canUse(player);
        final Vec3 origin = handheld ? MCH_SightTrace.eye(player) : MCH_SightTrace.sensor(player);
        final float yaw = player.rotationYaw, pitch = player.rotationPitch;
        final int range = (int)Math.max(1, Math.min(8192, !handheld && action == MCH_TargetingServer.MARK
                && MCH_TargetingServer.weapon(player) != null ? MCH_TargetingServer.weapon(player).getInfo().length : MCH_Config.RangeFinderMaxRange.prmDouble));
        if(action == MCH_TargetingServer.RANGE) send(new PacketSensorRequest(action, ++serial));
        if(!estimate) return;
        lastEstimate = world.getTotalWorldTime();
        MCH_DistantTerrainRange.estimate(world, origin, MCH_SightTrace.direction(yaw, pitch), range, position -> {
            Minecraft minecraft = Minecraft.getMinecraft();
            if(minecraft.thePlayer != player || player.worldObj != requestWorld || minecraft.getNetHandler() != requestConnection
                    || Math.abs(net.minecraft.util.MathHelper.wrapAngleTo180_float(player.rotationYaw - yaw)) > 1
                    || Math.abs(player.rotationPitch - pitch) > 1) return;
            Vec3 currentOrigin = handheld ? MCH_SightTrace.eye(player) : MCH_SightTrace.sensor(player);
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
        }, action == MCH_TargetingServer.MARK);
    }

    private static void send(PacketSensorRequest request) { MCH_MOD.getPacketHandler().sendToServer(request); }

    public static void markTerrain(EntityPlayer player) {
        context(player);
        PacketSensorResult current=reading();
        if(current!=null && current.quality==2 && current.action==MCH_TargetingServer.RANGE) {
            PacketSensorRequest request=new PacketSensorRequest(MCH_TargetingServer.MARK,++serial);
            request.estimatedPosition=true; request.x=current.x; request.y=current.y; request.z=current.z;
            send(request); return;
        }
        requestRange(player, MCH_TargetingServer.MARK, true);
    }

    public static void requestLock(Entity user, MCH_WeaponGuidanceSystem seeker) {
        if(!(user instanceof EntityPlayer)) return;
        context((EntityPlayer)user);
        long tick = world.getTotalWorldTime();
        if(pendingSeeker != seeker) { lastLock = -100; pendingSeeker = seeker; }
        if(tick - lastLock >= 5) {
            lastLock = tick;
            PacketSensorRequest request = new PacketSensorRequest(MCH_TargetingServer.LOCK, ++serial);
            request.targetUuid = seeker.getRemoteTargetUuid();
            if(request.targetUuid == null) request.targetUuid = mcheli.lod.MCH_VehicleLODManager.INSTANCE.selectTarget(
                MCH_SightTrace.sensor(user), MCH_SightTrace.direction(user.rotationYaw, user.rotationPitch), seeker.lockRange, seeker.lockAngle);
            LOCK_REQUESTS.put(request.serial, seeker);
            while(LOCK_REQUESTS.size() > 32) LOCK_REQUESTS.remove(LOCK_REQUESTS.keySet().iterator().next());
            send(request);
        }
    }

    public static void accept(EntityPlayer player, PacketSensorResult result) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if(result.action == MCH_TargetingServer.MARK) {
            if(player != null && minecraft.thePlayer == player && result.dimension == player.dimension) {
                if(result.quality > 0 && MCH_SightTrace.finite(Vec3.createVectorHelper(result.x, result.y, result.z))) {
                    mcheli.particles.MCH_ParticlesUtil.spawnMarkPoint(player, result.x, result.y, result.z);
                    mcheli.particles.MCH_ParticlesUtil.markPoint.estimatedTerrain=result.quality==2;
                } else mcheli.particles.MCH_ParticlesUtil.clearMarkPoint();
            }
            return;
        }
        if(player == null || minecraft.thePlayer != player || world != player.worldObj || operator != player
                || connection != minecraft.getNetHandler() || result.dimension != player.dimension
                || result.action < 1 || result.action > 3 || result.serial < accepted[result.action]) return;
        accepted[result.action] = result.serial;
        if(result.action == MCH_TargetingServer.LOCK) {
            MCH_WeaponGuidanceSystem requested = LOCK_REQUESTS.remove(result.serial);
            if(requested != null && requested == pendingSeeker && MCH_TargetingServer.weapon(player) == pendingSeeker.weapon)
                pendingSeeker.applyServerLock(result.targetId, result.targetUuid, result.count, result.countMax, result.x, result.y, result.z);
        } else {
            if(result.action == MCH_TargetingServer.ELEVATION && (result.serial != elevationSerial
                    || MCH_TargetingServer.weapon(player) != elevationWeapon
                    || Math.abs(net.minecraft.util.MathHelper.wrapAngleTo180_float(player.rotationYaw - elevationYaw)) > 1
                    || Math.abs(player.rotationPitch - elevationPitch) > 1)) return;
            // Periodic vanilla misses must not erase a still-current DH reading
            // between the more expensive repository queries.
            PacketSensorResult previous=reading();
            if(result.quality==0 && previous!=null && previous.action==result.action && previous.quality==2) return;
            reading = result; readingTick = world.getTotalWorldTime();
            readingOrigin=result.action==MCH_TargetingServer.RANGE ? MCH_SightTrace.eye(player) : MCH_SightTrace.sensor(player);
            readingYaw=player.rotationYaw; readingPitch=player.rotationPitch;
            if(result.action == MCH_TargetingServer.ELEVATION && Float.isFinite(result.elevation)
                    && MCH_TargetingServer.weapon(player) == elevationWeapon) {
                player.rotationPitch = result.elevation;
                player.prevRotationPitch = result.elevation;
            }
        }
    }

    public static PacketSensorResult reading() {
        if(world==null || operator==null || reading==null || world.getTotalWorldTime()-readingTick>20) return null;
        Vec3 origin=reading.action==MCH_TargetingServer.RANGE ? MCH_SightTrace.eye(operator) : MCH_SightTrace.sensor(operator);
        if(reading.quality==2 && (readingOrigin==null || readingOrigin.squareDistanceTo(origin)>1
            || Math.abs(net.minecraft.util.MathHelper.wrapAngleTo180_float(operator.rotationYaw-readingYaw))>1
            || Math.abs(operator.rotationPitch-readingPitch)>1)) return null;
        return reading;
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
