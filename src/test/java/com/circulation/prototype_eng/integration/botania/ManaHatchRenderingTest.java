package com.circulation.prototype_eng.integration.botania;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManaHatchRenderingTest {
    @Test
    void risingManaMovesSurfaceAndTopOfEveryWallAndLeavesBottomTexelsAnchored() {
        var top = new SampleSprite("top");
        var side = new SampleSprite("side");
        var low = volume(top, side, 0.25);
        var high = volume(top, side, 0.75);
        int stride = DefaultVertexFormats.BLOCK.getIntegerSize();
        int uv = DefaultVertexFormats.BLOCK.getUvOffsetById(0) / Integer.BYTES;
        assertEquals(low.length, high.length);
        assertEquals(5 * 4 * stride, low.length);

        for (int offset = 0; offset < low.length; offset += stride) {
            assertEquals(low[offset], high[offset]);
            assertEquals(low[offset + 2], high[offset + 2]);
            assertEquals(low[offset + uv], high[offset + uv]);
            boolean moves = low[offset + 1] == low[1];
            if (moves) assertTrue(Float.intBitsToFloat(high[offset + 1]) > Float.intBitsToFloat(low[offset + 1]));
            else assertEquals(low[offset + 1], high[offset + 1]);
            if (moves && offset >= 4 * stride)
                assertTrue(Float.intBitsToFloat(high[offset + uv + 1]) < Float.intBitsToFloat(low[offset + uv + 1]));
            else assertEquals(low[offset + uv + 1], high[offset + uv + 1]);
        }
    }

    private static int[] volume(TextureAtlasSprite top, TextureAtlasSprite side, double fill) {
        var vertices = new BufferBuilder(512);
        vertices.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
        ManaHatchRenderer.drawVolume(vertices, top, side, 0, 0, 0, 0.25, fill, 1);
        return vertices.getVertexState().getRawBuffer();
    }

    private static final class SampleSprite extends TextureAtlasSprite {
        SampleSprite(String name) {
            super(name);
            setIconWidth(16);
            setIconHeight(16);
            initSprite(32, 32, 0, 0, false);
        }
    }
}
