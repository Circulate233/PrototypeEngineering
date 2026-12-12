package com.circulation.prototype_eng.recipe.requirement;

import com.circulation.prototype_eng.api.energy.EnergyInput;
import com.circulation.prototype_eng.api.energy.EnergySnapshot;
import com.circulation.prototype_eng.api.machine.CrossRecipeBatch;
import com.circulation.prototype_eng.api.machine.attribute.StandardMachineAttributes;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.network.NetworkResourceState;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.EnergyRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.InputAllocation;
import com.circulation.prototype_eng.api.recipe.requirement.RecipePureComputation;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementSystem;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeWorkBudget;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementPreparation;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.storage.ReservationResult;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.api.storage.StorageContext;
import com.circulation.prototype_eng.localization.RecipeText;
import com.circulation.prototype_eng.recipe.PreparedRequirement;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

public final class EnergyRequirementSystem implements RecipeRequirementSystem<EnergyRequirement> {
    @SuppressWarnings("DataFlowIssue")
    private static RequirementTransaction acquire(RecipeProcess process, RecipeRequirement<EnergyRequirement> requirement,
                                                  RecipeStage stage, long input, long output) {
        var timing = process.crossRecipeTiming();
        boolean batched = timing != null && timing.duration() > 0 && process.requirementPath().parent() == null;
        if (batched) {
            if (stage != RecipeStage.TICK) return RequirementTransaction.SUCCESS;
            var offsets = timing.energyOffsets().get(process.requirementPath());
            var payload = requirement.payload();
            var tick = batchEnergyTick(process);
            input = timing.portion(CrossRecipeBatch.energyTotal(payload.input(), payload.inputPerTick(),
                process.recipe().durationTicks(), timing.parallelism()), offsets.input(), tick);
            output = timing.portion(CrossRecipeBatch.energyTotal(payload.output(), payload.outputPerTick(),
                process.recipe().durationTicks(), timing.parallelism()), offsets.output(), tick);
        }
        if (input == 0 && output == 0) {
            return RequirementTransaction.SUCCESS;
        }
        int parallelism = batched ? 1 : RecipeParallelism.effective(process);
        input = RecipeParallelism.scaleCount(input, parallelism);
        input = process.owner().networkEnergy(input);
        output = RecipeParallelism.scaleCount(output, parallelism);
        var reservations = new ObjectArrayList<ResourceReservation>(2);
        try {
            var transfer = new EnergyTransfer(process.hatches(), requirement, stage, input, output);
            var result = transfer.advance(new RecipeWorkBudget(Long.MAX_VALUE), reservations);
            if (result == null) throw new IllegalStateException("Unbounded energy allocation did not finish");
            return metered(process, result, reservations, input, transfer.delivered());
        } catch (RuntimeException | Error failure) {
            ReservedRequirement.rollbackAfterFailure(reservations, failure);
            throw failure;
        }
    }

    private static RecipeProcess.Tick batchEnergyTick(RecipeProcess process) {
        var tick = Objects.requireNonNull(process.tickContext(), "Batch energy requires an active tick");
        double settled = process.state().highestProgress();
        if (settled <= tick.progressBefore()) return tick;
        return new RecipeProcess.Tick(settled, Math.max(settled, tick.progressAfter()), tick.indexBefore(), tick.indexAfter());
    }

    private static RequirementTransaction metered(RecipeProcess process, ProcessResult result, List<ResourceReservation> tokens, long input, long output) {
        if (result != ProcessResult.SUCCESS || process.probing()) return new ReservedRequirement(result, tokens);
        return new RequirementTransaction() {
            @Override
            public ProcessResult result() {
                return result;
            }

            @Override
            public List<ResourceReservation> reservations() {
                return tokens;
            }

            @Override
            public void commit() {
            }

            @Override
            public void complete() {
                process.recordEnergyTransfer(input, output);
            }

            @Override
            public void rollback() {
            }
        };
    }

    /** Input and output share the cursor but deduplicate their physical balances independently. */
    private static final class EnergyTransfer {
        private final MachineHatches hatches;
        private final RecipeRequirement<EnergyRequirement> requirement;
        private final RecipeStage stage;
        private final long output;
        private long remaining;
        private boolean producing;
        private int index;
        private @Nullable StorageContext first;
        private @Nullable ReferenceOpenHashSet<StorageContext> others;
        private @Nullable EnergyAllocationCursor allocation;

