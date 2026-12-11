package com.circulation.prototype_eng.integration.botania;

import com.circulation.prototype_eng.Tags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.animation.FastTESR;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.jetbrains.annotations.NotNull;

public final class ManaHatchRenderer extends FastTESR<ManaHatchTile> {
    private static final ResourceLocation TOP_TEXTURE = new ResourceLocation(Tags.MOD_ID, "blocks/mana_hatch/mana_fluid_top");
    private static final ResourceLocation SIDE_TEXTURE = new ResourceLocation(Tags.MOD_ID, "blocks/mana_hatch/mana_fluid_side");
    private static final double CLEARANCE = 1.0 / 1024;
    private static final double BOTTOM = 4 / 16.0 + CLEARANCE;
    private static final double TOP = 12 / 16.0 - CLEARANCE;

    private TextureAtlasSprite topSprite;
    private TextureAtlasSprite sideSprite;

    @SubscribeEvent
    public void stitchTextures(TextureStitchEvent.Pre event) {
        var atlas = event.getMap();
        if (atlas != Minecraft.getMinecraft().getTextureMapBlocks()) return;
        topSprite = atlas.registerSprite(TOP_TEXTURE);
        sideSprite = atlas.registerSprite(SIDE_TEXTURE);
    }

    @Override
    public void renderTileEntityFast(@NotNull ManaHatchTile tile, double x, double y, double z, float partialTicks,
                                     int destroyStage, float alpha, @NotNull BufferBuilder vertices) {
        if (destroyStage >= 0) return;
        int amount = tile.getCurrentMana();
        if (amount <= 0 || !(tile.getBlockType() instanceof ManaHatchBlock block)) return;

        double fill = Math.min(1, (double) amount / tile.configuredCapacity());
        drawVolume(vertices, topSprite, sideSprite, x, y, z, block.manaSurfaceInset(), fill, alpha);
    }

    static void drawVolume(BufferBuilder vertices, TextureAtlasSprite topSprite, TextureAtlasSprite sideSprite,
                           double x, double y, double z, double inset, double fill, float alpha) {
        double near = inset + CLEARANCE;
        double far = 1 - near;
        double minX = x + near, maxX = x + far;
        double minZ = z + near, maxZ = z + far;
        double height = BOTTOM + fill * (TOP - BOTTOM);
        double lowerY = y + BOTTOM;
        double upperY = y + height;

        float minU = topSprite.getInterpolatedU(near * 16);
        float maxU = topSprite.getInterpolatedU(far * 16);
        float minV = topSprite.getInterpolatedV(near * 16);
        float maxV = topSprite.getInterpolatedV(far * 16);
        vertex(vertices, minX, upperY, minZ, minU, minV, 1, alpha);
        vertex(vertices, minX, upperY, maxZ, minU, maxV, 1, alpha);
        vertex(vertices, maxX, upperY, maxZ, maxU, maxV, 1, alpha);
        vertex(vertices, maxX, upperY, minZ, maxU, minV, 1, alpha);

        float leftU = sideSprite.getInterpolatedU(near * 16);
        float rightU = sideSprite.getInterpolatedU(far * 16);
        float upperV = sideSprite.getInterpolatedV((1 - height) * 16);
        float lowerV = sideSprite.getInterpolatedV((1 - BOTTOM) * 16);
        side(vertices, maxX, minZ, minX, minZ, lowerY, upperY, leftU, rightU, upperV, lowerV, 0.8F, alpha);
        side(vertices, maxX, maxZ, maxX, minZ, lowerY, upperY, leftU, rightU, upperV, lowerV, 0.65F, alpha);
        side(vertices, minX, maxZ, maxX, maxZ, lowerY, upperY, leftU, rightU, upperV, lowerV, 0.8F, alpha);
        side(vertices, minX, minZ, minX, maxZ, lowerY, upperY, leftU, rightU, upperV, lowerV, 0.65F, alpha);
    }

    private static void side(BufferBuilder vertices, double leftX, double leftZ, double rightX, double rightZ,
                             double lowerY, double upperY, float leftU, float rightU, float upperV, float lowerV,
                             float shade, float alpha) {
        vertex(vertices, leftX, upperY, leftZ, leftU, upperV, shade, alpha);
        vertex(vertices, leftX, lowerY, leftZ, leftU, lowerV, shade, alpha);
        vertex(vertices, rightX, lowerY, rightZ, rightU, lowerV, shade, alpha);
        vertex(vertices, rightX, upperY, rightZ, rightU, upperV, shade, alpha);
    }

    private static void vertex(BufferBuilder vertices, double x, double y, double z, float u, float v, float shade, float alpha) {
        vertices.pos(x, y, z).color(shade, shade, shade, alpha).tex(u, v).lightmap(240, 240).endVertex();
    }
}
