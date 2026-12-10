package com.circulation.prototype_eng.energy;

import ae2.api.config.Actionable;
import org.jetbrains.annotations.Nullable;

final class NativeEnergyPort {
    private NativeEnergyPort() {
    }

    static long transfer(@Nullable EnergyBuffer buffer, long amount, boolean receive, boolean simulate) {
        if (buffer == null || amount <= 0) return 0;
        var context = buffer.context();
        if (!context.tryOrdinaryLock()) return 0;
        try {
            var mode = simulate ? Actionable.SIMULATE : Actionable.MODULATE;
            return receive ? buffer.receiveEnergy(Math.min(amount, buffer.externalReceiveLimit()), mode)
                : buffer.extractEnergy(Math.min(amount, buffer.externalExtractLimit()), mode);
        } finally {
            context.unlock();
        }
    }
}
