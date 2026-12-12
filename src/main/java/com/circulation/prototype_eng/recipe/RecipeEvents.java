package com.circulation.prototype_eng.recipe;

import com.circulation.prototype_eng.api.machine.event.MachineEvent;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.recipe.event.RecipeCheckEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeFailureEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeFinishEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeOutputEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeStartEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeTickEvent;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementContinuation;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.storage.ResourceTransactions;
import org.jetbrains.annotations.Nullable;

public final class RecipeEvents {
    private RecipeEvents() {
    }

    public static boolean present(RecipeProcess process) {
        var type = process.owner().type();
        return !process.recipe().events().isEmpty() || type != null && type.hasRecipeEvents();
    }

    public static boolean handles(RecipeProcess process, Class<? extends MachineEvent> event) {
        var type = process.owner().type();
        if (type != null && type.handles(event)) return true;
        var handlers = process.recipe().events();
        for (int i = 0; i < handlers.size(); i++)
            if (handlers.get(i).type().isAssignableFrom(event)) return true;
        return false;
    }

    public static <E extends RecipeEvent> E dispatch(E event) {
        if (!handles(event.process(), event.getClass())) return event;
        try {
            var type = event.machine().type();
            if (type != null) type.dispatchEvent(event);
            for (var binding : event.process().recipe().events()) {
                if (event.propagationStopped()) break;
                binding.accept(event);
            }
            return event;
        } catch (RuntimeException | Error failure) {
            try {
                event.rollback();
            } catch (RuntimeException | Error cleanup) {
                if (failure != cleanup) failure.addSuppressed(cleanup);
            }
            try {
                ResourceTransactions.rollback(event.reservations());
            } catch (RuntimeException | Error cleanup) {
                if (failure != cleanup) failure.addSuppressed(cleanup);
            }
            PrototypeEngineering.LOGGER.error("Recipe event {} failed for {}", event.getClass().getSimpleName(), event.process().recipe().id(), failure);
            throw failure;
        }
    }

    public static RequirementTransaction before(RecipeProcess process, RecipeStage stage) {
        if (!present(process) || process.probing() && stage != RecipeStage.START) return RequirementTransaction.SUCCESS;
        return switch (stage) {
            case START -> dispatch(new RecipeCheckEvent(process, RecipeEvent.Phase.PRE));
            case TICK -> dispatch(new RecipeTickEvent(process, RecipeEvent.Phase.PRE));
            case END -> RequirementTransaction.SUCCESS;
        };
    }

    public static RequirementTransaction tail(RecipeProcess process, RecipeStage stage) {
        if (!present(process)) return RequirementTransaction.SUCCESS;
        return new RequirementTransaction() {
            private int step;
            private final RequirementContinuation continuation = () -> {
                int current = step++;
                if (stage == RecipeStage.START) {
                    if (current == 0) return dispatch(new RecipeCheckEvent(process, RecipeEvent.Phase.POST));
                    if (current == 1 && !process.probing())
                        return dispatch(new RecipeStartEvent(process, RecipeEvent.Phase.POST));
                    return null;
                }
                if (current != 0) return null;
                if (process.probing()) return RequirementTransaction.SUCCESS;
                return stage == RecipeStage.TICK ? dispatch(new RecipeTickEvent(process, RecipeEvent.Phase.POST))
                    : dispatch(new RecipeFinishEvent(process, RecipeEvent.Phase.POST));
            };

            @Override
            public RequirementContinuation continuation() {
                return continuation;
            }

            @Override
            public ProcessResult result() {
                return ProcessResult.SUCCESS;
            }

            @Override
            public void commit() {
            }

            @Override
            public void rollback() {
            }
        };
    }

    public static void output(RecipeOutputEvent event) {
        try {
            var type = event.machine().type();
            if (type != null) type.dispatchEvent(event);
            for (var binding : event.process().recipe().events()) binding.accept(event);
        } catch (RuntimeException | Error failure) {
            PrototypeEngineering.LOGGER.error("Recipe output event failed for {}", event.process().recipe().id(), failure);
            throw failure;
        }
    }

    public static @Nullable RecipeFailureEvent failure(RecipeProcess process, RecipeStage stage, ProcessResult result,
                                                       boolean rejectedByStage) {
        return present(process) ? dispatch(new RecipeFailureEvent(process, stage, result, rejectedByStage)) : null;
    }
}
