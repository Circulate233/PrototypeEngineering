package com.circulation.prototype_eng.client.render;

import com.circulation.prototype_eng.api.client.render.MachineRenderPass;
import com.circulation.prototype_eng.client.render.gecko.GeckoRenderRequest;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayFIFOQueue;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.ARBMapBufferRange;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.List;

/**
 * Native upload, client-array fallback and two-slot mapped writes; every native operation stays on client owner.
 */
public class ReusableModelVboUploader implements AutoCloseable {
    public static final int STRIDE = 28;
    private static final int QUAD_BYTES = 4 * STRIDE;
    private static final int MERGE_LIMIT = 8 * 1024 * 1024 / QUAD_BYTES * QUAD_BYTES;
    private static final long CACHE_BYTES = 128L * 1024 * 1024;
    private final ModelClientThread client;
    private final Object2ObjectOpenHashMap<Key, Entry> mapped = new Object2ObjectOpenHashMap<>();
    private final ObjectArrayFIFOQueue<Upload> freeUploads = new ObjectArrayFIFOQueue<>();
    private final Long2ObjectLinkedOpenHashMap<Retained> retained = new Long2ObjectLinkedOpenHashMap<>();
    private long cachedBytes;
    private @Nullable ByteBuffer mergeScratch;
    private boolean closed;
    private int arrayDepth;
    private int previousArrayBuffer;

    public ReusableModelVboUploader(ModelClientThread client) {
        this.client = client;
    }

    private static void enableArrays() {
        // Models use constant lightmap coordinates, not the world's inherited vertex array.
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
        GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glEnableClientState(GL11.GL_NORMAL_ARRAY);
    }

    private static void disableArrays() {
        GlStateManager.resetColor();
        GL11.glDisableClientState(GL11.GL_NORMAL_ARRAY);
        GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
    }

    public @Nullable Ticket tryMap(GeckoRenderRequest request, MachineRenderPass pass, int capacity) {
        client.requireOwner();
        if (closed || request.owner().retired() || capacity <= 0 || !supportsMapped()) return null;
        var key = new Key(request.baseKey(), pass);
        var entry = mapped.computeIfAbsent(key, ignored -> new Entry());
        Slot available = null;
        for (int i = 0; i < entry.slots.length; i++) {
            var slot = entry.slots[i];
            if (slot == null) {
                slot = new Slot(createBuffer());
                entry.slots[i] = slot;
            }
            if (!slot.writer && slot.readers == 0 && !slot.deleted) {
                available = slot;
                break;
            }
        }
        // Both slots can still be read by old current/queued draw/Bloom results. The caller uses packed fallback.
        if (available == null) return null;
        available.writer = true;
        ByteBuffer bytes;
        try {
            bytes = mapBuffer(available.id, capacity);
        } catch (RuntimeException | Error failure) {
            available.writer = false;
            if (entry.retired || closed) try {
                deleteIfUnused(available);
            } catch (RuntimeException | Error exception) {
                failure.addSuppressed(exception);
            }
            throw failure;
        }
        if (bytes == null) {
            available.writer = false;
            if (entry.retired || closed) deleteIfUnused(available);
            return null;
        }
        try {
            bytes.clear();
            bytes.limit(capacity);
            bytes.order(ByteOrder.nativeOrder());
            return new Ticket(key, entry, available, bytes, capacity);
        } catch (RuntimeException | Error failure) {
            try {
                unmapBuffer(available.id);
            } catch (RuntimeException | Error exception) {
                failure.addSuppressed(exception);
            } finally {
                available.writer = false;
            }
            entry.retired = true;
            mapped.remove(key, entry);
            for (var slot : entry.slots)
                if (slot != null) try {
                    deleteIfUnused(slot);
                } catch (RuntimeException | Error exception) {
                    failure.addSuppressed(exception);
                }
            throw failure;
        }
    }

