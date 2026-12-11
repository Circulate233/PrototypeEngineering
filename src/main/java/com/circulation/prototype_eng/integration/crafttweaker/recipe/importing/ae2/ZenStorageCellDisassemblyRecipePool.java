package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.api.recipe.importing.ae2.StorageCellDisassemblyRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.minecraft.CraftTweakerMC;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.ae2.StorageCellDisassemblyRecipePool")
public final class ZenStorageCellDisassemblyRecipePool extends ZenRecipePool {
    private ZenStorageCellDisassemblyRecipePool(StorageCellDisassemblyRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenStorageCellDisassemblyRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenStorageCellDisassemblyRecipePool create(String id, String title, String revision, @Nullable ZenStorageCellDisassemblyImportCallback callback) {
        return new ZenStorageCellDisassemblyRecipePool(new StorageCellDisassemblyRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, cell, components, portable) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, CraftTweakerMC.getIItemStack(cell), ZenAeRecipeInputs.stacks(components), portable)), revision);
    }
}
