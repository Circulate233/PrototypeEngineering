package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeCondition;
import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.network.recipe.NetworkRecipeWork;
import com.circulation.prototype_eng.api.recipe.probability.ResourceChance;
import com.circulation.prototype_eng.api.recipe.probability.WeightedSampling;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.requirement.AstralRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.AttributeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.CatalystRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.CheckpointRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.DynamicInputGroup;
import com.circulation.prototype_eng.api.recipe.requirement.EnergyRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.EnvironmentConditions;
import com.circulation.prototype_eng.api.recipe.requirement.FuzzyInputGroup;
import com.circulation.prototype_eng.api.recipe.requirement.InputAllocation;
import com.circulation.prototype_eng.api.recipe.requirement.InventoryInputRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.ItemProcessingRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RandomOutputPool;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.ResourcePresenceRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.SelectiveRequirement;
import com.circulation.prototype_eng.integration.crafttweaker.network.ZenNetworkRequirements;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.data.IData;
import crafttweaker.mc1120.data.NBTConverter;
import net.minecraft.nbt.NBTTagCompound;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Each factory produces the existing immutable, typed Java requirement.
 */
@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.Requirement")
public final class ZenRequirement {
    private final RecipeRequirement<?> value;
    private final @Nullable RecipeRequirement<ResourceRequirement> resource;
    private final @Nullable RecipeRequirement<EnergyRequirement> energy;

    /**
     * Addons retain their immutable Java payload/system; no type-name lookup occurs here.
     */
    public ZenRequirement(RecipeRequirement<?> value) {
        this(value, builtinResource(value), builtinEnergy(value));
    }

    private ZenRequirement(RecipeRequirement<?> value, @Nullable RecipeRequirement<ResourceRequirement> resource,
                           @Nullable RecipeRequirement<EnergyRequirement> energy) {
        this.value = value;
        this.resource = resource;
        this.energy = energy;
    }

    @SuppressWarnings("unchecked")
    private static @Nullable RecipeRequirement<ResourceRequirement> builtinResource(RecipeRequirement<?> value) {
        return value.type() == RecipeRequirements.RESOURCES ? (RecipeRequirement<ResourceRequirement>) value : null;
    }

    @SuppressWarnings("unchecked")
    private static @Nullable RecipeRequirement<EnergyRequirement> builtinEnergy(RecipeRequirement<?> value) {
        return value.type() == RecipeRequirements.ENERGY ? (RecipeRequirement<EnergyRequirement>) value : null;
    }

    private static ZenRequirement resources(String id, ResourceRequirement payload) {
        var value = RecipeRequirements.RESOURCES.requirement(ZenRecipeSupport.id(id), payload);
        return new ZenRequirement(value, value, null);
    }

    @ZenMethod
    public static ZenRequirement resources(String id, ZenResource[] inputs, ZenResource[] outputs) {
        return resources(id, new ResourceRequirement(ZenRecipeSupport.stacks(inputs), ZenRecipeSupport.stacks(outputs)));
    }

    @ZenMethod
    public static ZenRequirement network(String id, ZenNetworkRequirements demands) {
        return new ZenRequirement(NetworkRecipeWork.requirement(ZenRecipeSupport.id(id), demands.value()));
    }

    @ZenMethod
    public static ZenRequirement presence(String id, ZenRequirement inputs) {
        var requirement = RecipeRequirements.RESOURCE_PRESENCE.requirement(ZenRecipeSupport.id(id),
            new ResourcePresenceRequirement(inputs.resource().payload())).withPreviewsFrom(inputs.value);
        return new ZenRequirement(requirement);
    }

    @ZenMethod
    public static ZenRequirement resourceIO(String id, ZenResource[] inputs, ZenResource[] inputsPerTick,
                                            ZenResource[] outputsPerTick, ZenResource[] outputs, boolean voidExcessOutputs) {
        return resources(id, new ResourceRequirement(ZenRecipeSupport.stacks(inputs), ZenRecipeSupport.stacks(inputsPerTick),
            ZenRecipeSupport.stacks(outputsPerTick), ZenRecipeSupport.stacks(outputs), voidExcessOutputs));
    }

    @ZenMethod
    public static ZenRequirement fuel(String id, long burnTicks) {
        return new ZenRequirement(ItemProcessingRequirement.fuel(ZenRecipeSupport.id(id), burnTicks));
    }

