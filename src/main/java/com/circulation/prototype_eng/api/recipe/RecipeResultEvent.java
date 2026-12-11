package com.circulation.prototype_eng.api.recipe;

import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;

import java.util.List;

@FunctionalInterface
public interface RecipeResultEvent {
    /**
     * Inputs are held START quantities. Edits to outputs apply to this execution only.
     */
    void prepare(RecipeProcess process, List<GenericStack> inputs, List<GenericStack> outputs);
}
