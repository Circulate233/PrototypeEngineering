package com.circulation.prototype_eng.integration.top;

import com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistrationEvent;
import com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistry;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.event.FMLInterModComms;

public final class TopIntegration {
    private TopIntegration() {
    }

    public static void preInit() {
        FMLInterModComms.sendFunctionMessage("theoneprobe", "getTheOneProbe", TopRegistration.class.getName());
    }

    public static void registerExtensions() {
        MinecraftForge.EVENT_BUS.post(new ProbeInfoRegistrationEvent(ProbeInfoRegistry.INSTANCE));
        ProbeInfoRegistry.INSTANCE.freeze();
        MinecraftForge.EVENT_BUS.register(PrototypeProbeInfoProvider.INSTANCE);
    }
}
