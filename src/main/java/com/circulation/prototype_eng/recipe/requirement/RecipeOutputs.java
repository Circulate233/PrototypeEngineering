package com.circulation.prototype_eng.recipe.requirement;

import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.persistence.ResourceKeyNbt;
import com.circulation.prototype_eng.api.recipe.event.RecipeOutputEvent;
import com.circulation.prototype_eng.api.recipe.overlay.RecipeOverlays;
import com.circulation.prototype_eng.api.recipe.probability.ChanceMath;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.process.RequirementPath;
import com.circulation.prototype_eng.api.recipe.requirement.RandomResourceAmount;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.SelectiveRequirement;
import com.circulation.prototype_eng.api.recipe.selective.SelectiveState;
import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.recipe.RecipeEvents;
import com.circulation.prototype_eng.util.AEKeyLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.common.util.Constants;
import org.jetbrains.annotations.Nullable;

import java.util.BitSet;
import java.util.List;
import java.util.Set;

/**
 * Final products belong to a single execution, including END retries and reloads.
 */
public final class RecipeOutputs {
    private @Nullable Plan plan;

    private static <C> void collect(RecipeProcess process, RecipeRequirement<C> declaration, @Nullable RequirementPath parent,
                                    Set<String> paths, List<GenericStack> outputs, Set<GenericStack> voidable) {
        if (declaration.type() != RecipeRequirements.SELECTIVE && declaration.type() != RecipeRequirements.RESOURCES
            && declaration.type() != RecipeRequirements.RANDOM_AMOUNT) return;
        var path = declaration.path(parent);
        var overlays = process.components().get(RecipeOverlays.TYPE);
        var requirement = overlays == null ? declaration : overlays.resolve(declaration, path);
        if (requirement.type() == RecipeRequirements.SELECTIVE && requirement.payload() instanceof SelectiveRequirement selective) {
            var state = process.components().get(SelectiveState.TYPE);
            var choice = state == null ? null : state.selection(path);
            if (choice != null && choice.index() >= 0)
                collect(process, selective.candidates().get(choice.index()), path, paths, outputs, voidable);
            return;
        }
        if (requirement.type() == RecipeRequirements.RANDOM_AMOUNT && requirement.payload() instanceof RandomResourceAmount range && !range.input()) {
            paths.add(path.toString());
            long count = range.sample(process.random("amount:" + path), RecipeParallelism.effective(process));
            if (count > 0) outputs.add(new GenericStack(range.key(), count));
            return;
        }
        if (requirement.type() != RecipeRequirements.RESOURCES || !(requirement.payload() instanceof ResourceRequirement resource))
            return;
        paths.add(path.toString());
        if (resource.outputs().isEmpty() && resource.randomOutputs() == null) return;
        String salt = "resource:" + path + ":" + RecipeStage.END;
        int parallel = RecipeParallelism.effective(process);
        double chance = resource.chance().effective(process);
        long times = chance == 100 ? parallel : ChanceMath.sampleTimes(process.random(salt), parallel, chance, process.probabilityTuning());
        var amounts = ResourceRequirementSystem.scaled(resource.outputs(), times);
        if (resource.randomOutputs() != null && resource.randomOutputs().hasOutputs())
            ResourceRequirementSystem.randomOutputs(process, resource.randomOutputs(), salt, times, amounts);
        for (var entry : amounts.object2LongEntrySet()) {
            var value = new GenericStack(entry.getKey(), entry.getLongValue());
            outputs.add(value);
            if (resource.voidExcessOutputs()) voidable.add(value);
        }
    }

    public boolean owns(RequirementPath path) {
        return plan != null && plan.paths.contains(path.toString());
    }

    public List<GenericStack> inputs() {
        return plan == null ? List.of() : plan.inputs;
    }

    public List<GenericStack> outputs() {
        return plan == null ? List.of() : plan.stacks;
    }

    public void discard() {
        plan = null;
    }

