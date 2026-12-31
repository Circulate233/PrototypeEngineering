package com.circulation.prototype_eng.api.network.resource;

import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2DoubleMap;
import it.unimi.dsi.fastutil.objects.Reference2DoubleMaps;
import it.unimi.dsi.fastutil.objects.Reference2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.UUID;
import java.util.concurrent.locks.StampedLock;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * One team per tick. Existing leases can spend scalar balances concurrently; a vector or lease change needs exclusive access.
 * Research shares resource balances with other devices; refunds affect only the issuing tick.
 */
public final class NetworkTeamBudget implements AutoCloseable {
    private static final VarHandle ALLOCATED;
    private static final VarHandle STATE;

    static {
        try {
            var lookup = MethodHandles.lookup();
            ALLOCATED = lookup.findVarHandle(Balance.class, "allocated", double.class);
            STATE = lookup.findVarHandle(Reservation.class, "state", Reservation.State.class);
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private final long tick;
    private final Thread ownerThread = Thread.currentThread();
    private final Runnable ownerCheck;
    private final StampedLock lock = new StampedLock();
    private final Reference2ObjectOpenHashMap<NetworkResourceType, Balance> balances;
    private final ObjectOpenHashSet<UUID> leasedMachines = new ObjectOpenHashSet<>();
    private final ObjectOpenHashSet<UUID> networkLeases = new ObjectOpenHashSet<>(1);
    private final ObjectOpenHashSet<Operation> operations = new ObjectOpenHashSet<>(1);
    private volatile Reference2DoubleMap<NetworkResourceType> numericResources;
    private long concurrencyCapacity;
    private volatile boolean active = true;

    public NetworkTeamBudget(long tick, long concurrencyCapacity,
                             Reference2DoubleMap<NetworkResourceType> capacity, Runnable ownerCheck) {
        this.ownerCheck = ownerCheck;
        ownerCheck.run();
        if (tick < 0 || concurrencyCapacity < 0)
            throw new IllegalArgumentException("Negative tick or concurrency capacity");
        this.tick = tick;
        this.concurrencyCapacity = concurrencyCapacity;
        numericResources = capacity;
        balances = new Reference2ObjectOpenHashMap<>(capacity.size());
        for (var type : capacity.keySet()) balances.put(type, new Balance());
    }

    private void checkAccess() {
        if (!RecipeOwnerCalls.onWorkerFor(ownerThread)) ownerCheck.run();
    }

    public long tick() {
        return tick;
    }

    public boolean active() {
        ownerCheck.run();
        return active;
    }

    /**
     * Current total supply, borrowed read-only for display; reservations use the remaining balance.
     */
    public Reference2DoubleMap<NetworkResourceType> numericResources() {
        return numericResources;
    }

    /**
     * Detached snapshot for research planning and diagnostics.
     */
    public Reference2DoubleMap<NetworkResourceType> availableResources() {
        ownerCheck.run();
        long stamp = lock.writeLock();
        try {
            var snapshot = new Reference2DoubleOpenHashMap<NetworkResourceType>(balances.size());
            for (var type : balances.keySet()) snapshot.put(type, available(type));
            return snapshot;
        } finally {
            lock.unlockWrite(stamp);
        }
    }

    @SuppressWarnings("unused") // Public owner-side budget API for addons.
    public long concurrencyCapacity() {
        ownerCheck.run();
        return concurrencyCapacity;
    }

    public int usedConcurrency() {
        ownerCheck.run();
        long stamp = lock.readLock();
        try {
            return leasedMachines.size();
        } finally {
            lock.unlockRead(stamp);
        }
    }

    public double occupiedResource(NetworkResourceType type) {
        ownerCheck.run();
        long stamp = lock.readLock();
        try {
            var balance = balances.get(type);
            return balance == null ? 0 : balance.allocated;
        } finally {
            lock.unlockRead(stamp);
        }
    }

    public boolean hasLease(UUID machineId) {
        checkAccess();
        long stamp = lock.readLock();
        try {
            return leasedMachines.contains(machineId);
        } finally {
            lock.unlockRead(stamp);
        }
    }

    public boolean canRequestLease(UUID machineId) {
        checkAccess();
        long stamp = lock.readLock();
        try {
            return active && (leasedMachines.contains(machineId) || leasedMachines.size() < concurrencyCapacity);
        } finally {
            lock.unlockRead(stamp);
        }
    }

    public boolean canRequestNetworkLease(UUID machineId) {
        checkAccess();
        long stamp = lock.readLock();
        try {
            return active && (leasedMachines.contains(machineId) || concurrencyCapacity > networkLeases.size());
        } finally {
            lock.unlockRead(stamp);
        }
    }

    public long availableConcurrency(long currentSupply) {
        ownerCheck.run();
        long stamp = lock.readLock();
        try {
            return Math.max(0, currentSupply - networkLeases.size());
        } finally {
            lock.unlockRead(stamp);
        }
    }

    /** Exclusive refresh boundary, before any permit for this publication is issued. */
    public void retainNetworkLeases(Predicate<UUID> current) {
        ownerCheck.run();
        for (var iterator = networkLeases.iterator(); iterator.hasNext(); ) {
            var id = iterator.next();
            if (current.test(id)) continue;
            iterator.remove();
            leasedMachines.remove(id);
        }
    }

    /**
     * Infrastructure reclaims ordinary leases in stable UUID order without a temporary sorted list.
     */
    public LeaseStatus requestNetworkLease(UUID machineId) {
        checkAccess();
        long stamp = lock.writeLock();
        try {
            return requestNetworkLeaseLocked(machineId);
        } finally {
            lock.unlockWrite(stamp);
        }
    }

    private LeaseStatus requestNetworkLeaseLocked(UUID machineId) {
        if (!active) return LeaseStatus.EXPIRED;
        if (leasedMachines.contains(machineId)) {
            networkLeases.add(machineId);
            return LeaseStatus.ALREADY_GRANTED;
        }
        if (concurrencyCapacity <= networkLeases.size()) return LeaseStatus.INSUFFICIENT_CAPACITY;
        while (leasedMachines.size() >= concurrencyCapacity) {
            UUID victim = null;
            for (var candidate : leasedMachines)
                if (!networkLeases.contains(candidate) && (victim == null || candidate.compareTo(victim) > 0))
                    victim = candidate;
            leasedMachines.remove(victim);
        }
        leasedMachines.add(machineId);
        networkLeases.add(machineId);
        return LeaseStatus.GRANTED;
    }

    public LeaseStatus requestLease(UUID machineId) {
        checkAccess();
        long stamp = lock.writeLock();
        try {
            return requestLeaseLocked(machineId);
        } finally {
            lock.unlockWrite(stamp);
        }
    }

    private LeaseStatus requestLeaseLocked(UUID machineId) {
        if (!active) return LeaseStatus.EXPIRED;
        if (leasedMachines.contains(machineId)) return LeaseStatus.ALREADY_GRANTED;
        if (leasedMachines.size() >= concurrencyCapacity) return LeaseStatus.INSUFFICIENT_CAPACITY;
        leasedMachines.add(machineId);
        return LeaseStatus.GRANTED;
    }

    public void releaseLease(UUID machineId) {
        checkAccess();
        long stamp = lock.writeLock();
        try {
            if (!networkLeases.contains(machineId)) leasedMachines.remove(machineId);
        } finally {
            lock.unlockWrite(stamp);
        }
    }

    /**
     * Supply changes retain consumption and reservations, including across a drop and restoration.
     */
    public void refreshCapacity(long concurrency, Reference2DoubleMap<NetworkResourceType> supply) {
        ownerCheck.run();
        long stamp = lock.writeLock();
        try {
            concurrencyCapacity = concurrency;
            for (var type : supply.keySet()) balances.computeIfAbsent(type, _ -> new Balance());
            numericResources = supply;
        } finally {
            lock.unlockWrite(stamp);
        }
    }

    private double available(NetworkResourceType type) {
        var balance = balances.get(type);
        return balance == null ? 0 : Math.max(0, numericResources.getDouble(type) - balance.allocated);
    }

    public boolean canReserve(Reference2DoubleMap<NetworkResourceType> required) {
        checkAccess();
        long stamp = lock.writeLock();
        try {
            return active && fits(required);
        } finally {
            lock.unlockWrite(stamp);
        }
    }

    public boolean canReserve(NetworkResourceType type, double amount) {
        checkAccess();
        long stamp = lock.readLock();
        try {
            return active && amount >= 0 && Double.isFinite(amount) && available(type) >= amount;
        } finally {
            lock.unlockRead(stamp);
        }
    }

    private boolean fits(Reference2DoubleMap<NetworkResourceType> required) {
        for (var it = Reference2DoubleMaps.fastIterator(required); it.hasNext(); ) {
            var entry = it.next();
            double amount = entry.getDoubleValue();
            if (!(amount >= 0 && Double.isFinite(amount) && available(entry.getKey()) >= amount)) return false;
        }
        return true;
    }

    /** The resource map must remain unchanged until the transaction has finished. */
    public @Nullable Reservation reserve(Operation operation, Reference2DoubleMap<NetworkResourceType> required, BooleanSupplier authority) {
        return reserve(operation, required, null, 0, authority);
    }

    public @Nullable Reservation reserve(Operation operation, NetworkResourceType type, double amount, BooleanSupplier authority) {
        return reserve(operation, null, type, amount, authority);
    }

    private @Nullable Reservation reserve(Operation operation, @Nullable Reference2DoubleMap<NetworkResourceType> required,
                                          @Nullable NetworkResourceType single, double amount, BooleanSupplier authority) {
        checkAccess();
        var permit = authority instanceof WorkAuthority work ? work : null;
        if (!(permit == null ? authority.getAsBoolean() : permit.authorized())) return null;
        var lease = permit == null ? Lease.NONE : permit.lease();
        var id = operation.machineId();
        long stamp = single == null ? lock.writeLock() : lock.readLock();
        try {
            if (single != null && lease != Lease.NONE && !(lease == Lease.SERVICE ? networkLeases : leasedMachines).contains(id)) {
                lock.unlockRead(stamp);
                stamp = lock.writeLock();
            }
            if (!active || permit != null && !permit.current()) return null;
            synchronized (operations) {
                if (!operations.add(operation))
                    throw new IllegalStateException("Duplicate network operation at tick " + tick + ": " + operation);
            }
            boolean accepted = false;
            try {
                if (single == null) {
                    if (!fits(required)) return null;
                } else if (!(amount >= 0 && Double.isFinite(amount) && available(single) >= amount)) return null;
                if (lease != Lease.NONE && StampedLock.isWriteLockStamp(stamp)) {
                    var status = lease == Lease.SERVICE ? requestNetworkLeaseLocked(id) : requestLeaseLocked(id);
                    if (status == LeaseStatus.INSUFFICIENT_CAPACITY) return null;
                }
                if (single == null) {
                    changeVector(required, 1);
                } else if (amount > 0 && !balances.get(single).debit(numericResources.getDouble(single), amount)) return null;
                accepted = true;
                return new Reservation(this, operation, required, single, amount, authority);
            } finally {
                if (!accepted) synchronized (operations) {
                    operations.remove(operation);
                }
            }
        } finally {
            lock.unlock(stamp);
        }
    }

    private void changeVector(Reference2DoubleMap<NetworkResourceType> resources, int sign) {
        for (var it = Reference2DoubleMaps.fastIterator(resources); it.hasNext(); ) {
            var entry = it.next();
            if (entry.getDoubleValue() != 0) balances.get(entry.getKey()).allocated += sign * entry.getDoubleValue();
        }
    }

    private void refund(Reservation receipt) {
        if (receipt.resources == null) {
            if (receipt.amount == 0) return;
            long stamp = lock.readLock();
            try {
                ALLOCATED.getAndAdd(balances.get(receipt.single), -receipt.amount);
            } finally {
                lock.unlockRead(stamp);
            }
        } else {
            long stamp = lock.writeLock();
            try {
                changeVector(receipt.resources, -1);
            } finally {
                lock.unlockWrite(stamp);
            }
        }
    }

    private static final class Balance {
        private volatile double allocated;

        private boolean debit(double supply, double amount) {
            double previous = allocated;
            while (supply - previous >= amount) {
                double observed = (double) ALLOCATED.compareAndExchange(this, previous, previous + amount);
                if (Double.doubleToRawLongBits(observed) == Double.doubleToRawLongBits(previous)) return true;
                previous = observed;
            }
            return false;
        }
    }

    /** Only current() runs under the team lock. It must read published state without calling the owner or taking locks. */
    public interface WorkAuthority extends BooleanSupplier {
        boolean current();

        boolean authorized();

        Lease lease();
    }

    public enum Lease {NONE, MACHINE, SERVICE}

    @Override
    public void close() {
        ownerCheck.run();
        long stamp = lock.writeLock();
        try {
            active = false;
        } finally {
            lock.unlockWrite(stamp);
        }
    }

    public enum LeaseStatus {GRANTED, ALREADY_GRANTED, INSUFFICIENT_CAPACITY, EXPIRED, NOT_REQUIRED}

    public record Operation(UUID machineId, ResourceLocation sourceId, long sequence) {
        public Operation {
            if (sequence < 0) throw new IllegalArgumentException("Negative work sequence");
        }
    }

    public static final class Reservation {
        private final NetworkTeamBudget issuingBook;
        private final Operation operation;
        private final @Nullable Reference2DoubleMap<NetworkResourceType> resources;
        private final @Nullable NetworkResourceType single;
        private final double amount;
        private final BooleanSupplier authorized;
        private volatile State state = State.RESERVED;

        private Reservation(NetworkTeamBudget issuingBook, Operation operation, @Nullable Reference2DoubleMap<NetworkResourceType> resources,
                            @Nullable NetworkResourceType single, double amount, BooleanSupplier authorized) {
            this.issuingBook = issuingBook;
            this.operation = operation;
            this.resources = resources;
            this.single = single;
            this.amount = amount;
            this.authorized = authorized;
        }

        public Operation operation() {
            return operation;
        }

        public Reference2DoubleMap<NetworkResourceType> resources() {
            return resources != null ? resources : Reference2DoubleMaps.singleton(single, amount);
        }

        public void addResourcesTo(Reference2DoubleOpenHashMap<NetworkResourceType> totals) {
            if (single != null) totals.addTo(single, amount);
            else for (var it = Reference2DoubleMaps.fastIterator(resources); it.hasNext(); ) {
                var entry = it.next();
                totals.addTo(entry.getKey(), entry.getDoubleValue());
            }
        }

        public State state() {
            issuingBook.checkAccess();
            return state;
        }

        public boolean commit() {
            issuingBook.checkAccess();
            if (state != State.RESERVED)
                throw new IllegalStateException("Network operation cannot commit from " + state);
            if (!issuingBook.active || !authorized.getAsBoolean()) return false;
            if (!STATE.compareAndSet(this, State.RESERVED, State.COMMITTED))
                throw new IllegalStateException("Network operation cannot commit from " + state);
            return true;
        }

        public void rollback() {
            issuingBook.checkAccess();
            if (STATE.getAndSet(this, State.ROLLED_BACK) != State.ROLLED_BACK) issuingBook.refund(this);
        }

        public enum State {RESERVED, COMMITTED, ROLLED_BACK}
    }
}
