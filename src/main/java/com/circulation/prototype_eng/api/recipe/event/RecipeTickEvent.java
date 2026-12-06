package com.circulation.prototype_eng.api.recipe.event;

import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;

public final class RecipeTickEvent extends RecipeEvent {
    public RecipeTickEvent(RecipeProcess process, Phase phase) {
        super(process, phase, RecipeStage.TICK);
    }
}
