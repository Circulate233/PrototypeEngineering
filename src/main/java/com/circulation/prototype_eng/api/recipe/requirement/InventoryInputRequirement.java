package com.circulation.prototype_eng.api.recipe.requirement;

import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;

import java.util.List;
import java.util.Objects;

/**
 * Both callbacks must be pure. Admission can evaluate multiple parallel counts before START.
 */
public record InventoryInputRequirement(Check check, Consumption consumption) {
    public InventoryInputRequirement {
        Objects.requireNonNull(check);
        Objects.requireNonNull(consumption);
    }

    @FunctionalInterface
    public interface Check {
        ProcessResult evaluate(List<GenericStack> available, int parallelism);
    }

    @FunctionalInterface
    public interface Consumption {
        /**
         * Append the total quantities for this parallel count.
         */
        void select(List<GenericStack> available, int parallelism, List<GenericStack> consumed);
    }
}
