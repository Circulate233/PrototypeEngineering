package com.circulation.prototype_eng.storage;

import ae2.api.config.Actionable;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.AEKey2LongMap;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.storage.ImmutableResourceAmounts;
import com.circulation.prototype_eng.api.storage.ReservationResult;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.api.storage.ResourceStorage;
import com.circulation.prototype_eng.api.storage.StorageContext;
import com.circulation.prototype_eng.api.storage.StorageFence;
import com.circulation.prototype_eng.api.storage.StorageSnapshot;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A key-counted buffer with no slot limit and exact compensation per key.
 */
public final class UnboundedResourceBuffer implements ResourceStorage {
    private final AEKey2LongMap totals = new AEKey2LongMap.OpenHashMap();
    private final AEKey2LongMap insertHolds = new AEKey2LongMap.OpenHashMap();
    private final AEKey2LongMap extractHolds = new AEKey2LongMap.OpenHashMap();
    private final StorageContext context;
    private final @Nullable SharedCapacity sharedCapacity;
    private int reservations;
    private int externalReservations;
    private boolean destroyed;
    private @Nullable Consumer<List<GenericStack>> destructionDrops;
    private volatile @Nullable StorageSnapshot cachedSnapshot;

    public UnboundedResourceBuffer(Runnable onChanged) {
        this(null, onChanged);
    }

    public UnboundedResourceBuffer(AEKeyType type, long capacity, Runnable onChanged) {
        this(new SharedCapacity(type, capacity), onChanged);
    }

    private UnboundedResourceBuffer(@Nullable SharedCapacity sharedCapacity, Runnable onChanged) {
        this.sharedCapacity = sharedCapacity;
        context = new StorageContext(() -> {
            try {
                onChanged.run();
            } finally {
                publishDestructionDrops();
            }
        });
    }

    private void add(AEKey2LongMap map, AEKey key, long delta) {
        long next = Math.addExact(map.getLong(key), delta);
        if (next < 0) throw new IllegalStateException("Negative output resource balance");
        if (sharedCapacity != null) {
            if (map == totals) sharedCapacity.stored = Math.addExact(sharedCapacity.stored, delta);
            if (map == insertHolds) sharedCapacity.heldInsert = Math.addExact(sharedCapacity.heldInsert, delta);
            if (map == extractHolds) sharedCapacity.heldExtract = Math.addExact(sharedCapacity.heldExtract, delta);
        }
        map.addTo(key, delta);
        if (next == 0) map.removeLong(key);
    }

    @Override
    public StorageContext context() {
        return context;
    }

    boolean needsExport() {
        var previous = cachedSnapshot;
        return previous == null || !previous.available().isEmpty() || !context.current(previous.revision());
    }

    @Override
    public StorageSnapshot snapshot() {
        context.lock();
        try {
            var previous = cachedSnapshot;
            if (previous != null && context.current(previous.revision())) return previous;
            var available = ImmutableResourceAmounts.builder();
            if (context.isValid()) {
                totals.forEachEntry((key, total) -> {
                    long amount = total - extractHolds.getLong(key);
                    if (amount < 0) throw new IllegalStateException("Extraction holds exceed the output balance");
                    if (amount > 0) available.addTo(key, amount);
                });
            }
            var snapshot = new StorageSnapshot(context, context.revision(), available.build());
            cachedSnapshot = snapshot;
            return snapshot;
        } finally {
            context.unlock();
        }
    }

    @Override
    public StorageSnapshot snapshotFor(AEKey key) {
        context.lock();
        try {
            long available = context.isValid() ? totals.getLong(key) - extractHolds.getLong(key) : 0;
            return new StorageSnapshot(context, context.revision(), ImmutableResourceAmounts.single(key, available));
        } finally {
            context.unlock();
        }
    }

    @Override
    public long amount(AEKey key) {
        context.lock();
        try {
            return context.isValid() ? totals.getLong(key) : 0;
        } finally {
            context.unlock();
        }
    }

    @Override
    public long availableAmount(AEKey key) {
        context.lock();
        try {
            return context.isValid() ? totals.getLong(key) - extractHolds.getLong(key) : 0;
        } finally {
            context.unlock();
        }
    }

    private long room(AEKey key) {
        return Long.MAX_VALUE - totals.getLong(key) - insertHolds.getLong(key);
    }

    private long insertionRoom(AEKey key) {
        if (sharedCapacity == null) return room(key);
        var filter = sharedCapacity.filter;
        return key.getType() == sharedCapacity.type && (filter == null || filter.equals(key))
            ? sharedCapacity.room(sharedCapacity.limit) : 0;
    }

