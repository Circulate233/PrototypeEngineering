package com.circulation.prototype_eng.energy;

import ae2.api.config.Actionable;
import org.jetbrains.annotations.Nullable;

final class NativeEnergyPort {
    private NativeEnergyPort() {
    }

    static long transfer(@Nullable EnergyBuffer buffer, long amount, boolean receive, boolean simulate) {
        return transfer(buffer, amount, receive, simulate, 0);
    }

    static long transfer(@Nullable EnergyBuffer buffer, long amount, boolean receive, boolean simulate, long transferred) {
        if (buffer == null || amount <= 0) return 0;
        var context = buffer.context();
        if (!context.tryOrdinaryLock()) return 0;
        try {
            long remaining = (receive ? buffer.externalReceiveLimit() : buffer.externalExtractLimit()) - transferred;
            if (remaining <= 0) return 0;
            long request = Math.min(amount, remaining);
            var mode = simulate ? Actionable.SIMULATE : Actionable.MODULATE;
            return receive ? buffer.receiveEnergy(request, mode) : buffer.extractEnergy(request, mode);
        } finally {
            context.unlock();
        }
    }
}
