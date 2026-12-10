package com.circulation.prototype_eng.client.gui;

import ae2.client.gui.AEBaseGui;
import com.circulation.prototype_eng.integration.astralsorcery.ContainerStarlightHatch;
import hellfirepvp.astralsorcery.client.util.RenderConstellation;
import hellfirepvp.astralsorcery.common.constellation.ConstellationRegistry;
import hellfirepvp.astralsorcery.common.constellation.IConstellation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.nio.FloatBuffer;

public final class GuiStarlightHatch extends AEBaseGui<ContainerStarlightHatch> {
    private static final ResourceLocation BACKGROUND = GuiAtlas.texture("gui_life_essence_hatch");
    private static final RenderConstellation.BrightnessFunction BRIGHTNESS = new RenderConstellation.BrightnessFunction() {
        @Override public float getBrightness() { return 1; }
    };
    private final FloatBuffer color = BufferUtils.createFloatBuffer(4);
    private String renderedName = "";
    private IConstellation renderedConstellation;

    public GuiStarlightHatch(ContainerStarlightHatch container, InventoryPlayer player) {
        super(container, player);
        xSize = 176;
        ySize = 168;
    }

    @Override
    public void drawBG(int x, int y, int mouseX, int mouseY, float partialTicks) {
        GuiAtlas.draw(BACKGROUND, x, y, 0, 0, xSize, ySize, 256, 256);
        if (!container.constellation.equals(renderedName)) {
            renderedName = container.constellation;
            renderedConstellation = ConstellationRegistry.getConstellationByName(renderedName);
        }
        drawStarlightPanel(x, y);
    }

    private void drawStarlightPanel(int x, int y) {
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        int srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        color.clear();
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, color);
        try {
            drawRect(x + 67, y + 17, x + 109, y + 59, 0xff383d53);
            drawRect(x + 68, y + 18, x + 108, y + 58, 0xff10142d);
            if (renderedConstellation != null) {
                GlStateManager.enableBlend();
                GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
                RenderConstellation.renderConstellationIntoGUI(renderedConstellation, x + 72, y + 22, 0, 32, 32, 0.45, BRIGHTNESS, true, false);
                GlStateManager.resetColor();
            }
            drawRect(x + 20, y + 63, x + 156, y + 68, 0xff4c5060);
            int filled = container.capacity <= 0 ? 0 : (int) (136 * container.starlight / container.capacity);
            drawRect(x + 20, y + 63, x + 20 + filled, y + 68, 0xff89adff);
        } finally {
            GlStateManager.resetColor();
            GlStateManager.color(color.get(0), color.get(1), color.get(2), color.get(3));
            GlStateManager.bindTexture(texture);
            GlStateManager.tryBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (blend) GlStateManager.enableBlend();
            else GlStateManager.disableBlend();
        }
    }

    @Override
    public void drawFG(int x, int y, int mouseX, int mouseY) {
        GuiLabel.drawCentered(fontRenderer, I18n.format(container.titleKey()), 8, 6, 160, 10, 0x404040, false);
        GuiLabel.drawCentered(fontRenderer, I18n.format("gui.prototype_eng.starlight.amount",
            GuiNumbers.grouped(container.starlight), GuiNumbers.grouped(container.capacity)), 8, 70, 160, 10, 0x404040, false);
        if (renderedConstellation != null && mouseX >= 67 && mouseX < 109 && mouseY >= 17 && mouseY < 59)
            drawHoveringText(I18n.format(renderedName), mouseX, mouseY);
    }
}
