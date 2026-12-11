package com.circulation.prototype_eng.integration.appflux;

import ae2.api.stacks.AEKeyTypes;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.HatchCapabilities;
import com.circulation.prototype_eng.api.energy.EnergyInput;
import com.circulation.prototype_eng.api.storage.ResourceHatch;
import com.glodblock.github.appflux.common.me.key.FluxKey;
import com.glodblock.github.appflux.common.me.key.type.EnergyType;
import com.glodblock.github.appflux.common.me.key.type.FluxKeyType;
import com.google.common.collect.MapMaker;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ConcurrentMap;

/**
 * Loaded after Applied Flux has registered its key type.
 */
public final class AppliedFluxIntegration {
    static final FluxKey FE = FluxKey.of(EnergyType.FE);
    private static final ConcurrentMap<ResourceHatch, FluxEnergyInput> INPUTS =
        new MapMaker().weakKeys().weakValues().makeMap();

    private AppliedFluxIntegration() {
    }

    public static void register() {
        if (AEKeyTypes.get(FluxKeyType.TYPE.getId()) != FluxKeyType.TYPE)
            throw new IllegalStateException("Applied Flux must register its FE key before energy integration");
        HatchCapabilities.registerResourceEnergyInputs(AppliedFluxIntegration::energyInput);
        PrototypeEngineering.LOGGER.info("Applied Flux FE resource inputs enabled");
    }

    @Nullable
    public static EnergyInput energyInput(ResourceHatch hatch) {
        var storage = hatch.input();
        if (storage == null || !hatch.isValid() || !storage.isValid()) return null;
        return INPUTS.compute(hatch, (_, current) -> current != null && current.resourceStorage() == storage
            ? current : new FluxEnergyInput(hatch, storage));
    }
}
