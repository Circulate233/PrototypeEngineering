package com.circulation.prototype_eng.api.recipe.event;

import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;

public final class RecipeFinishEvent extends RecipeEvent {
    public RecipeFinishEvent(RecipeProcess process, Phase phase) {
        super(process, phase, RecipeStage.END);
    }
}
