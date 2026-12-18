package com.circulation.prototype_eng.api.network.recipe;

import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.component.ComponentType;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.network.MachineNetworkDevice;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.requirement.CheckpointRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.MachineRecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.SelectiveRequirement;
import com.circulation.prototype_eng.api.research.ResearchRegistry;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

/**
 * Machine-wide PN defaults and per-recipe extensions, executed by the ordinary requirement pipeline.
 * List arguments and results, including nested lists, must support constant-time indexed access.
 */
@SuppressWarnings("unused") // Machine declarations install this recreated component through the public Java API.
public final class NetworkRecipeWork implements MachineRecipeRequirements {
    private final ResourceLocation id;
    private final ComponentType<MachineInstance, MachineNetworkDevice> device;
    private final NetworkWorkRequirements defaults;
    private final NetworkRecipeExtensions extensions;

    private NetworkRecipeWork(ResourceLocation id, ComponentType<MachineInstance, MachineNetworkDevice> device,
                              NetworkWorkRequirements defaults, NetworkRecipeExtensions extensions) {
        this.id = id;
        this.device = device;
        this.defaults = defaults;
        this.extensions = extensions;
    }

    public static ComponentType<MachineInstance, NetworkRecipeWork> component(ResourceLocation id,
                                                                              ComponentType<MachineInstance, MachineNetworkDevice> device, NetworkWorkRequirements defaults) {
        return component(id, device, defaults, NetworkRecipeExtensions.INSTANCE, ResearchRegistry.INSTANCE);
    }

    public static ComponentType<MachineInstance, NetworkRecipeWork> component(ResourceLocation id,
                                                                              ComponentType<MachineInstance, MachineNetworkDevice> device, NetworkWorkRequirements defaults,
                                                                              NetworkRecipeExtensions extensions, ResearchRegistry research) {
        return new ComponentType<>(id, _ -> {
            defaults.validate(research);
            if (!extensions.published()) {
                throw new IllegalStateException("Network recipe requirements have not been published");
            }
            return new NetworkRecipeWork(id, device, defaults, extensions);
        }, List.of(), Set.of(device));
    }

    private static final RecipeRequirement<Binding> MACHINE_LEASE = requirement(
        new ResourceLocation(Tags.MOD_ID, "machine_network_lease"), NetworkWorkRequirements.EMPTY);

    public static RecipeRequirement<Binding> machineLease() {
        return MACHINE_LEASE;
    }

    public static RecipeRequirement<Binding> requirement(ResourceLocation id, NetworkWorkRequirements requirements) {
        return RecipeRequirements.NETWORK.requirement(id, new Binding(id, MachineNetworkDevice.DEFAULT, requirements));
    }

    /** One reservation must cover the full sum, including during non-consuming parallelism probes. */
    public static void combineRoots(ObjectArrayList<RecipeRequirement<?>> sorted) {
        int first = 0;
        while (first < sorted.size() && sorted.get(first).type() != RecipeRequirements.NETWORK) first++;
        int end = first + 1;
        if (end >= sorted.size() || sorted.get(end).type() != RecipeRequirements.NETWORK) return;
        var root = sorted.get(first);
        var initial = (Binding) root.payload();
        var device = initial.device();
        var merged = NetworkWorkRequirements.builder().addAll(initial.requirements());
        do {
            var next = (Binding) sorted.get(end++).payload();
            if (device == MachineNetworkDevice.DEFAULT) device = next.device();
            else if (next.device() != MachineNetworkDevice.DEFAULT && next.device() != device)
                throw new IllegalArgumentException("Conflicting network devices for recipe work: " + root.id());
            merged.addAll(next.requirements());
        } while (end < sorted.size() && sorted.get(end).type() == RecipeRequirements.NETWORK);
        var binding = new Binding(initial.sourceId(), device, merged.build());
        sorted.set(first, RecipeRequirements.NETWORK.requirement(root.id(), binding));
        sorted.removeElements(first + 1, end);
    }

    public static boolean usesNetwork(MachineRecipe recipe) {
        var roots = recipe.executionRequirements();
        for (int i = 0; i < roots.size(); i++) {
            if (inspect(roots.get(i), null)) return true;
        }
        return false;
    }

    static boolean inspect(RecipeRequirement<?> requirement, @Nullable ResearchRegistry research) {
        if (requirement.type() == RecipeRequirements.NETWORK) {
            if (research != null) ((Binding) requirement.payload()).requirements().validate(research);
            return true;
        }
        if (requirement.payload() instanceof CheckpointRequirement checkpoint) return inspect(checkpoint.requirement(), research);
        if (!(requirement.payload() instanceof SelectiveRequirement selective)) return false;
        var candidates = selective.candidates();
        boolean found = false;
        for (int i = 0; i < candidates.size(); i++) {
            found |= inspect(candidates.get(i), research);
            if (found && research == null) break;
        }
        return found;
    }

    @Override
    public List<RecipeRequirement<?>> requirementsFor(MachineRecipe recipe) {
        var combined = NetworkWorkRequirements.combined(defaults, extensions.require(recipe));
        if (combined.isEmpty() && recipe.requirements().containsKey(RecipeRequirements.NETWORK)) return List.of();
        return List.of(RecipeRequirements.NETWORK.requirement(id, new Binding(id, device, combined)));
    }

    /**
     * Immutable declaration only; work permits, sequences and receipts are acquired from the live owner.
     */
    public record Binding(ResourceLocation sourceId, ComponentType<MachineInstance, MachineNetworkDevice> device,
                          NetworkWorkRequirements requirements) {
    }
}
