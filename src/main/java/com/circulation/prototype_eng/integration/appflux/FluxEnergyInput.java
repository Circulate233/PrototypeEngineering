package com.circulation.prototype_eng.integration.appflux;

import ae2.api.config.Actionable;
import com.circulation.prototype_eng.api.energy.EnergyInput;
import com.circulation.prototype_eng.api.energy.EnergySnapshot;
import com.circulation.prototype_eng.api.storage.ReservationResult;
import com.circulation.prototype_eng.api.storage.ResourceHatch;
import com.circulation.prototype_eng.api.storage.ResourceStorage;
import com.circulation.prototype_eng.api.storage.StorageContext;

import java.util.Objects;

/**
 * Input-only FE view; resource and energy transactions retain the original storage's tokens.
 */
final class FluxEnergyInput implements EnergyInput {
    private final ResourceHatch hatch;
    private final ResourceStorage storage;
    private final Object identity;

    FluxEnergyInput(ResourceHatch hatch, ResourceStorage storage) {
        this.hatch = hatch;
        this.storage = storage;
        identity = Objects.requireNonNull(hatch.inputStorageIdentity(), "Input storage identity");
    }

    @Override
    public ResourceStorage resourceStorage() {
        return storage;
    }

    @Override
    public StorageContext context() {
        return storage.context();
    }

    @Override
    public Object storageIdentity() {
        return identity;
    }

    @Override
    public boolean isValid() {
        return hatch.isValid() && hatch.input() == storage && storage.isValid();
    }

    @Override
    public long storedEnergy() {
        return isValid() ? storage.amount(AppliedFluxIntegration.FE) : 0;
    }

    @Override
    public EnergySnapshot energySnapshot() {
        var context = context();
        context.lock();
        try {
            var snapshot = storage.snapshotFor(AppliedFluxIntegration.FE);
            return new EnergySnapshot(context, snapshot.revision(),
                isValid() ? snapshot.available().getLong(AppliedFluxIntegration.FE) : 0, 0, 0, Long.MAX_VALUE);
        } finally {
            context.unlock();
        }
    }

    @Override
    public long extractEnergy(long amount, Actionable mode) {
        if (amount < 0) throw new IllegalArgumentException("Negative energy extraction");
        var context = context();
        context.lock();
        try {
            return isValid() ? storage.extract(AppliedFluxIntegration.FE, amount, mode) : 0;
        } finally {
            context.unlock();
        }
    }

    @Override
    public ReservationResult reserveExtractEnergy(EnergySnapshot snapshot, long amount) {
        var context = context();
        context.lock();
        try {
            if (!isValid()) return ReservationResult.INVALID_STORAGE;
            if (snapshot.context() != context || !context.current(snapshot.revision()))
                return ReservationResult.STALE_SNAPSHOT;
            return storage.reserveExtract(storage.snapshotFor(AppliedFluxIntegration.FE), AppliedFluxIntegration.FE, amount);
        } finally {
            context.unlock();
        }
    }
}
