package com.circulation.prototype_eng.api.recipe;

import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.network.recipe.NetworkRecipeWork;
import com.circulation.prototype_eng.api.network.recipe.NetworkWorkRequirements;
import com.circulation.prototype_eng.api.network.resource.NetworkResourceType;
import com.circulation.prototype_eng.api.recipe.event.RecipeCallback;
import com.circulation.prototype_eng.api.recipe.event.RecipeEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeEventBinding;
import com.circulation.prototype_eng.api.recipe.event.RecipeOutputEvent;
import com.circulation.prototype_eng.api.recipe.requirement.DynamicInputGroup;
import com.circulation.prototype_eng.api.recipe.requirement.EnergyRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.FuzzyInputGroup;
import com.circulation.prototype_eng.api.recipe.requirement.RandomOutputPool;
import com.circulation.prototype_eng.api.recipe.requirement.RandomResourceAmount;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeEventHandler;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeEventRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeParallelismSelection;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.AbstractList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.RandomAccess;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * Mutable creation state. Built recipes retain independent collections and an unchanged identity.
 */
@SuppressWarnings("UnusedReturnValue") // Java addons may chain edits; scripts can use their setter effects.
public final class RecipeBuilder {
    private final ResourceLocation id;
    private final List<RecipeResultEvent> resultEvents = new ObjectArrayList<>();
    private final List<RecipeEventBinding<?>> events = new ObjectArrayList<>();
    private final Declarations requirements = new Declarations();
    private final ObjectLinkedOpenHashSet<ResourceLocation> groups = new ObjectLinkedOpenHashSet<>(1);
    private int durationTicks;
    private boolean loadJEI = true;
    private int maxConcurrentThreads = Integer.MAX_VALUE;
    private RecipeParallelismSelection parallelismSelection = RecipeParallelismSelection.NONE;

    public RecipeBuilder(ResourceLocation id, int durationTicks) {
        this.id = Objects.requireNonNull(id, "Recipe identity");
        durationTicks(durationTicks);
    }

    public static RecipeBuilder from(MachineRecipe recipe) {
        return from(recipe, recipe.id());
    }

    public static RecipeBuilder from(MachineRecipe recipe, ResourceLocation id) {
        var builder = new RecipeBuilder(id, recipe.durationTicks())
            .recipeGroups(recipe.recipeGroups()).maxConcurrentThreads(recipe.maxConcurrentThreads())
            .parallelismSelection(recipe.parallelismSelection()).loadJEI(recipe.loadJEI());
        builder.requirements.entries.addAll(recipe.orderedRequirements());
        builder.resultEvents.addAll(recipe.resultEvents());
        builder.events.addAll(recipe.events());
        return builder;
    }

    private static List<RecipeRequirement<?>> checkedRequirements(Collection<? extends RecipeRequirement<?>> values) {
        var prepared = new ObjectArrayList<RecipeRequirement<?>>(values.size());
        for (var value : values) prepared.add(Objects.requireNonNull(value, "Recipe requirement"));
        return prepared;
    }

    private static <C> RecipeRequirement<C> declaration(RecipeRequirement<C> value) {
        return value.definition() == value ? value : value.redeclare(value.payload());
    }

    private static ResourceRequirement resource(RecipeRequirement<?> requirement) {
        return resourceDeclaration(requirement).payload();
    }

    @SuppressWarnings("unchecked")
    private static RecipeRequirement<ResourceRequirement> resourceDeclaration(RecipeRequirement<?> requirement) {
        if (requirement.type() != RecipeRequirements.RESOURCES)
            throw new IllegalArgumentException("Recipe requirement is not a resource requirement: " + requirement.id());
        return (RecipeRequirement<ResourceRequirement>) requirement;
    }

    private static EnergyRequirement energy(RecipeRequirement<?> requirement) {
        if (requirement.type() != RecipeRequirements.ENERGY)
            throw new IllegalArgumentException("Recipe requirement is not an energy requirement: " + requirement.id());
        return (EnergyRequirement) requirement.payload();
    }

    private static ResourceRequirement withoutInputs(ResourceRequirement base) {
        return copyResources(base, List.of(), List.of(), base.outputsPerTick(), base.outputs(), base.randomOutputs(), List.of(), List.of());
    }

    private static ResourceRequirement withoutOutputs(ResourceRequirement base) {
        return copyResources(base, base.inputs(), base.inputsPerTick(), List.of(), List.of(), null, base.fuzzyInputs(), base.dynamicInputs());
    }