    public @Nullable GpuDraw finish(Ticket ticket, int bytesWritten, boolean publish) {
        client.requireOwner();
        if (ticket.finished) throw new IllegalStateException("Mapped ticket already finished");
        ticket.finished = true;
        var slot = ticket.slot;
        boolean validLength = bytesWritten >= 0 && bytesWritten <= ticket.capacity && bytesWritten % STRIDE == 0;
        boolean unmapped = false;
        Throwable failure = null;
        try {
            unmapped = unmapBuffer(slot.id);
        } catch (RuntimeException | Error exception) {
            failure = exception;
        } finally {
            slot.writer = false;
        }
        boolean current = !closed && !ticket.entry.retired && mapped.get(ticket.key) == ticket.entry &&
            !slot.deleted && unmapped && validLength && publish && bytesWritten > 0 && failure == null;
        if (current) {
            slot.readers++;
            return new GpuDraw(this, slot.id, bytesWritten / STRIDE, () -> release(ticket.entry, slot));
        }
        if (failure == null && !unmapped && publish && bytesWritten > 0 && !closed && !ticket.entry.retired && mapped.get(ticket.key) == ticket.entry)
            failure = new IllegalStateException("Native model buffer unmap failed; no complete result may publish");
        if (!unmapped || failure != null) ticket.entry.retired = true;
        if (ticket.entry.retired || closed) {
            mapped.remove(ticket.key, ticket.entry);
            try {
                deleteIfUnused(slot);
            } catch (RuntimeException | Error exception) {
                failure = BuiltModelBuffers.append(failure, exception);
            }
            for (var other : ticket.entry.slots)
                if (other != null && other != slot) try {
                    deleteIfUnused(other);
                } catch (RuntimeException | Error exception) {
                    failure = BuiltModelBuffers.append(failure, exception);
                }
        }
        BuiltModelBuffers.rethrow(failure);
        if (!validLength) throw new IllegalArgumentException("Mapped output exceeded ticket capacity or vertex stride");
        return null;
    }

    public void retire(GeckoRenderRequest.Owner owner) {
        client.requireOwner();
        Throwable failure = null;
        for (var entries = mapped.object2ObjectEntrySet().fastIterator(); entries.hasNext(); ) {
            var item = entries.next();
            if (item.getKey().base.owner() != owner) continue;
            var target = item.getValue();
            entries.remove();
            failure = retireEntry(target, failure);
        }
        BuiltModelBuffers.rethrow(failure);
    }

    public void retire(GeckoRenderRequest.BaseKey base) {
        client.requireOwner();
        if (mapped.isEmpty()) return;
        Throwable failure = null;
        for (var pass : MachineRenderPass.VALUES) {
            var entry = mapped.remove(new Key(base, pass));
            if (entry != null) failure = retireEntry(entry, failure);
        }
        BuiltModelBuffers.rethrow(failure);
    }

    private @Nullable Throwable retireEntry(Entry entry, @Nullable Throwable failure) {
        entry.retired = true;
        for (var slot : entry.slots)
            if (slot != null) try {
                deleteIfUnused(slot);
            } catch (RuntimeException | Error exception) {
                failure = BuiltModelBuffers.append(failure, exception);
            }
        return failure;
    }

    private void release(Entry entry, Slot slot) {
        client.requireOwner();
        slot.readers--;
        if (entry.retired || closed) deleteIfUnused(slot);
    }

    private void deleteIfUnused(Slot slot) {
        if (slot.writer || slot.readers != 0 || slot.deleted) return;
        slot.deleted = true;
        deleteBuffer(slot.id);
    }

    public void draw(BuiltModelBuffers.Lease lease, MachineRenderPass pass) {
        client.requireOwner();
        var result = lease.buffers();
        if (closed || !result.hasVertices(pass) || !result.bindTexture()) return;
        drawBound(result, pass);
    }

