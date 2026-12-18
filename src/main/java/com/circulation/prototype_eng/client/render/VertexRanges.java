package com.circulation.prototype_eng.client.render;

import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL14;

import java.nio.IntBuffer;

/** Retains submission order, including for back-to-front translucent meshes. */
public final class VertexRanges {
    private IntBuffer starts = BufferUtils.createIntBuffer(16);
    private IntBuffer counts = BufferUtils.createIntBuffer(16);

    public void add(int first, int count) {
        int last = starts.position() - 1;
        if (last >= 0 && starts.get(last) + counts.get(last) == first) {
            counts.put(last, counts.get(last) + count);
            return;
        }
        if (!starts.hasRemaining()) {
            starts = BufferUtils.createIntBuffer(starts.capacity() * 2).put(starts.flip());
            counts = BufferUtils.createIntBuffer(counts.capacity() * 2).put(counts.flip());
        }
        starts.put(first);
        counts.put(count);
    }

    public boolean empty() {
        return starts.position() == 0;
    }

    public int draw(int mode, boolean multiDraw) {
        try {
            int size = starts.position();
            if (size > 1 && multiDraw) {
                GL14.glMultiDrawArrays(mode, starts.flip(), counts.flip());
                return 1;
            }
            for (int i = 0; i < size; i++) GlStateManager.glDrawArrays(mode, starts.get(i), counts.get(i));
            return size;
        } finally {
            clear();
        }
    }

    public void clear() {
        starts.clear();
        counts.clear();
    }
}
