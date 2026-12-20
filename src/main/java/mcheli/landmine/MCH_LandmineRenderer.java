package mcheli.landmine;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.EnumMap;
import java.util.Map;
import mcheli.MCH_ModelManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public final class MCH_LandmineRenderer extends TileEntitySpecialRenderer {
    private static final Map<MCH_LandmineType, ResourceLocation> TEXTURES = new EnumMap<>(MCH_LandmineType.class);

    static {
        for (MCH_LandmineType type : MCH_LandmineType.values())
            TEXTURES.put(type, new ResourceLocation("mcheli", "textures/blocks/mines/" + type.registryName + ".png"));
    }

    public static void register() {
        ClientRegistry.bindTileEntitySpecialRenderer(MCH_TileLandmine.class, new MCH_LandmineRenderer());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityFallingLandmine.class, new FallingRenderer());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityNavalMine.class, new NavalRenderer());
    }

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (tile.getBlockType() instanceof MCH_BlockLandmine)
            render(((MCH_BlockLandmine) tile.getBlockType()).type, x + .5, y, z + .5);
    }

    private static void render(MCH_LandmineType type, double x, double y, double z) {
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_CURRENT_BIT | GL11.GL_ENABLE_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glTranslated(x, y, z);
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glEnable(GL11.GL_CULL_FACE);
            Minecraft.getMinecraft().getTextureManager().bindTexture(TEXTURES.get(type));
            MCH_ModelManager.load("mines", type.registryName).renderAll();
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }

    private static final class FallingRenderer extends Render {
        @Override
        public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
            MCH_BlockLandmine mine = ((MCH_EntityFallingLandmine) entity).getMine();
            if (mine != null) render(mine.type, x, y, z);
        }

        @Override
        protected ResourceLocation getEntityTexture(Entity entity) {
            MCH_BlockLandmine mine = ((MCH_EntityFallingLandmine) entity).getMine();
            return mine == null ? null : TEXTURES.get(mine.type);
        }
    }

    private static final class NavalRenderer extends Render {
        @Override
        public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
            render(((MCH_EntityNavalMine) entity).getModelType(), x, y, z);
        }

        @Override
        protected ResourceLocation getEntityTexture(Entity entity) {
            return TEXTURES.get(((MCH_EntityNavalMine) entity).getModelType());
        }
    }
}