    private long refundRoom(AEKey key) {
        return sharedCapacity == null ? room(key) : sharedCapacity.room(sharedCapacity.restoredLimit);
    }

    public long storedTotal() {
        context.requireLock();
        return Objects.requireNonNull(sharedCapacity).stored;
    }

    public long availableTotal() {
        context.requireLock();
        var capacity = Objects.requireNonNull(sharedCapacity);
        return context.isValid() ? capacity.stored - capacity.heldExtract : 0;
    }

    public @Nullable AEKey firstAvailableKey() {
        context.requireLock();
        if (!context.isValid()) return null;
        for (var key : totals.keySet()) {
            if (totals.getLong(key) > extractHolds.getLong(key)) return key;
        }
        return null;
    }

    public @Nullable AEKey insertionFilter() {
        return Objects.requireNonNull(sharedCapacity).filter;
    }

    public boolean setInsertionFilter(@Nullable AEKey key) {
        var capacity = Objects.requireNonNull(sharedCapacity);
        if (key != null && key.getType() != capacity.type)
            throw new IllegalArgumentException("Filter key type must match the buffer");
        if (!context.tryOrdinaryLock()) return false;
        try {
            if (!context.isValid() || reservations != 0) return false;
            if (Objects.equals(capacity.filter, key)) return true;
            context.requireChange();
            capacity.filter = key;
            context.changed();
            return true;
        } finally {
            context.unlock();
        }
    }

    @Override
    public long insert(AEKey key, long amount, Actionable mode) {
        return transfer(key, amount, mode, true);
    }

    @Override
    public long extract(AEKey key, long amount, Actionable mode) {
        return transfer(key, amount, mode, false);
    }

    private long transfer(AEKey key, long amount, Actionable mode, boolean insert) {
        if (amount < 0) throw new IllegalArgumentException("Negative output transfer");
        context.lock();
        try {
            if (!context.isValid()) return 0;
            long accepted = Math.min(amount, insert ? insertionRoom(key) : totals.getLong(key) - extractHolds.getLong(key));
            if (accepted > 0 && mode == Actionable.MODULATE) {
                context.requireChange();
                add(totals, key, insert ? accepted : -accepted);
                context.changed();
            }
            return accepted;
        } finally {
            context.unlock();
        }
    }

    @Override
    public ReservationResult reserveExtract(StorageSnapshot snapshot, AEKey key, long amount) {
        return reserve(snapshot, key, amount, false);
    }

    @Override
    public ReservationResult reserveInsert(StorageSnapshot snapshot, AEKey key, long amount) {
        return reserve(snapshot, key, amount, true);
    }

    private ReservationResult reserve(@Nullable StorageSnapshot snapshot, AEKey key, long amount, boolean insert) {
        if (amount <= 0) throw new IllegalArgumentException("A reservation needs a positive amount");
        context.lock();
        try {
            if (!context.isValid()) return ReservationResult.INVALID_STORAGE;
            if (snapshot != null && (snapshot.context() != context || !context.current(snapshot.revision())))
                return ReservationResult.STALE_SNAPSHOT;
            var token = reserveCurrent(key, amount, insert);
            return token == null ? ReservationResult.INSUFFICIENT
                : new ReservationResult(ReservationResult.Status.ACCEPTED, token);
        } finally {
            context.unlock();
        }
    }

    /**
     * Native ME transfers retain refund space around a reentrant external inventory callback.
     */
    @SuppressWarnings("ReturnOfInnerClass") // The receipt retains the exact native compensation token.
    public @Nullable NativeTransferReservation reserveTransfer(AEKey key, long amount, boolean insert) {
        context.requireOrdinaryLock();
        if (externalReservations == Integer.MAX_VALUE) throw new IllegalStateException("Too many external transfers");
        if (amount <= 0) throw new IllegalArgumentException("A reservation needs a positive amount");
        if (!context.isValid()) return null;
        var token = reserveCurrent(key, amount, insert);
        if (token == null) return null;
        if (!insert) token.apply();
        externalReservations++;
        return new NativeTransferReservation() {
            @Override
            public long amount() {
                return amount;
            }

            @Override
            public void complete(long actual) {
                token.completeTransfer(actual);
            }
        };
    }

