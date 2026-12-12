package com.circulation.prototype_eng.api.scheduler;

import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;

import java.util.function.Consumer;

/** ASYNC keeps the caller's execution policy. OWNER borrows the scheduler thread for this callback only. */
public enum CallbackThread {
    OWNER, ASYNC;

    public <E> void accept(Consumer<E> listener, E event) {
        if (this == OWNER) RecipeOwnerCalls.run(() -> listener.accept(event));
        else listener.accept(event);
    }
}