    @ZenMethod
    public static ZenRequirement toolDurability(String id, ZenResource tool, int damage) {
        if (!(tool.key() instanceof AEItemKey item)) throw new IllegalArgumentException("Tool must be an item");
        return new ZenRequirement(ItemProcessingRequirement.tool(ZenRecipeSupport.id(id),
            candidate -> candidate.getItem() == item.getItem(), damage));
    }

    @ZenMethod
    public static ZenRequirement condition(String id, String unavailableReason, boolean async, ZenRecipeCheck check) {
        return new ZenRequirement(RecipeRequirements.CONDITION.requirement(ZenRecipeSupport.id(id), new RecipeCondition() {
            @Override
            public boolean requiresOwnerThread() {
                return !async;
            }

            @Override
            public ProcessResult check(RecipeProcess process, int parallelism) {
                return check.test(new ZenRecipeEventContext(process, RecipeStage.START), parallelism)
                    ? ProcessResult.SUCCESS : new ProcessResult.Blocked(unavailableReason);
            }
        }));
    }

    @ZenMethod
    public static ZenRequirement biome(String id, String[] accepted) {
        var biomes = new ResourceLocation[accepted.length];
        for (int index = 0; index < biomes.length; index++) biomes[index] = ZenRecipeSupport.id(accepted[index]);
        return new ZenRequirement(EnvironmentConditions.biome(ZenRecipeSupport.id(id), biomes));
    }

    @ZenMethod
    public static ZenRequirement height(String id, int minY, int maxY) {
        return new ZenRequirement(EnvironmentConditions.height(ZenRecipeSupport.id(id), minY, maxY));
    }

    @ZenMethod
    public static ZenRequirement time(String id, int startTick, int endTick) {
        return new ZenRequirement(EnvironmentConditions.time(ZenRecipeSupport.id(id), startTick, endTick));
    }

    @ZenMethod
    public static ZenRequirement day(String id) {
        return new ZenRequirement(EnvironmentConditions.day(ZenRecipeSupport.id(id)));
    }

    @ZenMethod
    public static ZenRequirement night(String id) {
        return new ZenRequirement(EnvironmentConditions.night(ZenRecipeSupport.id(id)));
    }

    @ZenMethod
    public static ZenRequirement dimension(String id, int[] accepted) {
        return new ZenRequirement(EnvironmentConditions.dimension(ZenRecipeSupport.id(id), accepted));
    }

    @ZenMethod
    public static ZenRequirement moonPhase(String id, int[] accepted) {
        return new ZenRequirement(EnvironmentConditions.moonPhase(ZenRecipeSupport.id(id), accepted));
    }

    @ZenMethod
    public static ZenRequirement weather(String id, String weather) {
        var kind = EnvironmentConditions.Weather.valueOf(weather.toUpperCase(Locale.ROOT));
        return new ZenRequirement(EnvironmentConditions.weather(ZenRecipeSupport.id(id), kind));
    }

    @ZenMethod
    public static ZenRequirement inventoryInput(String id, String unavailableReason, boolean async,
                                                ZenInventoryCheck check, ZenInventoryConsumption consumption) {
        var thread = CallbackThread.fromAsync(async);
        var payload = new InventoryInputRequirement(thread, (available, parallelism) ->
            check.available(snapshot(available), parallelism) ? ProcessResult.SUCCESS : new ProcessResult.Blocked(unavailableReason),
            thread, (available, parallelism, selected) -> selected.addAll(ZenRecipeSupport.stacks(consumption.select(snapshot(available), parallelism))));
        return new ZenRequirement(RecipeRequirements.INVENTORY_INPUT.requirement(ZenRecipeSupport.id(id), payload));
    }

    private static ZenResource[] snapshot(List<GenericStack> inventory) {
        var result = new ZenResource[inventory.size()];
        for (int index = 0; index < result.length; index++) {
            var stack = inventory.get(index);
            result[index] = new ZenResource(stack.what(), stack.amount());
        }
        return result;
    }

    @ZenMethod
    public static ZenRequirement dynamicInput(String id, ZenMatcher matcher, ZenResource pattern, long amount,
                                              ZenResource[] displayedCandidates, int maxCandidates) {
        var group = new DynamicInputGroup(matcher.value(), pattern.key(),
            amount, ZenRecipeSupport.keys(displayedCandidates), maxCandidates);
        return resources(id, new ResourceRequirement(List.of(), List.of(), List.of(), List.of(), false,
            ResourceChance.ALWAYS, null, List.of(), List.of(group)));
    }

