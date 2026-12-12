package com.circulation.prototype_eng.api.recipe;

import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;

import java.util.List;

@FunctionalInterface
public interface RecipeResultEvent {
    default CallbackThread thread() {
        return CallbackThread.OWNER;
    }

    /**
     * Inputs are held START quantities. Edits to outputs apply to this execution only.
     */
    void prepare(RecipeProcess process, List<GenericStack> inputs, List<GenericStack> outputs);
}