    private void drawBound(BuiltModelBuffers result, MachineRenderPass pass) {
        var resident = result.gpu().get(pass);
        if (resident != null) {
            resident.draw();
            return;
        }
        boolean vbo = useVbo();
        var uploaded = vbo ? result.uploaded(pass) : null;
        if (uploaded != null) {
            uploaded.draw();
            return;
        }
        ByteBuffer bytes;
        int count;
        var builder = result.builders().get(pass);
        if (builder != null) {
            bytes = builder.getByteBuffer().duplicate().order(ByteOrder.nativeOrder());
            count = builder.getVertexCount();
        } else {
            var packed = result.packed().get(pass);
            if (packed == null) return;
            bytes = packed.duplicate().order(ByteOrder.nativeOrder());
            count = bytes.remaining() / STRIDE;
        }
        if (count == 0) return;
        if (!vbo) {
            drawClient(bytes, count);
            return;
        }
        int id = borrowUpload();
        int uploadedBytes = bytes.remaining();
        try {
            uploadBuffer(id, bytes);
        } catch (RuntimeException | Error failure) {
            try {
                deleteBuffer(id);
            } catch (RuntimeException | Error exception) {
                failure.addSuppressed(exception);
            }
            throw failure;
        }
        uploaded = new GpuDraw(this, id, count, () -> recycleUpload(id, uploadedBytes));
        result.uploaded(pass, uploaded);
        uploaded.draw();
    }

    /**
     * Mixed CPU sources share one scratch buffer. Each submitted GL_QUADS batch ends on a quad boundary.
     */
    public void drawMultiple(List<BuiltModelBuffers.Lease> leases, MachineRenderPass pass) {
        client.requireOwner();
        if (closed || leases.isEmpty()) return;
        if (leases.size() == 1) {
            draw(leases.getFirst(), pass);
            return;
        }
        var first = leases.getFirst().buffers();
        long key = first.staticId * MachineRenderPass.VALUES.length + pass.ordinal();
        boolean stable = first.staticId != 0 && useVbo();
        if (stable) {
            var previous = retained.getAndMoveToLast(key);
            if (previous != null && previous.matches(leases, 0, leases.size())) {
                if (first.bindTexture()) drawBuffer(previous.id, previous.bytes / STRIDE);
                return;
            }
        }
        var texture = first.textureIdentity();
        int cached = 0;
        long runBytes = 0;
        long largestRun = 0;
        for (int index = 0; index < leases.size(); index++) {
            var value = leases.get(index).buffers();
            if (!first.origin().equals(value.origin()) || texture != value.textureIdentity()) {
                for (int i = 0; i < leases.size(); i++) draw(leases.get(i), pass);
                return;
            }
            stable &= value.builders().containsKey(pass);
            if (value.gpu().containsKey(pass)) {
                cached++;
                largestRun = Math.max(largestRun, runBytes);
                runBytes = 0;
                continue;
            }
            if (value.hasUploaded(pass)) cached++;
            var source = cpuSource(value, pass);
            if (source != null) runBytes += source.remaining();
        }
        largestRun = Math.max(largestRun, runBytes);
        if (!first.bindTexture()) return;
        if (stable && largestRun > 0) {
            if (largestRun <= MERGE_LIMIT) drawRetained(key, leases, pass, 0, leases.size(), (int) largestRun);
            else drawStaticPages(leases, pass);
            return;
        }
        if (cached * 2 >= leases.size() || largestRun == 0) {
            for (int i = 0; i < leases.size(); i++) drawBound(leases.get(i).buffers(), pass);
            return;
        }
        var scratch = scratch((int) Math.min(largestRun, MERGE_LIMIT));
        for (int index = 0; index < leases.size(); index++) {
            var value = leases.get(index).buffers();
            var resident = value.gpu().get(pass);
            if (resident != null) {
                if (scratch.position() > 0) flushMerged(scratch);
                resident.draw();
                continue;
            }
            var source = cpuSource(value, pass);
            if (source == null) continue;
            int offset = source.position();
            while (offset < source.limit()) {
                int amount = Math.min(source.limit() - offset, scratch.remaining());
                scratch.put(scratch.position(), source, offset, amount);
                scratch.position(scratch.position() + amount);
                offset += amount;
                if (!scratch.hasRemaining()) flushMerged(scratch);
            }
        }
        if (scratch.position() > 0) flushMerged(scratch);
    }

