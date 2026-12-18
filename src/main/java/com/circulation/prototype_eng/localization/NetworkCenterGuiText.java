package com.circulation.prototype_eng.localization;

import ae2.core.localization.LocalizationEnum;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlotStatus;
import com.circulation.prototype_eng.api.network.NetworkWorkState;
import org.jetbrains.annotations.Nullable;

public enum NetworkCenterGuiText implements LocalizationEnum {
    Level, Active, Standby, Concurrency, Available, Resources, NoResources, OccupiedSupply,
    NoState, Unformed, TeamRejected, NoPower, PowerHint, NoActiveCenter, LevelInsufficient, NoConcurrency;

    public static NetworkCenterGuiText status(@Nullable NetworkWorkState state) {
        return switch (state) {
            case null -> NoState;
            case ACTIVE_CENTER, ACTIVE_DATA_CENTER, ACTIVE_DEVICE -> Active;
            case UNFORMED -> Unformed;
            case OWNER_TEAM_REJECTED -> TeamRejected;
            case INSUFFICIENT_POWER -> NoPower;
            case NO_ACTIVE_CENTER -> NoActiveCenter;
            case CENTER_LEVEL_INSUFFICIENT -> LevelInsufficient;
            case SAME_TYPE_CONFLICT -> Standby;
            case INSUFFICIENT_THREADS -> NoConcurrency;
        };
    }

    public static @Nullable NetworkCenterGuiText blocked(@Nullable NetworkWorkState state, boolean required, WorkSlotStatus work) {
        if (work == WorkSlotStatus.FAILED || !required && (state != NetworkWorkState.INSUFFICIENT_THREADS || work == WorkSlotStatus.RUNNING))
            return null;
        var message = status(state);
        return message == Active ? null : message;
    }

    @Override
    public String getTranslationKey() {
        return "gui." + Tags.MOD_ID + ".network_center." + name();
    }
}