        private EnergyTransfer(MachineHatches hatches, RecipeRequirement<EnergyRequirement> requirement,
                               RecipeStage stage, long input, long output) {
            this.hatches = hatches;
            this.requirement = requirement;
            this.stage = stage;
            this.output = output;
            remaining = input;
        }

        private long delivered() {
            return producing ? output - remaining : 0;
        }

        private boolean visit(StorageContext context) {
            if (first == null) {
                first = context;
                return true;
            }
            if (context == first) return false;
            if (others == null) others = new ReferenceOpenHashSet<>(2);
            return others.add(context);
        }

        private ProcessResult shortfall() {
            if (producing && first != null && requirement.payload().voidExcessOutputs()) return ProcessResult.SUCCESS;
            String id = requirement.id().toString();
            if (first == null) return producing ? RecipeText.NoEnergyOutput.blocked(id) : RecipeText.NoEnergyInput.blocked(id);
            return producing ? RecipeText.EnergyOutputFull.blocked(id, Long.toString(remaining))
                : RecipeText.EnergyMissing.blocked(id, Long.toString(remaining));
        }

        private @Nullable ProcessResult advance(RecipeWorkBudget budget, List<ResourceReservation> reservations) {
            if (!producing && remaining > 0 && requirement.payload().inputAllocation() != InputAllocation.SPLITTABLE) {
                if (allocation == null)
                    allocation = new EnergyAllocationCursor(hatches.energyInputs(), remaining, requirement.payload().inputAllocation(), stage, requirement.id());
                if (!allocation.advance(budget, reservations)) return null;
                if (allocation.result != ProcessResult.SUCCESS) return allocation.result;
                allocation = null;
                remaining = 0;
            }
            while (true) {
                if (remaining == 0) {
                    if (producing || output == 0) return ProcessResult.SUCCESS;
                    producing = true;
                    remaining = output;
                    index = 0;
                    first = null;
                    others = null;
                }
                boolean outputSide = producing;
                int count = outputSide ? hatches.energyOutputs().size() : hatches.energyInputs().size();
                if (index >= count) return shortfall();
                if (!budget.take()) return null;
                int current = index++;
                var source = outputSide ? null : hatches.energyInputs().get(current);
                var target = outputSide ? hatches.energyOutputs().get(current) : null;
                var context = outputSide ? target.context() : source.context();
                if (!(outputSide ? target.isValid() : source.isValid()) || !visit(context)) continue;
                context.lock();
                try {
                    if (!(outputSide ? target.isValid() : source.isValid())) return RecipeText.StorageChanged.blocked();
                    var snapshot = outputSide ? target.energySnapshot() : source.energySnapshot();
                    long portion = Math.min(remaining, outputSide ? snapshot.availableCapacity() : snapshot.availableEnergy());
                    if (portion == 0) continue;
                    var reserved = outputSide ? target.reserveReceiveEnergy(snapshot, portion) : source.reserveExtractEnergy(snapshot, portion);
                    if (reserved.status() != ReservationResult.Status.ACCEPTED) return RecipeText.StorageChanged.blocked();
                    reservations.add(reserved.reservation());
                    remaining -= portion;
                } finally {
                    context.unlock();
                }
            }
        }
    }