    private ByteBuffer scratch(int bytes) {
        int required = (bytes + QUAD_BYTES - 1) / QUAD_BYTES * QUAD_BYTES;
        var scratch = mergeScratch;
        if (scratch == null || scratch.capacity() < required) {
            int capacity = scratch == null ? required : Math.clamp(scratch.capacity() * 2L, required, MERGE_LIMIT);
            scratch = ByteBuffer.allocateDirect(capacity).order(ByteOrder.nativeOrder());
            mergeScratch = scratch;
        }
        return scratch.clear();
    }

    private void drawStaticPages(List<BuiltModelBuffers.Lease> leases, MachineRenderPass pass) {
        for (int start = 0; start < leases.size(); ) {
            var first = leases.get(start).buffers();
            int bytes = first.builders().get(pass).getByteBuffer().remaining();
            int end = start + 1;
            while (end < leases.size()) {
                int next = leases.get(end).buffers().builders().get(pass).getByteBuffer().remaining();
                if (next > MERGE_LIMIT - bytes) break;
                bytes += next;
                end++;
            }
            if (end == start + 1) drawBound(first, pass);
            else {
                long key = first.staticId * MachineRenderPass.VALUES.length + pass.ordinal();
                var previous = retained.getAndMoveToLast(key);
                if (previous != null && previous.matches(leases, start, end)) drawBuffer(previous.id, previous.bytes / STRIDE);
                else drawRetained(key, leases, pass, start, end, bytes);
            }
            start = end;
        }
    }

