package com.circulation.prototype_eng.client.preview;

import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.client.structure.ClientStructureCatalog;
import com.circulation.prototype_eng.api.client.structure.StructurePreviews;
import com.circulation.prototype_eng.api.client.structure.StructureProjectionOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.WorldVertexBufferUploader;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.nio.FloatBuffer;
import java.util.List;

/**
 * Client-side outline, ghost box and textured block model projection.
 */
public final class WorldProjectionManager implements AutoCloseable {
    private final Thread owner = Thread.currentThread();
    private final StructurePreviews previews;
    private final StructureProjectionState state;
    private final PreviewBlockModels blockModels;
    private final AutoCloseable catalogSubscription;
    private final AutoCloseable closeSubscription;
    private final BufferBuilder buffer = new BufferBuilder(1 << 16);
    private final WorldVertexBufferUploader uploader = new WorldVertexBufferUploader();
    private final FloatBuffer colorBuffer = BufferUtils.createFloatBuffer(4);
    private boolean closed;
    private boolean projectionActive;

    public WorldProjectionManager(StructurePreviews previews, ClientStructureCatalog catalog) {
        this.previews = previews;
        state = new StructureProjectionState(previews);
        blockModels = new PreviewBlockModels(previews);
        catalogSubscription = catalog.onInvalidated(blockModels::invalidate);
        closeSubscription = previews.onClosed(this::close);
    }

    private static Color color(StructureProjectionState.Sample sample, boolean outline, StructureProjectionOptions.Style style) {
        if (outline && style == StructureProjectionOptions.Style.BOX_AND_OUTLINE)
            return sample.status() == StructureProjectionState.Status.UNLOADED
                ? Color.UNLOADED_OUTLINE : Color.OUTLINE;
        if (!outline && sample.status() != StructureProjectionState.Status.UNLOADED)
            return sample.cell().display() == null ? Color.UNKNOWN_FILL : Color.FILL;
        return switch (sample.status()) {
            case DISPLAY_MATCH -> Color.MATCH;
            case MISSING, DIFFERENT -> Color.MISMATCH;
            case UNLOADED -> Color.UNLOADED;
            case UNKNOWN -> Color.UNKNOWN;
        };
    }

    private void requireOwner() {
        if (Thread.currentThread() != owner)
            throw new IllegalStateException("Projection renderer requires its client owner thread");
    }

    public void invalidateResources() {
        requireOwner();
        if (!closed) blockModels.invalidate();
    }

    @Override
    public void close() {
        requireOwner();
        if (closed) return;
        closed = true;
        Throwable failure = null;
        try {
            state.clear();
        } catch (RuntimeException | Error caught) {
            failure = caught;
        }
        try {
            MinecraftForge.EVENT_BUS.unregister(this);
        } catch (RuntimeException | Error caught) {
            failure = PreviewBlockModelCache.merge(failure, caught);
        }
        try {
            blockModels.close();
        } catch (RuntimeException | Error caught) {
            failure = PreviewBlockModelCache.merge(failure, caught);
        }
        try {
            catalogSubscription.close();
        } catch (Exception caught) {
            failure = PreviewBlockModelCache.merge(failure, new IllegalStateException(caught));
        } catch (Error caught) {
            failure = PreviewBlockModelCache.merge(failure, caught);
        }
        try {
            closeSubscription.close();
        } catch (Exception caught) {
            failure = PreviewBlockModelCache.merge(failure, new IllegalStateException(caught));
        } catch (Error caught) {
            failure = PreviewBlockModelCache.merge(failure, caught);
        }
        PreviewBlockModelCache.rethrow(failure);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (previews.closed()) {
            close();
            return;
        }
        var world = Minecraft.getMinecraft().world;
        try {
            if (previews.projection() == null) {
                clearProjectionResources();
                return;
            }
            projectionActive = true;
            state.tick(world, (model, cell, position) -> PreviewDisplayObservation.observe(world, model, cell, position));
            if (previews.projection() == null) clearProjectionResources();
        } catch (RuntimeException failure) {
            reportFailure(failure);
        }
    }

    private void clearProjectionResources() {
        if (!projectionActive) return;
        state.clear();
        projectionActive = false;
        blockModels.invalidate();
    }

    @SubscribeEvent
    public void render(RenderWorldLastEvent event) {
        if (previews.closed()) return;
        var minecraft = Minecraft.getMinecraft();
        var camera = minecraft.getRenderViewEntity();
        if (minecraft.world == null || camera == null) return;
        var intent = previews.projection();
        if (intent == null) {
            try {
                clearProjectionResources();
            } catch (RuntimeException failure) {
                reportFailure(failure);
            }
            return;
        }
        try {
            var samples = state.frame(minecraft.world);
            if (samples.isEmpty()) return;
            double x = camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * event.getPartialTicks();
            double y = camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * event.getPartialTicks();
            double z = camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * event.getPartialTicks();
            var options = intent.options();
            if (options.style() == StructureProjectionOptions.Style.BLOCK_MODEL) {
                var model = state.frameModel();
                if (model == null) return;
                var unknown = blockModels.render(model, samples, intent, x, y, z);
                if (!unknown.isEmpty() && !previews.closed() && previews.current(model) && previews.projection() == intent)
                    draw(unknown, StructureProjectionOptions.Style.BOX_OUTLINE, options.maxDistance(), x, y, z);
                return;
            }
            draw(samples, options.style(), options.maxDistance(), x, y, z);
        } catch (RuntimeException failure) {
            state.cancelFailedProjection(intent);
            reportFailure(failure);
        }
    }

