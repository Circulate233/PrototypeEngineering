package com.circulation.prototype_eng.integration.top;

import com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistrationEvent;
import com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistry;
import net.minecraftforge.common.MinecraftForge;
import ae2.api.integrations.igtooltip.TooltipBuilder;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.util.function.BiPredicate;

public final class TopIntegration {
    private TopIntegration() {
    }

    static BiPredicate<TooltipBuilder, ITextComponent> nativeText = (_, _) -> false;

    public static void text(TooltipBuilder tooltip, ITextComponent text) {
        if (!nativeText.test(tooltip, text) && FMLCommonHandler.instance().getEffectiveSide().isClient())
            tooltip.addLine(text.getFormattedText());
    }

    public static void registerExtensions() {
        MinecraftForge.EVENT_BUS.post(new ProbeInfoRegistrationEvent(ProbeInfoRegistry.INSTANCE));
        ProbeInfoRegistry.INSTANCE.freeze();
        MinecraftForge.EVENT_BUS.register(PrototypeProbeInfoProvider.INSTANCE);
    }
}
