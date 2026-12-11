package com.circulation.prototype_eng.api.recipe.requirement;

import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;

@FunctionalInterface
public interface RecipeCondition {
    /**
     * A side-effect-free admission check, repeated with the selected parallelism at START.
     */
    ProcessResult check(RecipeProcess process, int parallelism);
}
