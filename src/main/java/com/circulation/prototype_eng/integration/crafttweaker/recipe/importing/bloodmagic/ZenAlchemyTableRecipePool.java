package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.bloodmagic;

import com.circulation.prototype_eng.api.recipe.importing.bloodmagic.AlchemyTableRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.bloodmagic.AlchemyTableRecipePool")
public final class ZenAlchemyTableRecipePool extends ZenRecipePool {
    private ZenAlchemyTableRecipePool(AlchemyTableRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenAlchemyTableRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenAlchemyTableRecipePool create(String id, String title, String revision, @Nullable ZenAlchemyTableImportCallback callback) {
        return new ZenAlchemyTableRecipePool(new AlchemyTableRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, minimumOrbTier, lifeEssence, durationTicks, nativeRecipeClass, requiresAdapter) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, minimumOrbTier, lifeEssence, durationTicks, nativeRecipeClass, requiresAdapter)), revision);
    }
}
