package mcheli.aircraft;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.init.Blocks;
import net.minecraft.util.IIcon;
import org.lwjgl.opengl.GL11;

/** Draws the same hull-local panel volumes used by the installed attachment. */
@SideOnly(Side.CLIENT)
public final class MCH_MilitaryAttachmentRender {
   public static void render(MCH_MilitaryAttachment attachment) {
      if(attachment == null || attachment.boxes.isEmpty()) return;
      GL11.glPushAttrib(GL11.GL_TEXTURE_BIT | GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
      try {
         Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
         GL11.glEnable(GL11.GL_TEXTURE_2D);
         GL11.glDisable(GL11.GL_LIGHTING);
         RenderBlocks renderer = new RenderBlocks();
         // Use the steel block atlas and face shading to distinguish the removable panels.
         IIcon icon = Blocks.iron_block.getIcon(1, 0);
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

   private MCH_MilitaryAttachmentRender() {}
}
