package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.enderio;

import com.circulation.prototype_eng.api.recipe.importing.enderio.EnderIoRecipeDetails;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.enderio.EnderIoRecipeDetails")
public final class ZenEnderIoRecipeDetails {
    private final EnderIoRecipeDetails details;

    ZenEnderIoRecipeDetails(EnderIoRecipeDetails details) {
        this.details = details;
    }

    @ZenGetter("sourceId")
    public String sourceId() {
        return details.sourceId();
    }

    @ZenGetter("minimumTier")
    public String minimumTier() {
        return details.minimumTier();
    }

    @ZenGetter("energyInput")
    public int energyInput() {
        return details.energyInput();
    }

    @ZenGetter("energyOutputPerTick")
    public int energyOutputPerTick() {
        return details.energyOutputPerTick();
    }

    @ZenGetter("variant")
    public String variant() {
        return details.variant();
    }

    @ZenGetter("enchantmentLevel")
    public int enchantmentLevel() {
        return details.enchantmentLevel();
    }
}