    @ZenMethod
    public static ZenRequirement fuzzyInput(String id, ZenResource[] candidates, long amount) {
        var group = new FuzzyInputGroup(ZenRecipeSupport.keys(candidates), amount);
        return resources(id, new ResourceRequirement(List.of(), List.of(), List.of(), List.of(), false,
            ResourceChance.ALWAYS, null, List.of(group), List.of()));
    }

    @ZenMethod
    public static ZenRequirement energy(String id, long input, long inputPerTick, long outputPerTick, long output,
                                        boolean voidExcessOutputs) {
        var value = RecipeRequirements.ENERGY.requirement(ZenRecipeSupport.id(id),
            new EnergyRequirement(input, inputPerTick, outputPerTick, output, voidExcessOutputs));
        return new ZenRequirement(value, null, value);
    }

    @ZenMethod
    public static ZenRequirement lifeEssence(String id, int input, int inputPerTick, int outputPerTick, int output) {
        return new ZenRequirement(BloodMagicRequirements.lifeEssence(ZenRecipeSupport.id(id), input, inputPerTick, outputPerTick, output));
    }

    @ZenMethod
    public static ZenRequirement starlight(String id, int input, int inputPerTick, int outputPerTick, int output) {
        return new ZenRequirement(AstralRequirements.starlight(ZenRecipeSupport.id(id), input, inputPerTick, outputPerTick, output));
    }

    @ZenMethod
    public static ZenRequirement constellation(String id, String name) {
        return new ZenRequirement(AstralRequirements.constellation(ZenRecipeSupport.id(id), name));
    }

    @ZenMethod
    public static ZenRequirement starlightFocus(String id, String name) {
        return new ZenRequirement(AstralRequirements.starlightFocus(ZenRecipeSupport.id(id), name));
    }

    @ZenMethod
    public static ZenRequirement demonWillInput(String id, String type, double amount, double minimumRemaining) {
        return new ZenRequirement(BloodMagicRequirements.demonWillInput(ZenRecipeSupport.id(id),
            BloodMagicRequirements.WillType.parse(type), amount, minimumRemaining));
    }

    @ZenMethod
    public static ZenRequirement demonWillOutput(String id, String type, double amount, double maximumAfter) {
        return new ZenRequirement(BloodMagicRequirements.demonWillOutput(ZenRecipeSupport.id(id),
            BloodMagicRequirements.WillType.parse(type), amount, maximumAfter));
    }

    @ZenMethod
    public ZenRequirement withPreview(ZenResource actual, ZenResource icon) {
        return new ZenRequirement(value.withPreview(actual.key(), icon.key()));
    }

    @ZenMethod
    public ZenRequirement withPreviewNBT(ZenResource actual, IData nbt) {
        if (!(actual.key() instanceof AEItemKey item)) throw new IllegalArgumentException("Preview NBT requires an item");
        if (!(NBTConverter.from(nbt) instanceof NBTTagCompound tag)) throw new IllegalArgumentException("Expected compound preview NBT");
        return new ZenRequirement(value.withPreviewNBT(item, tag));
    }

    @ZenMethod
    public ZenRequirement withTooltip(ZenResource actual, String[] lines) {
        return new ZenRequirement(value.withTooltip(actual.key(), lines));
    }

    @ZenMethod
    public static ZenRequirement catalyst(String id, ZenResource input, double consumptionPercent,
                                          ZenSelectiveModifier[] modifiers) {
        return new ZenRequirement(CatalystRequirement.of(ZenRecipeSupport.id(id), input.stack(), consumptionPercent,
            ZenRecipeSupport.modifiers(modifiers)));
    }

    @ZenMethod
    public static ZenRequirement catalyst(String id, ZenResource input, double consumptionPercent,
                                          ZenSelectiveModifier[] modifiers, String[] tooltips) {
        return new ZenRequirement(CatalystRequirement.of(ZenRecipeSupport.id(id), input.stack(), consumptionPercent,
            ZenRecipeSupport.modifiers(modifiers), tooltips));
    }

    @ZenMethod
    public static ZenRequirement catalystAlternatives(String id, ZenResource[] candidates, double consumptionPercent,
                                                      ZenSelectiveModifier[] modifiers, String[] tooltips) {
        return new ZenRequirement(RecipeRequirements.CATALYST.requirement(ZenRecipeSupport.id(id),
            new CatalystRequirement(ZenRecipeSupport.stacks(candidates), consumptionPercent, ZenRecipeSupport.modifiers(modifiers),
                List.of(tooltips))));
    }

