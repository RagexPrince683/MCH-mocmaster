package mcheli.aircraft;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.IdentityHashMap;
import java.util.Map;
import mcheli.lod.MCH_VehicleLODRenderPass;
import mcheli.wrapper.modelloader.W_Face;
import mcheli.wrapper.modelloader.W_GroupObject;
import mcheli.wrapper.modelloader.W_TextureCoordinate;
import mcheli.wrapper.modelloader.W_Vertex;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.init.Blocks;
import net.minecraft.util.IIcon;
import org.lwjgl.opengl.GL11;

/** Draws the same hull-local panel volumes used by the installed attachment. */
@SideOnly(Side.CLIENT)
public final class MCH_MilitaryAttachmentRender {
   private static final int[] FACE_COLORS = {0x7E8168, 0x454939, 0x626651, 0x585D49};
   private static final RenderBlocks BLOCK_RENDERER = new RenderBlocks();
   private static final Map<MCH_MilitaryAttachment, W_GroupObject[]> LOD_MESHES = new IdentityHashMap<>();

   public static void render(MCH_MilitaryAttachment attachment) {
      render(attachment, 1.0F);
   }

   public static void render(MCH_MilitaryAttachment attachment, float alpha) {
      if(attachment == null || attachment.boxes.isEmpty()) return;
      GL11.glPushAttrib(GL11.GL_TEXTURE_BIT | GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
      try {
         Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
         GL11.glEnable(GL11.GL_TEXTURE_2D);
         GL11.glDisable(GL11.GL_LIGHTING);
         // Use the steel block atlas and face shading to distinguish the removable panels.
         IIcon icon = Blocks.iron_block.getIcon(1, 0);
         if(MCH_VehicleLODRenderPass.isActive()) {
            renderLOD(attachment, icon, alpha);
            return;
         }
         RenderBlocks renderer = BLOCK_RENDERER;
         Tessellator draw = Tessellator.instance;
         draw.startDrawingQuads();
         for(MCH_BoundingBox box : attachment.boxes) {
            double x = box.offsetX - box.width / 2, y = box.offsetY - box.height / 2, z = box.offsetZ - box.depth / 2;
            renderer.setRenderBounds(0, 0, 0, box.width, box.height, box.depth);
            draw.setColorOpaque_I(0x7E8168);
            renderer.renderFaceYPos(Blocks.iron_block, x, y, z, icon);
            draw.setColorOpaque_I(0x454939);
            renderer.renderFaceYNeg(Blocks.iron_block, x, y, z, icon);
            draw.setColorOpaque_I(0x626651);
            renderer.renderFaceZNeg(Blocks.iron_block, x, y, z, icon);
            renderer.renderFaceZPos(Blocks.iron_block, x, y, z, icon);
            draw.setColorOpaque_I(0x585D49);
            renderer.renderFaceXNeg(Blocks.iron_block, x, y, z, icon);
            renderer.renderFaceXPos(Blocks.iron_block, x, y, z, icon);
         }
         draw.draw();
      } finally {
         GL11.glPopAttrib();
      }
   }

   private static void renderLOD(MCH_MilitaryAttachment attachment, IIcon icon, float alpha) {
      // The late shader accepts retained model attributes rather than the block tessellator format.
      W_GroupObject[] groups = LOD_MESHES.computeIfAbsent(attachment, part -> buildMesh(part, icon));
      float oldX = OpenGlHelper.lastBrightnessX, oldY = OpenGlHelper.lastBrightnessY;
      OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
      try {
         for(int i = 0; i < groups.length; ++i) {
            int color = FACE_COLORS[i];
            GL11.glColor4f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, alpha);
            groups[i].renderOpaque();
         }
      } finally {
         OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, oldX, oldY);
      }
   }

   private static W_GroupObject[] buildMesh(MCH_MilitaryAttachment attachment, IIcon icon) {
      W_GroupObject[] groups = new W_GroupObject[FACE_COLORS.length];
      for(int i = 0; i < groups.length; ++i) groups[i] = new W_GroupObject("attachment", GL11.GL_TRIANGLES);
      for(MCH_BoundingBox box : attachment.boxes) {
         float x0 = (float)(box.offsetX - box.width / 2), y0 = (float)(box.offsetY - box.height / 2),
               z0 = (float)(box.offsetZ - box.depth / 2);
         float x1 = x0 + box.width, y1 = y0 + box.height, z1 = z0 + box.depth;
         W_Vertex a = new W_Vertex(x0,y0,z0), b = new W_Vertex(x1,y0,z0);
         W_Vertex c = new W_Vertex(x1,y0,z1), d = new W_Vertex(x0,y0,z1);
         W_Vertex e = new W_Vertex(x0,y1,z0), f = new W_Vertex(x1,y1,z0);
         W_Vertex g = new W_Vertex(x1,y1,z1), h = new W_Vertex(x0,y1,z1);
         addFace(groups[0], icon, box.width, box.depth, h, g, f, e);
         addFace(groups[1], icon, box.width, box.depth, a, b, c, d);
         addFace(groups[2], icon, box.width, box.height, f, b, a, e);
         addFace(groups[2], icon, box.width, box.height, h, d, c, g);
         addFace(groups[3], icon, box.depth, box.height, e, a, d, h);
         addFace(groups[3], icon, box.depth, box.height, g, c, b, f);
      }
      for(W_GroupObject group : groups) group.finalizeGeometry();
      return groups;
   }

   @SuppressWarnings("unchecked")
   private static void addFace(W_GroupObject group, IIcon icon, float width, float height,
         W_Vertex a, W_Vertex b, W_Vertex c, W_Vertex d) {
      float u0 = icon.getMinU(), u1 = (float)icon.getInterpolatedU(Math.min(width, 1) * 16);
      float v0 = icon.getMinV(), v1 = (float)icon.getInterpolatedV(Math.min(height, 1) * 16);
      W_TextureCoordinate ta = new W_TextureCoordinate(u0,v0), tb = new W_TextureCoordinate(u1,v0);
      W_TextureCoordinate tc = new W_TextureCoordinate(u1,v1), td = new W_TextureCoordinate(u0,v1);
      W_Face first = new W_Face();
      first.vertices = new W_Vertex[]{a,b,c};
      first.textureCoordinates = new W_TextureCoordinate[]{ta,tb,tc};
      group.faces.add(first);
      W_Face second = new W_Face();
      second.vertices = new W_Vertex[]{a,c,d};
      second.textureCoordinates = new W_TextureCoordinate[]{ta,tc,td};
      group.faces.add(second);
   }

   public static void invalidate(MCH_BaseVehicleInfo info) {
      for(MCH_MilitaryAttachment attachment : info.workshopAttachments) {
         W_GroupObject[] groups = LOD_MESHES.remove(attachment);
         if(groups != null) for(W_GroupObject group : groups) group.releaseVbo();
      }
   }

   public static void clear() {
      for(W_GroupObject[] groups : LOD_MESHES.values()) for(W_GroupObject group : groups) group.releaseVbo();
      LOD_MESHES.clear();
   }

   private MCH_MilitaryAttachmentRender() {}
}
