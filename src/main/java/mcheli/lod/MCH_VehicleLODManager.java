package mcheli.lod;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.HashMap;
import java.util.HashSet;
import java.util.WeakHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import mcheli.MCH_Camera;
import mcheli.MCH_ClientCommonTickHandler;
import mcheli.MCH_Lib;
import mcheli.MCH_Config;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_RenderBaseVehicle;
import mcheli.helicopter.MCH_HeliInfoManager;
import mcheli.helicopter.MCH_HeliInfo;
import mcheli.helicopter.MCH_RenderHeli;
import mcheli.network.packets.PacketVehicleLODSnapshot;
import mcheli.tank.MCH_PacketTurretPop;
import mcheli.tank.MCH_TurretPopModelCache;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.plane.MCP_RenderPlane;
import mcheli.ship.MCH_ShipInfoManager;
import mcheli.ship.MCH_ShipInfo;
import mcheli.ship.MCH_RenderShip;
import mcheli.tank.MCH_TankInfo;
import mcheli.tank.MCH_TankInfoManager;
import mcheli.vehicle.MCH_TurretInfoManager;
import mcheli.vehicle.MCH_TurretInfo;
import mcheli.vehicle.MCH_RenderTurret;
import mcheli.wrapper.W_MOD;
import mcheli.wrapper.W_Render;
import mcheli.wrapper.modelloader.W_ModelCustom;
import mcheli.wrapper.modelloader.W_VehicleModelTransparency;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraft.world.World;
import net.minecraftforge.client.model.IModelCustom;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.opengl.GL11;

/**
 * Client-only render cache for distant vehicles.  Entries are plain data and are
 * never added to a World, so they cannot collide, tick, mount, save, or interact.
 */
@SideOnly(Side.CLIENT)
public final class MCH_VehicleLODManager {
    public static final MCH_VehicleLODManager INSTANCE = new MCH_VehicleLODManager();
    private static final long STALE_AFTER_MS = 15000L;
    private long lastSequence = Long.MIN_VALUE;
    private long lastHeartbeatMs;
    private static final LODRenderState RENDER_STATE = new LODRenderState();
    private static final java.nio.FloatBuffer MODELVIEW_CAPTURE=org.lwjgl.BufferUtils.createFloatBuffer(16);
    private static final Map<IModelCustom, Double> TARGET_DIMENSIONS = new WeakHashMap<>();
    private static final AxisAlignedBB VEHICLE_VIEW_BOUNDS = AxisAlignedBB.getBoundingBox(0, 0, 0, 0, 0, 0);
    private static ICamera entityFrustum;
    private static long nextDiagnosticMs;
    private static long diagnosticWindow;
    private static int diagnosticCount;
    private static final Map<UUID, String> decisions = new HashMap<UUID, String>();
    private static final Map<UUID, Long> decisionTimes = new HashMap<UUID, Long>();
    private final Map<UUID, Display> displays = new HashMap<UUID, Display>();
    private int dimension = Integer.MIN_VALUE;
    private World world;
    private final Set<Integer> submitted = new HashSet<Integer>();

    /** Only a model actually submitted this frame owns the normal render path. */
    public synchronized void beginFrame() {
        submitted.clear();
        entityFrustum = null;
    }

    public static void setEntityFrustum(ICamera frustum) {
        entityFrustum = frustum;
    }

    public static boolean outsideEntityView(MCH_EntityBaseVehicle vehicle, MCH_BaseVehicleInfo info,
        double x, double y, double z) {
        if(entityFrustum == null || vehicle.riddenByEntity == Minecraft.getMinecraft().thePlayer
            || vehicle.ridingEntity != null || vehicle.haveSearchLight() || vehicle.isRepelling()
            || MCH_Config.TestMode.prmBool) return false;
        double radius = trackedRadius(vehicle, info);
        if(radius <= 0) return false;
        x += RenderManager.renderPosX;
        y += RenderManager.renderPosY;
        z += RenderManager.renderPosZ;
        VEHICLE_VIEW_BOUNDS.setBounds(x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        return !entityFrustum.isBoundingBoxInFrustum(VEHICLE_VIEW_BOUNDS);
    }

    private static double trackedRadius(MCH_EntityBaseVehicle vehicle, MCH_BaseVehicleInfo info) {
        if(info == null || !(info.model instanceof W_ModelCustom)) return 0;
        if(vehicle instanceof mcheli.tank.MCH_EntityTank) {
            mcheli.tank.MCH_EntityTank tank = (mcheli.tank.MCH_EntityTank)vehicle;
            // Their moving geometry can extend well beyond the hull.
            if(tank.turretPopStarted || tank.getConstructionEquipment() != null || tank.getMilitaryAttachment() != null) return 0;
        }
        return renderRadius(info);
    }

    private static double renderRadius(MCH_BaseVehicleInfo info) {
        if(info.hasExternalModelParts || !(info.model instanceof W_ModelCustom)) return 0;
        W_ModelCustom model = (W_ModelCustom)info.model;
        double x = Math.max(Math.abs(model.minX), Math.abs(model.maxX));
        double y = Math.max(Math.abs(model.minY), Math.abs(model.maxY));
        double z = Math.max(Math.abs(model.minZ), Math.abs(model.maxZ));
        // Leave room for articulated geometry around off-center pivots and for seats.
        return Math.max(8.0D, 3.0D * Math.sqrt(x*x + y*y + z*z) + 4.0D);
    }
    public synchronized void submitted(MCH_EntityBaseVehicle vehicle) {
        if (!mcheli.compat.MCH_AngelicaRenderCompat.isShadowPass()) submitted.add(vehicle.getEntityId());
    }

    private MCH_VehicleLODManager() {
    }

    public synchronized void update(int packetDimension, List<PacketVehicleLODSnapshot.Entry> entries) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null || mc.thePlayer.dimension != packetDimension) {
            return;
        }
        if (this.world != mc.theWorld) {
            this.displays.clear();
            this.world = mc.theWorld;
        }

        long now = System.currentTimeMillis();
        Set<UUID> received = new HashSet<UUID>();
        for (PacketVehicleLODSnapshot.Entry entry : entries) {
            if (entry.uuid == null || entry.typeName == null || entry.typeName.length() == 0) {
                continue;
            }
            received.add(entry.uuid);
            Display display = this.displays.get(entry.uuid);
            if (display == null) {
                display = new Display(entry);
                this.displays.put(entry.uuid, display);
            } else {
                display.update(entry);
            }
            display.lastUpdateMs = now;
        }

