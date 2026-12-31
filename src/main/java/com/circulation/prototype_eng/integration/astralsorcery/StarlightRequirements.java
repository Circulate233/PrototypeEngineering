package com.circulation.prototype_eng.integration.astralsorcery;

import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.AstralRequirements.Starlight;
import com.circulation.prototype_eng.api.recipe.requirement.EnvironmentSnapshot;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeCondition;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementSystem;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.api.storage.ResourceTransactions;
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
    private static final String[] NONE_VISIBLE = {};
    private static final EnvironmentSnapshot.Source<Boolean> NIGHT = lifecycle ->
        ConstellationSkyHandler.getInstance().isNight(lifecycle.host().world());
    private static final EnvironmentSnapshot.Source<String[]> VISIBLE = lifecycle -> {
        if (!Loader.isModLoaded("astralsorcery")) return NONE_VISIBLE;
        var world = lifecycle.host().world();
        var handler = ConstellationSkyHandler.getInstance();
        var sky = handler.getWorldHandler(world);
        if (sky == null || !handler.isNight(world)) return NONE_VISIBLE;
        var active = sky.getActiveConstellations();
        if (active.isEmpty() || !MiscUtils.canSeeSky(world, lifecycle.identity().controllerPos().up(), false, false))
            return NONE_VISIBLE;
        // Astral Sorcery returns a live view that can change on subsequent world ticks.
        var names = new String[active.size()];
        int i = 0;
        for (var constellation : active) {
            var name = constellation.getUnlocalizedName();
            if (constellation.equals(ConstellationRegistry.getConstellationByName(name))) names[i++] = name;
        }
        return names;
    };

    private StarlightRequirements() {
    }

    public static RecipeCondition night() {
        var unavailable = blocked("night");
        return (process, _) -> Boolean.TRUE.equals(process.environment(NIGHT)) ? ProcessResult.SUCCESS : unavailable;
    }

    public static RecipeCondition constellation(String name) {
        String key = constellationKey(name);
        var blocked = blocked("constellation", new TextComponentTranslation(key));
        return (process, _) -> {
            var visible = process.environment(VISIBLE);
            if (visible != null) {
                for (String candidate : visible) if (key.equals(candidate)) return ProcessResult.SUCCESS;
            }
            return blocked;
        };
    }

    public static RecipeCondition focus(String name) {
        String key = constellationKey(name);
        var unavailable = blocked("focus", new TextComponentTranslation(key));
        return (process, _) -> {
            var bindings = ports(process);
            for (int i = 0; i < bindings.size(); i++) {
                if (bindings.get(i).entry().component().hasFocus(process, key)) return ProcessResult.SUCCESS;
            }
            return unavailable;
        };
    }

    private static String constellationKey(String name) {
        if (name.isBlank()) throw new IllegalArgumentException("Missing constellation name");
        return name.contains(".constellation.") ? name : "astralsorcery.constellation." + name;
    }

    private static List<StructureComponents.Binding<StarlightPort.RecipePort>> ports(RecipeProcess process) {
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
            var bindings = ports(process);
            var reservations = new ObjectArrayList<ResourceReservation>();
            try {
                for (int i = 0; i < bindings.size(); i++) {
                    var port = bindings.get(i).entry().component();
                    boolean insert = port.output();
                    long requested = insert ? remainingOutput : remainingInput;
                    if (requested == 0) continue;
                    long amount = reserve(port, requested, insert, reservations);
                    if (insert) remainingOutput -= amount;
                    else remainingInput -= amount;
                    if (remainingInput == 0 && remainingOutput == 0)
                        return new Transfer(ProcessResult.SUCCESS, reservations);
                }
                var result = remainingInput > 0 ? blocked("insufficient", remainingInput) : blocked("full", remainingOutput);
                return new Transfer(result, reservations);
            } catch (RuntimeException | Error failure) {
                if (!reservations.isEmpty()) {
                    try {
                        ResourceTransactions.rollback(reservations);
                    } catch (RuntimeException | Error cleanup) {
                        if (cleanup != failure) failure.addSuppressed(cleanup);
                    }
                }
                throw failure;
            }
        }

        private static long reserve(StarlightPort.RecipePort port, long requested, boolean insert,
                                    ObjectArrayList<ResourceReservation> reservations) {
            var buffer = port.buffer();
            if (!buffer.isValid()) return 0;
            var context = buffer.context();
            context.lock();
            try {
                var snapshot = buffer.energySnapshot();
                long amount = Math.min(requested, insert ? snapshot.availableCapacity() : snapshot.availableEnergy());
                if (amount == 0) return 0;
                var result = insert ? buffer.reserveReceiveEnergy(snapshot, amount) : buffer.reserveExtractEnergy(snapshot, amount);
                var token = result.reservation();
                if (token == null) throw new IllegalStateException("Locked starlight reservation was rejected: " + result.status());
                reservations.add(token);
                return amount;
            } finally {
                context.unlock();
            }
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
