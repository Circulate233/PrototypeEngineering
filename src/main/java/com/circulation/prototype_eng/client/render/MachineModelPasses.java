package com.circulation.prototype_eng.client.render;

import com.circulation.prototype_eng.api.client.render.MachineRenderPass;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * One concrete pass pipeline shared by the native runtime and the preview's original camera matrices.
 */
public final class MachineModelPasses {
    private static final Runnable NO_REVOKE = () -> {
    };

    private MachineModelPasses() {
    }

    /**
     * Callers retain and finally close input leases; a deferred native Bloom phase takes its own forks.
     */
    public static void draw(ModelBuildCache cache, List<Entry> entries, Vec3d camera, boolean worldBloom) {
        draw(cache, entries, camera, camera, worldBloom, new Workspace(), NO_REVOKE);
    }

    /**
     * Preview matrices already place the camera, but transparent sorting still needs its model-space eye.
     */
    public static void draw(ModelBuildCache cache, List<Entry> entries, Vec3d translationCamera, Vec3d sortingCamera, boolean worldBloom) {
        draw(cache, entries, translationCamera, sortingCamera, worldBloom, new Workspace(), NO_REVOKE);
    }

    /**
     * Runtime callers capture their actual state/owner scope for a deferred native failure.
     */
    public static void draw(ModelBuildCache cache, List<Entry> entries, Vec3d translationCamera, Vec3d sortingCamera, boolean worldBloom, Runnable revoke) {
        draw(cache, entries, translationCamera, sortingCamera, worldBloom, new Workspace(), revoke);
    }

    public static void draw(ModelBuildCache cache, List<Entry> entries, Vec3d translationCamera, Vec3d sortingCamera, boolean worldBloom,
                            Workspace workspace, Runnable revoke) {
        draw(cache, entries, translationCamera, sortingCamera, worldBloom, workspace, revoke, null);
    }

    static void draw(ModelBuildCache cache, List<Entry> entries, Vec3d translationCamera, Vec3d sortingCamera, boolean worldBloom,
                     Workspace workspace, Runnable revoke, @Nullable ICamera frustum) {
        GlStateManager.pushMatrix();
        Throwable failure = null;
        try {
            GlStateManager.translate(-translationCamera.x, -translationCamera.y, -translationCamera.z);
            drawPass(cache, entries, sortingCamera, MachineRenderPass.DEFAULT, !worldBloom, workspace);
            drawPass(cache, entries, sortingCamera, MachineRenderPass.TRANSPARENT, !worldBloom, workspace);
            if (!worldBloom || !MachineModelBloom.submit(cache, entries, revoke, frustum, MachineModelBloom::requestNativeBloom))
                drawBloom(cache, entries, sortingCamera, workspace);
        } catch (RuntimeException | Error exception) {
            failure = exception;
        }
        try {
            GlStateManager.popMatrix();
        } catch (RuntimeException | Error cleanup) {
            failure = BuiltModelBuffers.append(failure, cleanup);
        } finally {
            workspace.clear();
        }
        BuiltModelBuffers.rethrow(failure);
    }

    public static void draw(ModelBuildCache cache, List<Entry> entries, Vec3d translationCamera, Vec3d sortingCamera,
                            boolean worldBloom, Workspace workspace) {
        draw(cache, entries, translationCamera, sortingCamera, worldBloom, workspace, NO_REVOKE);
    }

    public static void drawBloom(ModelBuildCache cache, List<Entry> entries, Vec3d camera, Workspace workspace) {
        drawPass(cache, entries, camera, MachineRenderPass.BLOOM, true, workspace);
        drawPass(cache, entries, camera, MachineRenderPass.BLOOM_TRANSPARENT, true, workspace);
    }

