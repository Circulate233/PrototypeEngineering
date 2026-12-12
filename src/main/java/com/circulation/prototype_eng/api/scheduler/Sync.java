package com.circulation.prototype_eng.api.scheduler;

import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.scheduler.TaskScheduler;

import java.util.Objects;
import java.util.function.Supplier;

@SuppressWarnings("resource") // The server session owns the borrowed scheduler.
public final class Sync {
    private Sync() {
    }

    /** Queues independent work after the batch exits. This action is outside the recipe transaction. */
    public static void addSyncTask(Runnable action) {
        Objects.requireNonNull(action);
        TaskScheduler.current().runAtBoundary(() -> {
            try {
                action.run();
            } catch (RuntimeException failure) {
                PrototypeEngineering.LOGGER.error("Scheduled main-thread action failed", failure);
            }
        });
    }

    /** Waits for one owner action inside a managed machine or recipe callback. */
    public static void runSync(Runnable action) {
        if (RecipeOwnerCalls.onWorker()) RecipeOwnerCalls.run(action);
        else {
            TaskScheduler.current().requireOwner();
            action.run();
        }
    }

    public static <T> T callSync(Supplier<T> action) {
        if (RecipeOwnerCalls.onWorker()) return RecipeOwnerCalls.call(action);
        TaskScheduler.current().requireOwner();
        return action.get();
    }
}