    private static ResourceRequirement copyResources(ResourceRequirement base, List<GenericStack> inputs, List<GenericStack> inputsPerTick,
                                                     List<GenericStack> outputsPerTick, List<GenericStack> outputs,
                                                     @Nullable RandomOutputPool randomOutputs, List<FuzzyInputGroup> fuzzyInputs,
                                                     List<DynamicInputGroup> dynamicInputs) {
        return new ResourceRequirement(inputs, inputsPerTick, outputsPerTick, outputs, base.voidExcessOutputs(), base.chance(),
            randomOutputs, fuzzyInputs, dynamicInputs, base.inputAllocation());
    }

    private static <T> List<T> without(List<T> values, int index) {
        Objects.checkIndex(index, values.size());
        var updated = new ObjectArrayList<>(values);
        updated.remove(index);
        return updated;
    }

    public ResourceLocation id() {
        return id;
    }

    public RecipeBuilder loadJEI(boolean enabled) {
        loadJEI = enabled;
        return this;
    }

    public int durationTicks() {
        return durationTicks;
    }

    public RecipeBuilder durationTicks(int value) {
        if (value < 0) throw new IllegalArgumentException("Negative recipe duration");
        durationTicks = value;
        return this;
    }

    public List<RecipeRequirement<?>> requirements() {
        return requirements;
    }

    public RecipeBuilder requirements(Collection<? extends RecipeRequirement<?>> values) {
        if (values == requirements) return this;
        var prepared = checkedRequirements(values);
        requirements.clear();
        requirements.addAll(prepared);
        return this;
    }

    public RecipeBuilder addRequirement(RecipeRequirement<?> value) {
        requirements.add(Objects.requireNonNull(value, "Recipe requirement"));
        return this;
    }

    public RecipeBuilder addRequirements(Collection<? extends RecipeRequirement<?>> values) {
        requirements.addAll(checkedRequirements(values));
        return this;
    }

    public RecipeRequirement<?> requirement(ResourceLocation requirementId) {
        return requirements.get(requiredIndex(requirementId));
    }

    public ResourceRequirement resources(ResourceLocation requirementId) {
        return resource(requirement(requirementId));
    }

    public EnergyRequirement energy(ResourceLocation requirementId) {
        return energy(requirement(requirementId));
    }

    public RecipeBuilder replaceRequirement(RecipeRequirement<?> value) {
        Objects.requireNonNull(value, "Recipe requirement");
        int index = requiredIndex(value.id());
        requirements.set(index, declaration(value));
        return this;
    }

    public RecipeBuilder removeRequirement(ResourceLocation requirementId) {
        requirements.remove(requiredIndex(requirementId));
        return this;
    }

    public RecipeBuilder addInput(ResourceLocation requirementId, GenericStack input) {
        var draft = resourceDraft(requirementId, input);
        draft.inputs = append(draft.inputs, draft.base.inputs(), input);
        return this;
    }

    public RecipeBuilder addOutput(ResourceLocation requirementId, GenericStack output) {
        var draft = resourceDraft(requirementId, output);
        draft.outputs = append(draft.outputs, draft.base.outputs(), output);
        return this;
    }

    public RecipeBuilder addInputPerTick(ResourceLocation requirementId, GenericStack input) {
        var draft = resourceDraft(requirementId, input);
        draft.tickInputs = append(draft.tickInputs, draft.base.inputsPerTick(), input);
        return this;
    }

    public RecipeBuilder addOutputPerTick(ResourceLocation requirementId, GenericStack output) {
        var draft = resourceDraft(requirementId, output);
        draft.tickOutputs = append(draft.tickOutputs, draft.base.outputsPerTick(), output);
        return this;
    }

    private static List<GenericStack> append(@Nullable List<GenericStack> pending, List<GenericStack> original, GenericStack stack) {
        if (pending == null) {
            pending = new ObjectArrayList<>(original.size() + 1);
            if (!original.isEmpty()) pending.addAll(original);
        }
        pending.add(stack);
        return pending;
    }

    private ResourceDraft resourceDraft(ResourceLocation id, GenericStack stack) {
        if (stack.amount() <= 0) throw new IllegalArgumentException("Resource requirements need positive quantities");
        int index = findIndex(id);
        if (index >= 0 && requirements.entries.get(index) instanceof ResourceDraft draft) return draft;
        var draft = new ResourceDraft(id, index < 0 ? null : resourceDeclaration(requirements.get(index)));
        requirements.putDraft(index, draft);
        return draft;
    }

