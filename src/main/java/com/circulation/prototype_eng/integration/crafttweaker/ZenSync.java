package com.circulation.prototype_eng.integration.crafttweaker;

import com.circulation.prototype_eng.api.scheduler.Sync;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeEventAction;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.data.IData;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods.prototype_eng.Sync")
@SuppressWarnings("unused")
public final class ZenSync {
    private ZenSync() {
    }

    @ZenMethod
    public static void addSyncTask(ZenRecipeEventAction action) {
        Sync.addSyncTask(action::run);
    }

    @ZenMethod
    public static void runSync(ZenRecipeEventAction action) {
        Sync.runSync(action::run);
    }

    @ZenMethod
    public static IData callSync(ZenSyncValue action) {
        return Sync.callSync(action::get);
    }
}
