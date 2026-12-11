package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania;

import com.circulation.prototype_eng.api.recipe.importing.botania.OrechidIgnemRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.mc1120.data.NBTConverter;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.botania.OrechidIgnemRecipePool")
public final class ZenOrechidIgnemRecipePool extends ZenRecipePool {
    private ZenOrechidIgnemRecipePool(OrechidIgnemRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenOrechidIgnemRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenOrechidIgnemRecipePool create(String id, String title, String revision, @Nullable ZenOrechidIgnemImportCallback callback) {
        return new ZenOrechidIgnemRecipePool(new OrechidIgnemRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, mana, durationTicks, oreWeights) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, mana, durationTicks, NBTConverter.from(oreWeights, true))), revision);
    }
}
