package com.circulation.prototype_eng.integration.astralsorcery;

import com.circulation.prototype_eng.api.recipe.requirement.RequirementThreading;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.AstralRequirements.Starlight;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeCondition;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementSystem;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.api.storage.StorageContext;
import com.circulation.prototype_eng.api.structure.StructureComponents;
import hellfirepvp.astralsorcery.common.constellation.ConstellationRegistry;
import hellfirepvp.astralsorcery.common.constellation.distribution.ConstellationSkyHandler;
import hellfirepvp.astralsorcery.common.util.MiscUtils;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.common.Loader;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class StarlightRequirements {
    private StarlightRequirements() {
    }

    public static RecipeCondition constellation(String name) {
        String key = constellationKey(name);
        var blocked = blocked("constellation", new TextComponentTranslation(key));
        return RecipeCondition.onOwner((process, _) -> {
            var lifecycle = process.owner().lifecycle();
            if (lifecycle == null || !Loader.isModLoaded("astralsorcery")) return blocked;
            var host = lifecycle.host();
            host.requireServerThread();
            var world = host.world();
            var handler = ConstellationSkyHandler.getInstance();
            var sky = handler.getWorldHandler(world);
            var constellation = ConstellationRegistry.getConstellationByName(key);
            return constellation != null && sky != null && sky.isActive(constellation)
                && handler.isNight(world) && MiscUtils.canSeeSky(world, host.identity().controllerPos().up(), false, false) ? ProcessResult.SUCCESS : blocked;
        });
    }

    public static RecipeCondition focus(String name) {
        String key = constellationKey(name);
        var unavailable = blocked("focus", new TextComponentTranslation(key));
        return RecipeCondition.onOwner((process, _) -> {
            var bindings = ports(process);
            for (int i = 0; i < bindings.size(); i++) {
                if (bindings.get(i).entry().component().hasFocus(key)) return ProcessResult.SUCCESS;
            }
            return unavailable;
        });
    }

    private static String constellationKey(String name) {
        if (name.isBlank()) throw new IllegalArgumentException("Missing constellation name");
        return name.contains(".constellation.") ? name : "astralsorcery.constellation." + name;
    }

    private static List<StructureComponents.Binding<StarlightPort>> ports(RecipeProcess process) {
        var components = process.owner().components().get(StructureComponents.TYPE);
        return components == null ? List.of() : components.get(StarlightPort.TYPE);
    }

    private static ProcessResult blocked(String key, Object... args) {
        return ProcessResult.blocked(new TextComponentTranslation("recipe.prototype_eng.starlight." + key, args));
    }

    private record Transfer(ProcessResult result,
                            List<ResourceReservation> reservations) implements RequirementTransaction {
        @Override
        public void commit() {
        }

        @Override
        public void rollback() {
        }
    }

    public static final class TransferSystem implements RecipeRequirementSystem<Starlight> {
        private static RequirementTransaction transfer(RecipeProcess process, int input, int output) {
            if (input == 0 && output == 0) return RequirementTransaction.SUCCESS;
            long parallel = RecipeParallelism.effective(process);
            long remainingInput = input * parallel;
            long remainingOutput = output * parallel;
            ObjectArrayList<ResourceReservation> reservations = null;
            var bindings = ports(process);
            for (int i = 0; i < bindings.size(); i++) {
                var port = bindings.get(i).entry().component();
                boolean insert = port.output();
                long requested = insert ? remainingOutput : remainingInput;
                if (requested == 0 || port.tile().isInvalid()) continue;
                var buffer = port.buffer();
                var snapshot = buffer.energySnapshot();
                long amount = Math.min(requested, insert ? snapshot.availableCapacity() : snapshot.availableEnergy());
                if (amount == 0) continue;
                var result = insert ? buffer.reserveReceiveEnergy(snapshot, amount) : buffer.reserveExtractEnergy(snapshot, amount);
                var token = result.reservation();
                if (token == null) continue;
                if (reservations == null) reservations = new ObjectArrayList<>();
                reservations.add(token);
                if (insert) remainingOutput -= amount;
                else remainingInput -= amount;
                if (remainingInput == 0 && remainingOutput == 0)
                    return new Transfer(ProcessResult.SUCCESS, reservations);
            }
            var result = remainingInput > 0 ? blocked("insufficient", remainingInput) : blocked("full", remainingOutput);
            return new Transfer(result, reservations == null ? List.of() : reservations);
        }

        private static final RequirementThreading TRANSFER = RequirementThreading.onOwner(
            RequirementThreading.Step.CONTEXT, RequirementThreading.Step.ACQUIRE);

        @Override
        public RequirementThreading threading(Starlight value, RecipeStage stage) {
            boolean transfer = switch (stage) {
                case START -> value.input() > 0;
                case TICK -> value.inputPerTick() > 0 || value.outputPerTick() > 0;
                case END -> value.output() > 0;
            };
            return transfer ? TRANSFER : RequirementThreading.ASYNC;
        }

        @Override
        public @Nullable Object crossRecipeTickIo(Starlight value) {
            return value.inputPerTick() == 0 && value.outputPerTick() == 0 ? null : value;
        }

        @Override
        public List<StorageContext> storageContexts(RecipeProcess process, RecipeRequirement<Starlight> requirement) {
            var value = requirement.payload();
            boolean input = value.input() > 0 || value.inputPerTick() > 0;
            boolean output = value.output() > 0 || value.outputPerTick() > 0;
            ObjectArrayList<StorageContext> contexts = null;
            var bindings = ports(process);
            for (int i = 0; i < bindings.size(); i++) {
                var port = bindings.get(i).entry().component();
                if (port.output() ? output : input) {
                    if (contexts == null) contexts = new ObjectArrayList<>();
                    contexts.add(port.buffer().context());
                }
            }
            return contexts == null ? List.of() : contexts;
        }

        @Override
        public RequirementTransaction start(RecipeProcess process, RecipeRequirement<Starlight> requirement) {
            return transfer(process, requirement.payload().input(), 0);
        }

        @Override
        public RequirementTransaction tick(RecipeProcess process, RecipeRequirement<Starlight> requirement) {
            return transfer(process, requirement.payload().inputPerTick(), requirement.payload().outputPerTick());
        }

        @Override
        public RequirementTransaction end(RecipeProcess process, RecipeRequirement<Starlight> requirement) {
            return transfer(process, 0, requirement.payload().output());
        }
    }
}