    /**
     * The caller holds the storage context lock. A null result means insufficient balance or capacity.
     */
    private @Nullable Reservation reserveCurrent(AEKey key, long amount, boolean insert) {
        if (amount > (insert ? insertionRoom(key) : totals.getLong(key) - extractHolds.getLong(key))) return null;
        if (reservations == Integer.MAX_VALUE) throw new IllegalStateException("Too many output reservations");
        context.requireChange(3);
        var token = new Reservation(key, amount, insert);
        add(insert ? insertHolds : extractHolds, key, amount);
        context.reserveChanges(3);
        reservations++;
        context.changed();
        return token;
    }

    public boolean hasTransferReservation() {
        context.lock();
        try {
            return externalReservations != 0;
        } finally {
            context.unlock();
        }
    }

    boolean hasReservations() {
        context.lock();
        try {
            return reservations != 0;
        } finally {
            context.unlock();
        }
    }

    /**
     * A detached list for save/drop ownership; callers retain this context throughout multi-side capture.
     */
    public List<GenericStack> committedContents() {
        context.requireLock();
        var result = new ObjectArrayList<GenericStack>(totals.size());
        totals.forEachEntry((key, amount) -> {
            if (amount > 0) result.add(new GenericStack(key, amount));
        });
        return result;
    }

    /**
     * Validate all entries before replacing any part of the live balance.
     */
    public void restore(List<GenericStack> contents) {
        var next = new AEKey2LongMap.OpenHashMap(contents.size());
        long total = 0;
        for (int index = 0; index < contents.size(); index++) {
            var stack = contents.get(index);
            if (stack.amount() <= 0 || stack.amount() > Long.MAX_VALUE - next.getLong(stack.what()))
                throw new IllegalArgumentException("Invalid saved output resource amount");
            if (sharedCapacity != null) {
                if (stack.what().getType() != sharedCapacity.type)
                    throw new IllegalArgumentException("Unexpected saved resource type: " + stack.what().getType().getId());
                total = Math.addExact(total, stack.amount());
            }
            next.addTo(stack.what(), stack.amount());
        }
        context.lock();
        try {
            if (reservations != 0 || !context.idleForReplacement())
                throw new IllegalStateException("Output buffer has unresolved reservations");
            context.requireChange();
            totals.clear();
            totals.putAll(next);
            if (sharedCapacity != null) {
                sharedCapacity.stored = total;
                sharedCapacity.restoredLimit = Math.max(sharedCapacity.limit, total);
            }
            context.changed();
        } finally {
            context.unlock();
        }
    }

    public List<GenericStack> removeForDrops(Consumer<List<GenericStack>> deferredDrops) {
        context.requireLock();
        if (destroyed) return List.of();
        context.invalidate();
        destroyed = true;
        destructionDrops = deferredDrops;
        if (reservations != 0) return List.of();
        return takeDestructionDrops();
    }

    private List<GenericStack> takeDestructionDrops() {
        context.requireLock();
        var contents = committedContents();
        totals.clear();
        if (sharedCapacity != null) sharedCapacity.stored = 0;
        destructionDrops = null;
        return contents;
    }

    private void publishDestructionDrops() {
        Consumer<List<GenericStack>> receiver;
        List<GenericStack> contents;
        context.lock();
        try {
            if (!destroyed || reservations != 0 || destructionDrops == null) return;
            receiver = destructionDrops;
            contents = takeDestructionDrops();
        } finally {
            context.unlock();
        }
        receiver.accept(contents);
    }

    private enum State {RESERVED, APPLIED, EXPOSED, COMPLETED, ROLLED_BACK}

    private static final class SharedCapacity {
        private final AEKeyType type;
        private final long limit;
        private long restoredLimit;
        private long stored;
        private long heldInsert;
        private long heldExtract;
        private volatile @Nullable AEKey filter;

        private SharedCapacity(AEKeyType type, long limit) {
            if (limit <= 0) throw new IllegalArgumentException("Shared capacity must be positive");
            this.type = Objects.requireNonNull(type);
            this.limit = limit;
            restoredLimit = limit;
        }

        private long room(long capacity) {
            return Math.max(0, Math.max(0, capacity - stored) - heldInsert);
        }
    }

    private final class Reservation implements ResourceReservation {
        private final AEKey key;
        private final long amount;
        private final boolean insert;
        private State state = State.RESERVED;
        private int changes = 3;
        private boolean ambiguous;
        private @Nullable StorageFence exposedFence;

        private Reservation(AEKey key, long amount, boolean insert) {
            this.key = key;
            this.amount = amount;
            this.insert = insert;
        }

        @Override
        public StorageContext context() {
            return context;
        }

