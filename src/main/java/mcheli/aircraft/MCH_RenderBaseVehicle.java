package mcheli.aircraft;

import java.nio.DoubleBuffer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import cpw.mods.fml.common.Loader;

import mcheli.MCH_ClientCommonTickHandler;
import mcheli.MCH_ClientProxy;
import mcheli.MCH_ClientEventHook;
import mcheli.MCH_Config;
import mcheli.MCH_Lib;
import mcheli.MCH_MOD;
import mcheli.flare.MCH_EntityChaff;
import mcheli.flare.MCH_EntityFlare;
import mcheli.gui.MCH_Gui;
import mcheli.lweapon.MCH_ClientLightWeaponTickHandler;
import mcheli.lod.MCH_VehicleLODProjection;
import mcheli.lod.MCH_VehicleLODManager;
import mcheli.multiplay.MCH_GuiTargetMarker;
import mcheli.plane.MCP_EntityPlane;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.vector.Vector3f;
import mcheli.weapon.*;
import mcheli.wrapper.W_Entity;
import mcheli.wrapper.W_EntityRenderer;
import mcheli.wrapper.W_Lib;
import mcheli.wrapper.W_MOD;
import mcheli.wrapper.W_Render;
import mcheli.wrapper.modelloader.W_ModelCustom;
import mcheli.wrapper.modelloader.W_VehicleModelTransparency;
import mcheli.tank.MCH_TurretPopModelCache;
import mcheli.tank.MCH_EntityTank;
import mcheli.tank.MCH_TankInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.util.*;
import net.minecraftforge.client.model.IModelCustom;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

public abstract class MCH_RenderBaseVehicle extends W_Render {

   public static boolean renderingEntity = false;
   public static IModelCustom debugModel = null;
   private static ResourceLocation activeSkinOverlayTexture = null;
   private static ResourceLocation activeBaseTexture = null;
   private static MCH_VehiclePaint.Design activePaintDesign = null;
   private static String[] workshopBodyExclusions;
   private static final boolean ANGELICA_DYNAMIC_PART_COMPAT = Loader.isModLoaded("angelica");
   private static final boolean DEBUG_ANGELICA_DYNAMIC_PART_RENDER = Boolean.getBoolean("mcheli.debugAngelicaDynamicPartRender");
   private static final Set angelicaDynamicPartRenderDiagnostics = new HashSet();
   private static final Map vehicleLODDiagnosticTimes = new HashMap();
   /** Shared immutable input for crawler tracks rendered without a live vehicle. */
   private static final float[] STATIC_CRAWLER_TRACK_STATE = new float[]{0.0F, 0.0F};
   private static final DoubleBuffer TRACK_SIDE_PLANE = BufferUtils.createDoubleBuffer(4);

   public static Random rand = new Random();


   public void doRender(Entity entity, double posX, double posY, double posZ, float par8, float tickTime) {



      MCH_EntityBaseVehicle ac = (MCH_EntityBaseVehicle)entity;
      //this will fire like constantly so yay emoji
      //if(ac.getAcInfo() != null) {
      //   ac.getAcInfo().reload();
      //   ac.changeType(ac.getAcInfo().name);
      //   ac.onAcInfoReloaded();
      //}
      MCH_BaseVehicleInfo info = ac.getAcInfo();
      MCH_ClientProxy.ensureVehicleModel(info);
      if(info != null) {
         GL11.glPushMatrix();
         float yaw = this.calcRot(ac.getRotYaw(), ac.prevRotationYaw, tickTime);
         float pitch = ac.calcRotPitch(tickTime);
         float roll = this.calcRot(ac.getRotRoll(), ac.prevRotationRoll, tickTime);
         MCH_Config configuration = MCH_MOD.config;
         if(MCH_Config.EnableModEntityRender.prmBool) {
            this.renderRiddenEntity(ac, tickTime, yaw, pitch + info.entityPitch, roll + info.entityRoll, info.entityWidth, info.entityHeight);
         }

         if(!shouldSkipRender(entity)) {
            this.setCommonRenderParam(info.smoothShading, ac.getBrightnessForRender(tickTime));
            if(ac.isDestroyed()) {
               GL11.glColor4f(0.15F, 0.15F, 0.15F, 1.0F);
            } else {
               GL11.glColor4f(0.75F, 0.75F, 0.75F, 1.0F);
            }

            // Shadow maps need geometry but must not select/mutate main-scene LOD ownership.
            if(!mcheli.compat.MCH_AngelicaRenderCompat.isShadowPass()
                  && this.shouldRenderAircraftLOD(ac, posX, posY, posZ)) {
               // Distant hulls are drawn after DH's terrain fade, using true depth.
               if (!mcheli.lod.MCH_VehicleLODRenderPass.prepare() || !mcheli.lod.MCH_VehicleLODDhCompat.isSafe()) {
                  this.renderAircraftLOD(ac, info, posX, posY, posZ, yaw, pitch, roll, tickTime);
                  MCH_VehicleLODManager.INSTANCE.submitted(ac);
               }
            } else {
               beginSkinOverlayRender(info, ac);
               try (W_VehicleModelTransparency transparency = new W_VehicleModelTransparency()) {
                  this.renderBaseVehicle(ac, posX, posY, posZ, yaw, pitch, roll, tickTime);
                  this.renderCommonPart(ac, info, posX, posY, posZ, tickTime);
                  if (!mcheli.compat.MCH_AngelicaRenderCompat.isShadowPass()) transparency.drawTranslucent();
               } finally {
                  endSkinOverlayRender();
               }
               renderLight(posX, posY, posZ, tickTime, ac, info);
               if(info.model != null) MCH_VehicleLODManager.INSTANCE.submitted(ac);
            }

            this.restoreCommonRenderParam();
         }

         GL11.glPopMatrix();
         MCH_GuiTargetMarker.addMarkEntityPos(1, entity, posX, posY + (double)info.markerHeight, posZ);
         MCH_ClientLightWeaponTickHandler.markEntity(entity, posX, posY, posZ);
         renderEntityMarker(ac);
      }

   }

   public boolean shouldRenderAircraftLOD(MCH_EntityBaseVehicle ac, double posX, double posY, double posZ) {
      if(MCH_Config.EnableAircraftLODRender == null || !MCH_Config.EnableAircraftLODRender.prmBool) {
         ac.isRenderingLOD = false;
         return false;
      }

      double startDistance = MCH_Config.AircraftLODStartDistance != null?MCH_Config.AircraftLODStartDistance.prmDouble:0.0D;
      if(startDistance <= 0.0D) {
         ac.isRenderingLOD = false;
         return false;
      }

      Minecraft mc = Minecraft.getMinecraft();
      Entity camera = mc.renderViewEntity;
      if(camera == null || camera.isDead || camera.worldObj != ac.worldObj || mc.theWorld != ac.worldObj) {
         ac.isRenderingLOD = false;
         return false;
      }

      // Do not use a player (or the renderer coordinates derived from one) cached
      // before respawn.  The render-view entity is replaceable and is authoritative
      // for the current frame's distance.
      double dx = ac.posX - camera.posX;
      double dy = ac.posY - camera.posY;
      double dz = ac.posZ - camera.posZ;
      double hysteresis = 16.0D;
      double exitDistance = Math.max(0.0D, startDistance - hysteresis);
      double threshold = ac.isRenderingLOD?exitDistance:startDistance;
      boolean shouldRenderLOD = dx * dx + dy * dy + dz * dz >= threshold * threshold;
      ac.isRenderingLOD = shouldRenderLOD;
      return shouldRenderLOD;
   }

   protected void renderAircraftLOD(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, double posX, double posY, double posZ, float yaw, float pitch, float roll, float tickTime) {
      // Keep real world coordinates. The late pass extends only its projection
      // and maps fragment depth back into Minecraft's original depth buffer.
      double realDistance = Math.sqrt(posX * posX + posY * posY + posZ * posZ);
      MCH_VehicleLODProjection.Context projection = MCH_VehicleLODProjection.capture(Minecraft.getMinecraft(), realDistance);
      double depthScale = 1.0D;
      diagnoseTrackedLOD(ac, posX, posY, posZ, realDistance, projection);
      int previousMatrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
      GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
      GL11.glMatrixMode(GL11.GL_MODELVIEW);
      GL11.glPushMatrix();
      // The late pass sorts all vehicles together; the fixed-function fallback owns its own queue.
      try (W_VehicleModelTransparency transparency = mcheli.lod.MCH_VehicleLODRenderPass.isActive()
            ? null : new W_VehicleModelTransparency()) {
         W_VehicleModelTransparency.bindAtlas(null, null);
         GL11.glDisable(GL11.GL_FOG);
         GL11.glEnable(GL11.GL_BLEND);
         if (transparency == null) GL11.glDisable(GL11.GL_ALPHA_TEST);
         else GL11.glEnable(GL11.GL_ALPHA_TEST);
         GL11.glEnable(GL11.GL_DEPTH_TEST);
         GL11.glDepthMask(true);
         GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
         // Pattern A: this wrapper owns world placement; every vehicle renderer was
         // audited to translate by its position arguments and accepts zero here.
         GL11.glTranslated(posX * depthScale, posY * depthScale, posZ * depthScale);
         GL11.glScaled(depthScale, depthScale, depthScale);
         beginSkinOverlayRender(info, ac);
         this.renderBaseVehicleLOD(ac, yaw, pitch, roll, tickTime);
         this.renderAircraftLODParts(ac, info, 0.0D, 0.0D, 0.0D, tickTime);
         if (transparency != null) transparency.drawTranslucent();
      } finally {
         endSkinOverlayRender();
         GL11.glPopMatrix();
         GL11.glPopAttrib();
         GL11.glMatrixMode(previousMatrixMode);
      }
   }

   protected void renderBaseVehicleLOD(MCH_EntityBaseVehicle ac, float yaw, float pitch, float roll, float tickTime) {
      this.renderBaseVehicle(ac, 0.0D, 0.0D, 0.0D, yaw, pitch, roll, tickTime);
   }

   /** Called once by the late world pass; no entity ticking, markers, or passengers. */
   public void renderLateVehicleLOD(MCH_EntityBaseVehicle ac, double x, double y, double z, float partial) {
      MCH_BaseVehicleInfo info = ac.getAcInfo();
      MCH_ClientProxy.ensureVehicleModel(info);
      if(info == null || info.model == null || shouldSkipRender(ac)) return;
      float lightX = OpenGlHelper.lastBrightnessX, lightY = OpenGlHelper.lastBrightnessY;
      GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
      GL11.glPushMatrix();
      try {
         this.setCommonRenderParam(info.smoothShading, ac.getBrightnessForRender(partial));
         if(ac.isDestroyed()) GL11.glColor4f(0.15F, 0.15F, 0.15F, 1.0F);
         this.renderAircraftLOD(ac, info, x, y, z, this.calcRot(ac.getRotYaw(), ac.prevRotationYaw, partial),
            ac.calcRotPitch(partial), this.calcRot(ac.getRotRoll(), ac.prevRotationRoll, partial), partial);
      } finally {
         this.restoreCommonRenderParam();
         OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
         GL11.glPopMatrix(); GL11.glPopAttrib();
      }
   }

   private static void diagnoseTrackedLOD(MCH_EntityBaseVehicle ac, double posX, double posY, double posZ,
      double realDistance, MCH_VehicleLODProjection.Context projection) {
      if(MCH_Config.DebugVehicleLODVisibility == null || !MCH_Config.DebugVehicleLODVisibility.prmBool) return;
      long now = System.currentTimeMillis();
      Integer id = Integer.valueOf(ac.getEntityId());
      Long previous = (Long)vehicleLODDiagnosticTimes.get(id);
      if(previous != null && now - previous.longValue() < 1000L) return;
      if(vehicleLODDiagnosticTimes.size() >= 512) vehicleLODDiagnosticTimes.clear();
      vehicleLODDiagnosticTimes.put(id, Long.valueOf(now));
      Minecraft mc = Minecraft.getMinecraft();
      Entity camera = mc.renderViewEntity;
      double dx = camera == null ? posX : ac.posX - camera.posX;
      double dy = camera == null ? posY : ac.posY - camera.posY;
      double dz = camera == null ? posZ : ac.posZ - camera.posZ;
      double horizontal = Math.sqrt(dx * dx + dz * dz);
      boolean eligible = ac.isInRangeToRenderDist(realDistance * realDistance);
      boolean snapshotReceived = MCH_VehicleLODManager.INSTANCE.hasSnapshotFor(ac);
      int glError = GL11.glGetError();
      String type = ac.getAcInfo() == null ? ac.getClass().getName() : ac.getAcInfo().name;
      MCH_Lib.DbgLog(true,
         "TrackedVehicleLOD id=%d type=%s camera=(%.2f,%.2f,%.2f) vehicle=(%.2f,%.2f,%.2f) horizontal=%.2f vertical=%.2f distance3d=%.2f renderer=(%.2f,%.2f,%.2f) doRender=true path=lod eligible=%s renderChunks=%d projectionValid=%s projection=[%.6f,%.6f,%.6f,%.6f] farPlane=%.2f safeDepth=%.2f depthScale=%.6f watchedChunk=true snapshotReceived=%s snapshotSuppressed=%s final=(%.2f,%.2f,%.2f) modelScale=%.6f glError=%d",
         new Object[]{id, type, Double.valueOf(camera == null ? Double.NaN : camera.posX),
            Double.valueOf(camera == null ? Double.NaN : camera.posY), Double.valueOf(camera == null ? Double.NaN : camera.posZ),
            Double.valueOf(ac.posX), Double.valueOf(ac.posY), Double.valueOf(ac.posZ), Double.valueOf(horizontal),
            Double.valueOf(Math.abs(dy)), Double.valueOf(realDistance), Double.valueOf(posX), Double.valueOf(posY),
            Double.valueOf(posZ), Boolean.valueOf(eligible), Integer.valueOf(mc.gameSettings.renderDistanceChunks),
            Boolean.valueOf(projection.validProjection), Float.valueOf(projection.projection[0]),
            Float.valueOf(projection.projection[5]), Float.valueOf(projection.projection[10]),
            Float.valueOf(projection.projection[14]), Double.valueOf(projection.farPlane),
            Double.valueOf(projection.safeProxyDepth), Double.valueOf(1.0D),
            Boolean.valueOf(snapshotReceived), Boolean.valueOf(snapshotReceived),
            Double.valueOf(posX), Double.valueOf(posY),
            Double.valueOf(posZ), Double.valueOf(1.0D), Integer.valueOf(glError)});
   }

