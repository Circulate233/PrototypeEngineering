package com.circulation.prototype_eng.api.client.structure;

import com.circulation.prototype_eng.api.structure.StructureCatalogView;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.Nullable;


/**
 * Client-thread presentation directory built from local structure definitions.
 * List arguments and results, including nested lists, must support constant-time indexed access.
 */
public final class ClientStructureCatalog {
    private final Thread owner = Thread.currentThread();
    private final ObjectArrayList<Invalidation> invalidations = new ObjectArrayList<>();
    @Nullable
    private Object connection;
    @Nullable
    private StructureCatalogView view;

    /**
     * Detached, screen-owned world selection; never installed in the connected server directory.
     */
    public static ClientStructureCatalog local(StructureCatalogView view) {
        var catalog = new ClientStructureCatalog();
        catalog.install(view);
        return catalog;
    }

    public void install(StructureCatalogView view) {
        requireOwner();
        if (this.view == view) return;
        this.view = view;
        invalidate();
    }

    public void connected(Object connection) {
        requireOwner();
        if (this.connection == connection) return;
        this.connection = connection;
        invalidate();
    }

    public void disconnected(Object connection) {
        requireOwner();
        if (this.connection != connection) return;
        this.connection = null;
        invalidate();
    }

    public @Nullable StructureCatalogView view() {
        requireOwner();
        return view;
    }

    public boolean current(StructureCatalogView captured) {
        requireOwner();
        return captured != null && view == captured;
    }

    public boolean connectedTo(Object candidate) {
        requireOwner();
        return connection != null && connection == candidate;
    }

    @Nullable Object connection() {
        requireOwner();
        return connection;
    }

    /**
     * A caller may hold a cache token only for this exact completed view, including session identity.
     * Callbacks must not add or remove subscriptions while invalidation is being delivered.
     */
    public AutoCloseable onInvalidated(Runnable callback) {
        requireOwner();
        var entry = new Invalidation(callback);
        invalidations.add(entry);
        return () -> {
            requireOwner();
            invalidations.remove(entry);
        };
    }


    private void invalidate() {
        Throwable failure = null;

        for (int index1 = 0; index1 < invalidations.size(); index1++) {
            var callback = invalidations.get(index1);
            try {
                callback.callback.run();
            } catch (RuntimeException | Error caught) {
                if (failure == null) failure = caught;
                else if (failure != caught) failure.addSuppressed(caught);
            }
        }

        if (failure instanceof RuntimeException runtime) throw runtime;
        if (failure instanceof Error error) throw error;
    }

    private void requireOwner() {
        if (Thread.currentThread() != owner)
            throw new IllegalStateException("Client structure directory requires its owner thread");
    }

    @SuppressWarnings("ClassCanBeRecord") // Each subscription needs identity even when its Runnable is shared.
    private static final class Invalidation {
        private final Runnable callback;

        private Invalidation(Runnable callback) {
            this.callback = callback;
        }
    }
}
