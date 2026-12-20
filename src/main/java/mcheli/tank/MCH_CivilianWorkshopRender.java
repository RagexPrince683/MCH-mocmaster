package mcheli.tank;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.aircraft.MCH_BaseVehicleInfo.PartWheel;
import net.minecraft.client.renderer.Tessellator;
import org.lwjgl.opengl.GL11;

/** Replacement faces on the stock wheels, drawn in the existing rotating wheel frame. */
@SideOnly(Side.CLIENT)
public final class MCH_CivilianWorkshopRender {
   private static final int SEGMENTS = 48;
   private static final double[] Y = new double[SEGMENTS + 1];
   private static final double[] Z = new double[SEGMENTS + 1];

   static {
      for(int i = 0; i <= SEGMENTS; i++) {
         double angle = 2.0D * Math.PI * i / SEGMENTS;
         Y[i] = Math.cos(angle);
         Z[i] = Math.sin(angle);
      }
   }

   public static void wheel(MCH_TankInfo info, PartWheel wheel, int parts) {
      int rims = MCH_CivilianWorkshop.Slot.RIMS.value(parts);
      int tires = MCH_CivilianWorkshop.Slot.TIRES.value(parts);
      if(rims == 0 && tires == 0) return;
      double side = Math.signum(wheel.pos.xCoord);
      double face = Math.abs(wheel.pos.xCoord) + info.workshopWheelFace;
      double radius = info.suspensionTireRadius;

      GL11.glPushMatrix();
      GL11.glPushAttrib(GL11.GL_CURRENT_BIT | GL11.GL_ENABLE_BIT);
      try {
         GL11.glTranslated(0, wheel.pos.yCoord, wheel.pos.zCoord);
         GL11.glScaled(side, 1, side);
         GL11.glDisable(GL11.GL_TEXTURE_2D);
         GL11.glDisable(GL11.GL_LIGHTING);
         Tessellator draw = Tessellator.instance;
         draw.startDrawingQuads();
         if(rims != 0) {
            int metal = rims == 1 ? 0xB8C3CC : 0x636D76;
            band(draw, face, radius * 0.03, radius * 0.66, 0x23282C, 1, 1);
            band(draw, face + 0.001, radius * 0.57, radius * 0.66, metal, 1, 1);
            band(draw, face + 0.002, radius * 0.14, radius * 0.60, metal,
                  rims == 1 ? 8 : 4, rims == 1 ? 2 : 1);
            band(draw, face + 0.003, 0, radius * 0.18, metal, 1, 1);
         }
         if(tires == 1) {
            band(draw, face, radius * 0.76, radius * 0.79, 0x505256, 1, 1);
            band(draw, face, radius * 0.87, radius * 0.89, 0x373A3E, 1, 1);
         } else if(tires == 2) {
            band(draw, face, radius * 0.79, radius * 0.97, 0x26292B, 1, 1);
            band(draw, face + 0.001, radius * 0.84, radius * 0.98, 0x4B4E50, 3, 2);
         }
         draw.draw();
      } finally {
         GL11.glPopAttrib();
         GL11.glPopMatrix();
      }
   }

   private static void band(Tessellator draw, double x, double inner, double outer, int color, int stride, int width) {
      draw.setColorOpaque_I(color);
      for(int i = 0; i < SEGMENTS; i += stride) {
         int end = i + width;
         draw.addVertex(x, inner * Y[i], inner * Z[i]);
         draw.addVertex(x, outer * Y[i], outer * Z[i]);
         draw.addVertex(x, outer * Y[end], outer * Z[end]);
         draw.addVertex(x, inner * Y[end], inner * Z[end]);
      }
   }

   private MCH_CivilianWorkshopRender() {}
}
