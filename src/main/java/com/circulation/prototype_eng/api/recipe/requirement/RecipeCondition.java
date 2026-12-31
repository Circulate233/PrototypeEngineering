package com.circulation.prototype_eng.api.recipe.requirement;

import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;

import java.util.Objects;

@FunctionalInterface
public interface RecipeCondition {
    /**
     * A side-effect-free admission check, repeated with the selected parallelism at START.
     */
    ProcessResult check(RecipeProcess process, int parallelism);

    default boolean requiresOwnerThread() {
        return false;
    }

    static RecipeCondition onOwner(RecipeCondition condition) {
        Objects.requireNonNull(condition);
        return new RecipeCondition() {
            @Override
            public boolean requiresOwnerThread() {
                return true;
            }

            @Override
            public ProcessResult check(RecipeProcess process, int parallelism) {
                return condition.check(process, parallelism);
            }
        };
    }
}
