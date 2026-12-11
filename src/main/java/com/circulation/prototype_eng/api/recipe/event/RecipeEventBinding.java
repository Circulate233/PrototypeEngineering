package com.circulation.prototype_eng.api.recipe.event;

import com.circulation.prototype_eng.api.machine.event.MachineEvent;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

public record RecipeEventBinding<E extends MachineEvent>(Class<E> type, Function<E, ProcessResult> handler) {
    public RecipeEventBinding {
        Objects.requireNonNull(type);
        Objects.requireNonNull(handler);
    }

    public static <E extends RecipeEvent> RecipeEventBinding<E> control(Class<E> type, RecipeCallback<E> callback) {
        Objects.requireNonNull(callback);
        return new RecipeEventBinding<>(type, callback::handle);
    }

    public static <E extends MachineEvent> RecipeEventBinding<E> observer(Class<E> type, Consumer<E> callback) {
        Objects.requireNonNull(callback);
        return new RecipeEventBinding<>(type, event -> {
            callback.accept(event);
            return ProcessResult.SUCCESS;
        });
    }

    public void accept(MachineEvent event) {
        if (!type.isInstance(event)) return;
        var result = Objects.requireNonNull(handler.apply(type.cast(event)), "Recipe callback result");
        if (event instanceof RecipeEvent controlled) controlled.acceptResult(result);
        else if (result != ProcessResult.SUCCESS)
            throw new IllegalStateException("Notification cannot reject a settled operation");
    }
}