    @Override
    @SuppressWarnings({"ReturnOfInnerClass", "DataFlowIssue"})
    // The owner binding intentionally retains its captured callback scope.
    public RequirementPreparation prepare(RecipeProcess process, RecipeRequirement<EnergyRequirement> requirement,
                                          RecipeStage stage) {
        var payload = requirement.payload();
        var timing = process.crossRecipeTiming();
        boolean batched = timing != null && timing.duration() > 0 && process.requirementPath().parent() == null;
        if (batched && stage != RecipeStage.TICK) return null;
        long input = switch (stage) {
            case START -> payload.input();
            case TICK -> payload.inputPerTick();
            case END -> 0;
        };
        long output = switch (stage) {
            case START -> 0;
            case TICK -> payload.outputPerTick();
            case END -> payload.output();
        };
        if (!batched && input == 0 && output == 0) {
            return null;
        }
        var hatches = process.hatches();
        var parallelCapture = process.attributes().beginValueCapture(StandardMachineAttributes.PROCESS_PARALLELISM, 1);
        var device = process.owner().networkDevice();
        double networkEnergy = device == null ? 1 : device.energyMultiplier();
        var offsets = batched ? timing.energyOffsets().get(process.requirementPath()) : null;
        var tick = batched ? batchEnergyTick(process) : null;
        int originalDuration = process.recipe().durationTicks();
        return new RequirementPreparation() {
            @Nullable
            private EnergyQuantities quantities;
            private @Nullable EnergyTransfer transfer;

            @Override
            public boolean ownerWorkMetered() {
                return true;
            }

            @Override
            public @Nullable RecipePureComputation computation() {
                return quantities;
            }

            @Override
            public RequirementTransaction acquire() {
                var budget = process.preparationBudget();
                if (!parallelCapture.current())
                    return new ReservedRequirement(RecipeText.StorageChanged.blocked(), List.of());
                if (quantities == null) {
                    if (!parallelCapture.advance(budget)) return new PreparedRequirement(this);
                    quantities = new EnergyQuantities(input, output, Math.max(1, (int) Math.floor(parallelCapture.result())), networkEnergy);
                    if (batched)
                        quantities.batch = new BatchEnergy(timing, offsets, payload, originalDuration, tick);
                    return new PreparedRequirement(this);
                }
                if (!quantities.complete || process.hatches() != hatches)
                    return new ReservedRequirement(RecipeText.StorageChanged.blocked(), List.of());

                if (transfer == null) transfer = new EnergyTransfer(hatches, requirement, stage, quantities.input, quantities.output);
                var reservations = new ObjectArrayList<ResourceReservation>(2);
                try {
                    var result = transfer.advance(budget, reservations);
                    if (result != null) return metered(process, result, reservations, quantities.input, transfer.delivered());
                    if (reservations.isEmpty()) return new PreparedRequirement(this);
                    return new PreparedRequirement(this) {
                        @Override
                        public List<ResourceReservation> reservations() {
                            return reservations;
                        }
                    };
                } catch (RuntimeException | Error failure) {
                    if (process.incrementalAcquisition()) {
                        if (!reservations.isEmpty())
                            process.capturePreparedCleanup(new ReservedRequirement(ProcessResult.SUCCESS, reservations)).reject();
                    } else ReservedRequirement.rollbackAfterFailure(reservations, failure);
                    throw failure;
                }
            }
        };
    }

    @Override
    public RequirementTransaction start(RecipeProcess process, RecipeRequirement<EnergyRequirement> requirement) {
        return acquire(process, requirement, RecipeStage.START, requirement.payload().input(), 0);
    }

    @Override
    public RequirementTransaction tick(RecipeProcess process, RecipeRequirement<EnergyRequirement> requirement) {
        return acquire(process, requirement, RecipeStage.TICK, requirement.payload().inputPerTick(), requirement.payload().outputPerTick());
    }

    @Override
    public RequirementTransaction end(RecipeProcess process, RecipeRequirement<EnergyRequirement> requirement) {
        return acquire(process, requirement, RecipeStage.END, 0, requirement.payload().output());
    }

    /**
     * Source capture and exact reservation stay on the original owner and original stage.
     */
    private static final class EnergyAllocationCursor {
        private final List<? extends EnergyInput> candidates;
        private final long amount;
        private final InputAllocation allocation;
        private final RecipeStage stage;
        private final ResourceLocation id;
        private final ReferenceOpenHashSet<StorageContext> seen = new ReferenceOpenHashSet<>();
        private final ObjectArrayList<EnergyInput> sources = new ObjectArrayList<>();
        private final ObjectArrayList<EnergySnapshot> snapshots = new ObjectArrayList<>();
        private final ObjectArrayList<InputAllocation.Source> facts = new ObjectArrayList<>();
        private int candidate;
        private int verified;
        private int source;
        @Nullable
        private InputAllocationPlan plan;
        private ProcessResult result = ProcessResult.SUCCESS;

