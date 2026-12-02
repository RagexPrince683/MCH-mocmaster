package mcheli.gui;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.OpenGlHelper;
import org.lwjgl.opengl.GL11;

/** A vanilla button with a label that can wrap within its actual clickable bounds. */
public class MCH_WrappedButton extends GuiButton {
    public MCH_WrappedButton(int id, int x, int y, int width, int height, String text) {
        super(id, x, y, width, height, text);
    }

    public static int heightFor(FontRenderer font, String text, int width) {
        return Math.max(20, font.listFormattedStringToWidth(text, Math.max(1, width - 10)).size()
                * font.FONT_HEIGHT + 6);
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        if (!visible) return;
        field_146123_n = mouseX >= xPosition && mouseX < xPosition + width
                && mouseY >= yPosition && mouseY < yPosition + height;
        mc.getTextureManager().bindTexture(buttonTextures);
        GL11.glColor4f(1F, 1F, 1F, 1F);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        int textureY = 46 + getHoverState(field_146123_n) * 20;
        drawStrip(yPosition, textureY, 4, 4);
        drawStrip(yPosition + 4, textureY + 4, 12, height - 8);
        drawStrip(yPosition + height - 4, textureY + 16, 4, 4);
        int color = !enabled ? 0xA0A0A0 : field_146123_n ? 0xFFFFA0 : 0xE0E0E0;
        FontRenderer font = mc.fontRenderer;
        @SuppressWarnings("unchecked")
        List<String> lines = font.listFormattedStringToWidth(displayString, Math.max(1, width - 10));
        int y = yPosition + (height - lines.size() * font.FONT_HEIGHT) / 2 + 1;
        for (String line : lines) {
            drawCenteredString(font, line, xPosition + width / 2, y, color);
            y += font.FONT_HEIGHT;
        }
    }

    private void drawStrip(int y, int textureY, int sampleHeight, int renderedHeight) {
        func_152125_a(xPosition, y, 0, textureY, 4, sampleHeight, 4, renderedHeight, 256, 256);
        func_152125_a(xPosition + 4, y, 4, textureY, 192, sampleHeight, width - 8, renderedHeight, 256, 256);
        func_152125_a(xPosition + width - 4, y, 196, textureY, 4, sampleHeight, 4, renderedHeight, 256, 256);
    }
}
