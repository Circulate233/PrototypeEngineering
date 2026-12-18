package com.circulation.prototype_eng.api.network.resource;

import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2DoubleMap;
import it.unimi.dsi.fastutil.objects.Reference2DoubleMaps;
import it.unimi.dsi.fastutil.objects.Reference2DoubleOpenHashMap;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * Owner-managed double resource balances and the fixed integer machine-concurrency limit.
 * Research shares resource balances with other devices; refunds affect only the issuing tick.
 */
public final class NetworkTeamBudget implements AutoCloseable {
    private final long tick;
    private final Runnable ownerCheck;
    private final Reference2DoubleOpenHashMap<NetworkResourceType> allocated;
    private final Reference2DoubleOpenHashMap<NetworkResourceType> available;
    private final ObjectOpenHashSet<UUID> leasedMachines = new ObjectOpenHashSet<>();
    private final ObjectOpenHashSet<UUID> networkLeases = new ObjectOpenHashSet<>(1);
    private final ObjectOpenHashSet<Operation> operations = new ObjectOpenHashSet<>(1);
    private Reference2DoubleMap<NetworkResourceType> numericResources;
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
        available = new Reference2DoubleOpenHashMap<>(capacity);
        allocated = new Reference2DoubleOpenHashMap<>(capacity.size());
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
     * Borrowed read-only until the next reservation, refund or capacity update.
     */
    public Reference2DoubleMap<NetworkResourceType> availableResources() {
        ownerCheck.run();
        return available;
    }

    @SuppressWarnings("unused") // Public owner-side budget API for addons.
    public long concurrencyCapacity() {
        ownerCheck.run();
        return concurrencyCapacity;
    }

    public int usedConcurrency() {
        ownerCheck.run();
        return leasedMachines.size();
    }

    public double occupiedResource(NetworkResourceType type) {
        ownerCheck.run();
        return allocated.getDouble(type);
    }

    public boolean hasLease(UUID machineId) {
        ownerCheck.run();
        return leasedMachines.contains(machineId);
    }

    public boolean canRequestLease(UUID machineId) {
        ownerCheck.run();
        return active && (leasedMachines.contains(machineId) || leasedMachines.size() < concurrencyCapacity);
    }

    public boolean canRequestNetworkLease(UUID machineId) {
        ownerCheck.run();
        return active && (leasedMachines.contains(machineId) || concurrencyCapacity > networkLeases.size());
    }

    public long availableConcurrency(long currentSupply) {
        ownerCheck.run();
        return Math.max(0, currentSupply - networkLeases.size());
    }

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
        ownerCheck.run();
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
        ownerCheck.run();
        if (!active) return LeaseStatus.EXPIRED;
        if (leasedMachines.contains(machineId)) return LeaseStatus.ALREADY_GRANTED;
        if (leasedMachines.size() >= concurrencyCapacity) return LeaseStatus.INSUFFICIENT_CAPACITY;
        leasedMachines.add(machineId);
        return LeaseStatus.GRANTED;
    }

    public void releaseLease(UUID machineId) {
        ownerCheck.run();
        if (!networkLeases.contains(machineId)) leasedMachines.remove(machineId);
    }

    /**
     * Supply changes retain consumption and reservations, including across a drop and restoration.
     */
    public void refreshCapacity(long concurrency, Reference2DoubleMap<NetworkResourceType> supply) {
        ownerCheck.run();
        concurrencyCapacity = concurrency;
        for (var type : supply.keySet()) available.putIfAbsent(type, 0);
        for (var it = available.reference2DoubleEntrySet().fastIterator(); it.hasNext(); ) {
            var entry = it.next();
            entry.setValue(Math.max(0, supply.getDouble(entry.getKey()) - allocated.getDouble(entry.getKey())));
        }
        numericResources = supply;
    }

    public boolean canReserve(Reference2DoubleMap<NetworkResourceType> required) {
        ownerCheck.run();
        return canReserveCurrent(required);
    }

    public boolean canReserve(NetworkResourceType type, double amount) {
        ownerCheck.run();
        return canReserveCurrent(type, amount);
    }

    private boolean canReserveCurrent(NetworkResourceType type, double amount) {
        return active && amount >= 0 && Double.isFinite(amount) && available.getDouble(type) >= amount;
    }

    private boolean canReserveCurrent(Reference2DoubleMap<NetworkResourceType> required) {
        if (!active) return false;
        for (var it = Reference2DoubleMaps.fastIterator(required); it.hasNext(); ) {
            var entry = it.next();
            if (!(available.getDouble(entry.getKey()) >= entry.getDoubleValue())) return false;
        }
        return true;
    }

    /**
     * The requirement map must contain finite positive amounts and remain unchanged until the receipt reaches its final state.
     * Admission prechecks the complete vector before any debit or operation-key consumption.
     */
    public @Nullable Reservation reserve(Operation operation, Reference2DoubleMap<NetworkResourceType> required, BooleanSupplier authorized) {
        checkOperation(operation);
        if (!canReserveCurrent(required) || !authorized.getAsBoolean()) return null;
        var receipt = new Reservation(this, operation, required, null, 0, authorized);
        operations.add(operation);
        for (var it = Reference2DoubleMaps.fastIterator(required); it.hasNext(); ) {
            var entry = it.next();
            allocated.addTo(entry.getKey(), entry.getDoubleValue());
            available.addTo(entry.getKey(), -entry.getDoubleValue());
        }
        return receipt;
    }

    public @Nullable Reservation reserve(Operation operation, NetworkResourceType type, double amount, BooleanSupplier authorized) {
        checkOperation(operation);
        if (!canReserveCurrent(type, amount) || !authorized.getAsBoolean()) return null;
        var receipt = new Reservation(this, operation, null, type, amount, authorized);
        operations.add(operation);
        allocated.addTo(type, amount);
        available.addTo(type, -amount);
        return receipt;
    }

    private void checkOperation(Operation operation) {
        ownerCheck.run();
        if (operations.contains(operation))
            throw new IllegalStateException("Duplicate network operation at tick " + tick + ": " + operation);
    }

    private void refund(NetworkResourceType type, double amount) {
        allocated.addTo(type, -amount);
        available.put(type, Math.max(0, numericResources.getDouble(type) - allocated.getDouble(type)));
    }

    @Override
    public void close() {
        ownerCheck.run();
        active = false;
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
        private State state = State.RESERVED;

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
            issuingBook.ownerCheck.run();
            return state;
        }

        public boolean commit() {
            issuingBook.ownerCheck.run();
            if (state != State.RESERVED)
                throw new IllegalStateException("Network operation cannot commit from " + state);
            if (!issuingBook.active || !authorized.getAsBoolean()) return false;
            state = State.COMMITTED;
            return true;
        }

        public void rollback() {
            issuingBook.ownerCheck.run();
            if (state == State.ROLLED_BACK) return;
            if (resources == null) issuingBook.refund(single, amount);
            else for (var it = Reference2DoubleMaps.fastIterator(resources); it.hasNext(); ) {
                var entry = it.next();
                issuingBook.refund(entry.getKey(), entry.getDoubleValue());
            }
            state = State.ROLLED_BACK;
        }

        public enum State {RESERVED, COMMITTED, ROLLED_BACK}
    }
}