        private EnergyAllocationCursor(List<? extends EnergyInput> candidates, long amount, InputAllocation allocation,
                                       RecipeStage stage, ResourceLocation id) {
            this.candidates = candidates;
            this.amount = amount;
            this.allocation = allocation;
            this.stage = stage;
            this.id = id;
        }

        private boolean advance(RecipeWorkBudget budget, List<ResourceReservation> reservations) {
            while (candidate < candidates.size()) {
                if (!budget.take()) return false;
                var input = candidates.get(candidate++);
                var context = input.context();
                if (!input.isValid() || !seen.add(context)) continue;
                context.lock();
                try {
                    if (!input.isValid()) return changed();
                    var snapshot = input.energySnapshot();
                    if (snapshot.context() != context || !context.current(snapshot.revision())) return changed();
                    facts.add(new InputAllocation.Source(sources.size(), snapshot.revision(),
                        snapshot.availableEnergy(), InputAllocationPlan.NO_RESOURCES,
                        snapshot.availableEnergy(), snapshot.maxExtract()));
                    sources.add(input);
                    snapshots.add(snapshot);
                } finally {
                    context.unlock();
                }
            }
            if (sources.isEmpty()) {
                result = RecipeText.NoEnergyInput.blocked(id.toString());
                return true;
            }
            if (plan == null) plan = new InputAllocationPlan(allocation, stage, 0, null, amount, facts);
            if (!plan.advance(budget)) return false;
            if (plan.missing() != 0) {
                result = RecipeText.EnergyMissing.blocked(id.toString(), Long.toString(plan.missing()));
                return true;
            }
            while (verified < sources.size()) {
                if (!budget.take()) return false;
                var input = sources.get(verified);
                var snapshot = snapshots.get(verified++);
                var context = input.context();
                context.lock();
                try {
                    if (!input.isValid() || !context.current(snapshot.revision())) return changed();
                } finally {
                    context.unlock();
                }
            }
            while (source < sources.size()) {
                if (!budget.take()) return false;
                int index = source++;
                long assigned = plan.amount(index);
                if (assigned == 0) continue;
                var input = sources.get(index);
                var snapshot = snapshots.get(index);
                var context = input.context();
                context.lock();
                try {
                    if (!input.isValid() || !context.current(snapshot.revision())) return changed();
                    var reserved = input.reserveExtractEnergy(snapshot, assigned);
                    if (reserved.status() != ReservationResult.Status.ACCEPTED) return changed();
                    reservations.add(reserved.reservation());
                } finally {
                    context.unlock();
                }
            }
            return true;
        }

        private boolean changed() {
            result = RecipeText.StorageChanged.blocked();
            return true;
        }
    }

    private static class EnergyQuantities implements RecipePureComputation {
        private final double networkEnergy;
        private final int parallelism;
        private long input;
        private long output;
        private boolean complete;
        @Nullable
        private BatchEnergy batch;

        private EnergyQuantities(long input, long output, int parallelism, double networkEnergy) {
            this.networkEnergy = networkEnergy;
            this.input = input;
            this.output = output;
            this.parallelism = parallelism;
        }

        @Override
        public boolean advance(RecipeWorkBudget budget) {
            if (complete) {
                return true;
            }
            if (!budget.take()) {
                return false;
            }
            if (batch == null) {
                input = RecipeParallelism.scaleCount(input, parallelism);
                output = RecipeParallelism.scaleCount(output, parallelism);
            } else {
                input = batch.timing.portion(CrossRecipeBatch.energyTotal(batch.payload.input(), batch.payload.inputPerTick(),
                    batch.originalDuration, batch.timing.parallelism()), batch.offsets.input(), batch.tick);
                output = batch.timing.portion(CrossRecipeBatch.energyTotal(batch.payload.output(), batch.payload.outputPerTick(),
                    batch.originalDuration, batch.timing.parallelism()), batch.offsets.output(), batch.tick);
            }
            input = NetworkResourceState.energy(input, networkEnergy);
            complete = true;
            return true;
        }
    }

    private record BatchEnergy(CrossRecipeBatch.Timing timing, CrossRecipeBatch.EnergyOffsets offsets,
                               EnergyRequirement payload, int originalDuration, RecipeProcess.Tick tick) {
    }
}