    @ZenMethod
    public static ZenRequirement selective(String id, ZenRequirement[] candidates, ZenSelectiveModifier[] modifiers) {
        var value = RecipeRequirements.SELECTIVE.requirement(ZenRecipeSupport.id(id),
            new SelectiveRequirement(ZenRecipeSupport.requirements(candidates), ZenRecipeSupport.modifiers(modifiers)));
        return new ZenRequirement(value, null, null);
    }

    @ZenMethod
    public static ZenRequirement checkpoint(String id, int time, ZenRequirement child, boolean scaleWithProcess) {
        var value = RecipeRequirements.CHECKPOINT.requirement(ZenRecipeSupport.id(id),
            new CheckpointRequirement(time, child.value(), scaleWithProcess));
        return new ZenRequirement(value, null, null);
    }

    @ZenMethod
    public static ZenRequirement attributeAddition(String id, String attribute, String modifierId, double amount,
                                                   boolean applyAtStart, boolean removeAtEnd) {
        return attribute(id, attribute, modifierId, amount, "ADDITION", applyAtStart, removeAtEnd);
    }

    /**
     * Operation is the Java API name: ADDITION, MULTIPLY_BASE or MULTIPLY_TOTAL.
     */
    @ZenMethod
    public static ZenRequirement attribute(String id, String attribute, String modifierId, double amount, String operation,
                                           boolean applyAtStart, boolean removeAtEnd) {
        var value = RecipeRequirements.ATTRIBUTES.requirement(ZenRecipeSupport.id(id),
            new AttributeRequirement(ZenRecipeSupport.id(attribute),
                ZenRecipeSupport.numericModifier(modifierId, amount, operation), applyAtStart, removeAtEnd));
        return new ZenRequirement(value, null, null);
    }

    /**
     * Combines resource declarations; names and matchers are captured before the recipe is constructed.
     */
    @ZenMethod
    public static ZenRequirement combineResources(String id, ZenRequirement[] requirements) {
        var inputs = new ObjectArrayList<GenericStack>(6);
        var ticksIn = new ObjectArrayList<GenericStack>(6);
        var ticksOut = new ObjectArrayList<GenericStack>(6);
        var outputs = new ObjectArrayList<GenericStack>(6);
        var fuzzy = new ObjectArrayList<FuzzyInputGroup>();
        var dynamic = new ObjectArrayList<DynamicInputGroup>();
        for (var requirement : requirements) {
            var base = requirement.resource().payload();
            if (!base.chance().equals(ResourceChance.ALWAYS) || base.randomOutputs() != null || base.voidExcessOutputs()
                || base.inputAllocation() != InputAllocation.SPLITTABLE) {
                throw new IllegalArgumentException("Combine before applying chance, random outputs, voiding or source allocation");
            }
            inputs.addAll(base.inputs());
            ticksIn.addAll(base.inputsPerTick());
            ticksOut.addAll(base.outputsPerTick());
            outputs.addAll(base.outputs());
            fuzzy.addAll(base.fuzzyInputs());
            dynamic.addAll(base.dynamicInputs());
        }
        var combined = RecipeRequirements.RESOURCES.requirement(ZenRecipeSupport.id(id),
            new ResourceRequirement(inputs, ticksIn, ticksOut, outputs, false, ResourceChance.ALWAYS, null, fuzzy, dynamic));
        for (var requirement : requirements) combined = combined.withPreviewsFrom(requirement.value);
        return new ZenRequirement(combined);
    }

    private static ZenResource[] resources(List<GenericStack> stacks) {
        var result = new ZenResource[stacks.size()];
        for (int i = 0; i < result.length; i++) {
            var stack = stacks.get(i);
            result[i] = new ZenResource(stack.what(), stack.amount());
        }
        return result;
    }

    /**
     * Each positive-weight entry may be picked once per output loop; repeated keys remain distinct entries.
     */
    @ZenMethod
    public ZenRequirement randomOutputs(ZenResource[] candidates, int[] weights, int pickCount) {
        if (candidates.length != weights.length)
            throw new IllegalArgumentException("Random output weights must match candidates");
        var entries = new ObjectArrayList<WeightedSampling.Weighted<GenericStack>>(candidates.length);
        for (int i = 0; i < candidates.length; i++)
            entries.add(new WeightedSampling.Weighted<>(candidates[i].stack(), weights[i]));
        var base = resource().payload();
        return new ZenRequirement(resource().redeclare(new ResourceRequirement(base.inputs(), base.inputsPerTick(), base.outputsPerTick(), base.outputs(),
            base.voidExcessOutputs(), base.chance(), new RandomOutputPool(entries, pickCount),
            base.fuzzyInputs(), base.dynamicInputs(), base.inputAllocation())));
    }