    // Numeric identities never pin a retired model or texture.
    private void drawRetained(long key, List<BuiltModelBuffers.Lease> leases, MachineRenderPass pass, int start, int end, int bytes) {
        var scratch = scratch(bytes);
        var previous = retained.remove(key);
        if (previous != null) cachedBytes -= previous.bytes;
        int id = previous == null ? borrowUpload() : previous.id;
        try {
            var members = previous != null && previous.members.length == end - start ? previous.members : new long[end - start];
            for (int i = 0; i < members.length; i++) {
                var value = leases.get(start + i).buffers();
                members[i] = value.staticId;
                var source = value.builders().get(pass).getByteBuffer();
                scratch.put(scratch.position(), source, source.position(), source.remaining());
                scratch.position(scratch.position() + source.remaining());
            }
            makeRoom(bytes);
            uploadBuffer(id, scratch.flip());
            retained.put(key, new Retained(id, bytes, members));
            cachedBytes += bytes;
        } catch (RuntimeException | Error failure) {
            try {
                deleteBuffer(id);
            } catch (RuntimeException | Error cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
        drawBuffer(id, bytes / STRIDE);
    }

    private static @Nullable ByteBuffer cpuSource(BuiltModelBuffers value, MachineRenderPass pass) {
        var builder = value.builders().get(pass);
        return builder == null ? value.packed().get(pass) : builder.getByteBuffer();
    }

    private void flushMerged(ByteBuffer bytes) {
        bytes.flip();
        int vertices = bytes.remaining() / STRIDE;
        if (!useVbo()) drawClient(bytes, vertices);
        else {
            int id = borrowUpload();
            int uploadedBytes = bytes.remaining();
            try {
                uploadBuffer(id, bytes);
                drawBuffer(id, vertices);
            } finally {
                recycleUpload(id, uploadedBytes);
            }
        }
        bytes.clear();
    }

    private int borrowUpload() {
        if (freeUploads.isEmpty()) return createBuffer();
        var free = freeUploads.dequeue();
        cachedBytes -= free.bytes;
        return free.id;
    }

    private void recycleUpload(int id, int bytes) {
        if (closed || bytes > CACHE_BYTES) {
            deleteBuffer(id);
            return;
        }
        makeRoom(bytes);
        freeUploads.enqueueFirst(new Upload(id, bytes));
        cachedBytes += bytes;
    }

    private void makeRoom(int bytes) {
        while (freeUploads.size() + retained.size() >= 256 || cachedBytes + bytes > CACHE_BYTES) {
            if (!freeUploads.isEmpty()) {
                var old = freeUploads.dequeueLast();
                cachedBytes -= old.bytes;
                deleteBuffer(old.id);
            } else {
                var old = retained.removeFirst();
                cachedBytes -= old.bytes;
                deleteBuffer(old.id);
            }
        }
    }

    @Override
    public void close() {
        client.requireOwner();
        if (closed) return;
        closed = true;
        mergeScratch = null;
        Throwable failure = null;
        for (var entries = mapped.object2ObjectEntrySet().fastIterator(); entries.hasNext(); ) {
            var entry = entries.next().getValue();
            entries.remove();
            failure = retireEntry(entry, failure);
        }
        while (!freeUploads.isEmpty()) try {
            deleteBuffer(freeUploads.dequeue().id);
        } catch (RuntimeException | Error exception) {
            failure = BuiltModelBuffers.append(failure, exception);
        }
        while (!retained.isEmpty()) try {
            deleteBuffer(retained.removeFirst().id);
        } catch (RuntimeException | Error exception) {
            failure = BuiltModelBuffers.append(failure, exception);
        }
        cachedBytes = 0;
        BuiltModelBuffers.rethrow(failure);
    }

    protected boolean useVbo() {
        return OpenGlHelper.useVbo();
    }

    protected boolean supportsMapped() {
        var caps = GLContext.getCapabilities();
        return useVbo() && (caps.OpenGL30 || caps.GL_ARB_map_buffer_range);
    }

    protected int createBuffer() {
        return OpenGlHelper.glGenBuffers();
    }

    protected void deleteBuffer(int id) {
        OpenGlHelper.glDeleteBuffers(id);
    }

    protected @Nullable ByteBuffer mapBuffer(int id, int capacity) {
        int previous = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, id);
        try {
            GL15.glBufferData(OpenGlHelper.GL_ARRAY_BUFFER, capacity, GL15.GL_STREAM_DRAW);
            var caps = GLContext.getCapabilities();
            int access = GL30.GL_MAP_WRITE_BIT | GL30.GL_MAP_INVALIDATE_BUFFER_BIT | GL30.GL_MAP_UNSYNCHRONIZED_BIT;
            return caps.OpenGL30 ? GL30.glMapBufferRange(OpenGlHelper.GL_ARRAY_BUFFER, 0, capacity, access, null) :
                ARBMapBufferRange.glMapBufferRange(OpenGlHelper.GL_ARRAY_BUFFER, 0, capacity, access, null);
        } finally {
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, previous);
        }
    }

