package com.circulation.prototype_eng.localization;

import ae2.core.localization.LocalizationEnum;
import com.circulation.prototype_eng.Tags;

public enum ProbeText implements LocalizationEnum {
    StructureMismatch, CallbackTime, SearchTime, EnergyConsumed, EnergyGenerated, WorkMode, MainThread, Concurrent, PlannedParallel, RecipeParallelism, Updating, Owner, OwnerSelf, Threads, Processes, Parallelism, SelectedParallelism, MaximumParallelism,
    Slots, AdditionalRows, Busy, Unavailable, Online, MissingChannel, Offline, NetworkBooting, Blocked, Failed;

    private final String key = "top." + Tags.MOD_ID + "." + name();

    @Override
    public String getTranslationKey() {
        return key;
    }
}
