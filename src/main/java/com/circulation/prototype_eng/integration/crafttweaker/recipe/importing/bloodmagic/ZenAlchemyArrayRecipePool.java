package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.bloodmagic;

import com.circulation.prototype_eng.api.recipe.importing.bloodmagic.AlchemyArrayRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.bloodmagic.AlchemyArrayRecipePool")
public final class ZenAlchemyArrayRecipePool extends ZenRecipePool {
    private ZenAlchemyArrayRecipePool(AlchemyArrayRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenAlchemyArrayRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenAlchemyArrayRecipePool create(String id, String title, String revision, @Nullable ZenAlchemyArrayImportCallback callback) {
        return new ZenAlchemyArrayRecipePool(new AlchemyArrayRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, durationTicks, circleTexture, effectId, requiresAdapter) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, durationTicks, circleTexture, effectId, requiresAdapter)), revision);
    }
}
