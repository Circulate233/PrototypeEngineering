package com.circulation.prototype_eng.api.recipe.event;

import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;

public final class RecipeStartEvent extends RecipeEvent {
    public RecipeStartEvent(RecipeProcess process, Phase phase) {
        super(process, phase, RecipeStage.START);
    }
}
