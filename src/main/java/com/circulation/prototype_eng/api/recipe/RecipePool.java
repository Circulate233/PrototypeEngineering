package com.circulation.prototype_eng.api.recipe;

import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import ae2.api.stacks.AEKey2LongMap;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.network.recipe.NetworkWorkRequirements;
import com.circulation.prototype_eng.api.network.resource.NetworkResourceType;
import com.circulation.prototype_eng.api.recipe.event.RecipeCallback;
import com.circulation.prototype_eng.api.recipe.event.RecipeEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeOutputEvent;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeEventHandler;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeCandidateIndex;
import com.circulation.prototype_eng.api.recipe.scanning.ResourceRecipeIndex;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Server-safe pool and optional pure candidate strategy; client pages bind separately.
 * List arguments and results, including nested lists, must support constant-time indexed access.
 */
public interface RecipePool {
    ResourceLocation id();

    String translationKey();

    List<MachineRecipe> recipes();

    List<MachineType> machines();

    default RecipePool withConfiguration(RecipeConfiguration configuration) {
        return new ConfiguredRecipePool(this, configuration);
    }

    default RecipePool withRequirements(List<RecipeRequirement<?>> requirements) {
        return withConfiguration(RecipeConfiguration.builder().requirements(requirements).build());
    }

    default RecipePool requireResearch(ResourceLocation researchId, int minimumLevel) {
        return withConfiguration(RecipeConfiguration.builder().requireResearch(researchId, minimumLevel).build());
    }

    default RecipePool requireNetworkResource(NetworkResourceType resource, double amountPerWorkUnit) {
        return withConfiguration(RecipeConfiguration.builder().requireNetworkResource(resource, amountPerWorkUnit).build());
    }

    default RecipePool withNetworkRequirements(NetworkWorkRequirements demands) {
        return withConfiguration(RecipeConfiguration.builder().networkRequirements(demands).build());
    }

    default RecipePool withAuxiliaryInputs(List<GenericStack> inputs) {
        return withConfiguration(RecipeConfiguration.builder().auxiliaryInputs(inputs).build());
    }

    default <E extends RecipeEvent> RecipePool withEvent(
        Class<E> type, RecipeCallback<E> handler) {
        return withConfiguration(RecipeConfiguration.builder().onEvent(type, handler).build());
    }

    default RecipePool withEvent(Class<RecipeOutputEvent> type,
                                 Consumer<RecipeOutputEvent> handler) {
        return withConfiguration(RecipeConfiguration.builder().onEvent(type, handler).build());
    }

    @SuppressWarnings("unused")
    default <E extends RecipeEvent> RecipePool withEvent(Class<E> type, CallbackThread thread, RecipeCallback<E> handler) {
        return withConfiguration(RecipeConfiguration.builder().onEvent(type, thread, handler).build());
    }

    @SuppressWarnings("unused")
    default RecipePool withEvent(Class<RecipeOutputEvent> type, CallbackThread thread, Consumer<RecipeOutputEvent> handler) {
        return withConfiguration(RecipeConfiguration.builder().onEvent(type, thread, handler).build());
    }

    default RecipePool withEvent(ResourceLocation eventId, RecipeStage stage, RecipeEventHandler handler) {
        return withConfiguration(RecipeConfiguration.builder().event(eventId, stage, handler).build());
    }

    default RecipePool withExistingJeiPage(@Nullable String categoryUid) {
        return new ConfiguredRecipePool(this, RecipeConfiguration.builder().build()).withExistingJeiPage(categoryUid);
    }

    /**
     * Applies pool-wide declarations to an appended recipe before registration. Retain its ID and
     * return an already prepared definition unchanged. Bind revisions and codecs to this result.
     */
    default MachineRecipe prepareRecipe(MachineRecipe recipe) {
        return recipe;
    }

    /**
     * First canonical inventory candidate; the scanner still checks FE, conditions and START.
     */
    default @Nullable MachineRecipe match(AEKey2LongMap inventory) {
        var matches = match(inventory, 1);
        return matches.isEmpty() ? null : matches.getFirst().recipe();
    }

    /**
     * Ordered candidates with independent quantity ceilings, not a reservation of shared inputs.
     */
    default List<RecipeInventoryMatch> match(AEKey2LongMap inventory, int parallelism) {
        return ResourceRecipeIndex.forFixedInputs(recipes(), _ -> true).match(inventory, parallelism);
    }

    /**
     * Pure, cooperative matching of an immutable inventory snapshot. No machine/world references
     * may be read, no START callbacks run, and no resources are acquired. The caller owns snapshot
     * freshness and final admission. Legacy match overrides execute once as an opaque callback;
     * built-in pools meter their postings and returned members separately.
     */
    default RecipeCandidateIndex.Cursor beginMatch(AEKey2LongMap inventory, int parallelism, Set<ResourceLocation> groups) {
        return new RecipeInventoryLookup(this, inventory, parallelism, groups);
    }

    /**
     * Whether this pool delegates JEI recipes to a category supplied by another registration.
     */
    default boolean hasExistingJeiPage() {
        return false;
    }

    /**
     * Exact HEI category UID; null or blank keeps this library's ordinary page registration.
     */
    default @Nullable String existingJeiPageId() {
        return null;
    }

    /**
     * Create this implementation's immutable canonical definition with complete registrations and
     * static reverse bindings. Retain strategy/configuration and exactly the supplied instances/order.
     * The supplied lists are complete and borrowed read-only for the definition's lifetime.
     * Implementations must preserve the pool ID, title and JEI metadata without changing list entries.
     */
    RecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines);

    /**
     * Pure pool-local discovery. Null (including a cursor's null result) falls back only to this
     * pool; empty rejects this pool. Return canonical members conservatively: never omit a recipe
     * that could succeed under this strategy's responsibility or execute START/acquire/mutate.
     * Meter internal visits and keep partial output private. Admission and permissions remain separate.
     */
    default @Nullable RecipeCandidateIndex.Cursor beginCandidates(MachineInstance machine, Set<ResourceLocation> groups) {
        return null;
    }
}
