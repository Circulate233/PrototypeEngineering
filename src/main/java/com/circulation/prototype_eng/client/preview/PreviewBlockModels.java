package com.circulation.prototype_eng.client.preview;

import com.circulation.prototype_eng.api.client.structure.StructurePreviewModel;
import com.circulation.prototype_eng.api.client.structure.StructurePreviews;
import com.circulation.prototype_eng.api.client.structure.StructureProjectionOptions;
import com.circulation.prototype_eng.client.render.VertexRanges;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.WorldVertexBufferUploader;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ARBVertexBufferObject;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GLContext;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Minecraft model callbacks and GL operations stay on the client thread.
 */
public final class PreviewBlockModels implements AutoCloseable {
    private final Thread owner = Thread.currentThread();
    private final StructurePreviews previews;
    private final PreviewBlockBufferPool buffers = new PreviewBlockBufferPool();
    private final PreviewBlockModelCache cache;
    private final PreviewSampleBlockModels sampleModels;
    private final WorldVertexBufferUploader uploader = new WorldVertexBufferUploader();
    private final FloatBuffer colors = BufferUtils.createFloatBuffer(4);
    private final Page[] pages = new Page[PreviewBlockModelCache.LAYERS];
    private final VertexRanges ranges = new VertexRanges();
    private StructurePreviewModel bakingModel;
    private PreviewBlockAccess sceneAccess;
    private Object sceneToken;
    private StructurePreviews.Projection sceneInput;
    private boolean closed;

    public PreviewBlockModels(StructurePreviews previews) {
        this.previews = previews;
        cache = new PreviewBlockModelCache(this::current, () -> new Baker(bakingModel), 8);
        sampleModels = new PreviewSampleBlockModels((model, cell) -> {
            var token = cache.epochToken();
            return new PreviewBlockQuadCursor(model, cell, () -> cache.currentEpoch(token) && current(model), sceneAccess);
        });
    }

    static boolean staticGeometry(StructureProjectionOptions options) {
        return !options.hideDisplayedMatches() && options.layer() == null;
    }

    private static double distance(BlockPos position, double x, double y, double z) {
        double dx = position.getX() + 0.5 - x, dy = position.getY() + 0.5 - y, dz = position.getZ() + 0.5 - z;
        return dx * dx + dy * dy + dz * dz;
    }

    private void requireOwner() {
        if (Thread.currentThread() != owner)
            throw new IllegalStateException("Block-model presentation requires its client owner thread");
    }

    private boolean current(StructurePreviewModel model) {
        return !closed && !previews.closed() && previews.current(model);
    }

    public void invalidate() {
        requireOwner();
        Throwable failure = null;
        try {
            cache.invalidate();
        } catch (RuntimeException | Error caught) {
            failure = caught;
        }
        try {
            sampleModels.invalidate();
        } catch (RuntimeException | Error caught) {
            failure = PreviewBlockModelCache.merge(failure, caught);
        }
        PreviewBlockModelCache.rethrow(failure);
    }