    static void drawPass(ModelBuildCache cache, List<Entry> entries, Vec3d camera, MachineRenderPass pass, boolean fullbright, Workspace workspace) {
        boolean transparent = pass == MachineRenderPass.TRANSPARENT || pass == MachineRenderPass.BLOOM_TRANSPARENT;
        try {
            if (workspace.collect(entries, camera, pass, fullbright) == 0) return;
            drawCollected(cache, pass, transparent, workspace);
        } finally {
            workspace.clear();
        }
    }

    private static void drawCollected(ModelBuildCache cache, MachineRenderPass pass, boolean transparent, Workspace workspace) {
        var uploader = cache.uploader();
        boolean arrays = false;
        float oldX = OpenGlHelper.lastBrightnessX, oldY = OpenGlHelper.lastBrightnessY;
        int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        int lightmapTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        int modelTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager.setActiveTexture(activeTexture);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        Throwable failure = null;
        try {
            GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, .01f);
            if (transparent) {
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                GL11.glDepthMask(false);
                GL11.glDepthFunc(GL11.GL_LEQUAL);
            }
            uploader.beginArrays();
            arrays = true;
            for (int i = 0; i < workspace.activeGroups; i++) {
                var group = workspace.groups.get(i);
                drawGroup(uploader, group.entries, pass, group.light(), workspace);
            }
        } catch (RuntimeException | Error exception) {
            failure = exception;
        }
        if (arrays) failure = uploader.endArrays(failure);
        try {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, oldX, oldY);
        } catch (RuntimeException | Error cleanup) {
            failure = BuiltModelBuffers.append(failure, cleanup);
        }
        try {
            // Raw attribute restoration does not update Minecraft's texture binding cache.
            GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GlStateManager.bindTexture(lightmapTexture);
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GlStateManager.bindTexture(modelTexture);
            GlStateManager.setActiveTexture(activeTexture);
        } catch (RuntimeException | Error cleanup) {
            failure = BuiltModelBuffers.append(failure, cleanup);
        }
        try {
            GL11.glPopAttrib();
            GlStateManager.resetColor();
        } catch (RuntimeException | Error cleanup) {
            failure = BuiltModelBuffers.append(failure, cleanup);
        }
        BuiltModelBuffers.rethrow(failure);
    }

    static List<Entry> selected(List<Entry> entries, Vec3d camera, MachineRenderPass pass) {
        var selected = new ObjectArrayList<Entry>();
        select(selected, entries, camera, pass);
        return selected;
    }

    private static void select(ObjectArrayList<Entry> selected, List<Entry> entries, Vec3d camera, MachineRenderPass pass) {
        selected.clear();
        for (int index = 0; index < entries.size(); index++) {
            var entry = entries.get(index);
            if (entry.lease.buffers().hasVertices(pass) && entry.current.getAsBoolean()) selected.add(entry);
        }
        if (selected.size() > 1 && (pass == MachineRenderPass.TRANSPARENT || pass == MachineRenderPass.BLOOM_TRANSPARENT))
            selected.sort(Comparator.comparingDouble((Entry entry) -> entry.center.squareDistanceTo(camera)).reversed());
    }

    private static void drawGroup(ReusableModelVboUploader uploader, List<Entry> entries, MachineRenderPass pass, int light, Workspace workspace) {
        var leases = workspace.leases;
        leases.clear();
        for (int index2 = 0; index2 < entries.size(); index2++) {
            var entry = entries.get(index2);
            if (entry.current.getAsBoolean()) leases.add(entry.lease);
        }
        if (leases.isEmpty()) return;
        var origin = leases.getFirst().buffers().origin();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 65535, light >>> 16);
        GlStateManager.pushMatrix();
        Throwable failure = null;
        try {
            GlStateManager.translate(origin.getX(), origin.getY(), origin.getZ());
            uploader.drawMultiple(leases, pass);
        } catch (RuntimeException | Error exception) {
            failure = exception;
        }
        try {
            GlStateManager.popMatrix();
        } catch (RuntimeException | Error cleanup) {
            failure = BuiltModelBuffers.append(failure, cleanup);
        } finally {
            leases.clear();
        }
        BuiltModelBuffers.rethrow(failure);
    }

    public record Entry(BuiltModelBuffers.Lease lease, Vec3d center, BooleanSupplier current, int combinedLight) {
        public Entry(BuiltModelBuffers.Lease lease, Vec3d center, BooleanSupplier current) {
            this(lease, center, current, 0xF000F0);
        }

        boolean hasVisibleBloom(@Nullable ICamera frustum) {
            var buffers = lease.buffers();
            if (!buffers.hasVertices(MachineRenderPass.BLOOM) && !buffers.hasVertices(MachineRenderPass.BLOOM_TRANSPARENT)) return false;
            var bounds = buffers.bloomBounds();
            return (frustum == null || bounds == null || frustum.isBoundingBoxInFrustum(bounds)) && current.getAsBoolean();
        }
    }

    public static final class Workspace {
        private final ObjectArrayList<Entry> selected = new ObjectArrayList<>();
        private final ObjectArrayList<BucketGroup> groups = new ObjectArrayList<>();
        private final ObjectArrayList<BuiltModelBuffers.Lease> leases = new ObjectArrayList<>();
        private final Object2ObjectOpenHashMap<GroupKey, BucketGroup> lookup = new Object2ObjectOpenHashMap<>();
        private final GroupKey query = new GroupKey();
        private int activeGroups;

        int collect(List<Entry> entries, Vec3d camera, MachineRenderPass pass, boolean fullbright) {
            boolean ordered = pass == MachineRenderPass.TRANSPARENT || pass == MachineRenderPass.BLOOM_TRANSPARENT;
            if (ordered) {
                select(selected, entries, camera, pass);
                entries = selected;
            }
            BucketGroup last = null;
            for (int i = 0; i < entries.size(); i++) {
                var entry = entries.get(i);
                var buffers = entry.lease.buffers();
                if (!ordered && (!buffers.hasVertices(pass) || !entry.current.getAsBoolean())) continue;
                int light = fullbright ? 0xF000F0 : entry.combinedLight;
                query.set(buffers.origin(), buffers.textureIdentity(), light, buffers.builders().containsKey(pass));
                // A transparent run may only extend its immediate predecessor in distance order.
                if (last == null || !last.key.equals(query)) {
                    last = ordered ? null : lookup.get(query);
                    if (last == null) {
                        if (activeGroups == groups.size()) groups.add(new BucketGroup());
                        last = groups.get(activeGroups++);
                        last.key.set(query.origin, query.texture, light, query.stable);
                        if (!ordered) lookup.put(last.key, last);
                    }
                }
                last.entries.add(entry);
            }
            return activeGroups;
        }

        private void clear() {
            selected.clear();
            leases.clear();
            lookup.clear();
            query.clear();
            for (int index = 0; index < activeGroups; index++) groups.get(index).clear();
            activeGroups = 0;
        }
    }

    private static final class BucketGroup {
        private final GroupKey key = new GroupKey();
        private final ObjectArrayList<Entry> entries = new ObjectArrayList<>();

        private void clear() {
            entries.clear();
            key.clear();
        }

        private int light() {
            return key.light;
        }
    }

    private static final class GroupKey {
        private BlockPos origin;
        private Object texture;
        private int light;
        private boolean stable;

        private void set(BlockPos origin, Object texture, int light, boolean stable) {
            this.origin = origin;
            this.texture = texture;
            this.light = light;
            this.stable = stable;
        }

        private void clear() {
            origin = null;
            texture = null;
        }

        @Override
        public int hashCode() {
            int hash = 31 * Objects.hashCode(origin) + System.identityHashCode(texture);
            return 31 * hash + light + (stable ? 1 : 0);
        }

        @Override
        public boolean equals(Object other) {
            return this == other || other instanceof GroupKey key && light == key.light &&
                stable == key.stable && texture == key.texture && Objects.equals(origin, key.origin);
        }
    }
}
