package com.circulation.prototype_eng.integration.mekanism;

import ae2.api.behaviors.ContainerItemStrategy;
import ae2.api.behaviors.ExternalStorageStrategy;
import ae2.api.behaviors.GenericInternalInventoryAdapters;
import ae2.api.behaviors.GenericSlotCapacities;
import ae2.api.behaviors.StackExportStrategy;
import ae2.api.behaviors.StackImportStrategy;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.AEKeyTypes;
import com.circulation.prototype_eng.PrototypeEngineering;
import mekanism.common.capabilities.Capabilities;

import java.util.Objects;

public final class MekanismIntegration {
    private MekanismIntegration() {
    }

    @SuppressWarnings("UnstableApiUsage")
    public static void registerStorage() {
        var gasCapability = Objects.requireNonNull(Capabilities.GAS_HANDLER_CAPABILITY, "Mekanism gas capability is not registered");
        AEKeyTypes.register(GasKey.TYPE);
        long capacity = GenericSlotCapacities.getMap().getOrDefault(AEKeyType.fluids(), 0L);
        if (capacity > 0) GenericSlotCapacities.register(GasKey.TYPE, capacity);
        GenericInternalInventoryAdapters.register(gasCapability, GasInventoryAdapter::new);
        ContainerItemStrategy.register(GasKey.TYPE, GasKey.class, new GasContainerStrategy());
        PrototypeEngineering.LOGGER.info("Mekanism gas storage handlers enabled");
    }

    @SuppressWarnings("UnstableApiUsage")
    public static void registerTransfer() {
        StackImportStrategy.register(GasKey.TYPE, GasWorldBehaviors::new);
        StackExportStrategy.register(GasKey.TYPE, GasWorldBehaviors::new);
        ExternalStorageStrategy.register(GasKey.TYPE, GasWorldBehaviors::new);
    }
}
