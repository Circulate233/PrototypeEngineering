package com.circulation.prototype_eng.integration.mekanism;

import ae2.api.client.AEKeyRenderHandler;
import ae2.api.client.AEKeyRendering;
import ae2.api.integrations.hei.IngredientConverter;
import ae2.api.integrations.hei.IngredientConverters;
import ae2.api.stacks.GenericStack;
import mekanism.api.gas.GasStack;
import mekanism.client.jei.MekanismJEI;
import mezz.jei.api.recipe.IIngredientType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;

import java.nio.FloatBuffer;

public final class MekanismClientIntegration {
    private MekanismClientIntegration() {
    }

    public static void registerRendering() {
        AEKeyRendering.register(GasKey.TYPE, GasKey.class, new GasRenderer());
    }

    public static void registerIngredients() {
        IngredientConverters.register(GasIngredientConverter.INSTANCE);
    }

    private enum GasIngredientConverter implements IngredientConverter<GasStack> {
        INSTANCE;

        @Override
        public IIngredientType<GasStack> getIngredientType() {
            return MekanismJEI.TYPE_GAS;
        }

        @Override
        public @Nullable GasStack getIngredientFromStack(GenericStack stack) {
            return stack != null && stack.what() instanceof GasKey key ? key.stack(Math.max(1, stack.amount())) : null;
        }

        @Override
        public @Nullable GenericStack getStackFromIngredient(GasStack stack) {
            return GasKey.toGeneric(stack);
        }
    }

    private static final class GasRenderer implements AEKeyRenderHandler<GasKey> {
        private final FloatBuffer color = BufferUtils.createFloatBuffer(4);

        @Override
        public void drawInGui(Minecraft minecraft, int x, int y, GasKey key) {
            draw(minecraft, key, x, y, x + 16, y + 16, 0);
        }

        @Override
        public void drawOnBlockFace(GasKey key, float scale, int combinedLight, World world) {
            float half = scale / 2;
            draw(Minecraft.getMinecraft(), key, -half, -half, half, half, 0.0001);
        }

        @Override
        public ITextComponent getDisplayName(GasKey key) {
            return key.getDisplayName();
        }

        private void draw(Minecraft minecraft, GasKey key, float x0, float y0, float x1, float y1, double z) {
            var gas = key.gas();
            var sprite = gas.getSprite();
            if (sprite == null) sprite = minecraft.getTextureMapBlocks().getMissingSprite();
            int tint = gas.getTint();
            int r = tint >> 16 & 255, g = tint >> 8 & 255, b = tint & 255;
            float minU = sprite.getMinU(), maxU = sprite.getMaxU();
            float minV = sprite.getMinV(), maxV = sprite.getMaxV();
            color.clear();
            GlStateManager.getFloat(GL11.GL_CURRENT_COLOR, color);
            int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING), blend = GL11.glIsEnabled(GL11.GL_BLEND);
            boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
            int src = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), dst = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
            int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
            GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            boolean lightmap = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
            GlStateManager.disableTexture2D();
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            boolean texture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
            int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            try {
                GlStateManager.enableTexture2D();
                GlStateManager.disableLighting();
                GlStateManager.disableCull();
                GlStateManager.enableBlend();
                GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
                minecraft.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
                var tessellator = Tessellator.getInstance();
                var buffer = tessellator.getBuffer();
                buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
                buffer.pos(x0, y0, z).tex(minU, minV).color(r, g, b, 255).endVertex();
                buffer.pos(x0, y1, z).tex(minU, maxV).color(r, g, b, 255).endVertex();
                buffer.pos(x1, y1, z).tex(maxU, maxV).color(r, g, b, 255).endVertex();
                buffer.pos(x1, y0, z).tex(maxU, minV).color(r, g, b, 255).endVertex();
                tessellator.draw();
            } finally {
                GlStateManager.bindTexture(bound);
                if (!texture) GlStateManager.disableTexture2D();
                GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
                if (lightmap) GlStateManager.enableTexture2D();
                GlStateManager.setActiveTexture(active);
                if (lighting) GlStateManager.enableLighting();
                if (cull) GlStateManager.enableCull();
                if (!blend) GlStateManager.disableBlend();
                GlStateManager.tryBlendFuncSeparate(src, dst, srcAlpha, dstAlpha);
                GlStateManager.resetColor();
                GlStateManager.color(color.get(0), color.get(1), color.get(2), color.get(3));
            }
        }
    }
}
