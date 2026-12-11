package com.circulation.prototype_eng.api.recipe.event;

import com.circulation.prototype_eng.api.machine.attribute.StandardMachineAttributes;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;

import java.util.LinkedHashMap;

public final class RecipeCheckEvent extends RecipeEvent {
    public RecipeCheckEvent(RecipeProcess process, Phase phase) {
        super(process, phase, RecipeStage.START);
    }

    public void setParallelism(int value) {
        if (phase() != Phase.PRE || value < 1)
            throw new IllegalArgumentException("Parallelism changes require a positive PRE value");
        var id = StandardMachineAttributes.PROCESS_PARALLELISM;
        var attributes = process().attributes();
        var previous = attributes.localSnapshot().get(id);
        addTransaction(new RequirementTransaction() {
            @Override
            public ProcessResult result() {
                return ProcessResult.SUCCESS;
            }

            @Override
            public void commit() {
            }

            @Override
            public void rollback() {
                var restored = new LinkedHashMap<>(attributes.localSnapshot());
                if (previous == null) restored.remove(id);
                else restored.put(id, previous);
                attributes.restoreLocal(restored);
            }
        });
        attributes.setResolvedBase(id, value);
    }
}