        this.displays.keySet().retainAll(received);
        this.dimension = packetDimension;
        this.lastHeartbeatMs = now;
    }

    public synchronized void updateDelta(mcheli.network.packets.PacketVehicleLODUpdate packet) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null || mc.thePlayer.dimension != packet.snapshot.dimension) return;
        if (this.world != mc.theWorld) clear();
        if (packet.sequence <= lastSequence) return;
        lastSequence = packet.sequence;
        if (packet.reset) displays.clear();
        world = mc.theWorld;
        dimension = packet.snapshot.dimension;
        long now = System.currentTimeMillis();
        lastHeartbeatMs = now;
        for (UUID id : packet.removed) displays.remove(id);
        for (PacketVehicleLODSnapshot.Entry entry : packet.snapshot.entries) {
            if (entry.dimension != dimension || entry.uuid == null || entry.category < 0 || entry.category > 4
                || entry.typeName == null || entry.typeName.isEmpty() || !validPose(entry)) continue;
            Display display = displays.get(entry.uuid);
            if (display == null) {
                if (displays.size() >= 512) continue;
                display = new Display(entry);
                displays.put(entry.uuid, display);
            } else display.update(entry);
            display.lastUpdateMs = now;
        }
    }

    private static boolean validPose(PacketVehicleLODSnapshot.Entry entry) {
        MCH_PacketTurretPop pop = entry.detachedTurret;
        return MCH_VehicleLODVisibility.isFinite(entry.x) && MCH_VehicleLODVisibility.isFinite(entry.y)
            && MCH_VehicleLODVisibility.isFinite(entry.z) && MCH_VehicleLODVisibility.isFinite(entry.yaw)
            && MCH_VehicleLODVisibility.isFinite(entry.pitch) && MCH_VehicleLODVisibility.isFinite(entry.roll)
            && (pop == null || entry.category == 3 && entry.destroyed
                && Double.isFinite(pop.x) && Double.isFinite(pop.y) && Double.isFinite(pop.z)
                && Float.isFinite(pop.yaw) && Float.isFinite(pop.pitch) && Float.isFinite(pop.roll)
                && Float.isFinite(pop.frozenYaw) && Float.isFinite(pop.frozenPitch));
    }

    public synchronized void clear() {
        this.displays.clear();
        this.submitted.clear();
        this.lastSequence = Long.MIN_VALUE;
        this.lastHeartbeatMs = 0L;
        this.dimension = Integer.MIN_VALUE;
        this.world = null;
    }

    public synchronized void invalidate(UUID vehicleId) {
        if (vehicleId != null) this.displays.remove(vehicleId);
    }

    /** Read-only target view from the existing bounded membership, never an Entity. */
    public synchronized Target target(UUID id) {
        if(world != Minecraft.getMinecraft().theWorld || System.currentTimeMillis() - lastHeartbeatMs > STALE_AFTER_MS) return null;
        Display display = displays.get(id);
        if(display == null || display.destroyed) return null;
        MCH_BaseVehicleInfo info=getInfo(display.category,display.typeName);
        double t = Math.max(0, Math.min(1, (double)(System.currentTimeMillis() - display.previousUpdateMs) / display.interpolationMs));
        return new Target(display.uuid, display.entityId,
            display.previousX + (display.x-display.previousX)*t,
            display.previousY + (display.y-display.previousY)*t,
            display.previousZ + (display.z-display.previousZ)*t, info == null ? 1 : info.bodyWidth, info == null ? 1 : info.bodyHeight);
    }

    public synchronized UUID selectTarget(net.minecraft.util.Vec3 origin, net.minecraft.util.Vec3 direction, double range, double angle) {
        UUID selected = null;
        double best = -1;
        for(Display display : displays.values()) {
            Target target = target(display.uuid);
            if(target == null) continue;
            double dx=target.x-origin.xCoord, dy=target.y+target.height*0.5-origin.yCoord, dz=target.z-origin.zCoord;
            double distance = Math.sqrt(dx*dx+dy*dy+dz*dz);
            if(distance <= 0 || distance > range) continue;
            double dot=(dx*direction.xCoord+dy*direction.yCoord+dz*direction.zCoord)/distance;
            if(dot > best && mcheli.weapon.MCH_TargetGeometry.withinCone(dx,dy,dz,direction.xCoord,direction.yCoord,direction.zCoord,
                range,angle,Math.max(target.width,target.height)*0.5)) { best=dot; selected=target.uuid; }
        }
        return selected;
    }

    public static final class Target {
        public final UUID uuid;
        public final int entityId;
        public final double x,y,z;
        public final double width,height;
        private Target(UUID uuid, int entityId, double x, double y, double z,double width,double height) {
            this.uuid=uuid; this.entityId=entityId; this.x=x; this.y=y; this.z=z;
            this.width=width; this.height=height;
        }
    }

    /** Snapshot availability for choosing one renderer for the current frame. */
    public synchronized boolean hasSnapshotFor(MCH_EntityBaseVehicle vehicle) {
        if (vehicle == null) return false;
        for (Display display : this.displays.values()) {
            if (matches(display, vehicle)) return true;
            String commonId = vehicle.getCommonUniqueId();
            if (commonId != null && commonId.length() > 0 && commonId.equals(display.commonUniqueId)
                && vehicle.getAcInfo() != null && display.typeName.equals(vehicle.getAcInfo().name)) return true;
        }
        return false;
    }

    @SubscribeEvent
    public synchronized void onRenderWorldLast(RenderWorldLastEvent event) {
        if (mcheli.compat.MCH_AngelicaRenderCompat.isShadowPass()) return;
        Minecraft mc = Minecraft.getMinecraft();
        mcheli.weapon.MCH_TargetingClient.captureTarget(event.partialTicks);
        if (mc.theWorld != this.world) {
            clear();
            this.world = mc.theWorld;
            this.dimension = mc.thePlayer == null ? Integer.MIN_VALUE : mc.thePlayer.dimension;
        }
        if (mc.theWorld == null || mc.thePlayer == null || this.dimension != mc.thePlayer.dimension
            || MCH_Config.EnableAircraftLODRender == null || !MCH_Config.EnableAircraftLODRender.prmBool) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastHeartbeatMs > STALE_AFTER_MS) {
            diagnostic("membership_expired", displays.size());
            displays.clear();
        }
        List<MCH_EntityBaseVehicle> trackedAircraft = new java.util.ArrayList<MCH_EntityBaseVehicle>();
        Map<String, MCH_EntityBaseVehicle> trackedByCommonId = new HashMap<String, MCH_EntityBaseVehicle>();
        Map<Integer, MCH_EntityBaseVehicle> trackedByEntityId = new HashMap<Integer, MCH_EntityBaseVehicle>();
        for (Object object : mc.theWorld.loadedEntityList) {
            if (object instanceof MCH_EntityBaseVehicle && !((Entity)object).isDead) {
                MCH_EntityBaseVehicle vehicle = (MCH_EntityBaseVehicle)object;
                trackedAircraft.add(vehicle);
                if(!displays.isEmpty()) {
                    trackedByCommonId.put(vehicle.getCommonUniqueId(), vehicle);
                    trackedByEntityId.put(vehicle.getEntityId(), vehicle);
                }
            }
        }

        Entity camera = mc.renderViewEntity;
        if (camera == null) {
            return;
        }
        double cameraX = camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * event.partialTicks;
        double cameraY = camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * event.partialTicks;
        double cameraZ = camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * event.partialTicks;
        double far = MCH_VehicleLODVisibility.hardDistance(config(MCH_Config.AircraftLODFarDistance,
            MCH_VehicleLODVisibility.MAX_LOD_DISTANCE));
        double farSq = far * far;
        List<MCH_EntityBaseVehicle> farTracked = new java.util.ArrayList<MCH_EntityBaseVehicle>();
        for (MCH_EntityBaseVehicle vehicle : trackedAircraft) {
            if(!submitted.contains(vehicle.getEntityId())
                && MCH_VehicleLODVisibility.insideHardRange(vehicle.posX-cameraX, vehicle.posY-cameraY, vehicle.posZ-cameraZ, far)
                && !hasSnapshotFor(vehicle)) farTracked.add(vehicle);
        }
        List<Display> proxies = new java.util.ArrayList<Display>();
        for (Display display : displays.values()) {
            MCH_EntityBaseVehicle real = trackedByCommonId.get(display.commonUniqueId);
            if (real == null) real = trackedByEntityId.get(display.entityId);
            boolean ownsNormal = real != null && matches(display, real) && submitted.contains(real.getEntityId());
            if (ownsNormal) hasRealEntity(display, trackedByCommonId, trackedByEntityId);
            else proxies.add(display);
        }
        if (proxies.isEmpty() && farTracked.isEmpty()) return;
        MCH_VehicleLODProjection.Context projection = MCH_VehicleLODProjection.capture(mc, 0.0D);
        if(!projection.validProjection) return;
        RenderContext context = captureRenderContext(mc, event.partialTicks, projection);
        MCH_VehicleLODDhCompat.capture();
        if (!MCH_VehicleLODDhCompat.isSafe()) { diagnostic("dh_depth_unavailable", proxies.size()+farTracked.size()); return; }
        MCH_VehicleLODRenderPass pass = null;
        try (W_VehicleModelTransparency transparency = new W_VehicleModelTransparency()) {
        for (MCH_EntityBaseVehicle vehicle : farTracked) {
            net.minecraft.client.renderer.entity.Render renderer = RenderManager.instance.getEntityRenderObject(vehicle);
            MCH_BaseVehicleInfo info = vehicle.getAcInfo();
            if(!(renderer instanceof MCH_RenderBaseVehicle) || info == null || MCH_RenderBaseVehicle.shouldSkipRender(vehicle)) continue;
            MCH_RenderBaseVehicle vehicleRenderer = (MCH_RenderBaseVehicle)renderer;
            double x = vehicle.lastTickPosX+(vehicle.posX-vehicle.lastTickPosX)*event.partialTicks-cameraX;
            double y = vehicle.lastTickPosY+(vehicle.posY-vehicle.lastTickPosY)*event.partialTicks-cameraY;
            double z = vehicle.lastTickPosZ+(vehicle.posZ-vehicle.lastTickPosZ)*event.partialTicks-cameraZ;
            if(!vehicleRenderer.shouldRenderAircraftLOD(vehicle, x, y, z)) continue;
            double radius = trackedRadius(vehicle, info);
            if(radius > 0 && mcheli.weapon.MCH_TargetGeometry.outsideView(x,y,z,radius,context.modelView,context.projection)) continue;
            mcheli.MCH_ClientProxy.ensureVehicleModel(info);
            if(info.model == null) continue;
            if(pass == null) {
                pass = MCH_VehicleLODRenderPass.begin(projection, far);
                if(pass == null) return;
                mc.entityRenderer.enableLightmap(event.partialTicks);
            }
            vehicleRenderer.renderLateVehicleLOD(vehicle, x, y, z, event.partialTicks);
        }
        int modelLoads = 0;
        for (Display display : proxies) {
            float interpolation = Math.min(1.0F, (float)(now - display.previousUpdateMs) / display.interpolationMs);
            double worldX = display.previousX + (display.x - display.previousX) * interpolation;
            double worldY = display.previousY + (display.y - display.previousY) * interpolation;
            double worldZ = display.previousZ + (display.z - display.previousZ) * interpolation;
            double x = worldX - cameraX;
            double y = worldY - cameraY;
            double z = worldZ - cameraZ;
            double distanceSq = x * x + y * y + z * z;
            double realDistance = Math.sqrt(distanceSq);
            if (distanceSq >= farSq) {
                diagnose(display, context, realDistance, far, 1.0D, display.scale, 0.0D, 0.0D, "hard_range", now);
                continue;
            }
            MCH_BaseVehicleInfo info = getInfo(display.category, display.typeName);
            if (mcheli.MCH_ClientProxy.needsVehicleModelRegistration(info)) {
                if(modelLoads != 0) continue;
                ++modelLoads;
                mcheli.MCH_ClientProxy.ensureVehicleModel(info);
            }
            if (info == null || info.model == null) {
                diagnose(display, context, realDistance, far, 1.0D, display.scale, 0.0D, 0.0D, "missing_model", now);
                continue;
            }
            double radius = renderRadius(info) * display.scale;
            if(radius > 0 && display.detachedTurret == null && display.militaryAttachment == 0
                && mcheli.weapon.MCH_TargetGeometry.outsideView(x,y,z,radius,context.modelView,context.projection)) {
                diagnose(display,context,realDistance,far,1,display.scale,0,0,"outside_view",now);
                continue;
            }
            double projectedPixels = MCH_VehicleLODVisibility.projectedPixels(
                targetDimension(info) * display.scale, realDistance, context.projection[5], context.viewportHeight);
            double minimumPixels = context.thermal ? nonNegativeConfig(MCH_Config.AircraftLODThermalMinPixels, 0.35D)
                : nonNegativeConfig(MCH_Config.AircraftLODOpticalMinPixels, 0.75D);
            if (MCH_VehicleLODVisibility.isSubpixel(projectedPixels, minimumPixels)) {
                diagnose(display, context, realDistance, far, 1.0D, display.scale, 0.0D, projectedPixels, "subpixel", now);
                continue;
            }
            double effectiveVisibility = config(MCH_Config.AircraftLODVisibilityDistance,
                MCH_VehicleLODVisibility.MAX_LOD_DISTANCE) * context.weatherMultiplier;
            double transmission = MCH_VehicleLODVisibility.transmission(realDistance, effectiveVisibility);
            double alpha = context.thermal ? MCH_VehicleLODVisibility.thermalAlpha(transmission,
                config(MCH_Config.AircraftLODThermalContrastExponent, 0.35D)) : transmission;
            double depthScale = 1.0D;
            if (alpha < 1.0D / 255.0D) {
                diagnose(display, context, realDistance, far, depthScale, display.scale * depthScale,
                    transmission, projectedPixels, "negligible_alpha", now);
                continue;
            }
            double renderScale = display.scale;
            if(pass == null) {
                pass = MCH_VehicleLODRenderPass.begin(projection, far);
                if(pass == null) return;
                mc.entityRenderer.enableLightmap(event.partialTicks);
            }
            render(display, info, x, y, z,
                (float)renderScale, (float)alpha, interpolation, now);
            diagnose(display, context, realDistance, far, depthScale, renderScale,
                transmission, projectedPixels, "submitted_depth_tested", now);
        }
        if(pass != null) transparency.drawTranslucent();
        } finally {
            if(pass != null) {
                try { mc.entityRenderer.disableLightmap(event.partialTicks); }
                finally { pass.close(); }
            }
        }
    }

    private static RenderContext captureRenderContext(Minecraft mc, float partialTicks, MCH_VehicleLODProjection.Context projection) {
        RenderContext context = new RenderContext();
        System.arraycopy(projection.projection, 0, context.projection, 0, 16);
        context.farPlane = projection.farPlane;
        context.safeProxyDepth = projection.safeProxyDepth;
        context.viewportHeight = projection.viewportHeight;
        MODELVIEW_CAPTURE.clear(); GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX,MODELVIEW_CAPTURE); MODELVIEW_CAPTURE.get(context.modelView);
        context.cameraMode = MCH_ClientCommonTickHandler.cameraMode;
        context.thermal = context.cameraMode == MCH_Camera.MODE_THERMALVISION;
        if (mc.theWorld.getWeightedThunderStrength(partialTicks) > 0.0F) {
            context.weather = "thunder";
            context.weatherMultiplier = config(MCH_Config.AircraftLODThunderVisibilityMultiplier, 0.45D);
        } else if (mc.theWorld.getRainStrength(partialTicks) > 0.0F) {
            context.weather = "rain";
            context.weatherMultiplier = config(MCH_Config.AircraftLODRainVisibilityMultiplier, 0.70D);
        } else {
            context.weather = "clear";
            context.weatherMultiplier = 1.0D;
        }
        return context;
    }

    private static double targetDimension(MCH_BaseVehicleInfo info) {
        Double cached = TARGET_DIMENSIONS.get(info.model);
        if (cached != null) return cached.doubleValue();
        double dimension = 1.0D;
        if (info.model instanceof W_ModelCustom) {
            W_ModelCustom model = (W_ModelCustom)info.model;
            dimension = Math.max((double)model.sizeX, Math.max((double)model.sizeY, (double)model.sizeZ));
        }
        dimension = MCH_VehicleLODVisibility.positive(dimension, 1.0D);
        TARGET_DIMENSIONS.put(info.model, Double.valueOf(dimension));
        return dimension;
    }

    private static double config(mcheli.MCH_ConfigPrm parameter, double fallback) {
        return parameter == null ? fallback : MCH_VehicleLODVisibility.positive(parameter.prmDouble, fallback);
    }

    private static double nonNegativeConfig(mcheli.MCH_ConfigPrm parameter, double fallback) {
        if (parameter == null || Double.isNaN(parameter.prmDouble) || Double.isInfinite(parameter.prmDouble)) return fallback;
        return Math.max(0.0D, parameter.prmDouble);
    }

    private static void diagnose(Display display, RenderContext context, double distance, double hardRange,
        double depthScale, double renderScale, double transmission, double pixels, String reason, long now) {
        if (MCH_Config.DebugVehicleLODVisibility == null || !MCH_Config.DebugVehicleLODVisibility.prmBool) return;
        if(now-diagnosticWindow>=1000) { diagnosticWindow=now; diagnosticCount=0; }
        Long previous=decisionTimes.get(display.uuid);
        if(diagnosticCount>=8 || reason.equals(decisions.get(display.uuid)) && previous!=null && now-previous<5000) return;
        ++diagnosticCount;
        if(decisions.size()>=512) { decisions.clear(); decisionTimes.clear(); }
        decisions.put(display.uuid,reason); decisionTimes.put(display.uuid,now);
        double effectiveVisibility = config(MCH_Config.AircraftLODVisibilityDistance,
            MCH_VehicleLODVisibility.MAX_LOD_DISTANCE) * context.weatherMultiplier;
        double alpha = context.thermal ? MCH_VehicleLODVisibility.thermalAlpha(transmission,
            config(MCH_Config.AircraftLODThermalContrastExponent, 0.35D)) : transmission;
        MCH_Lib.Log(
            "VehicleLODVisibility vehicle=%s type=%s distance3d=%.1f normalRange=%.1f hardRange=%.1f qualifies=true farPlane=%.1f safeDepth=%.1f proxyDepthScale=%.5f renderScale=%.5f visibility=%.1f transmission=%.5f alpha=%.5f projectedPixels=%.3f cameraMode=%d weather=%s result=%s",
            new Object[]{display.uuid, display.typeName, Double.valueOf(distance),
                Double.valueOf(MCH_VehicleLODVisibility.NORMAL_TRACKING_RANGE), Double.valueOf(hardRange),
                Double.valueOf(context.farPlane), Double.valueOf(context.safeProxyDepth), Double.valueOf(depthScale),
                Double.valueOf(renderScale), Double.valueOf(effectiveVisibility), Double.valueOf(transmission),
                Double.valueOf(alpha), Double.valueOf(pixels), Integer.valueOf(context.cameraMode), context.weather, reason});
    }

    private static void diagnostic(String reason, int count) {
        long now = System.currentTimeMillis();
        if (count == 0 || MCH_Config.DebugVehicleLODVisibility == null || !MCH_Config.DebugVehicleLODVisibility.prmBool
            || now < nextDiagnosticMs) return;
        nextDiagnosticMs = now + 1000L;
        MCH_Lib.Log("VehicleLOD result=%s affected=%d", reason, count);
    }

    private static final class RenderContext {
        private final float[] projection = new float[16];
        private final float[] modelView = new float[16];
        private int viewportHeight;
        private double farPlane;
        private double safeProxyDepth;
        private int cameraMode;
        private boolean thermal;
        private String weather;
        private double weatherMultiplier;
    }

    private static boolean matches(Display display, MCH_EntityBaseVehicle vehicle) {
        String common = vehicle.getCommonUniqueId();
        // Forge spawn packets do not carry Entity's UUID in 1.7.10. MCH's persisted
        // common ID arrives with its spawn data; an entity ID alone can be recycled.
        return vehicle.getAcInfo() != null && display.typeName.equals(vehicle.getAcInfo().name)
            && ((common != null && !common.isEmpty() && common.equals(display.commonUniqueId))
                || ((common == null || common.isEmpty()) && vehicle.getEntityId() == display.entityId));
    }

    private static boolean hasRealEntity(Display display, Map<String, MCH_EntityBaseVehicle> commonIds,
        Map<Integer, MCH_EntityBaseVehicle> entityIds) {
        MCH_EntityBaseVehicle vehicle = commonIds.get(display.commonUniqueId);
        if (vehicle == null) vehicle = entityIds.get(display.entityId);
        if (vehicle != null && matches(display, vehicle)) {
            // Follow the real entity while suppressed, so departure starts at the
            // last rendered pose even if the next server delta has not arrived yet.
            display.previousX = vehicle.lastTickPosX; display.x = vehicle.posX;
            display.previousY = vehicle.lastTickPosY; display.y = vehicle.posY;
            display.previousZ = vehicle.lastTickPosZ; display.z = vehicle.posZ;
            display.previousYaw = vehicle.prevRotationYaw; display.yaw = vehicle.getRotYaw();
            display.previousPitch = vehicle.prevRotationPitch; display.pitch = vehicle.getRotPitch();
            display.previousRoll = vehicle.prevRotationRoll; display.roll = vehicle.getRotRoll();
            display.previousUpdateMs = System.currentTimeMillis() - 50L;
            display.interpolationMs = 50L;
            return true;
        }
        return false;
    }

    private static void render(Display display, MCH_BaseVehicleInfo info, double x, double y, double z,
        float renderScale, float alpha, float interpolation, long now) {
        String textureFolder = info instanceof MCH_TurretInfo ? ((MCH_TurretInfo)info).getDirectoryName() : getTextureFolder(display.category);
        if (info == null || info.model == null || textureFolder == null) {
            return;
        }

        float previousLightX = OpenGlHelper.lastBrightnessX;
        float previousLightY = OpenGlHelper.lastBrightnessY;
        int previousMatrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        RENDER_STATE.begin(info.smoothShading, display.packedLight);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_FOG);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glDepthMask(true);
            float tint = display.destroyed ? 0.15F : 0.75F;
            GL11.glColor4f(tint, tint, tint, alpha);
            GL11.glTranslated(x, y, z);
            float hullYaw = interpolateAngle(display.previousYaw, display.yaw, interpolation);
            float hullPitch = interpolateAngle(display.previousPitch, display.pitch, interpolation);
            float hullRoll = interpolateAngle(display.previousRoll, display.roll, interpolation);
            GL11.glRotatef(hullYaw, 0.0F, -1.0F, 0.0F);
            GL11.glRotatef(hullPitch, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(hullRoll, 0.0F, 0.0F, 1.0F);
            GL11.glScalef(renderScale, renderScale, renderScale);
            MCH_RenderBaseVehicle.beginSkinOverlayRender(textureFolder, display.textureName);
            MCH_RenderBaseVehicle.beginPaintPreview(display.paintDesign);
            try {
                mcheli.aircraft.MCH_MilitaryAttachmentRender.render(
                        mcheli.aircraft.MCH_MilitaryAttachment.at(info, display.militaryAttachment), alpha);
                ResourceLocation texture = new ResourceLocation(W_MOD.DOMAIN, "textures/" + textureFolder + "/"
                    + MCH_RenderBaseVehicle.getBaseTextureName(display.textureName) + ".png");
                Minecraft.getMinecraft().renderEngine.bindTexture(texture);
                W_VehicleModelTransparency.bindAtlas(texture, texture);
                MCH_TurretPopModelCache.Entry pop = null;
                if (display.detachedTurret != null && info instanceof MCH_TankInfo) {
                    MCH_TankInfo tank = (MCH_TankInfo)info;
                    pop = MCH_TurretPopModelCache.get(tank, tank.getTurretPopRoot());
                }
                if (pop == null && !info.hasDamageModelGroups() && info instanceof MCH_TankInfo && ((MCH_TankInfo)info).lodModel != null) {
                    MCH_RenderBaseVehicle.renderBody(((MCH_TankInfo)info).lodModel);
                } else if (!info.hasDamageModelGroups() && info instanceof MCH_ShipInfo && ((MCH_ShipInfo)info).lodModel != null) {
                    MCH_RenderBaseVehicle.renderBody(((MCH_ShipInfo)info).lodModel);
                } else if (MCH_RenderBaseVehicle.hasSeparableBody(info.model)) {
                    MCH_RenderBaseVehicle.renderBody(pop == null ? info.model : pop.wreck);
                    MCH_RenderBaseVehicle.renderHullDamageModelGroups(info, display.openBlowoutPanels);
                    MCH_RenderBaseVehicle.renderPart(null, info.model, "construction_glass");
                    MCH_RenderBaseVehicle.renderPart(null, info.model, "cockpit_glass");
                    MCH_RenderBaseVehicle.renderClosedCanopies(info);
                    if (display.category == 3) {
                        MCH_RenderBaseVehicle.renderTrackRoller(info, display.trackRollerRotation,
                            display.previousTrackRollerRotation, interpolation);
                        MCH_RenderBaseVehicle.renderCrawlerTrack(info, display.crawlerTrackPhase,
                            display.previousCrawlerTrackPhase, display.crawlerTrackDirection, interpolation,
                            interpolateAngle(display.previousWheelYaw, display.wheelYaw, interpolation));
                        MCH_RenderBaseVehicle.renderWheel(info, display.wheelRotation, display.previousWheelRotation,
                            display.wheelYaw, display.previousWheelYaw, interpolation);
                        int weaponCount = Math.min(info.partWeapon.size(), display.weaponPoses.length);
                        for (int i = 0; i < weaponCount; ++i) {
                            MCH_BaseVehicleInfo.PartWeapon weapon = (MCH_BaseVehicleInfo.PartWeapon)info.partWeapon.get(i);
                            if (pop != null && pop.weapons.contains(weapon)) continue;
                            MCH_RenderBaseVehicle.renderSnapshotWeapon(info, weapon, display.weaponPoses[i],
                                interpolation, display.openBlowoutPanels);
                        }
                        if (pop != null) renderDetachedTurret(display, info, pop, hullYaw, hullPitch, hullRoll, interpolation);
                    } else if (display.category == 0 && info instanceof MCH_HeliInfo) {
                        MCH_RenderHeli.drawSnapshotBlades((MCH_HeliInfo)info, display.getRotorPhase(now), display.rotorFolded);
                    } else if (display.category == 1 && info instanceof MCP_PlaneInfo) {
                        MCP_PlaneInfo plane = (MCP_PlaneInfo)info;
                        MCP_RenderPlane.renderNozzle(plane, display.nozzleRotation, display.previousNozzleRotation, interpolation);
                        MCP_RenderPlane.renderWing(plane, display.wingRotation, display.previousWingRotation, interpolation);
                        float phase = display.getRotorPhase(now);
                        MCP_RenderPlane.renderRotor(plane, display.nozzleRotation, display.previousNozzleRotation, phase, phase, interpolation);
                        MCH_RenderBaseVehicle.renderLandingGear(info, display.landingGearRotation, display.previousLandingGearRotation, interpolation);
                    } else if (display.category == 2 && info instanceof MCH_ShipInfo) {
                        MCH_ShipInfo ship = (MCH_ShipInfo)info;
                        MCH_RenderShip.renderNozzle(ship, display.nozzleRotation, display.previousNozzleRotation, interpolation);
                        MCH_RenderShip.renderWing(ship, display.wingRotation, display.previousWingRotation, interpolation);
                        float phase = display.getRotorPhase(now);
                        MCH_RenderShip.renderRotor(ship, display.nozzleRotation, display.previousNozzleRotation, phase, phase, interpolation);
                        MCH_RenderBaseVehicle.renderLandingGear(info, display.landingGearRotation, display.previousLandingGearRotation, interpolation);
                    } else if (display.category == 4 && info instanceof MCH_TurretInfo) {
                        MCH_RenderTurret.drawSnapshotParts((MCH_TurretInfo)info,
                            interpolateAngle(display.previousYaw, display.yaw, interpolation),
                            interpolateAngle(display.previousPitch, display.pitch, interpolation),
                            interpolateAngle(display.previousAimYaw, display.aimYaw, interpolation),
                            display.previousAimPitch + (display.aimPitch - display.previousAimPitch) * interpolation,
                            interpolateAngle(display.previousTurretBarrelRotation, display.turretBarrelRotation, interpolation),
                            display.turretParts, interpolation);
                    }
                    if (display.category != 3 && (display.category != 4 || info.hasDamageModelGroups())) {
                        int weaponCount = Math.min(info.partWeapon.size(), display.weaponPoses.length);
                        for (int i = 0; i < weaponCount; ++i) MCH_RenderBaseVehicle.renderSnapshotWeapon(info,
                            (MCH_BaseVehicleInfo.PartWeapon)info.partWeapon.get(i), display.weaponPoses[i],
                            interpolation, display.openBlowoutPanels);
                    }
                } else {
                    // Legacy monolithic models cannot exclude bind-pose groups safely.
                    MCH_RenderBaseVehicle.renderAllModel(info.model);
                }
            } finally {
                MCH_RenderBaseVehicle.endSkinOverlayRender();
            }
        } finally {
            GL11.glPopMatrix();
            RENDER_STATE.end();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, previousLightX, previousLightY);
            GL11.glPopAttrib();
            GL11.glMatrixMode(previousMatrixMode);
        }
    }

    private static void renderDetachedTurret(Display display, MCH_BaseVehicleInfo info, MCH_TurretPopModelCache.Entry pop,
            float hullYaw, float hullPitch, float hullRoll, float partial) {
        MCH_PacketTurretPop current = display.detachedTurret;
        MCH_PacketTurretPop previous = display.previousDetachedTurret;
        double x = (previous.x - display.previousX) + ((current.x - display.x) - (previous.x - display.previousX)) * partial;
        double y = (previous.y - display.previousY) + ((current.y - display.y) - (previous.y - display.previousY)) * partial;
        double z = (previous.z - display.previousZ) + ((current.z - display.z) - (previous.z - display.previousZ)) * partial;
        GL11.glPushMatrix();
        try {
            GL11.glRotatef(-hullRoll, 0.0F, 0.0F, 1.0F);
            GL11.glRotatef(-hullPitch, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(-hullYaw, 0.0F, -1.0F, 0.0F);
            GL11.glTranslated(x, y, z);
            GL11.glRotatef(interpolateAngle(previous.yaw, current.yaw, partial), 0.0F, -1.0F, 0.0F);
            GL11.glRotatef(interpolateAngle(previous.pitch, current.pitch, partial), 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(interpolateAngle(previous.roll, current.roll, partial), 0.0F, 0.0F, 1.0F);
            MCH_RenderBaseVehicle.renderDetachedTankTurret(info, pop, display.openBlowoutPanels, current.frozenYaw, current.frozenPitch);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static float interpolateAngle(float previous, float current, float partial) {
        float delta = current - previous;
        while (delta < -180.0F) delta += 360.0F;
        while (delta >= 180.0F) delta -= 360.0F;
        return previous + delta * partial;
    }

    private static MCH_BaseVehicleInfo getInfo(byte category, String typeName) {
        switch (category) {
            case 0: return MCH_HeliInfoManager.get(typeName);
            case 1: return MCP_PlaneInfoManager.get(typeName);
            case 2: return MCH_ShipInfoManager.get(typeName);
            case 3: return MCH_TankInfoManager.get(typeName);
            case 4: return MCH_TurretInfoManager.get(typeName);
            default: return null;
        }
    }

    private static String getTextureFolder(byte category) {
        switch (category) {
            case 0: return "helicopters";
            case 1: return "planes";
            case 2: return "ships";
            case 3: return "tanks";
            case 4: return "vehicles";
            default: return null;
        }
    }

    /** Uses the same fixed-function model render setup as normal MCHeli renderers. */
    private static final class LODRenderState extends W_Render {
        private void begin(boolean smoothShading, int packedLight) {
            this.setCommonRenderParam(smoothShading, packedLight);
        }

        private void end() {
            this.restoreCommonRenderParam();
        }

        @Override
        public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
            // This adapter only exposes W_Render's shared render-state helpers.
        }

        @Override
        protected ResourceLocation getEntityTexture(Entity entity) {
            return TEX_DEFAULT;
        }
    }

    private static final class Display {
        private final UUID uuid;
        private int entityId;
        private String commonUniqueId;
        private int dimension;
        private byte category;
        private String typeName;
        private String textureName;
        private mcheli.aircraft.MCH_VehiclePaint.Design paintDesign;
        private double previousX;
        private double previousY;
        private double previousZ;
        private double x;
        private double y;
        private double z;
        private float previousYaw;
        private float previousPitch;
        private float previousRoll;
        private float yaw;
        private float pitch;
        private float roll;
        private float scale;
        private int packedLight;
        private boolean destroyed;
        private long openBlowoutPanels;
        private int militaryAttachment;
        private MCH_PacketTurretPop detachedTurret, previousDetachedTurret;
        private final float[] trackRollerRotation = new float[2];
        private final float[] previousTrackRollerRotation = new float[2];
        private final float[] crawlerTrackPhase = new float[2];
        private final float[] previousCrawlerTrackPhase = new float[2];
        private final float[] crawlerTrackDirection = new float[2];
        private float wheelRotation;
        private float previousWheelRotation;
        private float wheelYaw;
        private float previousWheelYaw;
        private boolean runningGearInitialized;
        private PacketVehicleLODSnapshot.WeaponPose[] weaponPoses = new PacketVehicleLODSnapshot.WeaponPose[0];
        private float rotorPhase;
        private float rotorAngularChange;
        private boolean rotorFolded;
        private float landingGearRotation, previousLandingGearRotation;
        private float nozzleRotation, previousNozzleRotation, wingRotation, previousWingRotation;
        private float aimYaw, previousAimYaw, aimPitch, previousAimPitch;
        private float turretBarrelRotation, previousTurretBarrelRotation;
        private PacketVehicleLODSnapshot.TurretPartPose[] turretParts = new PacketVehicleLODSnapshot.TurretPartPose[0];
        private long rotorPhaseTimeMs;
        private long previousUpdateMs;
        private long interpolationMs = 250L;
        private long lastUpdateMs;

        private Display(PacketVehicleLODSnapshot.Entry entry) {
            this.uuid = entry.uuid;
            this.previousX = this.x = entry.x;
            this.previousY = this.y = entry.y;
            this.previousZ = this.z = entry.z;
            this.previousYaw = this.yaw = entry.yaw;
            this.previousPitch = this.pitch = entry.pitch;
            this.previousRoll = this.roll = entry.roll;
            update(entry);
        }

        private void update(PacketVehicleLODSnapshot.Entry entry) {
            long now = System.currentTimeMillis();
            byte oldCategory = this.category;
            String oldTypeName = this.typeName;
            float partial = this.previousUpdateMs == 0L ? 1.0F : Math.min(1.0F, (float)(now - this.previousUpdateMs) / this.interpolationMs);
            this.previousX = this.previousX + (this.x - this.previousX) * partial;
            this.previousY = this.previousY + (this.y - this.previousY) * partial;
            this.previousZ = this.previousZ + (this.z - this.previousZ) * partial;
            this.previousYaw = interpolateAngle(this.previousYaw, this.yaw, partial);
            this.previousPitch = interpolateAngle(this.previousPitch, this.pitch, partial);
            this.previousRoll = interpolateAngle(this.previousRoll, this.roll, partial);
            this.interpolationMs = Math.max(100L, Math.min(8000L, entry.updateTicks * 50L));
            if (MCH_VehicleLODVisibility.distanceSq(entry.x - this.x, entry.y - this.y, entry.z - this.z) > 128.0D * 128.0D) {
                this.previousX = entry.x; this.previousY = entry.y; this.previousZ = entry.z;
                this.previousYaw = entry.yaw; this.previousPitch = entry.pitch; this.previousRoll = entry.roll;
            }
            this.previousUpdateMs = now;
            this.entityId = entry.entityId;
            this.commonUniqueId = entry.commonUniqueId;
            this.dimension = entry.dimension;
            this.category = entry.category;
            this.typeName = entry.typeName;
            this.textureName = entry.textureName;
            this.paintDesign = entry.paintDesign;
            this.openBlowoutPanels = entry.openBlowoutPanels;
            this.militaryAttachment = entry.militaryAttachment;
            this.x = entry.x;
            this.y = entry.y;
            this.z = entry.z;
            this.yaw = entry.yaw;
            this.pitch = entry.pitch;
            this.roll = entry.roll;
            this.scale = entry.scale > 0.0F ? entry.scale : 1.0F;
            boolean categoryChanged = oldTypeName != null && (oldCategory != entry.category || !oldTypeName.equals(entry.typeName));
            this.previousDetachedTurret = this.detachedTurret == null || categoryChanged
                ? entry.detachedTurret : this.detachedTurret;
            this.detachedTurret = entry.detachedTurret;
            if (categoryChanged) {
                this.weaponPoses = new PacketVehicleLODSnapshot.WeaponPose[0];
                this.rotorPhaseTimeMs = 0L;
                this.rotorAngularChange = 0.0F;
                this.runningGearInitialized = false;
                this.turretParts = new PacketVehicleLODSnapshot.TurretPartPose[0];
            }
            if (entry.category == 3) {
                for (int side = 0; side < 2; ++side) {
                    if (this.runningGearInitialized) {
                        this.previousTrackRollerRotation[side] = interpolateAngle(this.previousTrackRollerRotation[side],
                            this.trackRollerRotation[side], partial);
                        this.previousCrawlerTrackPhase[side] = interpolatePhase(this.previousCrawlerTrackPhase[side],
                            this.crawlerTrackPhase[side], this.crawlerTrackDirection[side], partial);
                    } else {
                        this.previousTrackRollerRotation[side] = entry.trackRollerRotation[side];
                        this.previousCrawlerTrackPhase[side] = entry.crawlerTrackPhase[side];
                    }
                    this.trackRollerRotation[side] = entry.trackRollerRotation[side];
                    this.crawlerTrackPhase[side] = entry.crawlerTrackPhase[side];
                    this.crawlerTrackDirection[side] = phaseDelta(entry.previousCrawlerTrackPhase[side],
                        entry.crawlerTrackPhase[side], 0.0F);
                }
                if (this.runningGearInitialized) {
                    this.previousWheelRotation = interpolateAngle(this.previousWheelRotation, this.wheelRotation, partial);
                    this.previousWheelYaw = interpolateAngle(this.previousWheelYaw, this.wheelYaw, partial);
                } else {
                    this.previousWheelRotation = entry.wheelRotation;
                    this.previousWheelYaw = entry.wheelYaw;
                }
                this.wheelRotation = entry.wheelRotation;
                this.wheelYaw = entry.wheelYaw;
                this.runningGearInitialized = true;
            } else {
                this.runningGearInitialized = false;
            }
            PacketVehicleLODSnapshot.WeaponPose[] incoming = entry.weaponPoses == null
                ? new PacketVehicleLODSnapshot.WeaponPose[0] : entry.weaponPoses;
            for (int i = 0; i < incoming.length; ++i) {
                PacketVehicleLODSnapshot.WeaponPose current = incoming[i];
                if (!categoryChanged && i < this.weaponPoses.length) {
                    PacketVehicleLODSnapshot.WeaponPose previous = this.weaponPoses[i];
                    current.prevYaw = previous.yaw;
                    current.prevPitch = previous.pitch;
                    current.prevTurretYaw = previous.turretYaw;
                    current.prevBarrelRotation = previous.barrelRotation;
                    current.prevRecoil = previous.recoil;
                } else {
                    current.prevYaw = current.yaw;
                    current.prevPitch = current.pitch;
                    current.prevTurretYaw = current.turretYaw;
                    current.prevBarrelRotation = current.barrelRotation;
                    current.prevRecoil = current.recoil;
                }
            }
            this.weaponPoses = incoming;
            this.previousLandingGearRotation = (categoryChanged || oldTypeName == null) ? entry.prevLandingGearRotation : this.landingGearRotation;
            this.landingGearRotation = entry.landingGearRotation;
            this.previousNozzleRotation = (categoryChanged || oldTypeName == null) ? entry.prevNozzleRotation : this.nozzleRotation;
            this.nozzleRotation = entry.nozzleRotation;
            this.previousWingRotation = (categoryChanged || oldTypeName == null) ? entry.prevWingRotation : this.wingRotation;
            this.wingRotation = entry.wingRotation;
            this.previousAimYaw = (categoryChanged || oldTypeName == null) ? entry.prevAimYaw : this.aimYaw;
            this.aimYaw = entry.aimYaw;
            this.previousAimPitch = (categoryChanged || oldTypeName == null) ? entry.prevAimPitch : this.aimPitch;
            this.aimPitch = entry.aimPitch;
            this.previousTurretBarrelRotation = (categoryChanged || oldTypeName == null) ? entry.prevTurretBarrelRotation : this.turretBarrelRotation;
            this.turretBarrelRotation = entry.turretBarrelRotation;
            PacketVehicleLODSnapshot.TurretPartPose[] incomingTurretParts = entry.turretParts == null
                ? new PacketVehicleLODSnapshot.TurretPartPose[0] : entry.turretParts;
            if (!categoryChanged && oldTypeName != null) {
                for (int i = 0; i < incomingTurretParts.length && i < this.turretParts.length; ++i) {
                    incomingTurretParts[i].prevRecoil = this.turretParts[i].recoil;
                }
            }
            this.turretParts = incomingTurretParts;
            if (entry.category == 0 || entry.category == 1 || entry.category == 2) {
                if (this.rotorPhaseTimeMs == 0L) {
                    this.rotorPhase = entry.rotorRotation;
                } else {
                    float predicted = advanceRotorPhase(now);
                    float error = interpolateAngle(predicted, entry.rotorRotation, 1.0F) - predicted;
                    this.rotorPhase = predicted + error * 0.25F;
                }
                this.rotorPhaseTimeMs = now;
                this.rotorAngularChange = entry.rotorAngularChange;
                this.rotorFolded = entry.rotorFolded;
            } else {
                this.rotorPhaseTimeMs = 0L;
                this.rotorAngularChange = 0.0F;
                this.rotorFolded = false;
            }
            this.packedLight = entry.packedLight;
            this.destroyed = entry.destroyed;
        }

        private float getRotorPhase(long now) {
            this.rotorPhase = advanceRotorPhase(now);
            this.rotorPhaseTimeMs = now;
            return this.rotorPhase;
        }

        private float advanceRotorPhase(long now) {
            if (this.rotorPhaseTimeMs == 0L) return this.rotorPhase;
            long elapsed = now - this.rotorPhaseTimeMs;
            long snapshotAge = now - this.lastUpdateMs;
            long predictionLimit = Math.max(1250L, this.interpolationMs * 2L);
            if (snapshotAge > predictionLimit) elapsed = Math.max(0L, predictionLimit - (this.rotorPhaseTimeMs - this.lastUpdateMs));
            if (elapsed < 0L) elapsed = 0L;
            return this.rotorPhase + this.rotorAngularChange * (float)elapsed / 50.0F;
        }

        private static float interpolatePhase(float previous, float current, float direction, float partial) {
            float value = previous + phaseDelta(previous, current, direction) * partial;
            value -= (float)Math.floor(value);
            return value;
        }

        private static float phaseDelta(float previous, float current, float direction) {
            float delta = current - previous;
            while (delta > 0.5F) delta -= 1.0F;
            while (delta < -0.5F) delta += 1.0F;
            if (Math.abs(Math.abs(delta) - 0.5F) < 0.0001F && direction != 0.0F) {
                delta = direction > 0.0F ? 0.5F : -0.5F;
            }
            return delta;
        }
    }
}