    /**
     * START slots are ordered as fixed inputs, fuzzy groups, then dynamic groups.
     */
    public RecipeBuilder removeInput(ResourceLocation requirementId, int index) {
        return editResources(requirementId, base -> {
            if (index < base.inputs().size())
                return copyResources(base, without(base.inputs(), index), base.inputsPerTick(), base.outputsPerTick(), base.outputs(),
                    base.randomOutputs(), base.fuzzyInputs(), base.dynamicInputs());
            int fuzzyIndex = index - base.inputs().size();
            if (fuzzyIndex < base.fuzzyInputs().size())
                return copyResources(base, base.inputs(), base.inputsPerTick(), base.outputsPerTick(), base.outputs(),
                    base.randomOutputs(), without(base.fuzzyInputs(), fuzzyIndex), base.dynamicInputs());
            return copyResources(base, base.inputs(), base.inputsPerTick(), base.outputsPerTick(), base.outputs(),
                base.randomOutputs(), base.fuzzyInputs(), without(base.dynamicInputs(), fuzzyIndex - base.fuzzyInputs().size()));
        });
    }

    /**
     * END slots are ordered as fixed outputs followed by weighted output candidates.
     */
    public RecipeBuilder removeOutput(ResourceLocation requirementId, int index) {
        return editResources(requirementId, base -> {
            if (index < base.outputs().size())
                return copyResources(base, base.inputs(), base.inputsPerTick(), base.outputsPerTick(), without(base.outputs(), index),
                    base.randomOutputs(), base.fuzzyInputs(), base.dynamicInputs());
            var random = base.randomOutputs();
            if (random == null) throw new IndexOutOfBoundsException("Recipe output slot: " + index);
            var replacement = new RandomOutputPool(without(random.candidates(), index - base.outputs().size()), random.pickCount());
            return copyResources(base, base.inputs(), base.inputsPerTick(), base.outputsPerTick(), base.outputs(),
                replacement, base.fuzzyInputs(), base.dynamicInputs());
        });
    }

    public RecipeBuilder removeInputPerTick(ResourceLocation requirementId, int index) {
        return editResources(requirementId, base -> copyResources(base, base.inputs(), without(base.inputsPerTick(), index),
            base.outputsPerTick(), base.outputs(), base.randomOutputs(), base.fuzzyInputs(), base.dynamicInputs()));
    }

    public RecipeBuilder removeOutputPerTick(ResourceLocation requirementId, int index) {
        return editResources(requirementId, base -> copyResources(base, base.inputs(), base.inputsPerTick(),
            without(base.outputsPerTick(), index), base.outputs(), base.randomOutputs(), base.fuzzyInputs(), base.dynamicInputs()));
    }

    public RecipeBuilder clearInputs(ResourceLocation requirementId) {
        return editResources(requirementId, RecipeBuilder::withoutInputs);
    }

    public RecipeBuilder clearOutputs(ResourceLocation requirementId) {
        return editResources(requirementId, RecipeBuilder::withoutOutputs);
    }

    /**
     * Clears top-level resource inputs without changing nested lifecycles or energy requirements.
     */
    public RecipeBuilder clearInputs() {
        return editAllResources(RecipeBuilder::withoutInputs);
    }

    /**
     * Clears top-level resource outputs without changing nested lifecycles or energy requirements.
     */
    public RecipeBuilder clearOutputs() {
        return editAllResources(RecipeBuilder::withoutOutputs);
    }

    public RecipeBuilder energy(ResourceLocation requirementId, long input, long inputPerTick, long outputPerTick, long output) {
        int index = findIndex(requirementId);
        var base = index < 0 ? null : energy(requirements.get(index));
        var updated = base == null ? new EnergyRequirement(input, inputPerTick, outputPerTick, output, false)
            : new EnergyRequirement(input, inputPerTick, outputPerTick, output, base.voidExcessOutputs(), base.inputAllocation());
        var replacement = RecipeRequirements.ENERGY.requirement(requirementId, updated);
        if (index < 0) requirements.add(replacement);
        else requirements.set(index, replacement);
        return this;
    }

    public RecipeBuilder requireResearch(ResourceLocation researchId, int minimumLevel) {
        return editNetwork(builder -> builder.research(researchId, minimumLevel));
    }

    public RecipeBuilder requireNetworkResource(NetworkResourceType resource, double amountPerWorkUnit) {
        return editNetwork(builder -> builder.resource(resource, amountPerWorkUnit));
    }

