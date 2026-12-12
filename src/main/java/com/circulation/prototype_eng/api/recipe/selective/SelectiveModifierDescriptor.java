package com.circulation.prototype_eng.api.recipe.selective;

import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import net.minecraft.util.ResourceLocation;


/**
 * A stable name bound directly to immutable modifier instructions, without a replaceable global registry.
 */
public record SelectiveModifierDescriptor(ResourceLocation id, CallbackThread thread, SelectiveModifier modifier) {
    public SelectiveModifierDescriptor(ResourceLocation id, SelectiveModifier modifier) {
        this(id, CallbackThread.OWNER, modifier);
    }
}
