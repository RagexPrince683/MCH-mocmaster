package mcheli.plane;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.Iterator;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_RenderBaseVehicle;
import mcheli.plane.MCP_EntityPlane;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.wrapper.W_Lib;
import mcheli.wrapper.W_Render;
import mcheli.wrapper.modelloader.W_ModelCustom;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.IModelCustom;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public class MCP_RenderPlane extends MCH_RenderBaseVehicle {

   public MCP_RenderPlane() {
      super.shadowSize = 2.0F;
   }

   public void renderBaseVehicle(MCH_EntityBaseVehicle entity, double posX, double posY, double posZ, float yaw, float pitch, float roll, float tickTime) {
      MCP_PlaneInfo planeInfo = null;
      if(entity != null && entity instanceof MCP_EntityPlane) {
         MCP_EntityPlane plane = (MCP_EntityPlane)entity;
         planeInfo = plane.getPlaneInfo();
         if(planeInfo != null) {
            this.renderDebugHitBox(plane, posX, posY, posZ, yaw, pitch, roll);
            this.renderDebugPilotSeat(plane, posX, posY, posZ, yaw, pitch, roll);
            GL11.glTranslated(posX, posY, posZ);
            GL11.glRotatef(yaw, 0.0F, -1.0F, 0.0F);
            GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
            try {
            this.bindTexture(MCH_EntityBaseVehicle.getTexturePath("planes", plane.getTextureName()), plane);
            } catch (Exception exception) {
               System.out.println("Texture not found : " + plane.getTextureName());
               this.bindTexture(new ResourceLocation("textures/blocks/planks_oak.png"));
            }
            if(planeInfo.haveNozzle() && plane.partNozzle != null) {
               this.renderNozzle(plane, planeInfo, tickTime);
            }

            if(planeInfo.haveWing() && plane.partWing != null) {
               this.renderWing(plane, planeInfo, tickTime);
            }

            renderControlSurfaces(plane, planeInfo, -1);

            if(planeInfo.haveRotor() && plane.partNozzle != null) {
               this.renderRotor(plane, planeInfo, tickTime);
            }

            renderBodyWithSkinOverlay(planeInfo.model, "planes", plane);
            if (planeInfo.model instanceof W_ModelCustom
                  && ((W_ModelCustom) planeInfo.model).containsPart("$cockpit_glass")) {
               renderCockpitGlass(planeInfo.model);
            }
         }
      }
   }

   private static void renderCockpitGlass(IModelCustom model) {
      GL11.glPushAttrib(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_ENABLE_BIT);
      try {
         GL11.glEnable(GL11.GL_BLEND);
         GL11.glDisable(GL11.GL_CULL_FACE);
         GL11.glDepthMask(false);
         GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
         model.renderPart("$cockpit_glass");
      } finally {
         GL11.glPopAttrib();
      }
   }

   public void renderRotor(MCP_EntityPlane plane, MCP_PlaneInfo planeInfo, float tickTime) {
      renderRotor(planeInfo, plane.getNozzleRotation(), plane.getPrevNozzleRotation(),
         plane.rotationRotor, plane.prevRotationRotor, tickTime);
   }

   public static void renderRotor(MCP_PlaneInfo planeInfo, float rot, float prevRot, float rotorPhase, float prevRotorPhase, float tickTime) {
      Iterator iteratedValueIndex = planeInfo.rotorList.iterator();

      while(iteratedValueIndex.hasNext()) {
         MCP_PlaneInfo.Rotor r = (MCP_PlaneInfo.Rotor)iteratedValueIndex.next();
         GL11.glPushMatrix();
         GL11.glTranslated(r.pos.xCoord, r.pos.yCoord, r.pos.zCoord);
         GL11.glRotatef((prevRot + (rot - prevRot) * tickTime) * r.maxRotFactor, (float)r.rot.xCoord, (float)r.rot.yCoord, (float)r.rot.zCoord);
         GL11.glTranslated(-r.pos.xCoord, -r.pos.yCoord, -r.pos.zCoord);
         renderPart(r.model, planeInfo.model, r.modelName);
         Iterator iteratedValueIndex1 = r.blades.iterator();

         while(iteratedValueIndex1.hasNext()) {
            MCP_PlaneInfo.Blade b = (MCP_PlaneInfo.Blade)iteratedValueIndex1.next();
            float br = prevRotorPhase + (rotorPhase - prevRotorPhase) * tickTime;
            GL11.glPushMatrix();
            GL11.glTranslated(b.pos.xCoord, b.pos.yCoord, b.pos.zCoord);
            GL11.glRotatef(br, (float)b.rot.xCoord, (float)b.rot.yCoord, (float)b.rot.zCoord);
            GL11.glTranslated(-b.pos.xCoord, -b.pos.yCoord, -b.pos.zCoord);

            for(int i = 0; i < b.numBlade; ++i) {
               GL11.glTranslated(b.pos.xCoord, b.pos.yCoord, b.pos.zCoord);
               GL11.glRotatef((float)b.rotBlade, (float)b.rot.xCoord, (float)b.rot.yCoord, (float)b.rot.zCoord);
               GL11.glTranslated(-b.pos.xCoord, -b.pos.yCoord, -b.pos.zCoord);
               renderPart(b.model, planeInfo.model, b.modelName);
            }

            GL11.glPopMatrix();
         }

         GL11.glPopMatrix();
      }

   }

   public void renderWing(MCP_EntityPlane plane, MCP_PlaneInfo planeInfo, float tickTime) {
      renderWing(planeInfo, plane.getWingRotation(), plane.getPrevWingRotation(), tickTime, plane);
   }

   public static void renderWing(MCP_PlaneInfo planeInfo, float rot, float prevRot, float tickTime) {
      renderWing(planeInfo, rot, prevRot, tickTime, null);
   }

   private static void renderWing(MCP_PlaneInfo planeInfo, float rot, float prevRot, float tickTime, MCP_EntityPlane plane) {
      int wingIndex = 0;
      for(Iterator iteratedValueIndex = planeInfo.wingList.iterator(); iteratedValueIndex.hasNext(); GL11.glPopMatrix()) {
         MCP_PlaneInfo.Wing w = (MCP_PlaneInfo.Wing)iteratedValueIndex.next();
         GL11.glPushMatrix();
         GL11.glTranslated(w.pos.xCoord, w.pos.yCoord, w.pos.zCoord);
         GL11.glRotatef((prevRot + (rot - prevRot) * tickTime) * w.maxRotFactor, (float)w.rot.xCoord, (float)w.rot.yCoord, (float)w.rot.zCoord);
         GL11.glTranslated(-w.pos.xCoord, -w.pos.yCoord, -w.pos.zCoord);
         renderPart(w.model, planeInfo.model, w.modelName);
         renderControlSurfaces(plane, planeInfo, wingIndex++);
         if(w.pylonList != null) {
            Iterator iteratedValueIndex1 = w.pylonList.iterator();

            while(iteratedValueIndex1.hasNext()) {
               MCP_PlaneInfo.Pylon p = (MCP_PlaneInfo.Pylon)iteratedValueIndex1.next();
               GL11.glPushMatrix();
               GL11.glTranslated(p.pos.xCoord, p.pos.yCoord, p.pos.zCoord);
               GL11.glRotatef((prevRot + (rot - prevRot) * tickTime) * p.maxRotFactor, (float)p.rot.xCoord, (float)p.rot.yCoord, (float)p.rot.zCoord);
               GL11.glTranslated(-p.pos.xCoord, -p.pos.yCoord, -p.pos.zCoord);
               renderPart(p.model, planeInfo.model, p.modelName);
               GL11.glPopMatrix();
            }
         }
      }

   }

   private static void renderControlSurfaces(MCP_EntityPlane plane, MCP_PlaneInfo info, int wingIndex) {
      if(info.controlSurfaces.isEmpty()) return;

      float pitch = 0.0F;
      float roll = 0.0F;
      float yaw = 0.0F;
      float flap = 0.0F;
      if(plane != null && !plane.isDestroyed()) {
         // The local flight integrator has body rates. Observers use the replicated attitude.
         boolean localPilot = W_Lib.isClientPlayer(plane.getRiddenByEntity());
         pitch = normalizedSurfaceRate(localPilot ? plane.getPitchAngularVelocity() : plane.getRotPitch() - plane.prevRotationPitch);
         roll = normalizedSurfaceRate(localPilot ? plane.getRollAngularVelocity() : plane.getRotRoll() - plane.prevRotationRoll);
         yaw = normalizedSurfaceRate(localPilot ? plane.getYawAngularVelocity() : plane.getRotYaw() - plane.prevRotationYaw);
         flap = plane.isCombatFlapsDeployed() ? 1.0F : 0.0F;
      }
      for(MCP_PlaneInfo.ControlSurface surface : info.controlSurfaces) {
         if(surface.wingIndex != wingIndex) continue;
         float angle = pitch * surface.pitch + roll * surface.roll + yaw * surface.yaw + flap * surface.flap;
         GL11.glPushMatrix();
         GL11.glTranslated(surface.pos.xCoord, surface.pos.yCoord, surface.pos.zCoord);
         GL11.glRotatef(angle, (float)surface.rot.xCoord, (float)surface.rot.yCoord, (float)surface.rot.zCoord);
         GL11.glTranslated(-surface.pos.xCoord, -surface.pos.yCoord, -surface.pos.zCoord);
         renderPart(surface.model, info.model, surface.modelName);
         GL11.glPopMatrix();
      }
   }

   private static float normalizedSurfaceRate(float rate) {
      return MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(rate) / 3.0F, -1.0F, 1.0F);
   }

   public void renderNozzle(MCP_EntityPlane plane, MCP_PlaneInfo planeInfo, float tickTime) {
      renderNozzle(planeInfo, plane.getNozzleRotation(), plane.getPrevNozzleRotation(), tickTime);
   }

   public static void renderNozzle(MCP_PlaneInfo planeInfo, float rot, float prevRot, float tickTime) {
      Iterator iteratedValueIndex = planeInfo.nozzles.iterator();

      while(iteratedValueIndex.hasNext()) {
         MCH_BaseVehicleInfo.DrawnPart n = (MCH_BaseVehicleInfo.DrawnPart)iteratedValueIndex.next();
         GL11.glPushMatrix();
         GL11.glTranslated(n.pos.xCoord, n.pos.yCoord, n.pos.zCoord);
         GL11.glRotatef(prevRot + (rot - prevRot) * tickTime, (float)n.rot.xCoord, (float)n.rot.yCoord, (float)n.rot.zCoord);
         GL11.glTranslated(-n.pos.xCoord, -n.pos.yCoord, -n.pos.zCoord);
         renderPart(n.model, planeInfo.model, n.modelName);
         GL11.glPopMatrix();
      }

   }

   @Override
   protected void renderAircraftLODParts(MCH_EntityBaseVehicle ac, MCH_BaseVehicleInfo info, double x, double y, double z, float tickTime) {
      renderLandingGear(ac, info, tickTime);
   }

   protected ResourceLocation getEntityTexture(Entity entity) {
      return W_Render.TEX_DEFAULT;
   }
}