    private void reportFailure(RuntimeException failure) {
        PrototypeEngineering.LOGGER.error("Cannot present structure projection", failure);
    }

    private void draw(List<StructureProjectionState.Sample> samples, StructureProjectionOptions.Style style, double maxDistance,
                      double cameraX, double cameraY, double cameraZ) {
        var before = RenderState.capture(colorBuffer);
        try {
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            GlStateManager.glLineWidth(2.0f);
            GlStateManager.depthMask(false);
            if (style != StructureProjectionOptions.Style.BOX_OUTLINE)
                batch(samples, style, maxDistance * maxDistance, cameraX, cameraY, cameraZ, false);
            if (style != StructureProjectionOptions.Style.TRANSLUCENT_BOX)
                batch(samples, style, maxDistance * maxDistance, cameraX, cameraY, cameraZ, true);
        } finally {
            before.restore();
        }
    }

    private void batch(List<StructureProjectionState.Sample> samples, StructureProjectionOptions.Style style, double maxDistanceSquared,
                       double cameraX, double cameraY, double cameraZ, boolean outline) {
        boolean building = false;
        try {
            buffer.begin(outline ? GL11.GL_LINES : GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            building = true;
            for (int index = 0; index < samples.size(); index++) {
                var sample = samples.get(index);
                var position = sample.position();
                double x = position.getX() - cameraX, y = position.getY() - cameraY, z = position.getZ() - cameraZ;
                double dx = x + 0.5, dy = y + 0.5, dz = z + 0.5;
                if (dx * dx + dy * dy + dz * dz > maxDistanceSquared) continue;
                var color = color(sample, outline, style);
                if (outline) PreviewBlockVertices.outline(buffer, x, y, z, .002, color.r, color.g, color.b, color.a);
                else ghost(x, y, z, color);
            }
            buffer.finishDrawing();
            building = false;
            uploader.draw(buffer);
        } finally {
            if (building) buffer.finishDrawing();
            buffer.reset();
        }
    }

    // Inset the faces to avoid fighting with real blocks.
    private void ghost(double x, double y, double z, Color c) {
        double a = x + 0.002, b = y + 0.002, d = z + 0.002;
        double e = x + 0.998, f = y + 0.998, g = z + 0.998;
        quad(a, b, d, e, b, d, e, b, g, a, b, g, c);
        quad(a, f, d, a, f, g, e, f, g, e, f, d, c);
        quad(a, b, d, a, f, d, e, f, d, e, b, d, c);
        quad(a, b, g, e, b, g, e, f, g, a, f, g, c);
        quad(a, b, d, a, b, g, a, f, g, a, f, d, c);
        quad(e, b, d, e, f, d, e, f, g, e, b, g, c);
    }

    private void quad(double x1, double y1, double z1, double x2, double y2, double z2,
                      double x3, double y3, double z3, double x4, double y4, double z4, Color color) {
        vertex(x1, y1, z1, color);
        vertex(x2, y2, z2, color);
        vertex(x3, y3, z3, color);
        vertex(x4, y4, z4, color);
    }

    private void vertex(double x, double y, double z, Color color) {
        buffer.pos(x, y, z).color(color.r, color.g, color.b, color.a).endVertex();
    }

    private record Color(float r, float g, float b, float a) {
        private static final Color OUTLINE = new Color(1.0f, 1.0f, 1.0f, 0.28f);
        private static final Color UNLOADED_OUTLINE = new Color(1.0f, 0.85f, 0.2f, 0.35f);
        private static final Color FILL = new Color(0.55f, 0.85f, 1.0f, 0.32f);
        private static final Color UNKNOWN_FILL = new Color(0.78f, 0.78f, 0.78f, 0.22f);
        private static final Color MATCH = new Color(0.2f, 1.0f, 0.2f, 0.2f);
        private static final Color MISMATCH = new Color(1.0f, 0.2f, 0.2f, 0.55f);
        private static final Color UNLOADED = new Color(1.0f, 0.85f, 0.2f, 0.25f);
        private static final Color UNKNOWN = new Color(0.7f, 0.7f, 0.7f, 0.25f);
    }

    /**
     * Restore every changed GL field through GlStateManager so its caches agree with native state.
     */
    private record RenderState(boolean texture, boolean lighting, boolean cull, boolean blend, boolean depthMask,
                               int srcRgb, int dstRgb, int srcAlpha, int dstAlpha, float lineWidth,
                               float r, float g, float b, float a) {
        static RenderState capture(FloatBuffer colors) {
            colors.clear();
            GL11.glGetFloat(GL11.GL_CURRENT_COLOR, colors);
            return new RenderState(GL11.glIsEnabled(GL11.GL_TEXTURE_2D), GL11.glIsEnabled(GL11.GL_LIGHTING),
                GL11.glIsEnabled(GL11.GL_CULL_FACE), GL11.glIsEnabled(GL11.GL_BLEND), GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
                GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
                GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA),
                GL11.glGetFloat(GL11.GL_LINE_WIDTH), colors.get(0), colors.get(1), colors.get(2), colors.get(3));
        }

        void restore() {
            if (texture) GlStateManager.enableTexture2D();
            else GlStateManager.disableTexture2D();
            if (lighting) GlStateManager.enableLighting();
            else GlStateManager.disableLighting();
            if (cull) GlStateManager.enableCull();
            else GlStateManager.disableCull();
            if (blend) GlStateManager.enableBlend();
            else GlStateManager.disableBlend();
            GlStateManager.depthMask(depthMask);
            GlStateManager.glLineWidth(lineWidth);
            GlStateManager.tryBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            GlStateManager.color(r, g, b, a);
        }
    }
}