    public RecipeBuilder networkRequirements(NetworkWorkRequirements demands) {
        if (demands.isEmpty()) return this;
        return editNetwork(builder -> builder.addAll(demands));
    }

    private RecipeBuilder editNetwork(Consumer<NetworkWorkRequirements.Builder> edit) {
        var key = RecipeRequirements.NETWORK.id();
        int index = findIndex(key);
        if (index >= 0 && requirements.entries.get(index) instanceof NetworkDraft draft) {
            edit.accept(draft.builder);
            return this;
        }
        var builder = NetworkWorkRequirements.builder();
        if (index >= 0) {
            var previous = requirements.get(index);
            if (previous.type() != RecipeRequirements.NETWORK)
                throw new IllegalArgumentException("Recipe requirement is not a network requirement: " + key);
            builder.addAll(((NetworkRecipeWork.Binding) previous.payload()).requirements());
        }
        edit.accept(builder);
        requirements.putDraft(index, new NetworkDraft(key, builder));
        return this;
    }

    private int findIndex(ResourceLocation requirementId) {
        Objects.requireNonNull(requirementId, "Recipe requirement identity");
        for (int i = 0; i < requirements.size(); i++)
            if (requirements.idAt(i).equals(requirementId)) return i;
        return -1;
    }

    private int requiredIndex(ResourceLocation requirementId) {
        int index = findIndex(requirementId);
        if (index < 0) throw new IllegalArgumentException("Unknown recipe requirement: " + requirementId);
        return index;
    }

    private RecipeBuilder editResources(ResourceLocation requirementId, UnaryOperator<ResourceRequirement> editor) {
        int index = requiredIndex(requirementId);
        var base = resourceDeclaration(requirements.get(index));
        requirements.set(index, base.redeclare(editor.apply(base.payload())));
        return this;
    }

    private RecipeBuilder editAllResources(UnaryOperator<ResourceRequirement> editor) {
        var updated = new ObjectArrayList<>(requirements);
        for (int i = 0; i < updated.size(); i++) {
            var requirement = updated.get(i);
            if (requirement.type() == RecipeRequirements.RESOURCES) {
                var base = resourceDeclaration(requirement);
                updated.set(i, base.redeclare(editor.apply(base.payload())));
            }
        }
        requirements.clear();
        requirements.addAll(updated);
        return this;
    }

    public Set<ResourceLocation> recipeGroups() {
        return groups;
    }

    public RecipeBuilder recipeGroups(Collection<ResourceLocation> values) {
        if (values == groups) return this;
        groups.clear();
        for (var value : values) groups.add(Objects.requireNonNull(value, "Recipe group"));
        return this;
    }

    public int maxConcurrentThreads() {
        return maxConcurrentThreads;
    }

    public RecipeBuilder maxConcurrentThreads(int value) {
        if (value < 1) throw new IllegalArgumentException("Recipe thread limit must be positive");
        maxConcurrentThreads = value;
        return this;
    }

    @SuppressWarnings("unused")
    public RecipeParallelismSelection parallelismSelection() {
        return parallelismSelection;
    }

    public RecipeBuilder parallelismSelection(RecipeParallelismSelection value) {
        parallelismSelection = Objects.requireNonNull(value, "Recipe parallelism selection");
        return this;
    }

    public <E extends RecipeEvent> RecipeBuilder onEvent(
        Class<E> type, RecipeCallback<E> callback) {
        return onEvent(type, CallbackThread.OWNER, callback);
    }

    public <E extends RecipeEvent> RecipeBuilder onEvent(
        Class<E> type, CallbackThread thread, RecipeCallback<E> callback) {
        events.add(RecipeEventBinding.control(type, thread, callback));
        return this;
    }

    public RecipeBuilder onEvent(Class<RecipeOutputEvent> type,
                                 Consumer<RecipeOutputEvent> callback) {
        return onEvent(type, CallbackThread.OWNER, callback);
    }

    public RecipeBuilder onEvent(Class<RecipeOutputEvent> type,
                                 CallbackThread thread, Consumer<RecipeOutputEvent> callback) {
        events.add(RecipeEventBinding.observer(type, thread, callback));
        return this;
    }

    public RecipeBuilder event(ResourceLocation eventId, RecipeStage stage, RecipeEventHandler handler) {
        return addRequirement(RecipeRequirements.EVENTS.requirement(eventId, new RecipeEventRequirement(stage, handler)));
    }