    public void prepareStart(RecipeProcess process) {
        var paths = new ObjectOpenHashSet<String>(1);
        var outputs = new ObjectArrayList<GenericStack>();
        var voidable = new ReferenceOpenHashSet<GenericStack>(1);
        for (var root : process.orderedRequirements())
            collect(process, root, null, paths, outputs, voidable);
        var callbacks = process.recipe().resultEvents();
        boolean publish = !callbacks.isEmpty() || RecipeEvents.handles(process, RecipeOutputEvent.class);
        if (paths.isEmpty() && !publish) return;
        var inputs = process.heldInputs();
        if (publish) {
            boolean worker = RecipeOwnerCalls.onWorker();
            for (int i = 0, size = callbacks.size(); i < size; ) {
                int start = i;
                while (worker && i < size && callbacks.get(i).thread() == CallbackThread.OWNER) i++;
                if (i > start) {
                    int end = i;
                    RecipeOwnerCalls.run(() -> {
                        for (int j = start; j < end; j++) callbacks.get(j).prepare(process, inputs, outputs);
                    });
                }
                if (i < size) callbacks.get(i++).prepare(process, inputs, outputs);
            }
            RecipeEvents.output(new RecipeOutputEvent(process, inputs, outputs));
        }
        ResourceRequirement.validateStacks(outputs);
        var policy = new BitSet(outputs.size());
        for (int i = 0; i < outputs.size(); i++) if (voidable.contains(outputs.get(i))) policy.set(i);
        plan = new Plan(paths, inputs, List.copyOf(outputs), policy);
    }

    public RequirementTransaction deliver(RecipeProcess process) {
        if (plan == null || plan.stacks.isEmpty()) return RequirementTransaction.SUCCESS;
        var tokens = new ObjectArrayList<ResourceReservation>();
        var hatches = process.hatches().resources();
        String id = process.recipe().id().toString();
        try {
            var amount = new AEKeyLinkedOpenHashMap(1);
            for (int index = 0; index < plan.stacks.size(); index++) {
                var stack = plan.stacks.get(index);
                amount.clear();
                amount.addTo(stack.what(), stack.amount());
                var result = ResourceRequirementSystem.reserve(hatches, amount, false, true, plan.voidable.get(index), id, tokens);
                if (result != ProcessResult.SUCCESS) return new ReservedRequirement(result, tokens);
            }
            return new ReservedRequirement(ProcessResult.SUCCESS, tokens);
        } catch (RuntimeException | Error failure) {
            ReservedRequirement.rollbackAfterFailure(tokens, failure);
            throw failure;
        }
    }

    public void write(NBTTagCompound parent, ResourceKeyNbt codec) {
        if (plan == null) return;
        var tag = new NBTTagCompound();
        var paths = new NBTTagList();
        for (var path : plan.paths) paths.appendTag(new NBTTagString(path));
        tag.setTag("Paths", paths);
        var entries = codec.writeStacks(plan.stacks);
        for (int i = plan.voidable.nextSetBit(0); i >= 0; i = plan.voidable.nextSetBit(i + 1))
            entries.getCompoundTagAt(i).setBoolean("VoidExcess", true);
        tag.setTag("Stacks", entries);
        tag.setTag("Inputs", codec.writeStacks(plan.inputs));
        parent.setTag("FinalOutputs", tag);
    }

    public void read(NBTTagCompound parent, ResourceKeyNbt codec) {
        if (!parent.hasKey("FinalOutputs")) return;
        var tag = parent.getCompoundTag("FinalOutputs");
        var paths = new ObjectOpenHashSet<String>(1);
        var encoded = tag.getTagList("Paths", Constants.NBT.TAG_STRING);
        for (int i = 0; i < encoded.tagCount(); i++) paths.add(encoded.getStringTagAt(i));
        if (!tag.hasKey("Stacks", Constants.NBT.TAG_LIST) || !tag.hasKey("Paths", Constants.NBT.TAG_LIST))
            throw new IllegalArgumentException("Incomplete final output plan");
        var entries = tag.getTagList("Stacks", Constants.NBT.TAG_COMPOUND);
        var stacks = codec.readStacks(entries);
        ResourceRequirement.validateStacks(stacks);
        var policy = new BitSet(stacks.size());
        for (int i = 0; i < entries.tagCount(); i++)
            if (entries.getCompoundTagAt(i).getBoolean("VoidExcess")) policy.set(i);
        plan = new Plan(paths, List.copyOf(codec.readStacks(tag.getTagList("Inputs", Constants.NBT.TAG_COMPOUND))), List.copyOf(stacks), policy);
    }

    private record Plan(Set<String> paths, List<GenericStack> inputs, List<GenericStack> stacks, BitSet voidable) {
    }
}
