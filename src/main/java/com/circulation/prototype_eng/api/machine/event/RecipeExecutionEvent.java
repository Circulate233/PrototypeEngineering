package com.circulation.prototype_eng.api.machine.event;

import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import org.jetbrains.annotations.Nullable;

public record RecipeExecutionEvent(RecipeProcess process, Kind kind, @Nullable RecipeStage stage,
                                   ProcessResult result) implements MachineEvent {
    public enum Kind { STARTED, TICKED, FINISHED, BLOCKED, FAILED, CANCELLED }

    @Override
    public MachineInstance machine() {
        return process.owner();
    }
}
