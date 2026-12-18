package com.circulation.prototype_eng.localization;

import ae2.core.localization.LocalizationEnum;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlotStatus;
import com.circulation.prototype_eng.container.MachineGuiSnapshot;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jetbrains.annotations.Nullable;

public enum MachineGuiText implements LocalizationEnum {
    OwnerPlayer, OwnerTeam, NetworkConcurrency, NetworkConsumption, StructureMismatch, Idle, Running, Error, ErrorWithMessage, Status, MainPage, Structure, Formed, NotFormed, Inactive, Threads, Recipes, Parallelism, RecipeParallelism;

    private final String translationKey = "gui." + Tags.MOD_ID + ".machine." + name();

    public static MachineGuiText status(WorkSlotStatus status) {
        return switch (status) {
            case IDLE -> Idle;
            case RUNNING -> Running;
            case BLOCKED, FAILED -> Error;
        };
    }

    @SideOnly(Side.CLIENT)
    public static String reason(MachineGuiSnapshot.Entry entry) {
        return reason(entry, entry.message());
    }

    @SideOnly(Side.CLIENT)
    public static String reason(MachineGuiSnapshot.Entry entry, @Nullable ITextComponent component) {
        if (component != null) return ErrorWithMessage.getLocal(component.getFormattedText());
        return status(entry.status()).getLocal();
    }

    @Override
    public String getTranslationKey() {
        return translationKey;
    }
}
