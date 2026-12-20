package mcheli.tank;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Config;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import mcheli.aircraft.MCH_EntityBaseVehicle;
import mcheli.aircraft.MCH_RenderBaseVehicle;
import mcheli.tank.MCH_EntityTank;
import mcheli.tank.MCH_EntityWheel;
import mcheli.tank.MCH_TankInfo;
import mcheli.wrapper.W_Render;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.model.IModelCustom;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public class MCH_RenderTank extends MCH_RenderBaseVehicle {
   private boolean drawingDistantTank;

   public MCH_RenderTank() {
      super.shadowSize = 2.0F;
   }

   @Override
   protected void renderAircraftLOD(MCH_EntityBaseVehicle tank, MCH_BaseVehicleInfo info, double x, double y,
         double z, float yaw, float pitch, float roll, float tickTime) {
      boolean previous = this.drawingDistantTank;
      this.drawingDistantTank = true;
      try {
         super.renderAircraftLOD(tank, info, x, y, z, yaw, pitch, roll, tickTime);
      } finally {
         this.drawingDistantTank = previous;
      }
   }

   @Override
   protected void renderAircraftLODParts(MCH_EntityBaseVehicle tank, MCH_BaseVehicleInfo info, double posX, double posY, double posZ, float tickTime) {
      if (info instanceof MCH_TankInfo && ((MCH_TankInfo)info).lodModel != null && !info.hasDamageModelGroups()
            && !(tank instanceof MCH_EntityTank && ((MCH_EntityTank)tank).turretPopStarted)) return;
      // Keep the far pass limited to named parts that are absent from $body.  These
      // are the same entity-state renderers used by the normal common-part pass.
      renderTrackRoller(tank, info, tickTime);
      renderCrawlerTrack(tank, info, tickTime);
      renderWheel(tank, info, tickTime);
      if(!info.hasDamageModelGroups()) renderWeapon(tank, info, tickTime);
      super.renderAircraftLODParts(tank, info, posX, posY, posZ, tickTime);
   }

   public void renderBaseVehicle(MCH_EntityBaseVehicle entity, double posX, double posY, double posZ, float yaw, float pitch, float roll, float tickTime) {
      MCH_TankInfo tankInfo = null;
      if(entity != null && entity instanceof MCH_EntityTank) {
         MCH_EntityTank tank = (MCH_EntityTank)entity;
         tankInfo = tank.getTankInfo();
         if(tankInfo != null) {
            this.renderWheel(tank, posX, posY, posZ);
            this.renderDebugHitBox(tank, posX, posY, posZ, yaw, pitch, roll);
            this.renderDebugPilotSeat(tank, posX, posY, posZ, yaw, pitch, roll);
            GL11.glTranslated(posX, posY, posZ);
            GL11.glRotatef(yaw, 0.0F, -1.0F, 0.0F);
            GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
            try {
            this.bindTexture(MCH_EntityBaseVehicle.getTexturePath("tanks", tank.getTextureName()), tank);
            } catch (Exception exception) {
               System.out.println("Texture not found : " + tank.getTextureName());
               this.bindTexture(new ResourceLocation("textures/blocks/planks_oak.png"));
            }
            MCH_TurretPopModelCache.Entry popModel = tank.turretPopStarted
                  ? MCH_TurretPopModelCache.get(tankInfo, tank.getTurretPopRoot()) : null;
            if(tank.turretPopStarted && popModel != null) {
               renderBodyWithSkinOverlay(popModel.wreck, "tanks", tank);
            } else {
               MCH_ConstructionEquipment equipment = this.drawingDistantTank ? null : tank.getConstructionEquipment();
               IModelCustom model =
                     this.drawingDistantTank && tankInfo.lodModel != null && !tankInfo.hasDamageModelGroups()
                           ? tankInfo.lodModel : tankInfo.model;
               if (equipment == null || !MCH_ConstructionRender.render(tankInfo.model, equipment, tickTime)) {
                  renderBodyWithSkinOverlay(model, "tanks", tank);
               }
               renderPart(null, model, "construction_glass");
            }
            mcheli.aircraft.MCH_MilitaryAttachmentRender.render(tank.getMilitaryAttachment());
            this.renderPoppedTurret(tank, tankInfo, popModel, yaw, pitch, roll, tickTime);
         }
      }
   }

   private void renderPoppedTurret(MCH_EntityTank tank, MCH_TankInfo info,
         MCH_TurretPopModelCache.Entry popModel, float hullYaw, float hullPitch, float hullRoll, float tickTime) {
      if(!tank.turretPopStarted || popModel == null) return;
      double x = tank.prevTurretPopX + (tank.turretPopX - tank.prevTurretPopX) * tickTime;
      double y = tank.prevTurretPopY + (tank.turretPopY - tank.prevTurretPopY) * tickTime;
      double z = tank.prevTurretPopZ + (tank.turretPopZ - tank.prevTurretPopZ) * tickTime;
      float popYaw = interpolateAngle(tank.prevTurretPopYaw, tank.turretPopYaw, tickTime);
      float popPitch = interpolateAngle(tank.prevTurretPopPitch, tank.turretPopPitch, tickTime);
      float popRoll = interpolateAngle(tank.prevTurretPopRoll, tank.turretPopRoll, tickTime);
      GL11.glPushMatrix();
      GL11.glRotatef(-hullRoll, 0.0F, 0.0F, 1.0F);
      GL11.glRotatef(-hullPitch, 1.0F, 0.0F, 0.0F);
      GL11.glRotatef(-hullYaw, 0.0F, -1.0F, 0.0F);
      double tankX = tank.prevPosX + (tank.posX - tank.prevPosX) * tickTime;
      double tankY = tank.prevPosY + (tank.posY - tank.prevPosY) * tickTime;
      double tankZ = tank.prevPosZ + (tank.posZ - tank.prevPosZ) * tickTime;
      GL11.glTranslated(x - tankX, y - tankY, z - tankZ);
      GL11.glRotatef(popYaw, 0.0F, -1.0F, 0.0F);
      GL11.glRotatef(popPitch, 1.0F, 0.0F, 0.0F);
      GL11.glRotatef(popRoll, 0.0F, 0.0F, 1.0F);
      renderDetachedTankTurret(tank, popModel, tank.turretPopFrozenYaw, tank.turretPopFrozenPitch);
      GL11.glPopMatrix();
   }

   private static float interpolateAngle(float previous, float current, float tickTime) {
      return previous + net.minecraft.util.MathHelper.wrapAngleTo180_float(current - previous) * tickTime;
   }

   public void renderWheel(MCH_EntityTank tank, double posX, double posY, double posZ) {
      MCH_Config configuration = MCH_MOD.config;
      if(MCH_Config.TestMode.prmBool) {
         if(MCH_RenderBaseVehicle.debugModel != null) {
            GL11.glColor4f(0.75F, 0.75F, 0.75F, 0.5F);
            MCH_EntityWheel[] tessellator = tank.WheelMng.wheels;
            int wp = tessellator.length;

            int i;
            MCH_EntityWheel w1;
            for(i = 0; i < wp; ++i) {
               w1 = tessellator[i];
               GL11.glPushMatrix();
               GL11.glTranslated(w1.posX - tank.posX + posX, w1.posY - tank.posY + posY + 0.25D, w1.posZ - tank.posZ + posZ);
               GL11.glScalef(w1.width, w1.height / 2.0F, w1.width);
               this.bindTexture("textures/seat_pilot.png");
               MCH_RenderBaseVehicle.debugModel.renderAll();
               GL11.glPopMatrix();
            }

            GL11.glColor4f(0.75F, 0.75F, 0.75F, 1.0F);
            Tessellator tessellator2 = Tessellator.instance;
            tessellator2.startDrawing(1);
            Vec3 position = tank.getTransformedPosition(tank.WheelMng.weightedCenter);
            position.xCoord -= tank.posX;
            position.yCoord -= tank.posY;
            position.zCoord -= tank.posZ;

            for(i = 0; i < tank.WheelMng.wheels.length / 2; ++i) {
               tessellator2.setColorRGBA_I(((i & 4) > 0?16711680:0) | ((i & 2) > 0?'\uff00':0) | ((i & 1) > 0?255:0), 192);
               w1 = tank.WheelMng.wheels[i * 2 + 0];
               MCH_EntityWheel w2 = tank.WheelMng.wheels[i * 2 + 1];
               if(w1.isPlus) {
                  tessellator2.addVertex(w2.posX - tank.posX + posX, w2.posY - tank.posY + posY, w2.posZ - tank.posZ + posZ);
                  tessellator2.addVertex(w1.posX - tank.posX + posX, w1.posY - tank.posY + posY, w1.posZ - tank.posZ + posZ);
                  tessellator2.addVertex(w1.posX - tank.posX + posX, w1.posY - tank.posY + posY, w1.posZ - tank.posZ + posZ);
                  tessellator2.addVertex(posX + position.xCoord, posY + position.yCoord, posZ + position.zCoord);
                  tessellator2.addVertex(posX + position.xCoord, posY + position.yCoord, posZ + position.zCoord);
                  tessellator2.addVertex(w2.posX - tank.posX + posX, w2.posY - tank.posY + posY, w2.posZ - tank.posZ + posZ);
               } else {
                  tessellator2.addVertex(w1.posX - tank.posX + posX, w1.posY - tank.posY + posY, w1.posZ - tank.posZ + posZ);
                  tessellator2.addVertex(w2.posX - tank.posX + posX, w2.posY - tank.posY + posY, w2.posZ - tank.posZ + posZ);
                  tessellator2.addVertex(w2.posX - tank.posX + posX, w2.posY - tank.posY + posY, w2.posZ - tank.posZ + posZ);
                  tessellator2.addVertex(posX + position.xCoord, posY + position.yCoord, posZ + position.zCoord);
                  tessellator2.addVertex(posX + position.xCoord, posY + position.yCoord, posZ + position.zCoord);
                  tessellator2.addVertex(w1.posX - tank.posX + posX, w1.posY - tank.posY + posY, w1.posZ - tank.posZ + posZ);
               }
            }

            tessellator2.draw();
         }
      }
   }

   protected ResourceLocation getEntityTexture(Entity entity) {
      return W_Render.TEX_DEFAULT;
   }
}