    @ZenMethod
    public ZenRequirement chance(double percent, @Nullable String attribute) {
        var base = resource().payload();
        return new ZenRequirement(resource().redeclare(new ResourceRequirement(base.inputs(), base.inputsPerTick(), base.outputsPerTick(), base.outputs(),
            base.voidExcessOutputs(), new ResourceChance(percent, attribute == null ? null : ZenRecipeSupport.id(attribute)),
            base.randomOutputs(), base.fuzzyInputs(), base.dynamicInputs(), base.inputAllocation())));
    }

    @ZenMethod
    public ZenRequirement singleInputSource() {
        return withInputAllocation(InputAllocation.SINGLE_SOURCE);
    }

    @ZenMethod
    public ZenRequirement customInputAllocation(ZenInputAllocation allocation) {
        return withInputAllocation(allocation.value());
    }

    private ZenRequirement withInputAllocation(InputAllocation allocation) {
        if (resource != null) return new ZenRequirement(resource.redeclare(resource.payload().withInputAllocation(allocation)));
        if (energy != null) {
            var next = RecipeRequirements.ENERGY.requirement(value.id(), energy.payload().withInputAllocation(allocation));
            return new ZenRequirement(next, null, next);
        }
        throw new IllegalArgumentException("Input allocation requires a resource or energy requirement");
    }

    @ZenGetter("id")
    public String id() {
        return value.id().toString();
    }

    @ZenGetter("isResource")
    public boolean isResource() {
        return resource != null;
    }

    @ZenGetter("isEnergy")
    public boolean isEnergy() {
        return energy != null;
    }

    @ZenGetter("inputCount")
    public int inputCount() {
        var payload = resource().payload();
        return payload.inputs().size() + payload.fuzzyInputs().size() + payload.dynamicInputs().size();
    }

    @ZenMethod
    public ZenResource[] inputCandidates(int index) {
        var payload = resource().payload();
        Objects.checkIndex(index, inputCount());
        if (index < payload.inputs().size()) {
            var input = payload.inputs().get(index);
            return new ZenResource[]{new ZenResource(input.what(), input.amount())};
        }
        index -= payload.inputs().size();
        if (index < payload.fuzzyInputs().size()) {
            var group = payload.fuzzyInputs().get(index);
            var result = new ZenResource[group.candidates().size()];
            for (int i = 0; i < result.length; i++)
                result[i] = new ZenResource(group.candidates().get(i), group.amount());
            return result;
        }
        var group = payload.dynamicInputs().get(index - payload.fuzzyInputs().size());
        var result = new ZenResource[group.displayedCandidates().size()];
        for (int i = 0; i < result.length; i++)
            result[i] = new ZenResource(group.displayedCandidates().get(i), group.amount());
        return result;
    }

    @ZenGetter("outputCount")
    public int outputCount() {
        var payload = resource().payload();
        return payload.outputs().size() + (payload.randomOutputs() == null ? 0 : payload.randomOutputs().candidates().size());
    }

    @ZenMethod
    public ZenResource output(int index) {
        var payload = resource().payload();
        Objects.checkIndex(index, outputCount());
        var output = index < payload.outputs().size() ? payload.outputs().get(index)
            : Objects.requireNonNull(payload.randomOutputs()).candidates().get(index - payload.outputs().size()).value();
        return new ZenResource(output.what(), output.amount());
    }

    @ZenGetter("inputsPerTick")
    public ZenResource[] inputsPerTick() {
        return resources(resource().payload().inputsPerTick());
    }

    @ZenGetter("outputsPerTick")
    public ZenResource[] outputsPerTick() {
        return resources(resource().payload().outputsPerTick());
    }

    @ZenGetter("energyInput")
    public long energyInput() {
        return energy().payload().input();
    }

    @ZenGetter("energyInputPerTick")
    public long energyInputPerTick() {
        return energy().payload().inputPerTick();
    }

    @ZenGetter("energyOutputPerTick")
    public long energyOutputPerTick() {
        return energy().payload().outputPerTick();
    }

    @ZenGetter("energyOutput")
    public long energyOutput() {
        return energy().payload().output();
    }

    public RecipeRequirement<?> value() {
        return value;
    }

    public RecipeRequirement<ResourceRequirement> resource() {
        if (resource == null) throw new IllegalArgumentException("Expected a resource requirement");
        return resource;
    }

    public RecipeRequirement<EnergyRequirement> energy() {
        if (energy == null) throw new IllegalArgumentException("Expected an energy requirement");
        return energy;
    }
}
