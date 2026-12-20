package mcheli.aircraft;

import mcheli.MCH_ClientProxy;
import mcheli.helicopter.MCH_HeliInfo;
import mcheli.helicopter.MCH_RenderHeli;
import mcheli.network.packets.PacketVehicleLODSnapshot;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.plane.MCP_RenderPlane;
import mcheli.ship.MCH_RenderShip;
import mcheli.ship.MCH_ShipInfo;
import mcheli.tank.MCH_TankInfo;
import mcheli.vehicle.MCH_RenderTurret;
import mcheli.vehicle.MCH_TurretInfo;
import mcheli.wrapper.W_MOD;
import mcheli.wrapper.W_Render;
import mcheli.wrapper.modelloader.W_VehicleModelTransparency;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import static mcheli.aircraft.MCH_RenderBaseVehicle.*;

public final class MCH_RenderVehicleWreck extends W_Render {
   private static final PacketVehicleLODSnapshot.WeaponPose NEUTRAL_WEAPON = new PacketVehicleLODSnapshot.WeaponPose();
   private static final PacketVehicleLODSnapshot.TurretPartPose[] NEUTRAL_TURRET = {};
   private static final float[] STATIONARY_TRACKS = {0.0F, 0.0F};

   @Override
   public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
      MCH_EntityVehicleWreck wreck = (MCH_EntityVehicleWreck)entity;
      MCH_BaseVehicleInfo info = wreck.getVehicleInfo();
      MCH_ClientProxy.ensureVehicleModel(info);
      if(info == null || info.model == null) return;

      float lightX = OpenGlHelper.lastBrightnessX;
      float lightY = OpenGlHelper.lastBrightnessY;
      GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT);
      GL11.glPushMatrix();
      try(W_VehicleModelTransparency transparency = new W_VehicleModelTransparency()) {
         this.setCommonRenderParam(info.smoothShading, wreck.getBrightnessForRender(partial));
         GL11.glColor4f(0.15F, 0.15F, 0.15F, 1.0F);
         GL11.glTranslated(x, y, z);
         GL11.glRotatef(wreck.rotationYaw, 0.0F, -1.0F, 0.0F);
         GL11.glRotatef(wreck.rotationPitch, 1.0F, 0.0F, 0.0F);
         if(!(info instanceof MCH_TurretInfo)) GL11.glRotatef(wreck.getRoll(), 0.0F, 0.0F, 1.0F);
         String base = getBaseTextureName(wreck.getTextureName());
         if(base.isEmpty()) base = info.name;
         ResourceLocation texture = new ResourceLocation(W_MOD.DOMAIN,
               MCH_EntityBaseVehicle.getTexturePath(info.getDirectoryName(), base));
         this.bindTexture(texture);
         W_VehicleModelTransparency.bindAtlas(texture, texture);
         renderWreckModel(wreck, info);
         if(!mcheli.compat.MCH_AngelicaRenderCompat.isShadowPass()) transparency.drawTranslucent();
      } finally {
         OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
         GL11.glPopMatrix();
         GL11.glPopAttrib();
      }
   }

   private static void renderWreckModel(MCH_EntityVehicleWreck wreck, MCH_BaseVehicleInfo info) {
      if(!hasSeparableBody(info.model)) {
         renderAllModel(info.model);
         return;
      }
      long hidden = wreck.getHiddenDamageGroups();
      renderBody(info.model);
      renderHullDamageModelGroups(info, hidden);
      renderPart(null, info.model, "construction_glass");
      renderPart(null, info.model, "cockpit_glass");
      renderClosedCanopies(info);
      renderLandingGear(info, 0.0F, 0.0F, 0.0F);
      if(info instanceof MCH_TankInfo) {
         renderTrackRoller(info, STATIONARY_TRACKS, STATIONARY_TRACKS, 0.0F);
         renderCrawlerTrack(info, 0.0F);
         renderWheel(info, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
         if(((MCH_TankInfo)info).getTurretPopRoot() == null) renderPart(null, info.model, "turret");
      } else if(info instanceof MCH_HeliInfo) {
         MCH_RenderHeli.drawSnapshotBlades((MCH_HeliInfo)info, 0.0F, false);
      } else if(info instanceof MCP_PlaneInfo) {
         MCP_PlaneInfo plane = (MCP_PlaneInfo)info;
         MCP_RenderPlane.renderWing(plane, 0.0F, 0.0F, 0.0F);
         MCP_RenderPlane.renderNozzle(plane, 0.0F, 0.0F, 0.0F);
         MCP_RenderPlane.renderRotor(plane, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
      } else if(info instanceof MCH_ShipInfo) {
         MCH_ShipInfo ship = (MCH_ShipInfo)info;
         MCH_RenderShip.renderWing(ship, 0.0F, 0.0F, 0.0F);
         MCH_RenderShip.renderNozzle(ship, 0.0F, 0.0F, 0.0F);
         MCH_RenderShip.renderRotor(ship, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
      } else if(info instanceof MCH_TurretInfo) {
         MCH_RenderTurret.drawSnapshotParts((MCH_TurretInfo)info, wreck.rotationYaw, wreck.rotationPitch,
               wreck.rotationYaw, wreck.rotationPitch, 0.0F, NEUTRAL_TURRET, 0.0F);
      }
      for(Object entry : info.partWeapon) {
         MCH_BaseVehicleInfo.PartWeapon weapon = (MCH_BaseVehicleInfo.PartWeapon)entry;
         if(!weapon.isMissile) renderSnapshotWeapon(info, weapon, NEUTRAL_WEAPON, 0.0F, hidden);
      }
   }
}
