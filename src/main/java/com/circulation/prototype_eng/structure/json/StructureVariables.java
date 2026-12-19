package com.circulation.prototype_eng.structure.json;

import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.storage.HatchTier;
import com.circulation.prototype_eng.api.structure.StructurePredicate;
import com.circulation.prototype_eng.api.structure.StructurePredicates;
import com.circulation.prototype_eng.api.structure.json.StructureBlockResolver;
import com.circulation.prototype_eng.api.structure.json.StructureJsonParameters;
import com.circulation.prototype_eng.api.structure.json.StructurePredicateRegistry;
import com.circulation.prototype_eng.resource.BinaryDocuments;
import com.circulation.prototype_eng.structure.json.StructureJsonLoader.Alternative;
import com.circulation.prototype_eng.structure.json.StructureJsonLoader.Option;
import com.circulation.prototype_eng.structure.json.StructureJsonLoader.Reference;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.block.Block;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class StructureVariables {
    private final Map<ResourceLocation, Definition> definitions = new LinkedHashMap<>();

    static StructureJsonParameters document(String source, InputStream input) throws IOException {
        return source.endsWith(".bin")
            ? StructureJsonParameters.fromDocument(source, BinaryDocuments.read(source, input))
            : StructureJsonParameters.read(source, new InputStreamReader(input, StandardCharsets.UTF_8));
    }

    void read(String source, InputStream input) throws IOException {
        add(document(source, input));
    }

    void add(StructureJsonParameters root) {
        for (var entry : root.json().entrySet()) {
            var id = root.memberId(entry.getKey());
            var values = root.array(entry.getKey());
            if (values.isEmpty()) throw root.at(entry.getKey()).error("Expected at least one block choice");
            var choices = new ObjectArrayList<Choice>(values.size());
            for (int i = 0; i < values.size(); i++) {
                var value = values.get(i);
                if (value.isString()) {
                    choices.add(new Literal(value.id(), value));
                } else if (value.has("ref")) {
                    value.fields("ref");
                    choices.add(StructureJsonLoader.reference(value));
                } else if (value.has("id")) {
                    value.fields("id", "params");
                    var identifier = value.at("id");
                    choices.add(new Factory(identifier.id(), identifier, value.parameters("params")));
                } else {
                    choices.add(StructureJsonLoader.option(value, true));
                }
            }
            var prior = definitions.putIfAbsent(id, new Definition(root.source(), choices));
            if (prior != null) throw root.at(entry.getKey()).error("Duplicate structure variable " + id
                + " first declared in " + prior.source);
        }
    }

    void overrideWith(StructureVariables overrides) {
        definitions.putAll(overrides.definitions);
    }

    sealed interface Choice permits Alternative, Factory {}
    record Literal(ResourceLocation id, @Nullable StructureJsonParameters location) implements Alternative {}
    private record Factory(ResourceLocation id, StructureJsonParameters identifier, StructureJsonParameters params) implements Choice {}
    private record Definition(String source, List<Choice> choices) {}
    record Binding(StructurePredicate predicate, boolean reusable) {}

    private static final class Builtins {
        static final Map<ResourceLocation, Definition> HATCHES = new HashMap<>();

        static {
            tiered("input", "me_input_assembly");
            tiered("output", "me_output_assembly");
            tiered("mixed", "me_interface");
            tiered("energy_input", null);
            tiered("energy_output", null);
            tiered("energy_mixed", null);
        }

        private static void tiered(String prefix, @Nullable String assembly) {
            var choices = new ObjectArrayList<Choice>(HatchTier.VALUES.length + 1);
            for (var tier : HatchTier.VALUES)
                choices.add(new Literal(new ResourceLocation(Tags.MOD_ID, prefix + "_hatch_" + tier.level()), null));
            if (assembly != null) choices.add(new Literal(new ResourceLocation(Tags.MOD_ID, assembly), null));
            HATCHES.put(new ResourceLocation(Tags.MOD_ID, prefix + "_hatches"), new Definition(Tags.MOD_ID, choices));
        }
    }

    private Definition lookup(Reference ref) {
        var definition = definitions.get(ref.id());
        if (definition == null) definition = Builtins.HATCHES.get(ref.id());
        if (definition == null) throw ref.location().error("Unknown structure variable: " + ref.id());
        return definition;
    }

    private record Frame(ResourceLocation id, Iterator<Choice> choices) {}

    Bindings bind(StructurePredicateRegistry factories, StructureBlockResolver blocks) {
        if (!definitions.isEmpty()) {
            var complete = new HashSet<ResourceLocation>();
            var path = new LinkedHashSet<ResourceLocation>();
            var stack = new ArrayDeque<Frame>();
            for (var entry : definitions.entrySet()) {
                if (complete.contains(entry.getKey())) continue;
                path.add(entry.getKey());
                stack.push(new Frame(entry.getKey(), entry.getValue().choices.iterator()));
                while (!stack.isEmpty()) {
                    var frame = stack.peek();
                    if (!frame.choices.hasNext()) {
                        complete.add(frame.id);
                        path.remove(stack.pop().id);
                    } else if (frame.choices.next() instanceof Reference ref && !complete.contains(ref.id())) {
                        if (!path.add(ref.id())) throw ref.location().error("Structure variable cycle: " + path + " -> " + ref.id());
                        stack.push(new Frame(ref.id(), lookup(ref).choices.iterator()));
                    }
                }
            }
        }
        return new Bindings(this, factories, blocks);
    }

    static final class Bindings {
        private final StructureVariables variables;
        private final Map<List<StructurePredicate>, Binding> alternatives = new HashMap<>();
        private final Map<List<Alternative>, Binding> palette = new IdentityHashMap<>();
        private final StructurePredicateRegistry factories;
        private final StructureBlockResolver blocks;
        private final Map<ResourceLocation, Binding> shared = new HashMap<>();
        private final Map<Choice, StructurePredicate> resolved = new IdentityHashMap<>();

        Bindings(StructureVariables variables, StructurePredicateRegistry factories, StructureBlockResolver blocks) {
            this.variables = variables;
            this.factories = factories;
            this.blocks = blocks;
        }

        Binding material(List<Alternative> options, int index, boolean compiled) {
            if (options.size() == 1 && options.getFirst() instanceof Reference ref) return get(ref);
            if (compiled) {
                var cached = palette.get(options);
                if (cached != null) return cached;
            }
            var choices = new ObjectArrayList<StructurePredicate>(options.size());
            List<Literal> literals = null;
            boolean reusable = true;
            for (int i = 0; i < options.size(); i++) {
                var option = options.get(i);
                if (option instanceof Literal literal) {
                    if (literals == null) literals = new ObjectArrayList<>();
                    literals.add(literal);
                    continue;
                }
                if (literals != null) flush(literals, choices, null, index);
                if (option instanceof Reference ref) {
                    var binding = get(ref);
                    reusable &= binding.reusable;
                    choices.add(binding.predicate);
                } else choices.add(StructureJsonLoader.resolveOption((Option) option, blocks, index));
            }
            if (literals != null) flush(literals, choices, null, index);
            if (!reusable) return new Binding(StructurePredicates.orderedAny(choices), false);
            var binding = alternatives.computeIfAbsent(choices, values -> new Binding(
                values.size() == 1 ? values.getFirst() : StructurePredicates.orderedAny(values), true));
            if (compiled) palette.put(options, binding);
            return binding;
        }

        private Binding get(Reference reference) {
            var cached = shared.get(reference.id());
            if (cached != null) return cached;
            var choices = new ObjectArrayList<StructurePredicate>();
            var literals = new ObjectArrayList<Literal>();
            var pending = new ArrayDeque<Iterator<Choice>>();
            var expanded = new HashSet<ResourceLocation>();
            pending.push(variables.lookup(reference).choices.iterator());
            boolean reusable = true;
            while (!pending.isEmpty()) {
                var iterator = pending.peek();
                if (!iterator.hasNext()) {
                    pending.pop();
                    continue;
                }
                var choice = iterator.next();
                if (choice instanceof Reference ref) {
                    if (expanded.add(ref.id())) pending.push(variables.lookup(ref).choices.iterator());
                } else if (choice instanceof Literal literal) {
                    literals.add(literal);
                } else {
                    flush(literals, choices, reference, 0);
                    if (choice instanceof Factory(var id, var identifier, var params) && !factories.reusable(id)) {
                        reusable = false;
                        choices.add(factories.create(identifier, params, blocks));
                    } else choices.add(resolved.computeIfAbsent(choice, this::resolve));
                }
            }
            flush(literals, choices, reference, 0);
            var result = new Binding(choices.size() == 1 ? choices.getFirst() : StructurePredicates.orderedAny(choices), reusable);
            if (reusable) shared.put(reference.id(), result);
            return result;
        }

        private StructurePredicate resolve(Choice choice) {
            if (choice instanceof Option option) return StructureJsonLoader.resolveOption(option, blocks, 0);
            var factory = (Factory) choice;
            return factories.create(factory.identifier, factory.params, blocks);
        }

        private void flush(List<Literal> literals, List<StructurePredicate> choices, @Nullable Reference reference, int index) {
            if (literals.isEmpty()) return;
            if (blocks instanceof ForgeStructureBlocks forge) {
                var accepted = new ObjectArrayList<Block>(literals.size());
                for (var literal : literals) {
                    try {
                        accepted.add(forge.nativeBlock(literal.id));
                    } catch (RuntimeException failure) {
                        report(literal, reference, index, failure);
                        accepted.add(forge.nativeBlock(StructureBlockFallback.BEDROCK));
                    }
                }
                choices.add(forge.membership(accepted));
            } else {
                for (var literal : literals) {
                    try {
                        choices.add(blocks.block(literal.id));
                    } catch (RuntimeException failure) {
                        report(literal, reference, index, failure);
                        choices.add(blocks.block(StructureBlockFallback.BEDROCK));
                    }
                }
            }
            literals.clear();
        }

        private static void report(Literal literal, @Nullable Reference reference, int index, RuntimeException failure) {
            StructureBlockFallback.report(literal.location == null ? Objects.requireNonNull(reference).location() : literal.location.atPatternIndex(index), literal.id, failure);
        }
    }
}
