package com.circulation.prototype_eng.integration.bloodmagic;

import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.api.storage.StorageContext;
import com.circulation.prototype_eng.api.storage.StorageFence;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.Nullable;

final class BloodMagicBalance {
    private final StorageContext context = new StorageContext(() -> {
    }, true);
    private final ObjectArrayList<Token> holds = new ObjectArrayList<>(2);

    StorageContext context() {
        return context;
    }

    @SuppressWarnings("ReturnOfInnerClass") // Settlement needs the token tied to this balance's shared holdings.
    @Nullable ResourceReservation reserve(Access access, double taken, double supplied, double floor, double ceiling) {
        if (!context.tryRecipeLock()) return null;
        try {
            if (!access.valid() || !allowsChange(access.read(), taken, supplied, floor, ceiling, null)) return null;
            var token = new Token(access, taken, supplied, floor, ceiling);
            context.reserveChanges(3);
            holds.add(token);
            context.changed();
            return token;
        } finally {
            context.unlock();
        }
    }

    private boolean allowsChange(double current, double taken, double supplied, double floor, double ceiling, @Nullable Token applying) {
        if (!Double.isFinite(current) || current < 0)
            throw new IllegalStateException("Invalid Blood Magic resource balance: " + current);
        double available = current;
        double occupied = current;
        for (int i = 0; i < holds.size(); i++) {
            var token = holds.get(i);
            if (token == applying || token.state == State.EXPOSED) continue;
            double reserved = token.state == State.RESERVED ? token.delta : -token.delta;
            if (reserved < 0) available += reserved;
            else occupied += reserved;
        }
        double delta = supplied - taken;
        double next = current + delta;
        return (taken == 0 && floor == 0 || available >= taken + floor)
            && (supplied == 0 || occupied + delta <= ceiling)
            && Double.isFinite(next) && (delta == 0 || next != current);
    }

    private enum State {RESERVED, APPLIED, EXPOSED, COMPLETED, ROLLED_BACK}

    interface Access {
        boolean valid();

        double read();

        void write(double amount);
    }

    private final class Token implements ResourceReservation {
        private final Access access;
        private final double taken;
        private final double supplied;
        private final double delta;
        private final double floor;
        private final double ceiling;
        private State state = State.RESERVED;
        private int changes = 3;
        private boolean writing;
        private double before;
        private double after;
        private @Nullable StorageFence fence;

        private Token(Access access, double taken, double supplied, double floor, double ceiling) {
            this.access = access;
            this.taken = taken;
            this.supplied = supplied;
            this.delta = supplied - taken;
            this.floor = floor;
            this.ceiling = ceiling;
        }

        @Override
        public StorageContext context() {
            return context;
        }

        @Override
        public boolean supportsSequentialUse() {
            return true;
        }

        @Override
        public boolean canApply() {
            context.requireLock();
            return state == State.RESERVED && access.valid() && allowsChange(access.read(), taken, supplied, floor, ceiling, this);
        }

        @Override
        public void apply() {
            context.requireLock();
            if (!canApply())
                throw new IllegalStateException("Blood Magic balance changed before the recipe could settle");
            context.requireReservedChange(changes);
            before = access.read();
            if (delta != 0) {
                writing = true;
                access.write(before + delta);
                writing = false;
            }
            after = access.read();
            state = State.APPLIED;
            context.reservedChanged(changes--, false);
        }

        @Override
        public void exposeApplied() {
            require(State.APPLIED);
            context.requireReservedChange(changes);
            fence = context.retainSequentialReservation();
            state = State.EXPOSED;
            context.reservedChanged(changes--, false);
        }

        @Override
        public void complete() {
            requireApplied();
            settle(State.COMPLETED);
        }

        @Override
        public void rollback() {
            context.requireLock();
            context.requireReservedChange(changes);
            if (writing) throw new IllegalStateException("Blood Magic balance write has an unknown outcome");
            if (state != State.RESERVED) {
                requireApplied();
                if (after != before) {
                    double current = access.read();
                    double restored = current == after ? before : current - (after - before);
                    if (!Double.isFinite(restored) || restored < 0)
                        throw new IllegalStateException("External Blood Magic changes prevent a complete recipe rollback");
                    writing = true;
                    access.write(restored);
                    writing = false;
                }
            }
            settle(State.ROLLED_BACK);
        }

        private void require(State expected) {
            context.requireLock();
            if (state != expected || writing)
                throw new IllegalStateException("Unexpected Blood Magic reservation state");
        }

        private void requireApplied() {
            require(state == State.EXPOSED ? State.EXPOSED : State.APPLIED);
            if (fence != null && context.requireFenceAccess() != fence)
                throw new IllegalStateException("Blood Magic reservation belongs to another sequence");
        }

        private void settle(State next) {
            context.requireReservedChange(changes);
            if (!holds.remove(this)) throw new IllegalStateException("Blood Magic reservation is no longer held");
            state = next;
            context.reservedChanged(changes, true);
            changes = 0;
            if (fence != null) {
                context.releaseSequentialReservation(fence);
                fence = null;
            }
        }

        @Override
        public Resolution resolution() {
            context.requireLock();
            if (writing) return Resolution.UNKNOWN;
            return switch (state) {
                case RESERVED -> Resolution.RESERVED;
                case APPLIED, EXPOSED -> Resolution.APPLIED;
                case COMPLETED -> Resolution.COMPLETED;
                case ROLLED_BACK -> Resolution.ROLLED_BACK;
            };
        }
    }
}