    public RecipeBuilder randomInput(ResourceLocation id, AEKey key, long minimum, long maximum) {
        return addRequirement(RecipeRequirements.RANDOM_AMOUNT.requirement(id,
            new RandomResourceAmount(key, minimum, maximum, true)));
    }

    public RecipeBuilder randomOutput(ResourceLocation id, AEKey key, long minimum, long maximum) {
        return addRequirement(RecipeRequirements.RANDOM_AMOUNT.requirement(id,
            new RandomResourceAmount(key, minimum, maximum, false)));
    }

    @SuppressWarnings("unused")
    public RecipeBuilder onResults(CallbackThread thread, RecipeResultEvent callback) {
        Objects.requireNonNull(thread);
        Objects.requireNonNull(callback);
        return onResults(new RecipeResultEvent() {
            @Override
            public CallbackThread thread() {
                return thread;
            }

            @Override
            public void prepare(RecipeProcess process, List<GenericStack> inputs, List<GenericStack> outputs) {
                callback.prepare(process, inputs, outputs);
            }
        });
    }

    public RecipeBuilder onResults(RecipeResultEvent callback) {
        resultEvents.add(Objects.requireNonNull(callback));
        return this;
    }

    public MachineRecipe build() {
        return new MachineRecipe(id, durationTicks, requirements, groups, maxConcurrentThreads, parallelismSelection, resultEvents, events, loadJEI);
    }

    private interface Draft {
        ResourceLocation id();

        RecipeRequirement<?> finish();
    }

    private record NetworkDraft(ResourceLocation id, NetworkWorkRequirements.Builder builder) implements Draft {
        @Override
        public RecipeRequirement<?> finish() {
            return NetworkRecipeWork.requirement(id, builder.build());
        }
    }

    private static final class ResourceDraft implements Draft {
        private static final ResourceRequirement EMPTY = new ResourceRequirement(List.of(), List.of());
        private final ResourceLocation id;
        private final ResourceRequirement base;
        private final @Nullable RecipeRequirement<ResourceRequirement> original;
        private List<GenericStack> inputs, tickInputs, tickOutputs, outputs;

        private ResourceDraft(ResourceLocation id, @Nullable RecipeRequirement<ResourceRequirement> original) {
            this.id = id;
            this.original = original;
            this.base = original == null ? EMPTY : original.payload();
        }

        @Override
        public ResourceLocation id() {
            return id;
        }

        @Override
        public RecipeRequirement<?> finish() {
            var updated = copyResources(base,
                inputs == null ? base.inputs() : inputs, tickInputs == null ? base.inputsPerTick() : tickInputs,
                tickOutputs == null ? base.outputsPerTick() : tickOutputs, outputs == null ? base.outputs() : outputs,
                base.randomOutputs(), base.fuzzyInputs(), base.dynamicInputs());
            return original == null ? RecipeRequirements.RESOURCES.requirement(id, updated) : original.redeclare(updated);
        }
    }

    /** A retained public list stays live. Reading a draft seals only that entry for subsequent edits. */
    private static final class Declarations extends AbstractList<RecipeRequirement<?>> implements RandomAccess {
        private final ObjectArrayList<Object> entries = new ObjectArrayList<>();

        ResourceLocation idAt(int index) {
            var entry = entries.get(index);
            return entry instanceof Draft draft ? draft.id() : ((RecipeRequirement<?>) entry).id();
        }

        void putDraft(int index, Draft draft) {
            if (index < 0) {
                entries.add(draft);
                modCount++;
            } else entries.set(index, draft);
        }

        @Override
        public RecipeRequirement<?> get(int index) {
            var entry = entries.get(index);
            if (entry instanceof Draft draft) {
                var sealed = draft.finish();
                entries.set(index, sealed);
                return sealed;
            }
            return (RecipeRequirement<?>) entry;
        }

        @Override
        public int size() {
            return entries.size();
        }

        @Override
        public void add(int index, RecipeRequirement<?> value) {
            entries.add(index, value);
            modCount++;
        }

        @Override
        public RecipeRequirement<?> set(int index, RecipeRequirement<?> value) {
            var previous = get(index);
            entries.set(index, value);
            return previous;
        }

        @Override
        public RecipeRequirement<?> remove(int index) {
            var previous = get(index);
            entries.remove(index);
            modCount++;
            return previous;
        }

        @Override
        public void clear() {
            entries.clear();
            modCount++;
        }
    }
}
