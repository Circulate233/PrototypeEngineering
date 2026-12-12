package com.circulation.prototype_eng.api.recipe.event;

import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import com.circulation.prototype_eng.api.machine.event.MachineEvent;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

public record RecipeEventBinding<E extends MachineEvent>(Class<E> type, CallbackThread thread, Function<E, ProcessResult> handler) {
    @SuppressWarnings("unused")
    public RecipeEventBinding(Class<E> type, Function<E, ProcessResult> handler) {
        this(type, CallbackThread.OWNER, handler);
    }

    public RecipeEventBinding {
        Objects.requireNonNull(type);
        Objects.requireNonNull(thread);
        Objects.requireNonNull(handler);
    }

    public static <E extends RecipeEvent> RecipeEventBinding<E> control(Class<E> type, RecipeCallback<E> callback) {
        return control(type, CallbackThread.OWNER, callback);
    }

    public static <E extends RecipeEvent> RecipeEventBinding<E> control(Class<E> type, CallbackThread thread, RecipeCallback<E> callback) {
        Objects.requireNonNull(callback);
        return new RecipeEventBinding<>(type, thread, callback::handle);
    }

    public static <E extends MachineEvent> RecipeEventBinding<E> observer(Class<E> type, Consumer<E> callback) {
        return observer(type, CallbackThread.OWNER, callback);
    }

    public static <E extends MachineEvent> RecipeEventBinding<E> observer(Class<E> type, CallbackThread thread, Consumer<E> callback) {
        Objects.requireNonNull(callback);
        return new RecipeEventBinding<>(type, thread, event -> {
            callback.accept(event);
            return ProcessResult.SUCCESS;
        });
    }

    public void accept(MachineEvent event) {
        if (!type.isInstance(event)) return;
        var value = type.cast(event);
        var result = Objects.requireNonNull(thread == CallbackThread.OWNER
            ? RecipeOwnerCalls.call(() -> handler.apply(value)) : handler.apply(value), "Recipe callback result");
        if (event instanceof RecipeEvent controlled) controlled.acceptResult(result);
        else if (result != ProcessResult.SUCCESS)
            throw new IllegalStateException("Notification cannot reject a settled operation");
    }
}
