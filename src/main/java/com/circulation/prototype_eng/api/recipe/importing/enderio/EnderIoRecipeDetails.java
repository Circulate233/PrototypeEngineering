package com.circulation.prototype_eng.api.recipe.importing.enderio;

/**
 * Source metadata for a single Ender IO import. Energy values use FE.
 */
public record EnderIoRecipeDetails(String sourceId, String minimumTier, int energyInput,
                                   int energyOutputPerTick, String variant, int enchantmentLevel) {
}
