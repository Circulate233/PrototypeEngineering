package com.circulation.prototype_eng.recipe.requirement;

import com.circulation.prototype_eng.api.recipe.requirement.RequirementThreading;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.network.MachineNetworkDevice;
import com.circulation.prototype_eng.api.network.NetworkRuntime;
import com.circulation.prototype_eng.api.network.recipe.NetworkRecipeWork;
import com.circulation.prototype_eng.api.network.resource.NetworkTeamBudget;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementSystem;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.localization.RecipeText;
import it.unimi.dsi.fastutil.objects.Object2IntMaps;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * PN research gating and parallel numeric occupancy share the real stage's commit and compensation.
 */
public final class NetworkRecipeWorkSystem implements RecipeRequirementSystem<NetworkRecipeWork.Binding> {
    private static RequirementTransaction acquire(RecipeProcess process, NetworkRecipeWork.Binding binding,
                                                  boolean occupying, boolean checkCapacity) {
        var device = binding.device() == MachineNetworkDevice.DEFAULT
            ? process.owner().networkDevice() : process.owner().components().get(binding.device());
        var permit = device == null ? null : device.workPermit();
        if (permit == null) {
            return rejected(RecipeText.NetworkUnavailable.blocked());
        }
        var demands = binding.requirements();
        var research = demands.researchRequirements();
        if (!research.isEmpty()) {
            var dataCenter = permit.dataCenterResearch();
            for (var it = Object2IntMaps.fastIterator(research); it.hasNext(); ) {
                var entry = it.next();
                if (dataCenter == null || dataCenter.storedResearch().getInt(entry.getKey()) < entry.getIntValue())
                    return rejected(RecipeText.NetworkResearchMissing.blocked(entry.getKey().toString(), Integer.toString(entry.getIntValue())));
            }
        }
        if (!checkCapacity) {
            return new WorkTransaction(permit, null, false);
        }
        boolean probe = process.probing() || !occupying;
        if (demands.resources().isEmpty()) {
            if (probe) return checked(permit, permit.canAcquireLease());
            return switch (permit.requestLease()) {
                case EXPIRED -> rejected(RecipeText.NetworkUnavailable.blocked());
                case INSUFFICIENT_CAPACITY -> shortage(permit);
                case GRANTED, ALREADY_GRANTED, NOT_REQUIRED -> new WorkTransaction(permit, null, true);
            };
        }
        long parallelism = process.crossRecipeTiming() != null && process.captureTickContext() != null
            ? process.crossRecipeTiming().materialTimes(process) : RecipeParallelism.effective(process);
        var single = demands.singleResource();
        NetworkTeamBudget.Reservation receipt;
        if (single != null) {
            double amount = demands.resources().getDouble(single) * parallelism;
            if (!Double.isFinite(amount)) return rejected(RecipeText.NetworkCapacityMissing.blocked());
            if (probe) return checked(permit, permit.canReserve(single, amount));
            receipt = permit.reserve(binding.sourceId(), single, amount);
        } else {
            if (parallelism > 1) {
                for (var it = demands.resources().values().iterator(); it.hasNext(); )
                    if (!Double.isFinite(it.nextDouble() * parallelism)) return rejected(RecipeText.NetworkCapacityMissing.blocked());
            }
            var required = demands.scaledResources(parallelism);
            if (probe) return checked(permit, permit.canReserve(required));
            receipt = permit.reserve(binding.sourceId(), required);
        }
        return receipt == null ? shortage(permit) : new WorkTransaction(permit, receipt, true);
    }

    private static RequirementTransaction checked(NetworkRuntime.WorkPermit permit, boolean available) {
        return available ? new WorkTransaction(permit, null, false) : shortage(permit);
    }

    private static RequirementTransaction shortage(NetworkRuntime.WorkPermit permit) {
        return rejected((permit.concurrencyUnavailable() ? RecipeText.NetworkConcurrencyMissing : RecipeText.NetworkCapacityMissing).blocked());
    }

    private static RequirementTransaction rejected(ProcessResult result) {
        return new ReservedRequirement(result, List.of());
    }

    private static final RequirementThreading NETWORK = RequirementThreading.onOwner(
        RequirementThreading.Step.ACQUIRE, RequirementThreading.Step.COMMIT, RequirementThreading.Step.COMPLETE, RequirementThreading.Step.ROLLBACK);

    @Override
    public RequirementThreading threading(NetworkRecipeWork.Binding payload, RecipeStage stage) {
        return NETWORK;
    }

    @Override
    public Object crossRecipeTickIo(NetworkRecipeWork.Binding payload) {
        // Combined declarations are recreated per process; numeric equality, not binding identity, defines tick IO.
        return payload.requirements().resources();
    }

    @Override
    public boolean crossRecipeRetimesTickIo(NetworkRecipeWork.Binding payload) {
        return true;
    }

    @Override
    public RequirementTransaction start(RecipeProcess process, RecipeRequirement<NetworkRecipeWork.Binding> requirement) {
        return acquire(process, requirement.payload(), process.recipe().durationTicks() == 0, true);
    }

    @Override
    public RequirementTransaction tick(RecipeProcess process, RecipeRequirement<NetworkRecipeWork.Binding> requirement) {
        return acquire(process, requirement.payload(), true, true);
    }

    @Override
    public RequirementTransaction end(RecipeProcess process, RecipeRequirement<NetworkRecipeWork.Binding> requirement) {
        return acquire(process, requirement.payload(), false, false);
    }

    private static final class WorkTransaction implements RequirementTransaction {
        private final NetworkRuntime.WorkPermit permit;
        @Nullable
        private final NetworkTeamBudget.Reservation receipt;
        private final boolean occupying;
        private Resolution resolution = Resolution.REVERSIBLE;

        private WorkTransaction(NetworkRuntime.WorkPermit permit, @Nullable NetworkTeamBudget.Reservation receipt, boolean occupying) {
            this.occupying = occupying;
            this.permit = permit;
            this.receipt = receipt;
        }

        @Override
        public ProcessResult result() {
            return ProcessResult.SUCCESS;
        }

        @Override
        public boolean prepareCommit() {
            return receipt == null ? validateCommit() : receipt.commit();
        }

        @Override
        public void commit() {
        }

        @Override
        public boolean validateCommit() {
            return occupying ? permit.holdsAuthorizedLease() : permit.authorized();
        }

        @Override
        public void complete() {
            if (receipt != null) permit.recordConsumption(receipt);
            resolution = Resolution.COMPLETED;
        }

        @Override
        public void rollback() {
            if (receipt != null) {
                receipt.rollback();
            }
            resolution = Resolution.ROLLED_BACK;
        }

        @Override
        public Resolution resolution() {
            return resolution;
        }
    }
}
