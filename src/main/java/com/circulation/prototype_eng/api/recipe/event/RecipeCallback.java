package com.circulation.prototype_eng.api.recipe.event;

import com.circulation.prototype_eng.api.recipe.process.ProcessResult;

/**
 * Returns a non-null stage decision. Failure notifications preserve their rejection when SUCCESS is returned.
 */
@FunctionalInterface
public interface RecipeCallback<E extends RecipeEvent> {
    ProcessResult handle(E event);
}
