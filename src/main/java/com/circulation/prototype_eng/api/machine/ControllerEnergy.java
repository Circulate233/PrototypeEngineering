package com.circulation.prototype_eng.api.machine;

import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.storage.ReservationResult;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.api.storage.ResourceTransactions;
import com.circulation.prototype_eng.api.storage.StorageContext;
import com.circulation.prototype_eng.api.transaction.ReservedTransaction;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Owner-side controller upkeep. A successful payment is charged at most once per server tick.
 * List arguments and results, including nested lists, must support constant-time indexed access.
 */
public final class ControllerEnergy {
    private long paidTick = Long.MIN_VALUE;
    private final ReferenceOpenHashSet<StorageContext> visited = new ReferenceOpenHashSet<>();

    public boolean canPay(MachineInstance machine, long tick) {
        long remaining = machine.networkEnergy(machine.energyPerTick());
        if (remaining == 0 || paidTick == tick) return true;
        visited.clear();
        var elements = MachineHatches.get(machine).energyInputs();
        for (int index = 0; index < elements.size(); index++) {
            var source = elements.get(index);
            var context = source.context();
            if (!source.isValid() || !visited.add(context)) continue;
            context.lock();
            try {
                var snapshot = source.energySnapshot();
                remaining -= Math.min(remaining, snapshot.availableEnergy());
            } finally {
                context.unlock();
            }
            if (remaining == 0) return true;
        }
        return false;
    }

    /**
     * Call with no other payment outstanding for this controller. Null means insufficient FE.
     */
    public @Nullable Payment reserve(MachineInstance machine, long tick) {
        return reserve(machine, tick, machine.energyPerTick());
    }

    /**
     * Explicit nonnegative subsystem cost; the machine itself need not have an upkeep fee.
     */
    public @Nullable Payment reserve(MachineInstance machine, long tick, long remaining) {
        remaining = machine.networkEnergy(remaining);
        if (remaining == 0 || paidTick == tick) return Payment.FREE;
        ObjectArrayList<ResourceReservation> tokens = null;
        visited.clear();
        try {
            var elements2 = MachineHatches.get(machine).energyInputs();
            for (int index2 = 0; index2 < elements2.size(); index2++) {
                var source = elements2.get(index2);
                var context = source.context();
                if (!source.isValid() || !visited.add(context)) continue;
                context.lock();
                try {
                    var snapshot = source.energySnapshot();
                    long amount = Math.min(remaining, snapshot.availableEnergy());
                    if (amount == 0) continue;
                    var reserved = source.reserveExtractEnergy(snapshot, amount);
                    if (reserved.status() != ReservationResult.Status.ACCEPTED) break;
                    if (tokens == null) tokens = new ObjectArrayList<>();
                    tokens.add(reserved.reservation());
                    remaining -= amount;
                } finally {
                    context.unlock();
                }
                if (remaining == 0) return new Payment(this, paidTick, tick, tokens);
            }
        } catch (RuntimeException | Error failure) {
            if (tokens != null) {
                try {
                    ResourceTransactions.rollback(tokens);
                } catch (RuntimeException | Error cleanup) {
                    if (cleanup != failure) failure.addSuppressed(cleanup);
                }
            }
            throw failure;
        }
        if (tokens != null) ResourceTransactions.rollback(tokens);
        return null;
    }

    /**
     * ResourceBatch settles tokens; commit/rollback below only update the tick receipt.
     */
    public static final class Payment implements ReservedTransaction {
        public static final Payment FREE = new Payment(null, 0, 0, List.of());
        private final @Nullable ControllerEnergy owner;
        private final long previousTick;
        private final long tick;
        private final List<ResourceReservation> reservations;
        private boolean committed;
        private Resolution resolution = Resolution.REVERSIBLE;

        private Payment(@Nullable ControllerEnergy owner, long previousTick, long tick, List<ResourceReservation> reservations) {
            this.owner = owner;
            this.previousTick = previousTick;
            this.tick = tick;
            this.reservations = reservations;
        }

        @Override
        public List<ResourceReservation> reservations() {
            return reservations;
        }

        @Override
        @SuppressWarnings("DataFlowIssue")
        public void commit() {
            owner.paidTick = tick;
            committed = true;
        }

        @Override
        public void complete() {
            resolution = Resolution.COMPLETED;
        }

        @Override
        @SuppressWarnings("DataFlowIssue")
        public void rollback() {
            if (committed) owner.paidTick = previousTick;
            committed = false;
            resolution = Resolution.ROLLED_BACK;
        }

        @Override
        public Resolution resolution() {
            return resolution;
        }
    }
}