   /**
    * Renders dynamic parts required by a vehicle's far-model pass.  The base model
    * renderer intentionally leaves the vehicle translation and interpolated hull
    * rotations on the current matrix, just as it does before the normal common-part
    * pass.  Subclasses can therefore reuse the normal part renderers without
    * duplicating animation calculations.
    */
   protected void renderAircraftLODParts(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, double posX, double posY, double posZ, float tickTime) {
      if(info.hasDamageModelGroups()) renderWeapon(ac, info, tickTime);
      renderCanopy(ac, info, tickTime);
   }

   public static boolean shouldSkipRender(Entity entity) {
      if(entity instanceof MCH_IEntityCanRideBaseVehicle) {
         MCH_IEntityCanRideBaseVehicle e = (MCH_IEntityCanRideBaseVehicle)entity;
         if(e.isSkipNormalRender()) {
            return !renderingEntity;
         }
      } else if((entity.getClass().toString().indexOf("flansmod.common.driveables.EntityPlane") > 0 || entity.getClass().toString().indexOf("flansmod.common.driveables.EntityVehicle") > 0) && entity.ridingEntity instanceof MCH_EntitySeat) {
         return !renderingEntity;
      }

      return false;
   }

   public void doRenderShadowAndFire(Entity entity, double p_76979_2_, double p_76979_4_, double p_76979_6_, float p_76979_8_, float p_76979_9_) {
      if(entity.canRenderOnFire()) {
         this.renderEntityOnFire(entity, p_76979_2_, p_76979_4_, p_76979_6_, p_76979_9_);
      }

   }

   private void renderEntityOnFire(Entity entity, double x, double y, double z, float tick) {
      GL11.glDisable(2896);
      IIcon iicon = Blocks.fire.getFireIcon(0);
      IIcon iicon1 = Blocks.fire.getFireIcon(1);
      GL11.glPushMatrix();
      GL11.glTranslatef((float)x, (float)y, (float)z);
      float f1 = entity.width * 1.4F;
      GL11.glScalef(f1 * 2.0F, f1 * 2.0F, f1 * 2.0F);
      Tessellator tessellator = Tessellator.instance;
      float f2 = 1.5F;
      float f3 = 0.0F;
      float f4 = entity.height / f1;
      float f5 = (float)(entity.posY + entity.boundingBox.minY);
      GL11.glRotatef(-super.renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
      GL11.glTranslatef(0.0F, 0.0F, -0.3F + (float)((int)f4) * 0.02F);
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      float f6 = 0.0F;
      int i = 0;
      tessellator.startDrawingQuads();

      while(f4 > 0.0F) {
         IIcon iicon2 = i % 2 == 0?iicon:iicon1;
         this.bindTexture(TextureMap.locationBlocksTexture);
         float f7 = iicon2.getMinU();
         float f8 = iicon2.getMinV();
         float f9 = iicon2.getMaxU();
         float f10 = iicon2.getMaxV();
         if(i / 2 % 2 == 0) {
            float f11 = f9;
            f9 = f7;
            f7 = f11;
         }

         tessellator.addVertexWithUV((double)(f2 - f3), (double)(0.0F - f5), (double)f6, (double)f9, (double)f10);
         tessellator.addVertexWithUV((double)(-f2 - f3), (double)(0.0F - f5), (double)f6, (double)f7, (double)f10);
         tessellator.addVertexWithUV((double)(-f2 - f3), (double)(1.4F - f5), (double)f6, (double)f7, (double)f8);
         tessellator.addVertexWithUV((double)(f2 - f3), (double)(1.4F - f5), (double)f6, (double)f9, (double)f8);
         f4 -= 0.45F;
         f5 -= 0.45F;
         f2 *= 0.9F;
         f6 += 0.03F;
         ++i;
      }

      tessellator.draw();
      GL11.glPopMatrix();
      GL11.glEnable(2896);
   }

   public static void renderLight(double x, double y, double z, float tickTime, MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info) {
      if(ac.haveSearchLight()) {
         boolean normalLightsOn = ac.isSearchLightON();
         boolean brakeLightsOn = ac instanceof MCH_EntityTank
               && info instanceof MCH_TankInfo
               && ((MCH_TankInfo)info).enableBrakeLights
               && ac.getBrake();
         if(normalLightsOn || brakeLightsOn) {
            Entity entity = ac.getEntityBySeatId(1);
            if(entity != null) {
               ac.lastSearchLightYaw = entity.rotationYaw;
               ac.lastSearchLightPitch = entity.rotationPitch;
            } else {
               entity = ac.getEntityBySeatId(0);
               if(entity != null) {
                  ac.lastSearchLightYaw = entity.rotationYaw;
                  ac.lastSearchLightPitch = entity.rotationPitch;
               }
            }

            float yaw = ac.lastSearchLightYaw;
            float pitch = ac.lastSearchLightPitch;
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(3553);
            GL11.glShadeModel(7425);
            GL11.glEnable(3042);
            GL11.glBlendFunc(770, 1);
            GL11.glDisable(3008);
            GL11.glDisable(2884);
            GL11.glDepthMask(false);
            float rot = ac.prevRotYawWheel + (ac.rotYawWheel - ac.prevRotYawWheel) * tickTime;
            int renderPasses = normalLightsOn && brakeLightsOn ? 2 : 1;
            for(int pass = 0; pass < renderPasses; ++pass) {
               boolean brakeOnlyPass = brakeLightsOn && (!normalLightsOn || pass == 1);
               Iterator iteratedValueIndex = info.searchLights.iterator();
               while(iteratedValueIndex.hasNext()) {
                  MCH_BaseVehicleInfo.SearchLight sl = (MCH_BaseVehicleInfo.SearchLight)iteratedValueIndex.next();
                  if(brakeOnlyPass && !sl.brakeLight) {
                     continue;
                  }
                  GL11.glPushMatrix();
                  GL11.glTranslated(sl.pos.xCoord, sl.pos.yCoord, sl.pos.zCoord);
                  float height;
                  if(!sl.fixDir) {
                     GL11.glRotatef(yaw - ac.getRotYaw() + sl.yaw, 0.0F, -1.0F, 0.0F);
                     GL11.glRotatef(pitch + 90.0F - ac.getRotPitch() + sl.pitch, 1.0F, 0.0F, 0.0F);
                  } else {
                     height = 0.0F;
                     if(sl.steering) {
                        height = -rot * sl.stRot;
                     }

                     GL11.glRotatef(0.0F + sl.yaw + height, 0.0F, -1.0F, 0.0F);
                     GL11.glRotatef(90.0F + sl.pitch, 1.0F, 0.0F, 0.0F);
                  }

                  height = sl.height;
                  float width = sl.width / 2.0F;
                  Tessellator tessellator = Tessellator.instance;
                  tessellator.startDrawing(6);
                  tessellator.setColorRGBA_I(16777215 & sl.colorStart, sl.colorStart >> 24 & 255);
                  tessellator.addVertex(0.0D, 0.0D, 0.0D);
                  tessellator.setColorRGBA_I(16777215 & sl.colorEnd, sl.colorEnd >> 24 & 255);
                  boolean VNUM = true;

                  for(int i = 0; i < 25; ++i) {
                     float angle = (float)(15.0D * (double)i / 180.0D * 3.141592653589793D);
                     tessellator.addVertex((double)(MathHelper.sin(angle) * width), (double)height, (double)(MathHelper.cos(angle) * width));
                  }

                  tessellator.draw();
                  GL11.glPopMatrix();
               }
            }

            GL11.glDepthMask(true);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glEnable(3553);
            GL11.glEnable(3008);
            GL11.glBlendFunc(770, 771);
            RenderHelper.enableStandardItemLighting();
         }
      }
   }

   protected void bindTexture(String path, MCH_EntityBaseVehicle ac) {
      // if(ac == MCH_ClientCommonTickHandler.ridingAircraft) {
      //    int bk = MCH_ClientCommonTickHandler.cameraMode;
      //    MCH_ClientCommonTickHandler.cameraMode = 0;
      //    super.bindTexture(new ResourceLocation(W_MOD.DOMAIN, path));
      //    MCH_ClientCommonTickHandler.cameraMode = bk;
      // } else {
      //   super.bindTexture(new ResourceLocation(W_MOD.DOMAIN, path));
      //}
      if(MCH_ClientCommonTickHandler.cameraMode == 2) {
         W_VehicleModelTransparency.bindAtlas(null, null);
         super.bindTexture(new ResourceLocation(W_MOD.DOMAIN, "textures/test.png"));
      }else {
         try {
            ResourceLocation sourceTexture = new ResourceLocation(W_MOD.DOMAIN, getBaseTexturePath(path));
            activeBaseTexture = mcheli.texture.MCH_ModelTextureRepairManager.resolve(sourceTexture,
                  ac.getAcInfo() != null ? ac.getAcInfo().model : null,
                  ac.getAcInfo() != null ? ac.getAcInfo().getDirectoryName() + "/" + ac.getAcInfo().name : "unknown");
            super.bindTexture(activeBaseTexture);
            W_VehicleModelTransparency.bindAtlas(sourceTexture, activeBaseTexture);
         } catch (Exception exception) {
            System.out.println("Error loading texture: " + path + " (" + exception.getMessage() + ")"); //why the fuck is this happening
            W_VehicleModelTransparency.bindAtlas(null, null);
            super.bindTexture(new ResourceLocation(W_MOD.DOMAIN, "textures/test.png"));
         }
      }
   }

   protected void renderBodyWithSkinOverlay(IModelCustom model, String directory, MCH_EntityBaseVehicle ac) {
      renderBody(model);
   }

   private static void beginSkinOverlayRender(MCH_BaseVehicleInfo info, MCH_EntityBaseVehicle ac) {
      activePaintDesign = ac.getPaintDesign();
      beginSkinOverlayRender(info.getDirectoryName(), ac.getTextureName());
      workshopBodyExclusions = workshopBody(info, ac.getCivilianWorkshop());
   }

   public static void beginSkinOverlayRender(String directory, String textureName) {
      activeSkinOverlayTexture = null;
      activeBaseTexture = null;
      String overlayTextureName = activePaintDesign != null && !activePaintDesign.camo.isEmpty()
              ? "skinoverlays/" + activePaintDesign.camo : getSkinOverlayTextureName(textureName);
      if(overlayTextureName != null && !overlayTextureName.isEmpty()) {
         activeSkinOverlayTexture = new ResourceLocation(W_MOD.DOMAIN,
                 MCH_EntityBaseVehicle.getTexturePath(directory, overlayTextureName));
      }
   }

   public static void endSkinOverlayRender() {
      activeSkinOverlayTexture = null;
      activeBaseTexture = null;
      activePaintDesign = null;
      workshopBodyExclusions = null;
   }

   private static void renderSkinOverlayPass(RenderRunnable renderer) {
      if(activeSkinOverlayTexture == null) {
         return;
      }

      int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
      // GL_CURRENT_BIT is required here: glColor is current state, not color-buffer
      // state. Without it, the overlay's alpha/tint leaks into the base pass for the
      // next moving part even though the blend, alpha-test, and depth state is restored.
      GL11.glPushAttrib(GL11.GL_CURRENT_BIT | GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
            | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_POLYGON_BIT);
      boolean previousOverlay = W_VehicleModelTransparency.setOverlay(true);
      try {
         GL11.glEnable(GL11.GL_BLEND);
         GL11.glDisable(GL11.GL_ALPHA_TEST);
         GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
         GL11.glDepthMask(false);
         GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
         GL11.glPolygonOffset(-1.0F, -1.0F);
         GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
         Minecraft.getMinecraft().renderEngine.bindTexture(activeSkinOverlayTexture);
         renderer.render();
      } finally {
         W_VehicleModelTransparency.setOverlay(previousOverlay);
         GL11.glPopAttrib();
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
      }
   }

   /** Draws the active canonical skin overlay through already-prepared geometry. */
   public static void renderPreparedSkinOverlay(final IModelCustom model) {
      if(model == null) return;
      renderSkinOverlayPass(new RenderRunnable() {
         public void render() {
            model.renderAll();
         }
      });
   }

   private interface RenderRunnable {
      void render();
   }

   public static String getBaseTexturePath(String path) {
      int overlaySeparator = path != null ? path.indexOf("|skinoverlays/") : -1;
      return overlaySeparator >= 0 ? path.substring(0, overlaySeparator) + ".png" : path;
   }

   public static String getBaseTextureName(String textureName) {
      int overlaySeparator = textureName != null ? textureName.indexOf("|skinoverlays/") : -1;
      return overlaySeparator >= 0 ? textureName.substring(0, overlaySeparator) : textureName;
   }

   private static String getSkinOverlayTextureName(String textureName) {
      int overlaySeparator = textureName != null ? textureName.indexOf("|skinoverlays/") : -1;
      return overlaySeparator >= 0 ? textureName.substring(overlaySeparator + 1) : null;
   }

   public void renderRiddenEntity(MCH_EntityBaseVehicle ac, float tickTime, float yaw, float pitch, float roll, float width, float height) {
      MCH_ClientEventHook.setCancelRender(false);
      GL11.glPushMatrix();
      this.renderEntitySimple(ac, ac.riddenByEntity, tickTime, yaw, pitch, roll, width, height);
      MCH_EntitySeat[] iteratedValues = ac.getSeats();
      int iteratedValueCount = iteratedValues.length;

      for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
         MCH_EntitySeat s = iteratedValues[iteratedValueIndex];
         if(s != null) {
            this.renderEntitySimple(ac, s.riddenByEntity, tickTime, yaw, pitch, roll, width, height);
         }
      }

      GL11.glPopMatrix();
      MCH_ClientEventHook.setCancelRender(true);
   }

