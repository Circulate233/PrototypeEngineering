package com.circulation.prototype_eng.api.recipe.event;

import com.circulation.prototype_eng.api.machine.event.MachineEvent;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

public record RecipeEventBinding<E extends MachineEvent>(Class<E> type, CallbackThread thread, Function<E, ProcessResult> handler) {
    public RecipeEventBinding {
        Objects.requireNonNull(type);
        Objects.requireNonNull(thread);
        Objects.requireNonNull(handler);
    }

    public static <E extends RecipeEvent> RecipeEventBinding<E> control(Class<E> type, CallbackThread thread, RecipeCallback<E> callback) {
        Objects.requireNonNull(callback);
        return new RecipeEventBinding<>(type, thread, callback::handle);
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
        if (thread == CallbackThread.OWNER && RecipeOwnerCalls.onWorker()) RecipeOwnerCalls.run(() -> invoke(event));
        else invoke(event);
    }

    public static void dispatch(List<RecipeEventBinding<?>> handlers, MachineEvent event) {
        for (int i = 0, size = handlers.size(); i < size; ) {
            if (event instanceof RecipeEvent controlled && controlled.propagationStopped()) break;
            var binding = handlers.get(i++);
            if (!binding.type.isInstance(event)) continue;
            if (binding.thread != CallbackThread.OWNER || !RecipeOwnerCalls.onWorker()) {
                binding.invoke(event);
                continue;
            }
            int start = i - 1;
            while (i < size) {
                var next = handlers.get(i);
                if (next.thread != CallbackThread.OWNER && next.type.isInstance(event)) break;
                i++;
            }
            int end = i;
            RecipeOwnerCalls.run(() -> {
                for (int index = start; index < end; index++) {
                    if (event instanceof RecipeEvent controlled && controlled.propagationStopped()) break;
                    var current = handlers.get(index);
                    if (current.type.isInstance(event)) current.invoke(event);
                }
            });
        }
    }

    private void invoke(MachineEvent event) {
        var result = Objects.requireNonNull(handler.apply(type.cast(event)), "Recipe callback result");
        if (event instanceof RecipeEvent controlled) controlled.acceptResult(result);
        else if (result != ProcessResult.SUCCESS)
            throw new IllegalStateException("Notification cannot reject a settled operation");
    }
}
