package com.circulation.prototype_eng.client.gui;

import ae2.client.gui.AEBaseGui;
import ae2.client.gui.style.Blitter;
import com.circulation.prototype_eng.integration.bloodmagic.ContainerLifeEssenceHatch;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

public final class GuiLifeEssenceHatch extends AEBaseGui<ContainerLifeEssenceHatch> {
    private static final ResourceLocation BACKGROUND = GuiAtlas.texture("gui_life_essence_hatch");
    private final Blitter orb = Blitter.texture(new ResourceLocation("bloodmagic", "textures/items/archmagebloodorb.png"), 32, 32)
        .blending(true).opacity(.5f);

    public GuiLifeEssenceHatch(ContainerLifeEssenceHatch container, InventoryPlayer player) {
        super(container, player);
        xSize = 176;
        ySize = 168;
    }

    @Override
    public void drawBG(int x, int y, int mouseX, int mouseY, float partialTicks) {
        GuiAtlas.draw(BACKGROUND, x, y, 0, 0, xSize, ySize, 256, 256);
        if (container.orbSlot().getHasStack()) return;
        boolean blending = GL11.glIsEnabled(GL11.GL_BLEND);
        int sourceRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        int destinationRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int sourceAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        int destinationAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        try {
            orb.dest(x + container.orbSlot().xPos, y + container.orbSlot().yPos, 16, 16).blit();
        } finally {
            GlStateManager.tryBlendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
            if (!blending) GlStateManager.disableBlend();
            GlStateManager.color(1, 1, 1, 1);
            mc.getTextureManager().bindTexture(BACKGROUND);
        }
    }

    @Override
    public void drawFG(int x, int y, int mouseX, int mouseY) {
        GuiLabel.drawCentered(fontRenderer, I18n.format(ContainerLifeEssenceHatch.TITLE_KEY), 8, 8, 160, 10, 0x404040, false);
        String amount = container.capacity > 0
            ? I18n.format("chat.prototype_eng.blood_magic.lp", GuiNumbers.grouped(container.lifeEssence), GuiNumbers.grouped(container.capacity))
            : I18n.format("gui.prototype_eng.blood_magic.no_network");
        GuiLabel.drawCentered(fontRenderer, amount, 8, 62, 160, 10, 0x404040, false);
    }
}