   public void renderEntitySimple(MCH_EntityBaseVehicle ac, Entity entity, float tickTime, float yaw, float pitch, float roll, float width, float height) {
      if(entity != null) {
         boolean isPilot = ac.isPilot(entity);
         boolean isClientPlayer = W_Lib.isClientPlayer(entity);
         if(!isClientPlayer || !W_Lib.isFirstPerson() || isClientPlayer && isPilot && ac.getCameraId() > 0) {
            GL11.glPushMatrix();
            if(entity.ticksExisted == 0) {
               entity.lastTickPosX = entity.posX;
               entity.lastTickPosY = entity.posY;
               entity.lastTickPosZ = entity.posZ;
            }

            double x = entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * (double)tickTime;
            double y = entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * (double)tickTime;
            double z = entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * (double)tickTime;
            float f1 = entity.prevRotationYaw + (entity.rotationYaw - entity.prevRotationYaw) * tickTime;
            int i = entity.getBrightnessForRender(tickTime);
            if(entity.isBurning()) {
               i = 15728880;
            }

            int j = i % 65536;
            int k = i / 65536;
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float)j / 1.0F, (float)k / 1.0F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            RenderManager renderManager2 = super.renderManager;
            double dx = x - RenderManager.renderPosX;
            renderManager2 = super.renderManager;
            double dy = y - RenderManager.renderPosY;
            renderManager2 = super.renderManager;
            double dz = z - RenderManager.renderPosZ;
            GL11.glTranslated(dx, dy, dz);
            GL11.glRotatef(yaw, 0.0F, -1.0F, 0.0F);
            GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
            GL11.glScaled((double)width, (double)height, (double)width);
            GL11.glRotatef(-yaw, 0.0F, -1.0F, 0.0F);
            GL11.glTranslated(-dx, -dy, -dz);
            boolean bk = renderingEntity;
            renderingEntity = true;
            Entity ridingEntity = entity.ridingEntity;
            if(!W_Lib.isEntityLivingBase(entity) && !(entity instanceof MCH_IEntityCanRideBaseVehicle)) {
               entity.ridingEntity = null;
            }

            EntityLivingBase entityLiving = entity instanceof EntityLivingBase?(EntityLivingBase)entity:null;
            float bkYaw = 0.0F;
            float bkPrevYaw = 0.0F;
            float bkPitch = 0.0F;
            float bkPrevPitch = 0.0F;
            if(isPilot && entityLiving != null) {
               entityLiving.renderYawOffset = ac.getRotYaw();
               entityLiving.prevRenderYawOffset = ac.getRotYaw();
               if(ac.getCameraId() > 0) {
                  entityLiving.rotationYawHead = ac.getRotYaw();
                  entityLiving.prevRotationYawHead = ac.getRotYaw();
                  bkPitch = entityLiving.rotationPitch;
                  bkPrevPitch = entityLiving.prevRotationPitch;
                  entityLiving.rotationPitch = ac.getRotPitch();
                  entityLiving.prevRotationPitch = ac.getRotPitch();
               }
            }

            W_EntityRenderer.renderEntityWithPosYaw(super.renderManager, entity, dx, dy, dz, f1, tickTime, false);

            if(isPilot && entityLiving != null && ac.getCameraId() > 0) {
               entityLiving.rotationPitch = bkPitch;
               entityLiving.prevRotationPitch = bkPrevPitch;
            }

            entity.ridingEntity = ridingEntity;
            renderingEntity = bk;
            GL11.glPopMatrix();
         }
      }

   }

   public static void Test_Material(int light, float a, float b, float c) {
      GL11.glMaterial(1032, light, setColorBuffer(a, b, c, 1.0F));
   }

   public static void Test_Light(int light, float a, float b, float c) {
      GL11.glLight(16384, light, setColorBuffer(a, b, c, 1.0F));
      GL11.glLight(16385, light, setColorBuffer(a, b, c, 1.0F));
   }

   public abstract void renderBaseVehicle(MCH_EntityBaseVehicle result1, double result2, double result4, double result6, float result8, float result9, float result10, float result11);

   public float calcRot(float rot, float prevRot, float tickTime) {
      rot = MathHelper.wrapAngleTo180_float(rot);
      prevRot = MathHelper.wrapAngleTo180_float(prevRot);
      if(rot - prevRot < -180.0F) {
         prevRot -= 360.0F;
      } else if(prevRot - rot < -180.0F) {
         prevRot += 360.0F;
      }

      return prevRot + (rot - prevRot) * tickTime;
   }

   public void renderDebugHitBox(MCH_EntityBaseVehicle e, double x, double y, double z, float yaw, float pitch, float roll) {
      MCH_Config configuration = MCH_MOD.config;
      if(MCH_Config.TestMode.prmBool && debugModel != null) {
         GL11.glPushMatrix();
         GL11.glTranslated(x, y, z);
         MCH_BoundingBox primary = e.getPrimaryBoundingBox();
         if(primary != null) {
            GL11.glRotatef(yaw, 0.0F, -1.0F, 0.0F);
            GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
            GL11.glTranslated(primary.offsetX, primary.offsetY, primary.offsetZ);
         }
         GL11.glScalef(e.width, e.height, e.width);
         this.bindTexture("textures/hit_box.png");
         debugModel.renderAll();
         GL11.glPopMatrix();
         GL11.glPushMatrix();
         GL11.glTranslated(x, y, z);
         GL11.glRotatef(yaw, 0.0F, -1.0F, 0.0F);
         GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
         GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
         MCH_BoundingBox[] iteratedValues = e.getCalculatedDamageBoundingBoxes();
         int iteratedValueCount = iteratedValues.length;

         for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
            MCH_BoundingBox bb = iteratedValues[iteratedValueIndex];
            if(!"hull".equals(bb.assembly) || bb.componentId != null) continue;
            GL11.glPushMatrix();
            GL11.glTranslated(bb.offsetX, bb.offsetY, bb.offsetZ);
            GL11.glPushMatrix();
            GL11.glScalef(bb.width, bb.height, bb.depth);
            this.bindTexture("textures/bounding_box.png");
            debugModel.renderAll();
            GL11.glPopMatrix();
            this.drawHitBoxDetail(bb);
            GL11.glPopMatrix();
         }

         GL11.glPopMatrix();
         for(MCH_BoundingBox bb : iteratedValues) {
            if((!"hull".equals(bb.assembly) || bb.componentId != null) && e.prepareDamageBox(bb)) {
               this.drawAttachedHitBox(bb, e.getComponent(bb.componentId), x - e.posX, y - e.posY, z - e.posZ);
            }
         }
      }

   }

   private void drawAttachedHitBox(MCH_BoundingBox box, MCH_VehicleComponent component, double x, double y, double z) {
      Vec3[] corners = box.getCorners();
      Tessellator tessellator = Tessellator.instance;
      GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LINE_BIT);
      GL11.glDisable(GL11.GL_TEXTURE_2D);
      GL11.glDisable(GL11.GL_LIGHTING);
      if(component != null && component.getType() == MCH_VehicleComponent.Type.AMMO_RACK) {
         GL11.glLineWidth(2.0F);
         if(component.getState() == MCH_VehicleComponent.State.DESTROYED) {
            GL11.glEnable(GL11.GL_LINE_STIPPLE);
            GL11.glLineStipple(1, (short)0x3333);
         }
      }
      tessellator.startDrawing(GL11.GL_LINES);
      tessellator.setColorOpaque_I(MCH_ComponentDebugHud.color(component));
      for(int vertex = 0; vertex < corners.length; ++vertex) {
         for(int axis = 1; axis < corners.length; axis <<= 1) {
            if((vertex & axis) != 0) continue;
            Vec3 start = corners[vertex];
            Vec3 end = corners[vertex | axis];
            tessellator.addVertex(start.xCoord + x, start.yCoord + y, start.zCoord + z);
            tessellator.addVertex(end.xCoord + x, end.yCoord + y, end.zCoord + z);
         }
      }
      tessellator.draw();
      GL11.glPopAttrib();
   }

   public void drawHitBoxDetail(MCH_BoundingBox bb) {
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      float f1 = 0.080000006F;
      String s = String.format("%.2f", new Object[]{Float.valueOf(bb.damegeFactor)});
      GL11.glPushMatrix();
      GL11.glTranslatef(0.0F, 0.5F + (float)(bb.offsetY * 0.0D + (double)bb.height), 0.0F);
      GL11.glNormal3f(0.0F, 1.0F, 0.0F);
      GL11.glRotatef(-super.renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
      GL11.glRotatef(super.renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
      GL11.glScalef(-f1, -f1, f1);
      GL11.glDisable(2896);
      GL11.glEnable(3042);
      OpenGlHelper.glBlendFunc(770, 771, 1, 0);
      GL11.glDisable(3553);
      FontRenderer fontrenderer = this.getFontRendererFromRenderManager();
      Tessellator tessellator = Tessellator.instance;
      tessellator.startDrawingQuads();
      int i = fontrenderer.getStringWidth(s) / 2;
      tessellator.setColorRGBA_F(0.0F, 0.0F, 0.0F, 0.4F);
      tessellator.addVertex((double)(-i - 1), -1.0D, 0.1D);
      tessellator.addVertex((double)(-i - 1), 8.0D, 0.1D);
      tessellator.addVertex((double)(i + 1), 8.0D, 0.1D);
      tessellator.addVertex((double)(i + 1), -1.0D, 0.1D);
      tessellator.draw();
      GL11.glEnable(3553);
      GL11.glDepthMask(false);
      int color = bb.damegeFactor < 1.0F?'\uffff':(bb.damegeFactor > 1.0F?16711680:16777215);
      fontrenderer.drawString(s, -fontrenderer.getStringWidth(s) / 2, 0, -1073741824 | color);
      GL11.glDepthMask(true);
      GL11.glEnable(2896);
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      GL11.glPopMatrix();
   }

   public void renderDebugPilotSeat(MCH_EntityBaseVehicle e, double x, double y, double z, float yaw, float pitch, float roll) {
      MCH_Config configuration = MCH_MOD.config;
      if(MCH_Config.TestMode.prmBool && debugModel != null) {
         GL11.glPushMatrix();
         MCH_SeatInfo seat = e.getSeatInfo(0);
         GL11.glTranslated(x, y, z);
         GL11.glRotatef(yaw, 0.0F, -1.0F, 0.0F);
         GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
         GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
         GL11.glTranslated(seat.pos.xCoord, seat.pos.yCoord, seat.pos.zCoord);
         GL11.glScalef(1.0F, 1.0F, 1.0F);
         this.bindTexture("textures/seat_pilot.png");
         debugModel.renderAll();
         GL11.glPopMatrix();
      }

   }

   public static void renderBody(final IModelCustom model) {
      if(model != null) {
         renderBodyModel(model);
         renderSelectedSkinOverlay(model, "$body", null);
         renderPaintPass(model, model instanceof W_ModelCustom && ((W_ModelCustom)model).containsPart("$body") ? "$body" : null, null);
      }

   }

   /**
    * Renders a popped tank's chassis without the canonical turret or the configured
    * main-gun groups. The same runnable is used for the base texture and skin overlay,
    * so neither pass can put the attached assembly back on the wreck.
   */
   public static void renderTankBodyWithoutPoppedTurret(final IModelCustom model,
         MCH_BaseVehicleInfo.PartWeapon turretRoot) {
      if(model == null) return;
      final String[] excluded = getDetachedTankTurretGroups(model, turretRoot);
      renderTankBodyModelWithoutPoppedTurret(model, excluded);
      renderSelectedSkinOverlay(model,
              model instanceof W_ModelCustom && ((W_ModelCustom)model).containsPart("$body") ? "$body" : null,
              null);
      renderPaintPass(model,
              model instanceof W_ModelCustom && ((W_ModelCustom)model).containsPart("$body") ? "$body" : null,
              null);
   }

   private static void renderTankBodyModelWithoutPoppedTurret(IModelCustom model, String[] excluded) {
      if(model instanceof W_ModelCustom) {
         W_ModelCustom custom = (W_ModelCustom)model;
         if(custom.containsPart("$body")) {
            custom.renderPart("$body");
         } else {
            custom.renderAllExcept(excluded);
         }
      } else {
         // Models without named-part support cannot contain the canonical $turret.
         model.renderAll();
      }
   }

   private static String[] getDetachedTankTurretGroups(IModelCustom model,
         MCH_BaseVehicleInfo.PartWeapon root) {
      java.util.List groups = new java.util.ArrayList();
      if(root != null && model instanceof W_ModelCustom) {
         W_ModelCustom custom = (W_ModelCustom)model;
         String rootName = "$" + root.modelName;
         if(custom.containsPart(rootName)) groups.add(rootName);
         for(Object object : root.child) {
            String childName = "$" + ((MCH_BaseVehicleInfo.PartWeaponChild)object).modelName;
            if(custom.containsPart(childName)) groups.add(childName);
         }
         // Some packs provide a separate shell around the configured main gun.
         if(custom.containsPart("$turret")) groups.add("$turret");
      }
      return (String[])groups.toArray(new String[groups.size()]);
   }

   /** True only when rendering the body separately cannot also draw named dynamic groups. */
   public static boolean hasSeparableBody(IModelCustom model) {
      return model instanceof W_ModelCustom && ((W_ModelCustom)model).containsPart("$body");
   }

   public static void renderSnapshotWeapon(MCH_BaseVehicleInfo info, MCH_BaseVehicleInfo.PartWeapon w,
         mcheli.network.packets.PacketVehicleLODSnapshot.WeaponPose pose, float tickTime) {
      renderSnapshotWeapon(info, w, pose, tickTime, 0L);
   }

   public static void renderSnapshotWeapon(MCH_BaseVehicleInfo info, MCH_BaseVehicleInfo.PartWeapon w,
         mcheli.network.packets.PacketVehicleLODSnapshot.WeaponPose pose, float tickTime, long openPanels) {
      if(info == null || w == null || pose == null || !pose.visible) return;
      GL11.glPushMatrix();
      try {
         float turretYaw = interpolateSnapshotAngle(pose.prevTurretYaw, pose.turretYaw, tickTime);
         if(w.turret) {
            GL11.glTranslated(info.turretPosition.xCoord, info.turretPosition.yCoord, info.turretPosition.zCoord);
            GL11.glRotatef(turretYaw, 0.0F, -1.0F, 0.0F);
            GL11.glTranslated(-info.turretPosition.xCoord, -info.turretPosition.yCoord, -info.turretPosition.zCoord);
         }
         GL11.glTranslated(w.pos.xCoord, w.pos.yCoord, w.pos.zCoord);
         if(w.yaw) GL11.glRotatef(interpolateSnapshotAngle(pose.prevYaw, pose.yaw, tickTime), 0.0F, -1.0F, 0.0F);
         if(w.turret) GL11.glRotatef(-(turretYaw - pose.rotationTurretYaw), 0.0F, -1.0F, 0.0F);
         renderTurretDamageModelGroups(info, w, openPanels);
         if(info instanceof mcheli.tank.MCH_TankInfo && w == ((mcheli.tank.MCH_TankInfo)info).getTurretPopRoot()) {
            renderAttachedTurretShell(info.model, w.pos);
         }
         boolean reversePitch = false;
         if((int)pose.defaultRotationYaw != 0) {
            float wrapped = MathHelper.wrapAngleTo180_float(pose.defaultRotationYaw);
            reversePitch = wrapped >= 45.0F && wrapped <= 135.0F || wrapped <= -45.0F && wrapped >= -135.0F;
            GL11.glRotatef(-pose.defaultRotationYaw, 0.0F, -1.0F, 0.0F);
         }
         if(w.pitch) {
            float pitch = pose.prevPitch + (pose.pitch - pose.prevPitch) * tickTime;
            GL11.glRotatef(reversePitch ? -pitch : pitch, 1.0F, 0.0F, 0.0F);
         }
         if(w.recoilBuf != 0.0F) {
            float recoil = pose.prevRecoil + (pose.recoil - pose.prevRecoil) * tickTime;
            GL11.glTranslated(0.0D, 0.0D, (double)(w.recoilBuf * recoil));
         }
         GL11.glRotatef(pose.defaultRotationYaw, 0.0F, -1.0F, 0.0F);
         if(w.rotBarrel) {
            GL11.glRotatef(interpolateSnapshotAngle(pose.prevBarrelRotation, pose.barrelRotation, tickTime),
               (float)w.rot.xCoord, (float)w.rot.yCoord, (float)w.rot.zCoord);
         }
         GL11.glTranslated(-w.pos.xCoord, -w.pos.yCoord, -w.pos.zCoord);
         renderPart(w.model, info.model, w.modelName);
         for(int i = 0; i < w.child.size(); ++i) {
            MCH_BaseVehicleInfo.PartWeaponChild child = (MCH_BaseVehicleInfo.PartWeaponChild)w.child.get(i);
            GL11.glPushMatrix();
            try {
               renderSnapshotWeaponChild(info, child, pose, tickTime);
            } finally {
               GL11.glPopMatrix();
            }
         }
      } finally {
         GL11.glPopMatrix();
      }
   }

   private static void renderSnapshotWeaponChild(MCH_BaseVehicleInfo info, MCH_BaseVehicleInfo.PartWeaponChild w,
         mcheli.network.packets.PacketVehicleLODSnapshot.WeaponPose pose, float tickTime) {
      GL11.glTranslated(w.pos.xCoord, w.pos.yCoord, w.pos.zCoord);
      if(w.yaw) GL11.glRotatef(interpolateSnapshotAngle(pose.prevYaw, pose.yaw, tickTime), 0.0F, -1.0F, 0.0F);
      float wrapped = MathHelper.wrapAngleTo180_float(pose.defaultRotationYaw);
      boolean reversePitch = wrapped >= 45.0F && wrapped <= 135.0F || wrapped <= -45.0F && wrapped >= -135.0F;
      if((int)pose.defaultRotationYaw != 0) GL11.glRotatef(-pose.defaultRotationYaw, 0.0F, -1.0F, 0.0F);
      if(w.pitch) {
         float pitch = pose.prevPitch + (pose.pitch - pose.prevPitch) * tickTime;
         GL11.glRotatef(reversePitch ? -pitch : pitch, 1.0F, 0.0F, 0.0F);
      }
      if(w.recoilBuf != 0.0F) {
         float recoil = pose.prevRecoil + (pose.recoil - pose.prevRecoil) * tickTime;
         GL11.glTranslated(0.0D, 0.0D, (double)(-w.recoilBuf * recoil));
      }
      GL11.glRotatef(pose.defaultRotationYaw, 0.0F, -1.0F, 0.0F);
      GL11.glTranslated(-w.pos.xCoord, -w.pos.yCoord, -w.pos.zCoord);
      renderPart(w.model, info.model, w.modelName);
   }

   private static float interpolateSnapshotAngle(float previous, float current, float partial) {
      float delta = MathHelper.wrapAngleTo180_float(current - previous);
      return previous + delta * partial;
   }

   public static void renderAllModel(final IModelCustom model) {
      if(model != null) {
         model.renderAll();
         renderSelectedSkinOverlay(model, null, null);
         renderPaintPass(model, null, null);
      }

   }

   private static void renderBodyModel(IModelCustom model) {
      if(model instanceof W_ModelCustom) {
         if(((W_ModelCustom)model).containsPart("$body")) {
            if(workshopBodyExclusions != null && model instanceof mcheli.wrapper.modelloader.W_MetasequoiaObject) {
               ((mcheli.wrapper.modelloader.W_MetasequoiaObject)model).renderPartExcept("$body", workshopBodyExclusions);
            } else {
               model.renderPart("$body");
            }
         } else {
            model.renderAll();
         }
      } else {
         model.renderAll();
      }
   }

   public static void renderPart(final IModelCustom model, final IModelCustom modelBody, final String partName) {
      renderPartModelTransformed(model, modelBody, partName);
      renderSelectedSkinOverlay(model, "$" + partName, modelBody);
      renderPaintPass(model, "$" + partName, modelBody);

   }

   public static void beginPaintPreview(MCH_VehiclePaint.Design design) {
      activePaintDesign = design;
      activeSkinOverlayTexture = design != null && !design.camo.isEmpty()
              ? new ResourceLocation(W_MOD.DOMAIN, "textures/skinoverlays/" + design.camo + ".png") : null;
   }

   public static void endPaintPreview() {
      activePaintDesign = null;
      activeSkinOverlayTexture = null;
   }

   public static void renderPaintPreview(IModelCustom model) {
      renderSelectedSkinOverlay(model, null, null);
      renderPaintPass(model, null, null);
   }

   /** Draw the assembled model in its neutral pose with the proposed livery. */
   private static String[] workshopBody(MCH_BaseVehicleInfo info, int parts) {
      return info instanceof MCH_TankInfo && mcheli.tank.MCH_CivilianWorkshop.Slot.BODY.value(parts) == 1
            ? ((MCH_TankInfo)info).workshopBodyGroups : null;
   }

   public static void renderWorkshopPreview(MCH_BaseVehicleInfo info, String texture, MCH_VehiclePaint.Design paint,
         int parts, int militaryIndex, long installedDamageMask) {
      ResourceLocation source = new ResourceLocation(W_MOD.DOMAIN, MCH_EntityBaseVehicle.getTexturePath(
            info.getDirectoryName(), getBaseTextureName(texture)));
      ResourceLocation resolved = mcheli.texture.MCH_ModelTextureRepairManager.resolve(
            source, info.model, info.getDirectoryName() + "/" + info.name);
      try(W_VehicleModelTransparency transparency = new W_VehicleModelTransparency()) {
         Minecraft.getMinecraft().getTextureManager().bindTexture(resolved);
         W_VehicleModelTransparency.bindAtlas(source, resolved);
         activePaintDesign = paint;
         beginSkinOverlayRender(info.getDirectoryName(), texture);
         workshopBodyExclusions = workshopBody(info, parts);
         MCH_MilitaryAttachment military = MCH_MilitaryAttachment.at(info, militaryIndex);
         if(!info.workshopAttachments.isEmpty()) {
            List<String> hidden = new ArrayList<>();
            for(MCH_ReactiveArmor.Model model : info.reactiveArmorByAssembly.getOrDefault("hull", java.util.Collections.emptyList())) {
               if(info.isWorkshopEraBank(model.id) && (military == null || !military.hasBank(model.id)
                     || (installedDamageMask & info.reactiveArmor.get(model.id).mask) != 0)) hidden.add("$" + model.group);
            }
            if(!hidden.isEmpty()) workshopBodyExclusions = hidden.toArray(new String[0]);
         }
         try {
            renderWorkshopModel(info.model);
            renderPaintPreview(info.model);
            renderCrawlerTrack(info, 0.0F);
            MCH_MilitaryAttachmentRender.render(military);
            transparency.drawTranslucent();
            if(parts != 0 && info instanceof MCH_TankInfo) {
               for(Object wheel : info.partWheel) {
                  mcheli.tank.MCH_CivilianWorkshopRender.wheel((MCH_TankInfo)info, (MCH_BaseVehicleInfo.PartWheel)wheel, parts);
               }
            }
         } finally {
            endSkinOverlayRender();
         }
      }
   }

   private static void renderWorkshopModel(IModelCustom model) {
      if(workshopBodyExclusions != null && model instanceof W_ModelCustom) {
         ((W_ModelCustom)model).renderAllExcept(workshopBodyExclusions);
      } else {
         model.renderAll();
      }
   }

   private static void renderWorkshopPaintPart(W_ModelCustom model, String part) {
      if("$body".equals(part) && workshopBodyExclusions != null) {
         renderBodyModel(model);
      } else if(workshopBodyExclusions == null || !java.util.Arrays.asList(workshopBodyExclusions).contains(part)) {
         model.renderPart(part);
      }
   }

   private static void renderSelectedSkinOverlay(final IModelCustom model, final String partName,
         final IModelCustom fallbackModel) {
      final MCH_VehiclePaint.Design design = activePaintDesign;
      if(activeSkinOverlayTexture == null) return;
      if(design == null) {
         renderSkinOverlayPass(new RenderRunnable() {
            public void render() {
               renderSelectedPart(model, fallbackModel, partName);
            }
         });
         return;
      }
      renderSkinOverlayPass(new RenderRunnable() {
         public void render() {
            if(partName == null && model instanceof W_ModelCustom) {
               W_ModelCustom custom = (W_ModelCustom)model;
               for(Object object : design.parts) {
                  String selected = (String)object;
                  if(custom.containsPart(selected)) renderWorkshopPaintPart(custom, selected);
               }
            } else if(isSelectedPaintPart(partName)) {
               renderSelectedPart(model, fallbackModel, partName);
            }
         }
      });
   }

   private static void renderPaintPass(final IModelCustom model, final String partName,
         final IModelCustom fallbackModel) {
      final MCH_VehiclePaint.Design design = activePaintDesign;
      if(design == null || !design.isVisible()) return;
      // Preserve the base-pass color as well as blend/depth state. GL_COLOR_BUFFER_BIT
      // does not include the current glColor value used to tint subsequent geometry.
      GL11.glPushAttrib(GL11.GL_CURRENT_BIT | GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
            | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_POLYGON_BIT);
      GL11.glEnable(GL11.GL_BLEND);
      GL11.glDisable(GL11.GL_ALPHA_TEST);
      GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
      GL11.glDepthMask(false);
      GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
      GL11.glPolygonOffset(-2.0F, -2.0F);
      GL11.glDisable(GL11.GL_TEXTURE_2D);
      float red = (float)(design.color >> 16 & 255) / 255.0F;
      float green = (float)(design.color >> 8 & 255) / 255.0F;
      float blue = (float)(design.color & 255) / 255.0F;
      GL11.glColor4f(red, green, blue, (float)design.opacity / 255.0F);
      boolean previousOverlay = W_VehicleModelTransparency.setOverlay(true);
      try {
         if(partName == null && model instanceof W_ModelCustom) {
            W_ModelCustom custom = (W_ModelCustom)model;
            for(Object object : design.parts) {
               String selected = (String)object;
               if(custom.containsPart(selected)) renderWorkshopPaintPart(custom, selected);
            }
         } else if(isSelectedPaintPart(partName)) {
            renderSelectedPart(model, fallbackModel, partName);
         }
      } finally {
         W_VehicleModelTransparency.setOverlay(previousOverlay);
         GL11.glPopAttrib();
      }
   }

   private static void renderSelectedPart(IModelCustom model, IModelCustom fallbackModel, String partName) {
      if(partName == null) {
         if(model != null) renderWorkshopModel(model);
      } else if("$body".equals(partName)) {
         if(model instanceof W_ModelCustom && ((W_ModelCustom)model).containsPart("$body")) {
            renderBodyModel(model);
         }
      } else {
         renderPartModelTransformed(model, fallbackModel, partName.substring(1));
      }
   }

   private static void renderPartModel(IModelCustom model, IModelCustom modelBody, String partName) {
      if(model != null) {
         model.renderAll();
      } else if(modelBody instanceof W_ModelCustom && ((W_ModelCustom)modelBody).containsPart("$" + partName)) {
         modelBody.renderPart("$" + partName);
      }
   }

   private static void renderPartModelTransformed(IModelCustom model, IModelCustom modelBody, String partName) {
      if(ANGELICA_DYNAMIC_PART_COMPAT && model instanceof W_ModelCustom) {
         logAngelicaDynamicPartRender((W_ModelCustom)model, partName, "external", "retained-vbo");
         ((W_ModelCustom)model).renderAllTransformed();
      } else if(model != null) {
         logAngelicaDynamicPartRender(model, partName, "external", "vbo");
         model.renderAll();
      } else if(modelBody instanceof W_ModelCustom && ((W_ModelCustom)modelBody).containsPart("$" + partName)) {
         if(ANGELICA_DYNAMIC_PART_COMPAT) {
            logAngelicaDynamicPartRender(modelBody, partName, "body-part", "retained-vbo");
            ((W_ModelCustom)modelBody).renderPartTransformed("$" + partName);
         } else {
            logAngelicaDynamicPartRender(modelBody, partName, "body-part", "vbo");
            modelBody.renderPart("$" + partName);
         }
      }
   }

   private static void logAngelicaDynamicPartRender(IModelCustom model, String partName, String modelType, String path) {
      if(!DEBUG_ANGELICA_DYNAMIC_PART_RENDER || !ANGELICA_DYNAMIC_PART_COMPAT) {
         return;
      }

      String key = model.getClass().getName() + ":" + modelType + ":" + partName + ":" + path;
      if(angelicaDynamicPartRenderDiagnostics.add(key)) {
         MCH_Lib.Log("[AngelicaDynamicPartRender] angelica=true model=%s modelType=%s group=%s transformedDynamicPart=true path=%s", new Object[]{model.getClass().getName(), modelType, partName, path});
      }
   }

   public void renderCommonPart(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, double x, double y, double z, float tickTime) {
      renderRope(ac, info, x, y, z, tickTime);
      renderWeapon(ac, info, tickTime);
      renderRotPart(ac, info, tickTime);
      renderHatch(ac, info, tickTime);
      renderTrackRoller(ac, info, tickTime);
      renderCrawlerTrack(ac, info, tickTime);
      renderSteeringWheel(ac, info, tickTime);
      renderLightHatch(ac, info, tickTime);
      renderWheel(ac, info, tickTime);
      renderThrottle(ac, info, tickTime);
      renderCamera(ac, info, tickTime);
      renderLandingGear(ac, info, tickTime);
      renderWeaponBay(ac, info, tickTime);
      renderCanopy(ac, info, tickTime);
   }

   public static void renderLightHatch(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime) {
      if(info.lightHatchList.size() > 0) {
         float rot = ac.prevRotLightHatch + (ac.rotLightHatch - ac.prevRotLightHatch) * tickTime;
         Iterator iteratedValueIndex = info.lightHatchList.iterator();

         while(iteratedValueIndex.hasNext()) {
            MCH_BaseVehicleInfo.Hatch t = (MCH_BaseVehicleInfo.Hatch)iteratedValueIndex.next();
            GL11.glPushMatrix();
            GL11.glTranslated(t.pos.xCoord, t.pos.yCoord, t.pos.zCoord);
            GL11.glRotated((double)(rot * t.maxRot), t.rot.xCoord, t.rot.yCoord, t.rot.zCoord);
            GL11.glTranslated(-t.pos.xCoord, -t.pos.yCoord, -t.pos.zCoord);
            renderPart(t.model, info.model, t.modelName);
            GL11.glPopMatrix();
         }

      }
   }

   public static void renderSteeringWheel(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime) {
      if(info.partSteeringWheel.size() > 0) {
         float rot = ac.prevRotYawWheel + (ac.rotYawWheel - ac.prevRotYawWheel) * tickTime;
         Iterator iteratedValueIndex = info.partSteeringWheel.iterator();

         while(iteratedValueIndex.hasNext()) {
            MCH_BaseVehicleInfo.PartWheel t = (MCH_BaseVehicleInfo.PartWheel)iteratedValueIndex.next();
            GL11.glPushMatrix();
            GL11.glTranslated(t.pos.xCoord, t.pos.yCoord, t.pos.zCoord);
            GL11.glRotated((double)(rot * t.rotDir), t.rot.xCoord, t.rot.yCoord, t.rot.zCoord);
            GL11.glTranslated(-t.pos.xCoord, -t.pos.yCoord, -t.pos.zCoord);
            renderPart(t.model, info.model, t.modelName);
            GL11.glPopMatrix();
         }

      }
   }

   public static void renderWheel(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime) {
      renderWheel(ac, info, ac.rotWheel, ac.prevRotWheel, ac.rotYawWheel, ac.prevRotYawWheel, tickTime);
   }

   private static void renderWheel(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float wheelRotation,
         float previousWheelRotation, float wheelYaw, float previousWheelYaw, float tickTime) {
      if(info.partWheel.size() > 0) {
         float yaw = interpolateSnapshotAngle(previousWheelYaw, wheelYaw, tickTime);
         float rotation = interpolateSnapshotAngle(previousWheelRotation, wheelRotation, tickTime);
         Iterator iterator = info.partWheel.iterator();
         MCH_EntityTank tank = ac instanceof MCH_EntityTank ? (MCH_EntityTank)ac : null;
         boolean articulated = tank != null && tank.getTankInfo() != null
               && tank.getTankInfo().getSteeringType() == mcheli.tank.MCH_GroundSteering.Type.ARTICULATED;
         mcheli.tank.MCH_WheelManager suspension = ac instanceof mcheli.tank.MCH_EntityTank
               && ((mcheli.tank.MCH_EntityTank)ac).getTankInfo() != null
               && ((mcheli.tank.MCH_EntityTank)ac).getTankInfo().civilianCarGrip
               ? ((mcheli.tank.MCH_EntityTank)ac).WheelMng : null;
         Vec3 suspensionAxis = suspension != null ? suspension.getRenderSuspensionAxis(tickTime) : null;
         while(iterator.hasNext()) {
            MCH_BaseVehicleInfo.PartWheel wheel = (MCH_BaseVehicleInfo.PartWheel)iterator.next();
            GL11.glPushMatrix();
            if(suspension != null) {
               double travel = suspension.getRenderWheelTravel(wheel.pos.xCoord, wheel.pos.zCoord, tickTime);
               GL11.glTranslated(suspensionAxis.xCoord * travel, suspensionAxis.yCoord * travel,
                     suspensionAxis.zCoord * travel);
            }
            if(articulated) {
               if(tank.isArticulatedSection(wheel.pos.zCoord)) {
                  Vec3 pivot = tank.getSteeringHingePivot();
                  GL11.glTranslated(pivot.xCoord, pivot.yCoord, pivot.zCoord);
                  GL11.glRotatef(tank.getSteeringHingeRotation(tickTime), 0, 1, 0);
                  GL11.glTranslated(-pivot.xCoord, -pivot.yCoord, -pivot.zCoord);
               }
            } else {
               GL11.glTranslated(wheel.pos2.xCoord, wheel.pos2.yCoord, wheel.pos2.zCoord);
               GL11.glRotated(yaw * wheel.rotDir, wheel.rot.xCoord, wheel.rot.yCoord, wheel.rot.zCoord);
               GL11.glTranslated(-wheel.pos2.xCoord, -wheel.pos2.yCoord, -wheel.pos2.zCoord);
            }
            GL11.glTranslated(wheel.pos.xCoord, wheel.pos.yCoord, wheel.pos.zCoord);
            float tireRotation = ac instanceof mcheli.tank.MCH_EntityTank
                  && ((mcheli.tank.MCH_EntityTank)ac).hasCarDrivetrain()
                  ? ((mcheli.tank.MCH_EntityTank)ac).getCarWheelRotation(wheel.pos.zCoord, tickTime) : rotation;
            GL11.glRotatef(tireRotation, 1.0F, 0.0F, 0.0F);
            GL11.glTranslated(-wheel.pos.xCoord, -wheel.pos.yCoord, -wheel.pos.zCoord);
            renderPart(wheel.model, info.model, wheel.modelName);
            if(tank != null && tank.getCivilianWorkshop() != 0) {
               mcheli.tank.MCH_CivilianWorkshopRender.wheel(tank.getTankInfo(), wheel, tank.getCivilianWorkshop());
            }
            GL11.glPopMatrix();
         }
      }
   }

   public static void renderWheel(MCH_BaseVehicleInfo info, float wheelRotation, float previousWheelRotation,
         float wheelYaw, float previousWheelYaw, float tickTime) {
      if(info.partWheel.size() > 0) {
         float yaw = interpolateSnapshotAngle(previousWheelYaw, wheelYaw, tickTime);
         float rotation = interpolateSnapshotAngle(previousWheelRotation, wheelRotation, tickTime);
         Iterator iteratedValueIndex = info.partWheel.iterator();

         while(iteratedValueIndex.hasNext()) {
            MCH_BaseVehicleInfo.PartWheel t = (MCH_BaseVehicleInfo.PartWheel)iteratedValueIndex.next();
            GL11.glPushMatrix();
            GL11.glTranslated(t.pos2.xCoord, t.pos2.yCoord, t.pos2.zCoord);
            GL11.glRotated((double)(yaw * t.rotDir), t.rot.xCoord, t.rot.yCoord, t.rot.zCoord);
            GL11.glTranslated(-t.pos2.xCoord, -t.pos2.yCoord, -t.pos2.zCoord);
            GL11.glTranslated(t.pos.xCoord, t.pos.yCoord, t.pos.zCoord);
            GL11.glRotatef(rotation, 1.0F, 0.0F, 0.0F);
            GL11.glTranslated(-t.pos.xCoord, -t.pos.yCoord, -t.pos.zCoord);
            renderPart(t.model, info.model, t.modelName);
            GL11.glPopMatrix();
         }

      }
   }

   public static void renderRotPart(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime) {
      if(ac.haveRotPart()) {
         for(int i = 0; i < ac.rotPartRotation.length; ++i) {
            float rot = ac.rotPartRotation[i];
            float prevRot = ac.prevRotPartRotation[i];
            if(prevRot > rot) {
               rot += 360.0F;
            }

            rot = MCH_Lib.smooth(rot, prevRot, tickTime);
            MCH_BaseVehicleInfo.RotPart h = (MCH_BaseVehicleInfo.RotPart)info.partRotPart.get(i);
            GL11.glPushMatrix();
            GL11.glTranslated(h.pos.xCoord, h.pos.yCoord, h.pos.zCoord);
            GL11.glRotatef(rot, (float)h.rot.xCoord, (float)h.rot.yCoord, (float)h.rot.zCoord);
            GL11.glTranslated(-h.pos.xCoord, -h.pos.yCoord, -h.pos.zCoord);
            renderPart(h.model, info.model, h.modelName);
            GL11.glPopMatrix();
         }

      }
   }

   public static void renderWeapon(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime) {
      renderWeapon(ac, info, tickTime, false);
   }

   public static void renderHullBlowoutPanels(MCH_BaseVehicleInfo info, long openPanels) {
      renderBlowoutPanels(info, info.model, "hull", openPanels, false, false);
   }

   public static void renderHullDamageModelGroups(MCH_BaseVehicleInfo info, long hiddenGroups) {
      renderDamageModelGroups(info, info.model, "hull", hiddenGroups, false, false);
   }

   private static void renderTurretDamageModelGroups(MCH_BaseVehicleInfo info, MCH_BaseVehicleInfo.PartWeapon root, long hiddenGroups) {
      if(!info.hasDamageModelGroups()) return;
      GL11.glPushMatrix();
      try {
         GL11.glTranslated(-root.pos.xCoord, -root.pos.yCoord, -root.pos.zCoord);
         renderDamageModelGroups(info, info.model, "turret:" + root.modelName, hiddenGroups, false, false);
      } finally {
         GL11.glPopMatrix();
      }
   }

   private static void renderDamageModelGroups(MCH_BaseVehicleInfo info, IModelCustom model, String assembly,
         long hiddenGroups, boolean detached, boolean selectedOnly) {
      renderBlowoutPanels(info, model, assembly, hiddenGroups, detached, selectedOnly);
      List<MCH_ReactiveArmor.Model> parts = info.reactiveArmorByAssembly.get(assembly);
      if(parts == null) return;
      for(MCH_ReactiveArmor.Model part : parts) {
         if((hiddenGroups & info.reactiveArmor.get(part.id).mask) == 0L) {
            renderDamageModelGroup(model, part.group, detached, selectedOnly);
         }
      }
   }

   private static void renderBlowoutPanels(MCH_BaseVehicleInfo info, IModelCustom model, String assembly,
         long openPanels, boolean detached, boolean selectedOnly) {
      List<MCH_ProtectedAmmoCompartments.Panel> panels = info.protectedAmmoCompartments.panelsByAssembly.get(assembly);
      if(panels == null) return;
      for(MCH_ProtectedAmmoCompartments.Panel panel : panels) {
         if((openPanels & panel.compartment.panelMask) != 0L) continue;
         renderDamageModelGroup(model, panel.group, detached, selectedOnly);
      }
   }

   private static void renderDamageModelGroup(IModelCustom model, String name, boolean detached, boolean selectedOnly) {
      if(detached) {
         String group = "$" + name;
         if(!selectedOnly || activePaintDesign.parts.contains(group)) model.renderPart(group);
      } else {
         renderPart(null, model, name);
      }
   }

   public static void renderDetachedTurretWeapon(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime) {
      renderWeapon(ac, info, tickTime, true);
   }

   /** Draws only cached detached groups with their frozen destruction pose. */
   public static void renderDetachedTankTurret(MCH_EntityBaseVehicle tank, MCH_TurretPopModelCache.Entry entry,
         float frozenYaw, float frozenPitch) {
      renderDetachedTankTurret(tank.getAcInfo(), entry, tank.getHiddenDamageModelMask(), frozenYaw, frozenPitch);
   }

   public static void renderDetachedTankTurret(final MCH_BaseVehicleInfo info, final MCH_TurretPopModelCache.Entry entry,
         final long hiddenGroups, final float frozenYaw, final float frozenPitch) {
      if(entry == null) return;
      renderDetachedTankTurretModel(info, entry, hiddenGroups, frozenYaw, frozenPitch, false);
      renderSkinOverlayPass(new RenderRunnable() {
         public void render() { renderDetachedTankTurretModel(info, entry, hiddenGroups, frozenYaw, frozenPitch, activePaintDesign != null); }
      });
      if(activePaintDesign != null && activePaintDesign.opacity > 0) {
         GL11.glPushAttrib(GL11.GL_CURRENT_BIT | GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT
                 | GL11.GL_POLYGON_BIT);
         GL11.glEnable(GL11.GL_BLEND);
         GL11.glDisable(GL11.GL_ALPHA_TEST);
         GL11.glDisable(GL11.GL_TEXTURE_2D);
         GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
         GL11.glDepthMask(false);
         GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
         GL11.glPolygonOffset(-2.0F, -2.0F);
         GL11.glColor4f((float)(activePaintDesign.color >> 16 & 255) / 255.0F,
                 (float)(activePaintDesign.color >> 8 & 255) / 255.0F,
                 (float)(activePaintDesign.color & 255) / 255.0F,
                 (float)activePaintDesign.opacity / 255.0F);
         boolean previousOverlay = W_VehicleModelTransparency.setOverlay(true);
         try {
            renderDetachedTankTurretModel(info, entry, hiddenGroups, frozenYaw, frozenPitch, true);
         } finally {
            W_VehicleModelTransparency.setOverlay(previousOverlay);
            GL11.glPopAttrib();
         }
      }
   }

   private static void renderDetachedTankTurretModel(MCH_BaseVehicleInfo info, MCH_TurretPopModelCache.Entry entry,
         long hiddenGroups, float frozenYaw, float frozenPitch, boolean selectedOnly) {
      GL11.glPushMatrix();
      try {
         GL11.glRotatef(frozenYaw, 0.0F, -1.0F, 0.0F);
         // The world origin is already the flying pivot; recenter source geometry
         // instead of translating to turretPosition and applying that pivot twice.
         GL11.glTranslated(-entry.pivot.xCoord, -entry.pivot.yCoord, -entry.pivot.zCoord);
         if(!selectedOnly || isSelectedPaintPart("$turret")) {
            entry.detached.renderPart("$turret");
         }
         for(MCH_BaseVehicleInfo.PartWeapon root : entry.weapons) {
            renderDamageModelGroups(info, entry.source, "turret:" + root.modelName, hiddenGroups, true, selectedOnly);
            float pitch = root == entry.mainGun ? frozenPitch : 0.0F;
            GL11.glPushMatrix();
            try {
               applyFrozenTurretPitch(root.pos, root.pitch, pitch);
               renderDetachedTurretPart(entry, root.modelName, root.model, selectedOnly);
               for(Object object : root.child) {
                  MCH_BaseVehicleInfo.PartWeaponChild child = (MCH_BaseVehicleInfo.PartWeaponChild)object;
                  GL11.glPushMatrix();
                  try {
                     applyFrozenTurretPitch(child.pos, child.pitch, pitch);
                     renderDetachedTurretPart(entry, child.modelName, child.model, selectedOnly);
                  } finally { GL11.glPopMatrix(); }
               }
            } finally { GL11.glPopMatrix(); }
         }
      } finally { GL11.glPopMatrix(); }
   }

   private static void renderDetachedTurretPart(MCH_TurretPopModelCache.Entry entry, String name,
         IModelCustom partModel, boolean selectedOnly) {
      String section = "$" + name;
      if(selectedOnly && !activePaintDesign.parts.contains(section)) return;
      if(partModel != null) partModel.renderAll();
      else if(entry.detached.containsPart(section)) entry.detached.renderPart(section);
   }

   private static void renderAttachedTurretShell(IModelCustom model, Vec3 root) {
      GL11.glPushMatrix();
      try {
         GL11.glTranslated(-root.xCoord, -root.yCoord, -root.zCoord);
         renderPart(null, model, "turret");
      } finally { GL11.glPopMatrix(); }
   }

   private static boolean isSelectedPaintPart(String name) {
      // Existing paint that selected the old main-gun shell still covers a separately authored turret.
      return activePaintDesign.parts.contains(name)
            || "$turret".equals(name) && activePaintDesign.parts.contains("$weapon0");
   }

   private static void applyFrozenTurretPitch(Vec3 pivot, boolean pitches, float frozenPitch) {
      if(!pitches) return;
      GL11.glTranslated(pivot.xCoord, pivot.yCoord, pivot.zCoord);
      GL11.glRotatef(frozenPitch, 1.0F, 0.0F, 0.0F);
      GL11.glTranslated(-pivot.xCoord, -pivot.yCoord, -pivot.zCoord);
   }

   private static void renderWeapon(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime, boolean detachedOnly) {
      long openPanels = info.hasDamageModelGroups() ? ac.getHiddenDamageModelMask() : 0L;
      if(info.hasDamageModelGroups() && !detachedOnly) renderHullDamageModelGroups(info, openPanels);
      MCH_WeaponSet beforeWs = null;
      Entity e = ac.getRiddenByEntity();
      mcheli.tank.MCH_EntityTank tank = ac instanceof mcheli.tank.MCH_EntityTank ? (mcheli.tank.MCH_EntityTank)ac : null;
      MCH_BaseVehicleInfo.PartWeapon turretRoot = tank == null ? null : tank.getTurretPopRoot();
      MCH_TurretPopModelCache.Entry popModel = tank != null && tank.turretPopStarted
            ? MCH_TurretPopModelCache.get(tank.getTankInfo(), turretRoot) : null;
      int weaponIndex = 0;
      int cnt = 0;
      Iterator iteratedValueIndex = info.partWeapon.iterator();

      while(iteratedValueIndex.hasNext()) {
         MCH_BaseVehicleInfo.PartWeapon w = (MCH_BaseVehicleInfo.PartWeapon)iteratedValueIndex.next();
         if(detachedOnly && (popModel == null || w != turretRoot)) continue;
         // Shared-turret accessories have no mount left on the chassis once the shell departs.
         if(!detachedOnly && popModel != null && (w == turretRoot || w.turret)) continue;
         MCH_WeaponSet ws = ac.getWeaponByName(w.name[0]);

         if(ws != beforeWs) {
            weaponIndex = 0;
            beforeWs = ws;
         }

         float rotYaw = 0.0F;
         float prevYaw = 0.0F;
         float rotPitch = 0.0F;
         float prevPitch = 0.0F;
         boolean rev_sign;
         int iteratedValueCount;
         if(w.hideGM && W_Lib.isFirstPerson()) {
            if(ws != null) {
               rev_sign = false;
               String[] iteratedValueIndex1 = w.name;
               int wc = iteratedValueIndex1.length;

               for(iteratedValueCount = 0; iteratedValueCount < wc; ++iteratedValueCount) {
                  String iteratedValueIndex2 = iteratedValueIndex1[iteratedValueCount];
                  if(W_Lib.isClientPlayer(ac.getWeaponUserByWeaponName(iteratedValueIndex2))) {
                     rev_sign = true;
                     break;
                  }
               }

               if(rev_sign) {
                  continue;
               }
            } else if(ac.isMountedEntity(MCH_Lib.getClientPlayer())) {
               continue;
            }
         }

         GL11.glPushMatrix();
         float rotationYaw2 = 0.0F;
         if(w.turret) {
            GL11.glTranslated(info.turretPosition.xCoord, info.turretPosition.yCoord, info.turretPosition.zCoord);
            float previous = ac.prevLastRiderYaw - ac.prevRotationYaw;
            float current = ac.getLastRiderYaw() - ac.getRotYaw();
            rotationYaw2 = ac instanceof MCH_EntityTank ? interpolateSnapshotAngle(previous, current, tickTime)
                  : MCH_Lib.smooth(current, previous, tickTime);
            GL11.glRotatef(rotationYaw2, 0.0F, -1.0F, 0.0F);
            GL11.glTranslated(-info.turretPosition.xCoord, -info.turretPosition.yCoord, -info.turretPosition.zCoord);
         }

         GL11.glTranslated(w.pos.xCoord, w.pos.yCoord, w.pos.zCoord);
         if(w.yaw) {
            if(ws != null) {
               rotYaw = ws.rotationYaw - ws.defaultRotationYaw;
               prevYaw = ws.prevRotationYaw - ws.defaultRotationYaw;
            } else if(e != null) {
               rotYaw = e.rotationYaw - ac.getRotYaw();
               prevYaw = e.prevRotationYaw - ac.prevRotationYaw;
            } else {
               rotYaw = ac.getLastRiderYaw() - ac.rotationYaw;
               prevYaw = ac.prevLastRiderYaw - ac.prevRotationYaw;
            }

            if(rotYaw - prevYaw > 180.0F) {
               prevYaw += 360.0F;
            } else if(rotYaw - prevYaw < -180.0F) {
               prevYaw -= 360.0F;
            }

            GL11.glRotatef(prevYaw + (rotYaw - prevYaw) * tickTime, 0.0F, -1.0F, 0.0F);
         }

         if(w.turret && ws != null) {
            rotationYaw2 -= ws.rotationTurretYaw;
            GL11.glRotatef(-rotationYaw2, 0.0F, -1.0F, 0.0F);
         }
         renderTurretDamageModelGroups(info, w, openPanels);

         // The shell follows the main root's traverse and stays level when the gun pitches or recoils.
         if(!detachedOnly && w == turretRoot) renderAttachedTurretShell(info.model, w.pos);

         rev_sign = false;
         float rotationYaw3;
         if(ws != null && (int)ws.defaultRotationYaw != 0) {
            rotationYaw3 = MathHelper.wrapAngleTo180_float(ws.defaultRotationYaw);
            rev_sign = rotationYaw3 >= 45.0F && rotationYaw3 <= 135.0F || rotationYaw3 <= -45.0F && rotationYaw3 >= -135.0F;
            GL11.glRotatef(-ws.defaultRotationYaw, 0.0F, -1.0F, 0.0F);
         }

         if(w.pitch) {
            if(ws != null) {
               rotPitch = ws.rotationPitch;
               prevPitch = ws.prevRotationPitch;
            } else if(e != null) {
               rotPitch = e.rotationPitch;
               prevPitch = e.prevRotationPitch;
            } else {
               rotPitch = ac.getLastRiderPitch();
               prevPitch = ac.prevLastRiderPitch;
            }

            if(rev_sign) {
               rotPitch = -rotPitch;
               prevPitch = -prevPitch;
            }

            GL11.glRotatef(prevPitch + (rotPitch - prevPitch) * tickTime, 1.0F, 0.0F, 0.0F);
         }

         if(ws != null && w.recoilBuf != 0.0F) {
            MCH_WeaponSet.Recoil recoil = ws.recoilBuf[0];
            if(w.name.length > 1) {
               String[] name2 = w.name;
               iteratedValueCount = name2.length;

               for(int index = 0; index < iteratedValueCount; ++index) {
                  String wnm = name2[index];
                  MCH_WeaponSet tws = ac.getWeaponByName(wnm);
                  if(tws != null && tws.recoilBuf[0].recoilBuf > recoil.recoilBuf) {
                     recoil = tws.recoilBuf[0];
                  }
               }
            }

            float result = recoil.prevRecoilBuf + (recoil.recoilBuf - recoil.prevRecoilBuf) * tickTime;
            GL11.glTranslated(0.0D, 0.0D, (double)(w.recoilBuf * result));
         }

         if(ws != null) {
            GL11.glRotatef(ws.defaultRotationYaw, 0.0F, -1.0F, 0.0F);
            if(w.rotBarrel) {
               rotationYaw3 = ws.prevRotBarrel + (ws.rotBarrel - ws.prevRotBarrel) * tickTime;
               GL11.glRotatef(rotationYaw3, (float)w.rot.xCoord, (float)w.rot.yCoord, (float)w.rot.zCoord);
            }
         }

         GL11.glTranslated(-w.pos.xCoord, -w.pos.yCoord, -w.pos.zCoord);
         if((detachedOnly || !mcheli.MCH_GunnerSight.hidesPart(ac, w))
               && (!w.isMissile || !ac.isWeaponNotCooldown(ws, weaponIndex))) {
            renderPart(w.model, info.model, w.modelName);
            Iterator iterator2 = w.child.iterator();

            while(iterator2.hasNext()) {
               MCH_BaseVehicleInfo.PartWeaponChild partWeaponChild = (MCH_BaseVehicleInfo.PartWeaponChild)iterator2.next();
               GL11.glPushMatrix();
               renderWeaponChild(ac, info, partWeaponChild, ws, e, tickTime);
               GL11.glPopMatrix();
            }
         }

         GL11.glPopMatrix();
         ++weaponIndex;
         ++cnt;
      }

   }

   public static void renderWeaponChild(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, MCH_BaseVehicleInfo.PartWeaponChild w, MCH_WeaponSet ws, Entity e, float tickTime) {
      float rotYaw = 0.0F;
      float prevYaw = 0.0F;
      float rotPitch = 0.0F;
      float prevPitch = 0.0F;
      GL11.glTranslated(w.pos.xCoord, w.pos.yCoord, w.pos.zCoord);
      if(w.yaw) {
         if(ws != null) {
            rotYaw = ws.rotationYaw - ws.defaultRotationYaw;
            prevYaw = ws.prevRotationYaw - ws.defaultRotationYaw;
         } else if(e != null) {
            rotYaw = e.rotationYaw - ac.getRotYaw();
            prevYaw = e.prevRotationYaw - ac.prevRotationYaw;
         } else {
            rotYaw = ac.getLastRiderYaw() - ac.rotationYaw;
            prevYaw = ac.prevLastRiderYaw - ac.prevRotationYaw;
         }

         if(rotYaw - prevYaw > 180.0F) {
            prevYaw += 360.0F;
         } else if(rotYaw - prevYaw < -180.0F) {
            prevYaw -= 360.0F;
         }

         GL11.glRotatef(prevYaw + (rotYaw - prevYaw) * tickTime, 0.0F, -1.0F, 0.0F);
      }

      boolean rev_sign = false;
      if(ws != null && (int)ws.defaultRotationYaw != 0) {
         float r = MathHelper.wrapAngleTo180_float(ws.defaultRotationYaw);
         rev_sign = r >= 45.0F && r <= 135.0F || r <= -45.0F && r >= -135.0F;
         GL11.glRotatef(-ws.defaultRotationYaw, 0.0F, -1.0F, 0.0F);
      }

      if(w.pitch) {
         if(ws != null) {
            rotPitch = ws.rotationPitch;
            prevPitch = ws.prevRotationPitch;
         } else if(e != null) {
            rotPitch = e.rotationPitch;
            prevPitch = e.prevRotationPitch;
         } else {
            rotPitch = ac.getLastRiderPitch();
            prevPitch = ac.prevLastRiderPitch;
         }

         if(rev_sign) {
            rotPitch = -rotPitch;
            prevPitch = -prevPitch;
         }

         GL11.glRotatef(prevPitch + (rotPitch - prevPitch) * tickTime, 1.0F, 0.0F, 0.0F);
      }

      if(ws != null && w.recoilBuf != 0.0F) {
         MCH_WeaponSet.Recoil recoil = ws.recoilBuf[0];
         if(w.name.length > 1) {
            String[] recoilBuf = w.name;
            int iteratedValueCount = recoilBuf.length;

            for(int iteratedValueIndex = 0; iteratedValueIndex < iteratedValueCount; ++iteratedValueIndex) {
               String wnm = recoilBuf[iteratedValueIndex];
               MCH_WeaponSet tws = ac.getWeaponByName(wnm);
               if(tws != null && tws.recoilBuf[0].recoilBuf > recoil.recoilBuf) {
                  recoil = tws.recoilBuf[0];
               }
            }
         }

         float result = recoil.prevRecoilBuf + (recoil.recoilBuf - recoil.prevRecoilBuf) * tickTime;
         GL11.glTranslated(0.0D, 0.0D, (double)(-w.recoilBuf * result));
      }

      if(ws != null) {
         GL11.glRotatef(ws.defaultRotationYaw, 0.0F, -1.0F, 0.0F);
      }

      GL11.glTranslated(-w.pos.xCoord, -w.pos.yCoord, -w.pos.zCoord);
      renderPart(w.model, info.model, w.modelName);
   }

   public static void renderTrackRoller(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime) {
      if(!info.partTrackRoller.isEmpty() && usesPairedTrackMesh(ac, info)
            && (differentTrackAngles(ac.prevRotTrackRoller) || differentTrackAngles(ac.rotTrackRoller))) {
         GL11.glPushAttrib(GL11.GL_TRANSFORM_BIT | GL11.GL_ENABLE_BIT);
         try {
            for(int side = 0; side < 2; ++side) {
               clipToTrackSide(side);
               renderTrackRoller(info, bothTrackSides(ac.rotTrackRoller[side]),
                     bothTrackSides(ac.prevRotTrackRoller[side]), tickTime);
            }
         } finally {
            GL11.glPopAttrib();
         }
         return;
      }
      renderTrackRoller(info, ac.rotTrackRoller, ac.prevRotTrackRoller, tickTime);
   }

   public static void renderTrackRoller(MCH_BaseVehicleInfo info, float[] rot, float[] prevRot, float tickTime) {
      if(info.partTrackRoller.size() > 0) {
         Iterator iteratedValueIndex = info.partTrackRoller.iterator();

         while(iteratedValueIndex.hasNext()) {
            MCH_BaseVehicleInfo.TrackRoller t = (MCH_BaseVehicleInfo.TrackRoller)iteratedValueIndex.next();
            GL11.glPushMatrix();
            GL11.glTranslated(t.pos.xCoord, t.pos.yCoord, t.pos.zCoord);
            GL11.glRotatef(interpolateSnapshotAngle(prevRot[t.side], rot[t.side], tickTime), 1.0F, 0.0F, 0.0F);
            GL11.glTranslated(-t.pos.xCoord, -t.pos.yCoord, -t.pos.zCoord);
            renderPart(t.model, info.model, t.modelName);
            GL11.glPopMatrix();
         }

      }
   }

   public static void renderCrawlerTrack(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime) {
      if(ac == null) {
         renderCrawlerTrack(info, tickTime);
         return;
      }

      float[] direction = new float[2];
      for(int side = 0; side < 2; ++side) direction[side] = ac.getCrawlerPhaseDelta(side);
      float steering = interpolateSnapshotAngle(ac.prevRotYawWheel, ac.rotYawWheel, tickTime);
      float phaseDifference = ac.prevRotCrawlerTrack[0] - ac.prevRotCrawlerTrack[1];
      if(usesPairedTrackMesh(ac, info) && (Math.abs(phaseDifference - Math.round(phaseDifference)) > 1.0E-5F
            || Math.abs(direction[0] - direction[1]) > 1.0E-5F)) {
         GL11.glPushAttrib(GL11.GL_TRANSFORM_BIT | GL11.GL_ENABLE_BIT);
         try {
            for(int side = 0; side < 2; ++side) {
               clipToTrackSide(side);
               renderCrawlerTrack(info, bothTrackSides(ac.rotCrawlerTrack[side]),
                     bothTrackSides(ac.prevRotCrawlerTrack[side]), bothTrackSides(direction[side]), tickTime, steering, true);
            }
         } finally {
            GL11.glPopAttrib();
         }
         return;
      }
      renderCrawlerTrack(info, ac.rotCrawlerTrack, ac.prevRotCrawlerTrack, direction, tickTime, steering, true);
   }

   private static boolean usesPairedTrackMesh(MCH_EntityBaseVehicle vehicle, MCH_BaseVehicleInfo info) {
      // Legacy twin-belt chassis use a single path and shared link/roller geometry.
      return info.partCrawlerTrack.size() == 1 && vehicle instanceof MCH_EntityTank && info instanceof MCH_TankInfo
            && (((MCH_EntityTank)vehicle).hasTrackHealth()
                  || ((MCH_TankInfo)info).getSteeringType().differential());
   }

   private static boolean differentTrackAngles(float[] angles) {
      return Math.abs(MathHelper.wrapAngleTo180_float(angles[0] - angles[1])) > 1.0E-4F;
   }

   private static void clipToTrackSide(int side) {
      TRACK_SIDE_PLANE.clear();
      TRACK_SIDE_PLANE.put(side == 0 ? -1.0D : 1.0D).put(0.0D).put(0.0D).put(0.0D);
      TRACK_SIDE_PLANE.flip();
      GL11.glClipPlane(GL11.GL_CLIP_PLANE0, TRACK_SIDE_PLANE);
      GL11.glEnable(GL11.GL_CLIP_PLANE0);
   }

   private static float[] bothTrackSides(float phase) {
      return new float[]{phase, phase};
   }

   public static void renderCrawlerTrack(MCH_BaseVehicleInfo info, float tickTime) {
      renderCrawlerTrack(info, STATIC_CRAWLER_TRACK_STATE, STATIC_CRAWLER_TRACK_STATE,
         STATIC_CRAWLER_TRACK_STATE, tickTime);
   }

   public static void renderCrawlerTrack(MCH_BaseVehicleInfo info, float[] phase, float[] previousPhase,
         float[] movementDirection, float tickTime) {
      renderCrawlerTrack(info, phase, previousPhase, movementDirection, tickTime, 0, false);
   }

   private static void renderCrawlerTrack(MCH_BaseVehicleInfo info, float[] phase, float[] previousPhase,
         float[] movementDirection, float tickTime, float steering, boolean measuredTravel) {
      if(info.partCrawlerTrack.size() > 0) {
         GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_POINT_BIT);
         Tessellator tessellator = Tessellator.instance;
         Iterator iteratedValueIndex = info.partCrawlerTrack.iterator();
         try {
         while(iteratedValueIndex.hasNext()) {
            MCH_BaseVehicleInfo.CrawlerTrack c = (MCH_BaseVehicleInfo.CrawlerTrack)iteratedValueIndex.next();
            Vec3 pivot = c.steeringPivot;
            if (pivot != null) GL11.glPushMatrix();
            try {
            if (pivot != null) {
               GL11.glTranslated(pivot.xCoord, pivot.yCoord, pivot.zCoord);
               GL11.glRotatef(steering * c.steeringAngle, 0, 1, 0);
               GL11.glTranslated(-pivot.xCoord, -pivot.yCoord, -pivot.zCoord);
               renderPart(null, info.model, c.modelName + "_frame");
            }
            GL11.glPointSize(c.len * 20.0F);
            MCH_Config configuration = MCH_MOD.config;
            int L;
            if(MCH_Config.TestMode.prmBool) {
               GL11.glDisable(3553);
               GL11.glDisable(3042);
               tessellator.startDrawing(0);

               for(L = 0; L < c.cx.length; ++L) {
                  tessellator.setColorRGBA((int)(255.0F / (float)c.cx.length * (float)L), 80, 255 - (int)(255.0F / (float)c.cx.length * (float)L), 255);
                  tessellator.addVertex((double)c.z, c.cx[L], c.cy[L]);
               }

               tessellator.draw();
            }

            GL11.glEnable(3553);
            GL11.glEnable(3042);
            L = c.lp.size() - 1;
            float phaseDelta = measuredTravel ? movementDirection[c.side]
                  : wrappedPhaseDelta(previousPhase[c.side], phase[c.side], movementDirection[c.side]);
            double trackPhase = previousPhase[c.side] + phaseDelta * tickTime;
            trackPhase -= Math.floor(trackPhase);

            for(int i = 0; i < L; ++i) {
               MCH_BaseVehicleInfo.CrawlerTrackPrm cp = (MCH_BaseVehicleInfo.CrawlerTrackPrm)c.lp.get(i);
               MCH_BaseVehicleInfo.CrawlerTrackPrm np = (MCH_BaseVehicleInfo.CrawlerTrackPrm)c.lp.get((i + 1) % L);
               double x1 = (double)cp.x;
               double x2 = (double)np.x;
               double r1 = (double)cp.r;
               double y1 = (double)cp.y;
               double y2 = (double)np.y;
               double r2 = (double)np.r;
               if(r2 - r1 < -180.0D) {
                  r2 += 360.0D;
               }

               if(r2 - r1 > 180.0D) {
                  r2 -= 360.0D;
               }

               double x = x1 + (x2 - x1) * trackPhase;
               double y = y1 + (y2 - y1) * trackPhase;
               double r = r1 + (r2 - r1) * trackPhase;
               GL11.glPushMatrix();
               GL11.glTranslated(0.0D, x, y);
               GL11.glRotatef((float)r, -1.0F, 0.0F, 0.0F);
               renderPart(c.model, info.model, c.modelName);
               GL11.glPopMatrix();
            }
            } finally {
               if (pivot != null) GL11.glPopMatrix();
            }
         }

         } finally {
            GL11.glPopAttrib();
         }
      }
   }

   private static float wrappedPhaseDelta(float previous, float current, float movementDirection) {
      float delta = current - previous;
      while(delta > 0.5F) delta -= 1.0F;
      while(delta < -0.5F) delta += 1.0F;
      if(Math.abs(Math.abs(delta) - 0.5F) < 0.0001F && movementDirection != 0.0F) {
         delta = movementDirection > 0.0F ? 0.5F : -0.5F;
      }
      return delta;
   }

   public static void renderHatch(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime) {
      if(info.haveHatch() && ac.partHatch != null) {
         float rot = ac.getHatchRotation();
         float prevRot = ac.getPrevHatchRotation();
         Iterator iteratedValueIndex = info.hatchList.iterator();

         while(iteratedValueIndex.hasNext()) {
            MCH_BaseVehicleInfo.Hatch h = (MCH_BaseVehicleInfo.Hatch)iteratedValueIndex.next();
            GL11.glPushMatrix();
            if(h.isSlide) {
               float r = ac.partHatch.rotation / ac.partHatch.rotationMax;
               float pr = ac.partHatch.prevRotation / ac.partHatch.rotationMax;
               float f = pr + (r - pr) * tickTime;
               GL11.glTranslated(h.pos.xCoord * (double)f, h.pos.yCoord * (double)f, h.pos.zCoord * (double)f);
            } else {
               GL11.glTranslated(h.pos.xCoord, h.pos.yCoord, h.pos.zCoord);
               GL11.glRotatef((prevRot + (rot - prevRot) * tickTime) * h.maxRotFactor, (float)h.rot.xCoord, (float)h.rot.yCoord, (float)h.rot.zCoord);
               GL11.glTranslated(-h.pos.xCoord, -h.pos.yCoord, -h.pos.zCoord);
            }

            renderPart(h.model, info.model, h.modelName);
            GL11.glPopMatrix();
         }

      }
   }

   public static void renderThrottle(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime) {
      if(info.havePartThrottle()) {
         float throttle = MCH_Lib.smooth((float)ac.getCurrentThrottle(), (float)ac.getPrevCurrentThrottle(), tickTime);
         Iterator iteratedValueIndex = info.partThrottle.iterator();

         while(iteratedValueIndex.hasNext()) {
            MCH_BaseVehicleInfo.Throttle h = (MCH_BaseVehicleInfo.Throttle)iteratedValueIndex.next();
            GL11.glPushMatrix();
            GL11.glTranslated(h.pos.xCoord, h.pos.yCoord, h.pos.zCoord);
            GL11.glRotatef(throttle * h.rot2, (float)h.rot.xCoord, (float)h.rot.yCoord, (float)h.rot.zCoord);
            GL11.glTranslated(-h.pos.xCoord, -h.pos.yCoord, -h.pos.zCoord);
            GL11.glTranslated(h.slide.xCoord * (double)throttle, h.slide.yCoord * (double)throttle, h.slide.zCoord * (double)throttle);
            renderPart(h.model, info.model, h.modelName);
            GL11.glPopMatrix();
         }

      }
   }

   public static void renderWeaponBay(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime) {
      for(int i = 0; i < info.partWeaponBay.size(); ++i) {
         MCH_BaseVehicleInfo.WeaponBay w = (MCH_BaseVehicleInfo.WeaponBay)info.partWeaponBay.get(i);
         MCH_EntityBaseVehicle.WeaponBay ws = ac.weaponBays[i];
         GL11.glPushMatrix();
         if(w.isSlide) {
            float r = ws.rot / 90.0F;
            float pr = ws.prevRot / 90.0F;
            float f = pr + (r - pr) * tickTime;
            GL11.glTranslated(w.pos.xCoord * (double)f, w.pos.yCoord * (double)f, w.pos.zCoord * (double)f);
         } else {
            GL11.glTranslated(w.pos.xCoord, w.pos.yCoord, w.pos.zCoord);
            GL11.glRotatef((ws.prevRot + (ws.rot - ws.prevRot) * tickTime) * w.maxRotFactor, (float)w.rot.xCoord, (float)w.rot.yCoord, (float)w.rot.zCoord);
            GL11.glTranslated(-w.pos.xCoord, -w.pos.yCoord, -w.pos.zCoord);
         }

         renderPart(w.model, info.model, w.modelName);
         GL11.glPopMatrix();
      }

   }

   public static void renderCamera(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime) {
      if(info.havePartCamera()) {
         float rotYaw = ac.camera.partRotationYaw;
         float prevRotYaw = ac.camera.prevPartRotationYaw;
         float rotPitch = ac.camera.partRotationPitch;
         float prevRotPitch = ac.camera.prevPartRotationPitch;
         float yaw = prevRotYaw + (rotYaw - prevRotYaw) * tickTime - ac.getRotYaw();
         float pitch = prevRotPitch + (rotPitch - prevRotPitch) * tickTime - ac.getRotPitch();
         Iterator iteratedValueIndex = info.cameraList.iterator();

         while(iteratedValueIndex.hasNext()) {
            MCH_BaseVehicleInfo.Camera c = (MCH_BaseVehicleInfo.Camera)iteratedValueIndex.next();
            GL11.glPushMatrix();
            GL11.glTranslated(c.pos.xCoord, c.pos.yCoord, c.pos.zCoord);
            if(c.yawSync) {
               GL11.glRotatef(yaw, 0.0F, -1.0F, 0.0F);
            }

            if(c.pitchSync) {
               GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
            }

            GL11.glTranslated(-c.pos.xCoord, -c.pos.yCoord, -c.pos.zCoord);
            renderPart(c.model, info.model, c.modelName);
            GL11.glPopMatrix();
         }

      }
   }

   public static void renderCanopy(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime) {
      if(info.haveCanopy() && ac.partCanopy != null) {
         float rot = ac.getCanopyRotation();
         float prevRot = ac.getPrevCanopyRotation();
         Iterator iteratedValueIndex = info.canopyList.iterator();

         while(iteratedValueIndex.hasNext()) {
            MCH_BaseVehicleInfo.Canopy c = (MCH_BaseVehicleInfo.Canopy)iteratedValueIndex.next();
            GL11.glPushMatrix();
            if(c.isSlide) {
               float r = ac.partCanopy.rotation / ac.partCanopy.rotationMax;
               float pr = ac.partCanopy.prevRotation / ac.partCanopy.rotationMax;
               float f = pr + (r - pr) * tickTime;
               GL11.glTranslated(c.pos.xCoord * (double)f, c.pos.yCoord * (double)f, c.pos.zCoord * (double)f);
            } else {
               GL11.glTranslated(c.pos.xCoord, c.pos.yCoord, c.pos.zCoord);
               GL11.glRotatef((prevRot + (rot - prevRot) * tickTime) * c.maxRotFactor, (float)c.rot.xCoord, (float)c.rot.yCoord, (float)c.rot.zCoord);
               GL11.glTranslated(-c.pos.xCoord, -c.pos.yCoord, -c.pos.zCoord);
            }

            renderPart(c.model, info.model, c.modelName);
            GL11.glPopMatrix();
         }
      }

   }

   public static void renderClosedCanopies(MCH_BaseVehicleInfo info) {
      for (Object part : info.canopyList) {
         MCH_BaseVehicleInfo.Canopy canopy = (MCH_BaseVehicleInfo.Canopy)part;
         renderPart(canopy.model, info.model, canopy.modelName);
      }
   }

   public static void renderLandingGear(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, float tickTime) {
      if (info.haveLandingGear() && ac.partLandingGear != null) {
         renderLandingGear(info, ac.getLandingGearRotation(), ac.getPrevLandingGearRotation(), tickTime);
      }
   }

   public static void renderLandingGear(MCH_BaseVehicleInfo info, float rot, float prevRot, float tickTime) {
      if (info.haveLandingGear()) {
         float revR = 90.0F - rot;
         float revPr = 90.0F - prevRot;
         float rot1 = prevRot + (rot - prevRot) * tickTime;
         float rot1Rev = revPr + (revR - revPr) * tickTime;
         float rotHatch = 90.0F * MathHelper.sin(rot1 * 2.0F * 3.1415927F / 180.0F) * 3.0F;
         if (rotHatch > 90.0F) {
            rotHatch = 90.0F;
         }

         Iterator iteratedValueIndex = info.landingGear.iterator();

         while (iteratedValueIndex.hasNext()) {
            MCH_BaseVehicleInfo.LandingGear n = (MCH_BaseVehicleInfo.LandingGear) iteratedValueIndex.next();
            GL11.glPushMatrix();
            try {
            GL11.glTranslated(n.pos.xCoord, n.pos.yCoord, n.pos.zCoord);
            if (!n.reverse) {
               if (!n.hatch) {
                  GL11.glRotatef(rot1 * n.maxRotFactor, (float) n.rot.xCoord, (float) n.rot.yCoord, (float) n.rot.zCoord);
               } else {
                  GL11.glRotatef(rotHatch * n.maxRotFactor, (float) n.rot.xCoord, (float) n.rot.yCoord, (float) n.rot.zCoord);
               }
            } else {
               GL11.glRotatef(rot1Rev * n.maxRotFactor, (float) n.rot.xCoord, (float) n.rot.yCoord, (float) n.rot.zCoord);
            }

            if (n.enableRot2) {
               if (!n.reverse) {
                  GL11.glRotatef(rot1 * n.maxRotFactor2, (float) n.rot2.xCoord, (float) n.rot2.yCoord, (float) n.rot2.zCoord);
               } else {
                  GL11.glRotatef(rot1Rev * n.maxRotFactor2, (float) n.rot2.xCoord, (float) n.rot2.yCoord, (float) n.rot2.zCoord);
               }
            }

            GL11.glTranslated(-n.pos.xCoord, -n.pos.yCoord, -n.pos.zCoord);
            if (n.slide != null) {
               float f = rot1 / 90.0F;
               if (n.reverse) {
                  f = 1.0F - f;
               }

               GL11.glTranslated((double) f * n.slide.xCoord, (double) f * n.slide.yCoord, (double) f * n.slide.zCoord);
            }

            renderPart(n.model, info.model, n.modelName);
            } finally {
               GL11.glPopMatrix();
            }
         }
      }

   }

   public static void renderEntityMarker(Entity entity) {
      EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
      if(player != null) {
         if(!W_Entity.isEqual(player, entity)) {
            MCH_EntityBaseVehicle ac = null; //Entity ridden by the player
            if(player.ridingEntity instanceof MCH_EntityBaseVehicle) {
               ac = (MCH_EntityBaseVehicle)player.ridingEntity;
            } else if(player.ridingEntity instanceof MCH_EntitySeat) {
               ac = ((MCH_EntitySeat)player.ridingEntity).getParent();
            } else if(player.ridingEntity instanceof MCH_EntityUavStation) {
               ac = ((MCH_EntityUavStation)player.ridingEntity).getControlAircract();
            }

            if(ac != null) {
               if(!W_Entity.isEqual(ac, entity)) {
                  MCH_IGuidanceSystem guidanceSystem = ac.getCurrentWeapon(player).getCurrentWeapon().getGuidanceSystem();
                  MCH_WeaponInfo wi = ac.getCurrentWeapon(player).getCurrentWeapon().getInfo();
                  if(guidanceSystem == null) {
                     return;
                  }

                  if (guidanceSystem instanceof MCH_EntityGuidanceSystem) {
                     MCH_EntityGuidanceSystem gs = (MCH_EntityGuidanceSystem) guidanceSystem;
                     // Checks whether the current weapon has a guidance system and whether it can lock the target entity
                     if(gs.canLockEntity(entity)) {
                        RenderManager rm = RenderManager.instance;
                        // Calculates squared distance between target entity and player
                        double dist = entity.getDistanceSqToEntity(rm.livingPlayer);
                        double distance = Math.sqrt(dist);
                        if(wi != null && wi.enableBVR && distance > wi.minRangeBVR) {
                           return;
                        }
//                     if(entity instanceof MCH_EntityFlare) {
//                        long worldTime = Minecraft.getMinecraft().theWorld.getTotalWorldTime();
//                        float blinkBaseFrequency = 1.0F; // Base blink frequency (blinks once per second)
//                        float randomFrequencyFactor = 0.5F + rand.nextFloat() * 0.5F; // Random frequency range [0.5, 1.0]
//                        float blinkFrequency = blinkBaseFrequency * randomFrequencyFactor;
//                        float sinValue = (float) Math.sin(worldTime * blinkFrequency * Math.PI * 2.0F); // Sine wave function
//                        boolean isFlareVisible = sinValue > 0.0F; // Determines whether to show the box from the sine value
//                        if(!isFlareVisible) return;
//                     }
                        Vec3 src = Vec3.createVectorHelper(RenderManager.renderPosX, RenderManager.renderPosY, RenderManager.renderPosZ);
                        Vec3 dst = Vec3.createVectorHelper(entity.posX, entity.posY, entity.posZ);
                        MovingObjectPosition mop = player.worldObj.rayTraceBlocks(src, dst, true);
                        if(mop != null && mop.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                           return;
                        }

                        // Calculates coordinate offset of the entity relative to the player
                        double x = entity.posX - RenderManager.renderPosX;
                        double y = entity.posY - RenderManager.renderPosY;
                        double z = entity.posZ - RenderManager.renderPosZ;

                        // Renders if target entity is within 1000 units of the player
                        if(dist < 1000000.0D) {
                           float scl = 0.02666667F; // Scale factor
                           GL11.glPushMatrix();
                           // Transforms position to render target entity in the player view
                           GL11.glTranslatef((float)x, (float)y + entity.height + 2F, (float)z);
                           GL11.glNormal3f(0.0F, 1.0F, 0.0F);
                           GL11.glRotatef(-rm.playerViewY, 0.0F, 1.0F, 0.0F);
                           GL11.glRotatef(rm.playerViewX, 1.0F, 0.0F, 0.0F);
                           GL11.glScalef(-0.02666667F, -0.02666667F, 0.02666667F);
                           GL11.glDisable(2896); // Disables depth testing
                           GL11.glTranslatef(0.0F, 9.374999F, 0.0F); // Moves up by an offset
                           GL11.glDepthMask(false); // Disables depth writes
                           GL11.glEnable(3042); // Enables blending
                           GL11.glBlendFunc(770, 771); // Sets blend mode
                           GL11.glDisable(3553); // Disables textures
                           GL11.glDisable(2929 /* GL_DEPTH_TEST */);

                           // Gets screen width before drawing
                           int prevWidth = GL11.glGetInteger(2849);
                           // Sets target entity size (adjusted based on entity width and height)
                           float size1 = Math.max(entity.width, entity.height) * 20.0F;
                           if(entity instanceof MCH_EntityBaseVehicle
                                   || entity instanceof MCH_EntityFlare
                                   || entity instanceof MCH_EntityChaff) {
                              size1 *= 2.0F; // Doubles size for aircraft-type entities
                           }
                           float size = size1 + (float)((distance - 10.0D) / (300.0D - 10.0D)) * (300.0F - size1);
                           // Ensures font size is between size1 and 100
                           size = Math.max(size1, Math.min(300.0F, size));

                           // Creates a Tessellator object for drawing graphics
                           Tessellator tessellator = Tessellator.instance;
                           tessellator.startDrawing(2); // Starts drawing lines
                           tessellator.setBrightness(240); // Sets brightness

                           Vector3f playerVelocity = new Vector3f(ac.motionX, ac.motionY, ac.motionZ);  // Velocity vector of the player aircraft
                           Vector3f targetVelocity = new Vector3f(entity.motionX, entity.motionY, entity.motionZ);  // Velocity vector of the target aircraft
                           float angleInDegrees = 0;
                           if(playerVelocity.length() > 0.001 && targetVelocity.length() > 0.001) {
                              // Calculates the dot product of the two vectors
                              float dotProduct = Vector3f.dot(playerVelocity, targetVelocity);
                              // Calculates lengths of the two vectors
                              float playerSpeed = playerVelocity.length();
                              float targetSpeed = targetVelocity.length();
                              // Calculates the cosine of the angle
                              float cosAngle = dotProduct / (playerSpeed * targetSpeed);
                              // Ensures the angle cosine is within the valid range [-1, 1],avoids abnormal values caused by floating-point error
                              cosAngle = Math.max(-1.0f, Math.min(1.0f, cosAngle));
                              // Calculates the angle (radians)
                              float angle = (float) Math.acos(cosAngle);
                              // If the angle is greater than 90 degrees, converts it to an acute angle (within 90 degrees)
                              if (angle > Math.PI / 2) {
                                 angle = (float) (Math.PI - angle);  // Converts to an acute angle
                              }
                              // Converts angle to degrees (optional)
                              angleInDegrees = (float) Math.toDegrees(angle);
                           }

                           // Checks whether the target entity is currently locked
                           boolean isLockEntity = gs.isLockingEntity(entity);
                           float alpha = 1.0F;
                           if (angleInDegrees > ac.getCurrentWeapon(player).getCurrentWeapon().getInfo().pdHDNMaxDegree) {
                              //alpha = 0.4F * (float) (Math.sin(System.currentTimeMillis() * 1000) * MCH_ClientCommonTickHandler.smoothing + 1.0F);
                              alpha = 0.2F;
                           }
                           if (distance > ac.getCurrentWeapon(player).getCurrentWeapon().getInfo().maxLockOnRange) {
                              alpha = 0.2F;
                           }

                           if(isLockEntity) {
                              GL11.glLineWidth((float)MCH_Gui.scaleFactor * 2.5F); // Sets line width
                              tessellator.setColorRGBA_F(1.0F, 0.0F, 0.0F, alpha); // Shows red while locked
                           } else {
                              GL11.glLineWidth((float)MCH_Gui.scaleFactor * 1.5F); // Sets line width
                              tessellator.setColorRGBA_F(0.0F, 1.0F, 0.0F, alpha); // Green
                           }

                           // Draws a rectangle representing the lock range
                           tessellator.addVertex(-size - 1.0F, 0.0D, 0.0D);
                           tessellator.addVertex(-size - 1.0F, size * 2.0F, 0.0D);
                           tessellator.addVertex(size + 1.0F, size * 2.0F, 0.0D);
                           tessellator.addVertex(size + 1.0F, 0.0D, 0.0D);
                           tessellator.draw(); // Draws lines

                           // Gets distance and draws text
                           String distanceText = String.format("%.1f", distance); // Formats with one decimal place

                           // Gets the FontRenderer object and sets the color to green
                           FontRenderer fontRenderer = Minecraft.getMinecraft().fontRenderer;
                           {
                              GL11.glPushMatrix();
                              GL11.glTranslatef(0.0F, size * 2.0F + 1.0F, 0.0F); // Places text below the rectangle
                              float fontSize = 5.0F + (float)((distance - 10.0D) / (300.0D - 10.0D)) * (40.0F - 5.0F);
                              // Ensures font size is between 5 and 40
                              fontSize = Math.max(5.0F, Math.min(40.0F, fontSize));
                              GL11.glScalef(fontSize, fontSize, fontSize);
                              // Draws green text showing distance to target
                              String text = "";
                              if (gs.isHeatSeekerMissile) {
                                 text = "HEAT";
                              } else if (gs.isRadarMissile) {
                                 if (entity instanceof MCH_EntityBaseVehicle) {
                                    MCH_EntityBaseVehicle entityAircraft = (MCH_EntityBaseVehicle) entity;
                                    text = entityAircraft.getNameOnOtherRadar(ac);
                                 } else {
                                    text = "?";
                                 }
                              }
                              text += " " + distanceText;

                              if(ac instanceof MCP_EntityPlane && entity instanceof MCP_EntityPlane && angleInDegrees != 0) {
                                 // Outputs the angle value as text
                                 String angleText = String.format("%.1f", angleInDegrees);  // Keeps one decimal place
                                 text += " " + angleText;
                              }

                              fontRenderer.drawString(text, -fontRenderer.getStringWidth(text) / 2, 0, 0x00ff00);

                              GL11.glPopMatrix();
                           }

                           GL11.glPopMatrix();



                           // Draws a connecting line if the entity is a UAV, current view is first person, and target entity is locked
                           if(!ac.isUAV() && isLockEntity && Minecraft.getMinecraft().gameSettings.thirdPersonView == 0) {
                              GL11.glPushMatrix();
                              tessellator.startDrawing(1); // Draws a point-to-point line
                              GL11.glLineWidth(1.0F);
                              tessellator.setColorRGBA_F(1.0F, 0.0F, 0.0F, 1.0F); // Sets color to red
                              // Connecting line goes from entity center to aircraft previous position
                              tessellator.addVertex(x, y + (double)(entity.height / 2.0F), z);
                              tessellator.addVertex(ac.lastTickPosX - RenderManager.renderPosX, ac.lastTickPosY - RenderManager.renderPosY - 1.0D, ac.lastTickPosZ - RenderManager.renderPosZ);
                              tessellator.setBrightness(240); // Sets brightness
                              tessellator.draw(); // Draws lines
                              GL11.glPopMatrix(); // Restores matrix state
                           }

                           // Restores previous line width, enables textures, restores depth writes and depth testing
                           GL11.glLineWidth((float)prevWidth);
                           GL11.glEnable(3553);
                           GL11.glDepthMask(true);
                           GL11.glEnable(2896);
                           GL11.glDisable(3042);
                           GL11.glEnable(2929 /* GL_DEPTH_TEST */);
                           GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F); // Restores default color
                        }
                     }
                  }



               }
            }
         }
      }
   }

   public static void renderRope(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, double x, double y, double z, float tickTime) {
      GL11.glPushMatrix();
      Tessellator tessellator = Tessellator.instance;
      if(ac.isRepelling()) {
         GL11.glDisable(3553);
         GL11.glDisable(2896);

         for(int i = 0; i < info.repellingHooks.size(); ++i) {
            tessellator.startDrawing(3);
            tessellator.setColorOpaque_I(0);
            tessellator.addVertex(((MCH_BaseVehicleInfo.RepellingHook)info.repellingHooks.get(i)).pos.xCoord, ((MCH_BaseVehicleInfo.RepellingHook)info.repellingHooks.get(i)).pos.yCoord, ((MCH_BaseVehicleInfo.RepellingHook)info.repellingHooks.get(i)).pos.zCoord);
            tessellator.addVertex(((MCH_BaseVehicleInfo.RepellingHook)info.repellingHooks.get(i)).pos.xCoord, ((MCH_BaseVehicleInfo.RepellingHook)info.repellingHooks.get(i)).pos.yCoord + (double)ac.ropesLength, ((MCH_BaseVehicleInfo.RepellingHook)info.repellingHooks.get(i)).pos.zCoord);
            tessellator.draw();
         }

         GL11.glEnable(2896);
         GL11.glEnable(3553);
      }

      GL11.glPopMatrix();
   }

}