    /**
     * Static VBOs require unfiltered geometry. Other modes consume only the selected samples.
     */
    public List<StructureProjectionState.Sample> render(StructurePreviewModel model, List<StructureProjectionState.Sample> samples,
                                                        StructurePreviews.Projection intent, double x, double y, double z) {
        requireOwner();
        if (!current(model) || previews.projection() != intent) return List.of();
        var options = intent.options();
        PreviewBlockModelCache.Ready ready = null;
        boolean staticVbo = staticGeometry(options) && OpenGlHelper.useVbo();
        if (staticVbo) {
            bakingModel = model;
            try {
                ready = cache.advance(model, options.blockModelBuildVisitsPerFrame());
            } finally {
                bakingModel = null;
            }
        }
        if (!current(model) || previews.projection() != intent) return List.of();
        // A pending static cache never causes a second synchronous bake through the fallback path.
        if (staticVbo && ready == null) return samples;
        var boxes = new ObjectArrayList<StructureProjectionState.Sample>();
        var visible = ready == null ? new ObjectArrayList<StructureProjectionState.Sample>() : null;
        double maxDistanceSquared = options.maxDistance() * options.maxDistance();
        for (int index = 0; index < samples.size(); index++) {
            var sample = samples.get(index);
            if (!PreviewBlockStates.represented(sample.cell())) boxes.add(sample);
            else if (visible != null && distance(sample.position(), x, y, z) <= maxDistanceSquared) visible.add(sample);
        }
        if (visible != null && visible.isEmpty()) return boxes;
        var token = cache.epochToken();
        var before = State.capture(colors);
        Throwable failure = null;
        try {
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            GlStateManager.pushMatrix();
            try {
                GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
                GlStateManager.enableTexture2D();
                GlStateManager.disableLighting();
                GlStateManager.disableCull();
                GlStateManager.enableBlend();
                GlStateManager.enableDepth();
                GlStateManager.depthMask(false);
                GlStateManager.enableAlpha();
                GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
                GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
                GlStateManager.enablePolygonOffset();
                GlStateManager.doPolygonOffset(-1.0f, -10.0f);
                Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
                GlStateManager.color(1, 1, 1, 1);
                if (ready != null) drawChunks(ready, intent, x, y, z);
                else boxes.addAll(drawSamples(model, visible, intent, token, x, y, z, () -> previews.projection() == intent));
            } finally {
                GlStateManager.popMatrix();
            }
        } catch (RuntimeException | Error caught) {
            failure = caught;
        } finally {
            try {
                before.restore();
            } catch (RuntimeException | Error caught) {
                failure = PreviewBlockModelCache.merge(failure, caught);
            }
            if (failure != null) try {
                invalidate();
            } catch (RuntimeException | Error caught) {
                failure = PreviewBlockModelCache.merge(failure, caught);
            }
            PreviewBlockModelCache.rethrow(failure);
        }
        return boxes;
    }

    /** A pending mesh still needs the scene's loading outlines. */
    public boolean renderScene(StructurePreviewView view, PreviewBlockAccess access, double cameraX, double cameraY, double cameraZ) {
        requireOwner();
        var model = view.model();
        if (model == null || !access.ready() || !current(model)) return false;
        var previousLayer = sceneInput == null ? null : sceneInput.options().layer();
        boolean threeDimensional = view.threeDimensional;
        if (sceneToken != view.token() || (previousLayer == null) != threeDimensional
            || previousLayer != null && previousLayer.y() != view.layer || sceneAccess != access) {
            invalidate();
            sceneToken = view.token();
            sceneAccess = access;
            var options = new StructureProjectionOptions(StructureProjectionOptions.Style.BLOCK_MODEL, false,
                threeDimensional ? null : new StructurePreviewModel.Layer(view.layer), 2048, 0, 4096, Double.MAX_VALUE, 4096, 96, 128);
            sceneInput = new StructurePreviews.Projection(model.structureId(), model.settings(), BlockPos.ORIGIN, options);
        }
        var token = sceneToken;
        BooleanSupplier valid = () -> !closed && token == view.token() && access.current() && current(model);
        var intent = sceneInput;
        var options = intent.options();
        PreviewBlockModelCache.Ready ready = null;
        if (threeDimensional) {
            bakingModel = model;
            try {
                ready = cache.advance(model, options.blockModelBuildVisitsPerFrame());
            } finally {
                bakingModel = null;
            }
            if (ready == null) return false;
        }
        if (!valid.getAsBoolean()) return false;
        var before = State.capture(colors);
        Throwable failure = null;
        try {
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            GlStateManager.pushMatrix();
            try {
                GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
                GlStateManager.enableTexture2D();
                GlStateManager.disableLighting();
                GlStateManager.enableCull();
                GlStateManager.disableBlend();
                GlStateManager.enablePolygonOffset();
                GlStateManager.doPolygonOffset(-1, -10);
                GlStateManager.enableDepth();
                GlStateManager.depthMask(true);
                GlStateManager.enableAlpha();
                GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
                GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
                Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
                if (ready != null) drawChunks(ready, intent, cameraX, cameraY, cameraZ, valid);
                else {
                    var elements = view.sceneSamples(options.renderVisitsPerFrame());
                    var samples = new ObjectArrayList<StructureProjectionState.Sample>(elements.size());
                    for (int index = 0; index < elements.size(); index++) {
                        var cell = elements.get(index);
                        samples.add(new StructureProjectionState.Sample(cell, cell.position(), StructureProjectionState.Status.UNKNOWN));
                    }

                    drawSamples(model, samples, intent, cache.epochToken(), cameraX, cameraY, cameraZ, valid);
                }
            } finally {
                GlStateManager.popMatrix();
            }
        } catch (RuntimeException | Error caught) {
            failure = caught;
        } finally {
            try {
                before.restore();
            } catch (RuntimeException | Error caught) {
                failure = PreviewBlockModelCache.merge(failure, caught);
            }
            if (failure != null) try {
                invalidate();
            } catch (RuntimeException | Error caught) {
                failure = PreviewBlockModelCache.merge(failure, caught);
            }
            PreviewBlockModelCache.rethrow(failure);
        }
        return true;
    }