        @Override
        public Resolution resolution() {
            context.requireLock();
            if (ambiguous) return Resolution.UNKNOWN;
            requireExposure();
            return switch (state) {
                case RESERVED -> Resolution.RESERVED;
                case APPLIED, EXPOSED -> Resolution.APPLIED;
                case COMPLETED -> Resolution.COMPLETED;
                case ROLLED_BACK -> Resolution.ROLLED_BACK;
            };
        }

        @Override
        public boolean canApply() {
            context.requireLock();
            requireState(State.RESERVED);
            return context.isValid();
        }

        @Override
        public void apply() {
            context.requireLock();
            requireState(State.RESERVED);
            if (!context.isValid()) throw new IllegalStateException("Cannot apply an invalid output buffer");
            context.requireReservedChange(changes);
            long delta = insert ? amount : -amount;
            long total = Math.addExact(totals.getLong(key), delta);
            long nextInsert = Math.subtractExact(insertHolds.getLong(key), delta);
            long nextExtract = Math.addExact(extractHolds.getLong(key), delta);
            if (total < 0 || nextInsert < 0 || nextExtract < 0)
                throw new IllegalStateException("Output reservation lost its held resources");
            ambiguous = true;
            add(totals, key, delta);
            add(insertHolds, key, -delta);
            add(extractHolds, key, delta);
            state = State.APPLIED;
            changed(false);
            ambiguous = false;
        }

        @Override
        public boolean supportsSequentialUse() {
            return true;
        }

        @Override
        public void exposeApplied() {
            context.requireLock();
            requireState(State.APPLIED);
            context.requireReservedChange(changes);
            ambiguous = true;
            exposedFence = context.retainSequentialReservation();
            add(insert ? extractHolds : insertHolds, key, -amount);
            state = State.EXPOSED;
            changed(false);
            ambiguous = false;
        }

        @Override
        public void complete() {
            context.requireLock();
            if (state != State.APPLIED && state != State.EXPOSED)
                throw new IllegalStateException("Only applied output reservations may complete");
            requireExposure();
            context.requireReservedChange(changes);
            if (ambiguous) throw new IllegalStateException("Output reservation retains unknown mutation effects");
            ambiguous = true;
            if (state == State.APPLIED) add(insert ? extractHolds : insertHolds, key, -amount);
            finish(State.COMPLETED);
            ambiguous = false;
        }

        @Override
        public void rollback() {
            context.requireLock();
            if (state == State.COMPLETED || state == State.ROLLED_BACK)
                throw new IllegalStateException("Output reservation is already terminal");
            requireExposure();
            context.requireReservedChange(changes);
            if (ambiguous) throw new IllegalStateException("Output reservation retains unknown mutation effects");
            if (state != State.RESERVED) {
                if (state == State.EXPOSED && amount > (insert ? totals.getLong(key) - extractHolds.getLong(key) : refundRoom(key)))
                    throw new IllegalStateException("Resolve later dependent reservations before rollback");
                ambiguous = true;
                add(totals, key, insert ? -amount : amount);
            }
            ambiguous = true;
            if (state != State.EXPOSED) {
                boolean holdsInsert = (state == State.APPLIED) != insert;
                add(holdsInsert ? insertHolds : extractHolds, key, -amount);
            }
            finish(State.ROLLED_BACK);
            ambiguous = false;
        }

        private void completeTransfer(long actual) {
            context.requireOrdinaryLock();
            requireState(insert ? State.RESERVED : State.APPLIED);
            if (actual < 0 || actual > amount) throw new IllegalArgumentException("Invalid external transfer result");
            if (externalReservations <= 0) throw new IllegalStateException("Missing native external transfer");
            context.requireReservedChange(changes);
            ambiguous = true;
            add(totals, key, insert ? actual : amount - actual);
            add(insertHolds, key, -amount);
            externalReservations--;
            finish(State.COMPLETED);
            ambiguous = false;
        }

        private void requireState(State expected) {
            if (ambiguous) throw new IllegalStateException("Output reservation retains unknown mutation effects");
            if (state != expected) throw new IllegalStateException("Unexpected output reservation state " + state);
        }

        private void requireExposure() {
            if (exposedFence != null && context.requireFenceAccess() != exposedFence)
                throw new IllegalStateException("Sequential reservation belongs to another fence");
        }

        private void changed(boolean terminal) {
            context.reservedChanged(changes, terminal);
            changes = terminal ? 0 : changes - 1;
        }

        private void finish(State next) {
            if (reservations <= 0) throw new IllegalStateException("Missing output reservation");
            reservations--;
            state = next;
            changed(true);
            if (exposedFence != null) {
                context.releaseSequentialReservation(exposedFence);
                exposedFence = null;
            }
        }
    }
}