    protected boolean unmapBuffer(int id) {
        int previous = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, id);
        try {
            return GL15.glUnmapBuffer(OpenGlHelper.GL_ARRAY_BUFFER);
        } finally {
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, previous);
        }
    }

    protected void uploadBuffer(int id, ByteBuffer bytes) {
        int previous = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, id);
        try {
            OpenGlHelper.glBufferData(OpenGlHelper.GL_ARRAY_BUFFER, bytes, OpenGlHelper.GL_STATIC_DRAW);
        } finally {
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, previous);
        }
    }

    void beginArrays() {
        if (arrayDepth != 0) {
            arrayDepth++;
            return;
        }
        previousArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
        arrayDepth = 1;
        try {
            enableArrays();
        } catch (RuntimeException | Error failure) {
            BuiltModelBuffers.rethrow(endArrays(failure));
        }
    }

    @Nullable Throwable endArrays(@Nullable Throwable failure) {
        if (--arrayDepth != 0) return failure;
        try {
            disableArrays();
        } catch (RuntimeException | Error cleanup) {
            failure = BuiltModelBuffers.append(failure, cleanup);
        }
        try {
            GL11.glPopClientAttrib();
        } catch (RuntimeException | Error cleanup) {
            failure = BuiltModelBuffers.append(failure, cleanup);
        }
        try {
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, previousArrayBuffer);
        } catch (RuntimeException | Error cleanup) {
            failure = BuiltModelBuffers.append(failure, cleanup);
        }
        return failure;
    }

    protected void drawBuffer(int id, int vertices) {
        beginArrays();
        Throwable failure = null;
        try {
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, id);
            GL11.glVertexPointer(3, GL11.GL_FLOAT, STRIDE, 0L);
            GL11.glTexCoordPointer(2, GL11.GL_FLOAT, STRIDE, 12L);
            GL11.glColorPointer(4, GL11.GL_UNSIGNED_BYTE, STRIDE, 20L);
            GL11.glNormalPointer(GL11.GL_BYTE, STRIDE, 24L);
            GL11.glDrawArrays(GL11.GL_QUADS, 0, vertices);
        } catch (RuntimeException | Error exception) {
            failure = exception;
        }
        BuiltModelBuffers.rethrow(endArrays(failure));
    }

    protected void drawClient(ByteBuffer bytes, int vertices) {
        beginArrays();
        Throwable failure = null;
        try {
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
            int offset = bytes.position();
            GL11.glVertexPointer(3, GL11.GL_FLOAT, STRIDE, bytes);
            bytes.position(offset + 12);
            GL11.glTexCoordPointer(2, GL11.GL_FLOAT, STRIDE, bytes);
            bytes.position(offset + 20);
            GL11.glColorPointer(4, GL11.GL_UNSIGNED_BYTE, STRIDE, bytes);
            bytes.position(offset + 24);
            GL11.glNormalPointer(GL11.GL_BYTE, STRIDE, bytes);
            GL11.glDrawArrays(GL11.GL_QUADS, 0, vertices);
        } catch (RuntimeException | Error exception) {
            failure = exception;
        }
        BuiltModelBuffers.rethrow(endArrays(failure));
    }

    private record Upload(int id, int bytes) {
    }

    private record Retained(int id, int bytes, long[] members) {
        boolean matches(List<BuiltModelBuffers.Lease> leases, int start, int end) {
            if (end - start != members.length) return false;
            for (int i = 1; i < members.length; i++)
                if (leases.get(start + i).buffers().staticId != members[i]) return false;
            return true;
        }
    }

    private record Key(GeckoRenderRequest.BaseKey base, MachineRenderPass pass) {
    }

    private static final class Entry {
        final Slot[] slots = new Slot[2];
        boolean retired;
    }

    private static final class Slot {
        final int id;
        boolean writer;
        int readers;
        boolean deleted;

        Slot(int id) {
            this.id = id;
        }
    }

    public static final class Ticket {
        private final Key key;
        private final Entry entry;
        private final Slot slot;
        private final ByteBuffer bytes;
        private final int capacity;
        private volatile boolean finished;

        private Ticket(Key key, Entry entry, Slot slot, ByteBuffer bytes, int capacity) {
            this.key = key;
            this.entry = entry;
            this.slot = slot;
            this.bytes = bytes;
            this.capacity = capacity;
        }

        /**
         * Only the task's worker writes this view until it dispatches exactly one finish/abort.
         */
        public IntBuffer writerView() {
            return bytes.asIntBuffer();
        }

        public boolean finished() {
            return finished;
        }
    }

    public static final class GpuDraw implements AutoCloseable {
        private final ReusableModelVboUploader owner;
        private final int id;
        private final int vertices;
        private final Runnable release;
        private boolean released;

        private GpuDraw(ReusableModelVboUploader owner, int id, int vertices, Runnable release) {
            this.owner = owner;
            this.id = id;
            this.vertices = vertices;
            this.release = release;
        }

        public void draw() {
            owner.client.requireOwner();
            if (released) throw new IllegalStateException("GPU slot already released");
            owner.drawBuffer(id, vertices);
        }

        @Override
        public void close() {
            owner.client.execute(() -> {
                if (released) return;
                released = true;
                release.run();
            });
        }
    }
}