    private void drawChunks(PreviewBlockModelCache.Ready ready, StructurePreviews.Projection intent, double x, double y, double z) {
        drawChunks(ready, intent, x, y, z, () -> previews.projection() == intent);
    }

    private void drawChunks(PreviewBlockModelCache.Ready ready, StructurePreviews.Projection intent, double x, double y, double z, BooleanSupplier guard) {
        var options = intent.options();
        int visits = ready.chunks().size() <= options.blockModelRenderAllChunksIfUnder()
            ? ready.chunks().size() : options.blockModelChunkVisitsPerFrame();
        var selected = cache.select(ready, visits, intent.anchor(), x, y, z, options.maxDistance());
        if (sceneAccess == null)
            GlStateManager.translate(intent.anchor().getX() - x, intent.anchor().getY() - y, intent.anchor().getZ() - z);
        // Native client-array stack preserves the caller's pointers/enables/texture-coordinate units.
        GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
        int oldArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        try {
            if (sceneAccess != null) {
                GlStateManager.disableBlend();
                GlStateManager.depthMask(true);
            }
            GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
            GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
            boolean multiDraw = GLContext.getCapabilities().OpenGL14;
            for (int layer = 0; layer < 3; layer++) {
                if (!drawLayer(ready, selected, layer, multiDraw, guard)) return;
            }
            var translucent = PreviewBlockModelCache.translucentOrder(selected, intent.anchor(), x, y, z, ready.translucent);
            if (translucent.isEmpty()) return;
            if (sceneAccess != null) {
                GlStateManager.enableBlend();
                GlStateManager.depthMask(false);
            }
            drawLayer(ready, translucent, 3, multiDraw, guard);
        } finally {
            GL11.glPopClientAttrib();
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, oldArrayBuffer);
        }
    }

    private boolean drawLayer(PreviewBlockModelCache.Ready ready, List<PreviewBlockModelCache.ChunkMesh> chunks,
                              int layer, boolean multiDraw, BooleanSupplier guard) {
        Page page = null;
        try {
            for (int i = 0; i < chunks.size(); i++) {
                var mesh = chunks.get(i).layers[layer];
                if (mesh == null) continue;
                if (!cache.valid(ready) || !guard.getAsBoolean()) return false;
                if (mesh instanceof Vbo slice) {
                    if (page != slice.page) {
                        if (page != null) ranges.draw(GL11.GL_QUADS, multiDraw);
                        page = slice.page;
                        page.bind();
                    }
                    ranges.add(slice.first, slice.count);
                } else {
                    if (page != null) {
                        ranges.draw(GL11.GL_QUADS, multiDraw);
                        page = null;
                    }
                    mesh.draw();
                }
            }
            if (page != null) ranges.draw(GL11.GL_QUADS, multiDraw);
            return true;
        } finally {
            ranges.clear();
        }
    }

    private List<StructureProjectionState.Sample> drawSamples(StructurePreviewModel model, ObjectArrayList<StructureProjectionState.Sample> visible,
                                                              StructurePreviews.Projection intent, Object token, double x, double y, double z, BooleanSupplier guard) {
        BooleanSupplier valid = () -> cache.currentEpoch(token) && current(model) && guard.getAsBoolean();
        if (visible.size() > 1)
            visible.sort((left, right) -> Double.compare(distance(right.position(), x, y, z), distance(left.position(), x, y, z)));
        var buffer = buffers.borrow();
        boolean building = false;
        Throwable failure = null;
        List<StructureProjectionState.Sample> pending = List.of();
        try {
            if (sceneAccess == null)
                GlStateManager.translate(intent.anchor().getX() - x, intent.anchor().getY() - y, intent.anchor().getZ() - z);
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
            building = true;
            pending = sampleModels.present(model, visible, intent.options().blockModelBuildVisitsPerFrame(), valid,
                (data, offset, length) -> PreviewBlockVertices.append(buffer, data, offset, length));
            buffer.finishDrawing();
            building = false;
            if (valid.getAsBoolean()) {
                GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
                int oldArray = OpenGlHelper.vboSupported ? GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING) : 0;
                try {
                    if (OpenGlHelper.vboSupported) OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
                    uploader.draw(buffer);
                } finally {
                    GL11.glPopClientAttrib();
                    if (OpenGlHelper.vboSupported) OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, oldArray);
                }
            }
        } catch (RuntimeException | Error caught) {
            failure = caught;
        } finally {
            if (building) try {
                buffer.finishDrawing();
            } catch (RuntimeException | Error caught) {
                failure = PreviewBlockModelCache.merge(failure, caught);
            }
            try {
                buffers.recycle(buffer);
            } catch (RuntimeException | Error caught) {
                failure = PreviewBlockModelCache.merge(failure, caught);
            }
            PreviewBlockModelCache.rethrow(failure);
        }
        return pending;
    }

    @Override
    public void close() {
        requireOwner();
        if (closed) return;
        closed = true;
        Throwable failure = null;
        try {
            cache.close();
        } catch (RuntimeException | Error caught) {
            failure = caught;
        }
        try {
            sampleModels.invalidate();
        } catch (RuntimeException | Error caught) {
            failure = PreviewBlockModelCache.merge(failure, caught);
        }
        try {
            buffers.close();
        } catch (RuntimeException | Error caught) {
            failure = PreviewBlockModelCache.merge(failure, caught);
        }
        PreviewBlockModelCache.rethrow(failure);
    }

    private Vbo uploadSlice(int layer, BufferBuilder buffer) {
        int count = buffer.getVertexCount();
        var page = pages[layer];
        if (page == null || page.references == 0 || count > page.capacity - page.used) {
            int target = Math.min(1_048_576 / PreviewBlockVertices.STRIDE, count * 4);
            page = new Page(Math.max(count, target));
            pages[layer] = page;
        }
        var slice = new Vbo(page, page.used, count);
        try {
            page.append(buffer.getByteBuffer());
            page.used += count;
            return slice;
        } catch (RuntimeException | Error failure) {
            try {
                slice.close();
            } catch (RuntimeException | Error cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    private static final class Page {
        final int capacity;
        final boolean core = GLContext.getCapabilities().OpenGL15;
        final int id = OpenGlHelper.glGenBuffers();
        int used;
        int references;

        Page(int capacity) {
            this.capacity = capacity;
        }

        void append(ByteBuffer vertices) {
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, id);
            long bytes = (long) capacity * PreviewBlockVertices.STRIDE;
            long offset = (long) used * PreviewBlockVertices.STRIDE;
            if (core) {
                if (used == 0) GL15.glBufferData(OpenGlHelper.GL_ARRAY_BUFFER, bytes, OpenGlHelper.GL_STATIC_DRAW);
                GL15.glBufferSubData(OpenGlHelper.GL_ARRAY_BUFFER, offset, vertices);
            } else {
                if (used == 0) ARBVertexBufferObject.glBufferDataARB(OpenGlHelper.GL_ARRAY_BUFFER, bytes, OpenGlHelper.GL_STATIC_DRAW);
                ARBVertexBufferObject.glBufferSubDataARB(OpenGlHelper.GL_ARRAY_BUFFER, offset, vertices);
            }
        }

        void bind() {
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, id);
            GL11.glVertexPointer(3, GL11.GL_FLOAT, PreviewBlockVertices.STRIDE, 0L);
            GL11.glColorPointer(4, GL11.GL_UNSIGNED_BYTE, PreviewBlockVertices.STRIDE, 12L);
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glTexCoordPointer(2, GL11.GL_FLOAT, PreviewBlockVertices.STRIDE, 16L);
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glTexCoordPointer(2, GL11.GL_SHORT, PreviewBlockVertices.STRIDE, 24L);
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
        }
    }

    private static final class Vbo implements PreviewBlockModelCache.LayerMesh {
        private final Page page;
        private final int first;
        private final int count;
        private boolean closed;

        Vbo(Page page, int first, int count) {
            this.page = page;
            this.first = first;
            this.count = count;
            page.references++;
        }

        @Override
        public void draw() {
            page.bind();
            GlStateManager.glDrawArrays(GL11.GL_QUADS, first, count);
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            if (--page.references == 0) OpenGlHelper.glDeleteBuffers(page.id);
        }
    }

    /**
     * Changed server state restores through GlStateManager, including atlas bindings and both texture units.
     */
    public record State(boolean lighting, boolean cull, boolean blend, boolean depth, boolean depthMask, boolean alpha,
                        int alphaFunc, float alphaRef, int srcRgb, int dstRgb, int srcAlpha, int dstAlpha,
                        boolean polygonOffset, float factor, float units, int activeTexture, int matrixMode,
                        int atlasBinding, boolean atlasEnabled, int lightBinding, boolean lightEnabled,
                        float r, float g, float b, float a) {
        public static State capture(FloatBuffer colors) {
            colors.clear();
            GL11.glGetFloat(GL11.GL_CURRENT_COLOR, colors);
            int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            int atlas = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            boolean atlasEnabled = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
            GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            int light = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            boolean lightEnabled = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
            GlStateManager.setActiveTexture(active);
            return new State(GL11.glIsEnabled(GL11.GL_LIGHTING), GL11.glIsEnabled(GL11.GL_CULL_FACE), GL11.glIsEnabled(GL11.GL_BLEND),
                GL11.glIsEnabled(GL11.GL_DEPTH_TEST), GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK), GL11.glIsEnabled(GL11.GL_ALPHA_TEST),
                GL11.glGetInteger(GL11.GL_ALPHA_TEST_FUNC), GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF),
                GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
                GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA),
                GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL), GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_FACTOR), GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_UNITS),
                active, GL11.glGetInteger(GL11.GL_MATRIX_MODE), atlas, atlasEnabled, light, lightEnabled, colors.get(0), colors.get(1), colors.get(2), colors.get(3));
        }

        public void restore() {
            if (lighting) GlStateManager.enableLighting();
            else GlStateManager.disableLighting();
            if (cull) GlStateManager.enableCull();
            else GlStateManager.disableCull();
            if (blend) GlStateManager.enableBlend();
            else GlStateManager.disableBlend();
            if (depth) GlStateManager.enableDepth();
            else GlStateManager.disableDepth();
            GlStateManager.depthMask(depthMask);
            if (alpha) GlStateManager.enableAlpha();
            else GlStateManager.disableAlpha();
            GlStateManager.alphaFunc(alphaFunc, alphaRef);
            GlStateManager.tryBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (polygonOffset) GlStateManager.enablePolygonOffset();
            else GlStateManager.disablePolygonOffset();
            GlStateManager.doPolygonOffset(factor, units);
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GlStateManager.bindTexture(atlasBinding);
            if (atlasEnabled) GlStateManager.enableTexture2D();
            else GlStateManager.disableTexture2D();
            GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GlStateManager.bindTexture(lightBinding);
            if (lightEnabled) GlStateManager.enableTexture2D();
            else GlStateManager.disableTexture2D();
            GlStateManager.setActiveTexture(activeTexture);
            GlStateManager.matrixMode(matrixMode);
            // A VBO color array invalidates the native current color even when MC's cache still says white.
            GlStateManager.resetColor();
            GlStateManager.color(r, g, b, a);
        }
    }

    private final class CpuMesh implements PreviewBlockModelCache.LayerMesh {
        private int[] vertices;

        private CpuMesh(int[] vertices) {
            this.vertices = vertices;
        }

        @Override
        public void draw() {
            var buffer = buffers.borrow();
            try {
                OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
                buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
                buffer.addVertexData(vertices);
                buffer.finishDrawing();
                uploader.draw(buffer);
            } finally {
                buffers.recycle(buffer);
            }
        }

        @Override
        public void close() {
            vertices = null;
        }
    }

    private final class Baker implements PreviewBlockModelCache.ChunkBaker {
        private final StructurePreviewModel model;
        private final Object token;
        private final BufferBuilder[] layerBuffers = new BufferBuilder[4];
        private final PreviewBlockQuadCursor.QuadSink sink = this::append;
        private boolean released;
        private StructurePreviewModel.Cell activeCell;
        private PreviewBlockQuadCursor cursor;

        private Baker(StructurePreviewModel model) {
            this.model = model;
            token = cache.epochToken();
        }

        private boolean valid() {
            return !released && cache.currentEpoch(token) && current(model);
        }

        @Override
        public boolean appendStep(StructurePreviewModel.Cell cell) {
            requireOwner();
            if (!valid()) return false;
            if (activeCell != cell) {
                activeCell = cell;
                cursor = new PreviewBlockQuadCursor(model, cell, this::valid, sceneAccess);
            }
            boolean done = cursor.step(sink);
            if (done) {
                activeCell = null;
                cursor = null;
            }
            return done;
        }

        private void append(int layer, int[] data, int offset, int tint, @Nullable BlockPos translation) {
            if (!valid()) return;
            var buffer = layerBuffers[layer];
            if (buffer == null) {
                buffer = buffers.borrow();
                layerBuffers[layer] = buffer;
                buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
            }
            PreviewBlockVertices.append(buffer, data, offset, tint, ByteOrder.nativeOrder(), translation);
        }

        @Override
        public PreviewBlockModelCache.LayerMesh upload(int layer) {
            requireOwner();
            if (!valid()) return null;
            var buffer = layerBuffers[layer];
            layerBuffers[layer] = null;
            if (buffer == null) return null;
            PreviewBlockModelCache.LayerMesh created = null;
            Throwable failure = null;
            int oldArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
            try {
                buffer.finishDrawing();
                if (buffer.getVertexCount() > 0 && valid()) {
                    if (OpenGlHelper.useVbo()) {
                        created = uploadSlice(layer, buffer);
                    } else {
                        int[] data = new int[buffer.getVertexCount() * 7];
                        buffer.getByteBuffer().duplicate().order(ByteOrder.nativeOrder()).asIntBuffer().get(data);
                        created = new CpuMesh(data);
                    }
                    if (!valid()) {
                        var obsolete = created;
                        created = null;
                        obsolete.close();
                    }
                }
            } catch (RuntimeException | Error caught) {
                failure = caught;
            }
            try {
                OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, oldArrayBuffer);
            } catch (RuntimeException | Error caught) {
                failure = PreviewBlockModelCache.merge(failure, caught);
            }
            try {
                buffers.recycle(buffer);
            } catch (RuntimeException | Error caught) {
                failure = PreviewBlockModelCache.merge(failure, caught);
            }
            if (failure != null && created != null) {
                try {
                    created.close();
                } catch (RuntimeException | Error caught) {
                    failure = PreviewBlockModelCache.merge(failure, caught);
                }
            }
            PreviewBlockModelCache.rethrow(failure);
            return created;
        }

        @Override
        public void close() {
            requireOwner();
            if (released) return;
            released = true;
            activeCell = null;
            cursor = null;
            Throwable failure = null;
            for (int layer = 0; layer < PreviewBlockModelCache.LAYERS; layer++) {
                var buffer = layerBuffers[layer];
                layerBuffers[layer] = null;
                if (buffer != null) {
                    try {
                        buffer.finishDrawing();
                    } catch (RuntimeException | Error caught) {
                        failure = PreviewBlockModelCache.merge(failure, caught);
                    }
                    try {
                        buffers.recycle(buffer);
                    } catch (RuntimeException | Error caught) {
                        failure = PreviewBlockModelCache.merge(failure, caught);
                    }
                }
            }
            PreviewBlockModelCache.rethrow(failure);
        }
    }
}
