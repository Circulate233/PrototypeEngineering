package com.circulation.prototype_eng.integration.botania;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import vazkii.botania.client.core.handler.MiscellaneousIcons;
import vazkii.botania.client.core.helper.ShaderHelper;
import vazkii.botania.client.core.proxy.ClientProxy;

import java.nio.FloatBuffer;

final class ManaHatchRenderer extends TileEntitySpecialRenderer<ManaHatchTile> {
    private static final double SURFACE_BOTTOM = 4 / 16.0 + 1.0 / 1024;
    private static final double SURFACE_TOP = 12 / 16.0 - 1.0 / 1024;
    private final FloatBuffer color = BufferUtils.createFloatBuffer(4);

    private static int currentShader() {
        return OpenGlHelper.openGL21 ? GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM)
            : ARBShaderObjects.glGetHandleARB(ARBShaderObjects.GL_PROGRAM_OBJECT_ARB);
    }

    @Override
    public void render(@NotNull ManaHatchTile tile, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        int amount = tile.getCurrentMana();
        if (destroyStage >= 0 || amount <= 0 || !(tile.getBlockType() instanceof ManaHatchBlock block)) return;
        double fill = Math.min(1.0, (double) amount / tile.configuredCapacity());
        double height = y + SURFACE_BOTTOM + fill * (SURFACE_TOP - SURFACE_BOTTOM);
        double inset = block.manaSurfaceInset();
        var sprite = MiscellaneousIcons.INSTANCE.manaWater;
        drawSurface(sprite, x + inset, x + 1 - inset, z + inset, z + 1 - inset, height, alpha);
    }

    private void drawSurface(TextureAtlasSprite sprite, double minX, double maxX, double minZ, double maxZ, double y, float alpha) {
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean alphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        int srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        color.clear();
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, color);

        int shader = ShaderHelper.manaPool;
        boolean useShader = shader != 0 && ShaderHelper.useShaders();
        int previousShader = useShader ? currentShader() : 0;
        int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            GlStateManager.disableAlpha();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager.color(1, 1, 1, alpha);
            if (useShader) ShaderHelper.useShader(shader);

            var tessellator = Tessellator.getInstance();
            var vertices = tessellator.getBuffer();
            vertices.begin(GL11.GL_QUADS, ClientProxy.POSITION_TEX_LMAP);
            vertices.pos(minX, y, minZ).tex(sprite.getMinU(), sprite.getMinV()).lightmap(240, 240).endVertex();
            vertices.pos(minX, y, maxZ).tex(sprite.getMinU(), sprite.getMaxV()).lightmap(240, 240).endVertex();
            vertices.pos(maxX, y, maxZ).tex(sprite.getMaxU(), sprite.getMaxV()).lightmap(240, 240).endVertex();
            vertices.pos(maxX, y, minZ).tex(sprite.getMaxU(), sprite.getMinV()).lightmap(240, 240).endVertex();
            tessellator.draw();
        } finally {
            if (useShader) OpenGlHelper.glUseProgram(previousShader);
            GlStateManager.color(color.get(0), color.get(1), color.get(2), color.get(3));
            GlStateManager.tryBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (!blend) GlStateManager.disableBlend();
            if (alphaTest) GlStateManager.enableAlpha();
            if (cull) GlStateManager.enableCull();
            if (lighting) GlStateManager.enableLighting();
            GlStateManager.bindTexture(previousTexture);
            GlStateManager.setActiveTexture(activeTexture);
        }
    }
}
