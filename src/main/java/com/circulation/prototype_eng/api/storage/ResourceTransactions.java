package com.circulation.prototype_eng.api.storage;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;

import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Ordered per-storage locks make staged application/compensation invisible to other threads.
 * Call without already holding a storage lock; participants must honor the reservation contract.
 */
public final class ResourceTransactions {
    private static final Runnable NO_OP = () -> {
    };
    private static final BooleanSupplier ACCEPT = () -> true;
    private static final Comparator<StorageContext> LOCK_ORDER = Comparator.comparingLong(StorageContext::order);

    private ResourceTransactions() {
    }

    public static boolean commit(List<? extends ResourceReservation> reservations) {
        return commit(reservations, NO_OP, NO_OP, NO_OP);
    }

    /**
     * Apply all reservations, then reversible business changes, before releasing any compensation
     * rights. Business rollback runs before reverse token rollback, under all participant locks.
     * Completion must not fail; if it does, all remaining completions are still attempted and faults
     * are aggregated. Completion/notification faults never trigger rollback.
     * Callbacks may access only enrolled storage domains and must not wait for another execution lane.
     */
    public static boolean commit(List<? extends ResourceReservation> reservations, Runnable apply,
                                 Runnable complete, Runnable rollback) {
        return commit(reservations, ACCEPT, apply, complete, rollback);
    }

    /**
     * Prepares reversible business effects after source application, while holding all domain locks.
     * False rolls back business and sources normally without entering any ordinary business commit.
     * The preparation is attempted once; a failure also takes the existing compensation path.
     */
    public static boolean commit(List<? extends ResourceReservation> reservations, BooleanSupplier prepareCommit,
                                 Runnable apply, Runnable complete, Runnable rollback) {
        return commit(reservations, prepareCommit, ACCEPT, apply, complete, rollback);
    }

    /**
     * A read-only validation after all business commits retains the same full compensation boundary.
     */
    public static boolean commit(List<? extends ResourceReservation> reservations, BooleanSupplier prepareCommit,
                                 BooleanSupplier validateCommit, Runnable apply, Runnable complete, Runnable rollback) {
        return settle(reservations, true, prepareCommit, validateCommit, apply, complete, rollback);
    }

    public static void rollback(List<? extends ResourceReservation> reservations) {
        rollback(reservations, NO_OP);
    }

    public static void rollback(List<? extends ResourceReservation> reservations, Runnable rollback) {
        settle(reservations, false, ACCEPT, ACCEPT, NO_OP, NO_OP, rollback);
    }

    private static boolean settle(List<? extends ResourceReservation> reservations, boolean commit,
                                  BooleanSupplier prepareCommit, BooleanSupplier validateCommit,
                                  Runnable apply, Runnable complete, Runnable rollback) {
        // Take ownership before calling context(): a participant may mutate the caller's list.
        List<? extends ResourceReservation> participants = switch (reservations.size()) {
            case 0 -> List.of();
            case 1 -> List.of(reservations.getFirst());
            case 2 -> List.of(reservations.getFirst(), reservations.getLast());
            default -> new ObjectArrayList<>(reservations);
        };
        var ordered = domains(participants);
        StorageContext.lockAll(ordered);
        Throwable primary = null;
        try {
            if (!commit) {
                rollbackAll(participants, rollback, null);
                return false;
            }
            boolean accepted = true;
            try {
                for (int index2 = 0; index2 < participants.size(); index2++) {
                    var reservation = participants.get(index2);
                    if (!reservation.canApply()) {
                        accepted = false;
                        break;
                    }
                }
                if (accepted) {
                    for (int index = 0; index < participants.size(); index++) {
                        var reservation = participants.get(index);
                        reservation.apply();
                    }
                    accepted = prepareCommit.getAsBoolean();
                    if (accepted) {
                        apply.run();
                        accepted = validateCommit.getAsBoolean();
                    }
                }
            } catch (RuntimeException | Error failure) {
                rollbackAll(participants, rollback, failure);
                throw failure;
            }
            if (!accepted) {
                rollbackAll(participants, rollback, null);
                return false;
            }
            // Crossing this boundary relinquishes compensation rights. Never roll back a terminal token.
            completeAll(participants, complete);
            return true;
        } catch (RuntimeException | Error failure) {
            primary = failure;
            throw failure;
        } finally {
            for (int i = ordered.size() - 1; i >= 0; i--) {
                ordered.get(i).unlockDeferred();
            }
            publishAll(ordered, primary);
        }
    }

    private static List<StorageContext> domains(List<? extends ResourceReservation> participants) {
        int count = participants.size();
        if (count == 0) return List.of();
        if (count == 1) return List.of(participants.getFirst().context());
        if (count == 2) {
            var first = participants.getFirst();
            var second = participants.getLast();
            if (first == second) throw new IllegalArgumentException("Repeated reservation token");
            var a = first.context();
            var b = second.context();
            if (a == b) return List.of(a);
            return a.order() < b.order() ? List.of(a, b) : List.of(b, a);
        }
        var tokens = new ReferenceOpenHashSet<ResourceReservation>(count);
        var domains = new ReferenceOpenHashSet<StorageContext>(count);
        for (int index = 0; index < count; index++) {
            var reservation = participants.get(index);
            if (!tokens.add(reservation)) throw new IllegalArgumentException("Repeated reservation token");
            domains.add(reservation.context());
        }
        var ordered = new ObjectArrayList<>(domains);
        ordered.sort(LOCK_ORDER);
        return ordered;
    }

    private static void completeAll(List<? extends ResourceReservation> reservations, Runnable complete) {
        Throwable failure = null;
        try {
            complete.run();
        } catch (RuntimeException | Error completion) {
            failure = completion;
        }
        for (int index4 = 0; index4 < reservations.size(); index4++) {
            var reservation = reservations.get(index4);
            try {
                reservation.complete();
            } catch (RuntimeException | Error completion) {
                failure = accumulate(failure, completion);
            }
        }
        rethrow(failure);
    }

    private static void publishAll(List<StorageContext> contexts, Throwable primary) {
        Throwable failure = primary;
        for (int index1 = 0; index1 < contexts.size(); index1++) {
            var context = contexts.get(index1);
            try {
                context.publishChanges();
            } catch (RuntimeException | Error notification) {
                failure = accumulate(failure, notification);
            }
        }
        if (primary == null) {
            rethrow(failure);
        }
    }

    private static void rollbackAll(List<? extends ResourceReservation> reservations, Runnable rollback,
                                    Throwable primary) {
        Throwable failure = primary;
        try {
            rollback.run();
        } catch (RuntimeException | Error cleanup) {
            failure = accumulate(failure, cleanup);
        }
        for (int i = reservations.size() - 1; i >= 0; i--) {
            try {
                reservations.get(i).rollback();
            } catch (RuntimeException | Error cleanup) {
                failure = accumulate(failure, cleanup);
            }
        }
        if (primary == null) {
            rethrow(failure);
        }
    }

    private static Throwable accumulate(Throwable primary, Throwable secondary) {
        if (primary == null) {
            return secondary;
        }
        if (primary != secondary) {
            primary.addSuppressed(secondary);
        }
        return primary;
    }

    private static void rethrow(Throwable failure) {
        if (failure instanceof RuntimeException runtime) {
            throw runtime;
        }
        if (failure instanceof Error error) {
            throw error;
        }
    }
}
