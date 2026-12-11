package com.circulation.prototype_eng.api.recipe.event;

import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.event.MachineEvent;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;

import java.util.List;

public record RecipeOutputEvent(RecipeProcess process, List<GenericStack> inputs,
                                List<GenericStack> outputs) implements MachineEvent {
    public RecipeOutputEvent {
        inputs = List.copyOf(inputs);
    }

    @Override
    public MachineInstance machine() {
        return process.owner();
    }
}
