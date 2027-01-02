package com.circulation.prototype_eng.structure.json;

import ae2.api.orientation.BlockOrientation;
import com.circulation.prototype_eng.api.resource.ModResources;
import com.circulation.prototype_eng.api.structure.MachineStructure;
import com.circulation.prototype_eng.api.structure.StructureCatalog;
import com.circulation.prototype_eng.api.structure.StructureDefinition;
import com.circulation.prototype_eng.api.structure.StructureDefinitions;
import com.circulation.prototype_eng.api.structure.StructureDisplay;
import com.circulation.prototype_eng.api.structure.StructurePattern;
import com.circulation.prototype_eng.api.structure.StructurePredicate;
import com.circulation.prototype_eng.api.structure.StructurePredicates;
import com.circulation.prototype_eng.api.structure.json.StructureBlockResolver;
import com.circulation.prototype_eng.api.structure.json.StructureJsonException;
import com.circulation.prototype_eng.api.structure.json.StructureJsonParameters;
import com.circulation.prototype_eng.api.structure.json.StructurePredicateRegistry;
import com.circulation.prototype_eng.api.structure.json.StructureResolution;
import com.circulation.prototype_eng.resource.BinaryDocuments;
import com.circulation.prototype_eng.resource.StructureCompiler;
import com.circulation.prototype_eng.structure.SliceStructure;
import com.circulation.prototype_eng.structure.TemplateStructure;
import com.circulation.prototype_eng.structure.json.StructureVariables.Literal;
import com.circulation.prototype_eng.util.BlockPos2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTException;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class StructureJsonLoader {
    private final List<Data> definitions;
    private final StructureVariables variables;

    private StructureJsonLoader(List<Data> definitions, StructureVariables variables) {
        this.definitions = definitions;
        this.variables = variables;
    }

    public static StructureJsonLoader empty() {
        return new StructureJsonLoader(List.of(), new StructureVariables());
    }

    public static StructureJsonLoader readDirectory(Path directory) {
        var definitions = new Object2ObjectLinkedOpenHashMap<ResourceLocation, Data>();
        var variables = new StructureVariables();
        readFiles(directory.resolveSibling(StructureCompiler.VARIABLES), variables::read);
        readFiles(directory, (source, input) -> addData(definitions, readDefinition(source, input)));
        return new StructureJsonLoader(new ObjectArrayList<>(definitions.values()), variables);
    }

    @FunctionalInterface
    private interface SourceReader {
        void read(String source, InputStream input) throws IOException;
    }

    private static void readFiles(Path directory, SourceReader reader) {
        if (Files.notExists(directory)) return;
        if (!Files.isDirectory(directory))
            throw new StructureJsonException(directory.toString(), "$", "Structure root is not an accessible directory");
        try {
            var files = new ObjectArrayList<String>();
            Files.walkFileTree(directory, new SimpleFileVisitor<>() {
                @Override
                public @NotNull FileVisitResult visitFile(@NotNull Path file, @NotNull BasicFileAttributes attributes) {
                    if ((attributes.isRegularFile() || attributes.isSymbolicLink() && Files.isRegularFile(file))
                        && BinaryDocuments.supported(file.getFileName().toString()))
                        files.add(directory.relativize(file).toString().replace('\\', '/'));
                    return FileVisitResult.CONTINUE;
                }
            });
            files.sort(Comparator.naturalOrder());
            for (int index8 = 0; index8 < files.size(); index8++) {
                String source = files.get(index8);
                if (source.endsWith(".bin") && Files.exists(directory.resolve(BinaryDocuments.stem(source) + ".json"))) continue;
                try (var input = Files.newInputStream(directory.resolve(source))) {
                    reader.read(source, input);
                } catch (IOException failure) {
                    throw new StructureJsonException(source, "$", "Cannot read structure file", failure);
                }
            }
        } catch (IOException failure) {
            throw new StructureJsonException(directory.toString(), "$", "Cannot enumerate structure directory", failure);
        }
    }

    public static StructureJsonLoader readSources(Map<String, String> sources) {
        return readSources(sources, Map.of());
    }

    public static StructureJsonLoader readSources(Map<String, String> sources, Map<String, String> variableSources) {
        var variables = new StructureVariables();
        variableSources.forEach((source, json) -> variables.add(StructureJsonParameters.read(source, new StringReader(json))));
        var definitions = new Object2ObjectLinkedOpenHashMap<ResourceLocation, Data>(sources.size());
        var orderedSources = new ObjectArrayList<>(sources.keySet());
        orderedSources.sort(Comparator.naturalOrder());
        for (int index9 = 0; index9 < orderedSources.size(); index9++) {
            var source = orderedSources.get(index9);
            addData(definitions, data(StructureJsonParameters.read(source, new StringReader(sources.get(source)))));
        }
        return new StructureJsonLoader(new ObjectArrayList<>(definitions.values()), variables);
    }

    private static void addData(Object2ObjectLinkedOpenHashMap<ResourceLocation, Data> definitions, Data definition) {
        var prior = definitions.putIfAbsent(definition.id, definition);
        if (prior != null)
            throw definition.location.at("id").error("Duplicate structure ID " + definition.id + "; first declared in " + prior.location.source());
    }

    private static Data data(StructureJsonParameters root) {
        root.fields("id", "translationKey", "type", "offset", "hideWorldBlocks", "pattern", "validators", "children", "minCount", "maxCount", "sliceOffset");
        var id = root.id("id");
        String type = root.string("type");
        if (!type.equals("template") && !type.equals("slice"))
            throw root.at("type").error("Expected template or slice");
        int min = 0, max = 0;
        BlockPos sliceOffset = BlockPos.ORIGIN;
        if (type.equals("slice")) {
            min = root.at("minCount").integer();
            max = root.at("maxCount").integer();
            if (min < 0) throw root.at("minCount").error("Slice minimum must be nonnegative");
            if (max < min) throw root.at("maxCount").error("Slice maximum must be at least the minimum");
            sliceOffset = root.position("sliceOffset", new BlockPos(0, 1, 0));
        } else {

            var elements4 = List.of("minCount", "maxCount", "sliceOffset");
            for (int index4 = 0; index4 < elements4.size(); index4++) {
                String field = elements4.get(index4);
                if (root.has(field)) throw root.at(field).error("Slice field is not valid for a template");
            }

        }
        var elements = new ObjectArrayList<Cell>();
        var positions = new ObjectLinkedOpenHashSet<BlockPos>();

        var elements7 = root.array("pattern");
        for (int index7 = 0; index7 < elements7.size(); index7++) {
            var entry = elements7.get(index7);
            var cell = cell(entry);
            if (!positions.add(cell.position))
                throw entry.at("pos").error("Duplicate pattern coordinate " + cell.position);
            elements.add(cell);
        }

        var children = new ObjectArrayList<ChildReference>();
        if (root.has("children")) {
            for (var child : root.array("children")) {
                if (child.isString()) {
                    children.add(new ChildReference(child.id(), false, child));
                } else {
                    child.fields("id", "optional");
                    var identifier = child.at("id");
                    children.add(new ChildReference(identifier.id(), child.bool("optional", false), identifier));
                }
            }
        }
        return new Data(id, root.has("translationKey") ? root.nonBlank("translationKey") : null, type,
            root.position("offset", BlockPos.ORIGIN), root.bool("hideWorldBlocks", false), elements,
            specs(root, "validators"), children, min, max, sliceOffset, root);
    }

    private static Cell cell(StructureJsonParameters entry) {
        entry.fields("pos", "ref", "blockId", "meta", "nbt", "properties", "alternatives", "predicates", "display");
        var position = entry.at("pos").position();
        if (!BlockPos2ObjectMap.canPackY(position.getY()))
            throw entry.at("pos").at("y").error("Template Y is outside the packed BlockPos range: " + position.getY());
        var options = new ObjectArrayList<Alternative>();
        if (entry.has("blockId")) options.add(option(entry, false));
        else if (entry.has("meta") || entry.has("nbt") || entry.has("properties"))
            throw entry.error("meta/nbt/properties require blockId");
        if (entry.has("ref")) {
            if (entry.has("blockId")) throw entry.at("ref").error("ref and blockId are mutually exclusive");
            options.add(reference(entry));
        }
        if (entry.has("alternatives")) {
            var entries = entry.array("alternatives");
            for (int i = 0; i < entries.size(); i++) {
                var alternative = entries.get(i);
                if (alternative.isString()) {
                    options.add(new Literal(alternative.id(), alternative));
                } else if (alternative.has("ref")) {
                    alternative.fields("ref");
                    options.add(reference(alternative));
                } else options.add(option(alternative, true));
            }
        }
        var predicates = specs(entry, "predicates");
        if (options.isEmpty() && predicates.isEmpty())
            throw entry.error("Pattern cell needs a block option or predicate");
        Display display = null;
        if (entry.has("display")) {
            var spec = entry.at("display");
            spec.fields("key", "blocks", "blockIdRegex", "tileNbt");
            var blocks = new ObjectArrayList<Option>();
            if (spec.has("blocks")) {
                var elements1 = spec.array("blocks");
                for (int index = 0; index < elements1.size(); index++) {
                    var block = elements1.get(index);
                    if (block.isString()) {
                        blocks.add(new Option(block.id(), 0, Map.of(), Map.of(), block));
                    } else blocks.add(option(block, true));
                }
            }
            var regex = new ObjectArrayList<StructureJsonParameters>();
            if (spec.has("blockIdRegex")) {
                var elements6 = spec.array("blockIdRegex");
                for (int index6 = 0; index6 < elements6.size(); index6++) {
                    var expression = elements6.get(index6);
                    if (expression.string().isBlank()) throw expression.error("Empty display regex");
                    regex.add(expression);
                }
            }
            if (blocks.isEmpty() && regex.isEmpty()) throw spec.error("Display needs blocks or blockIdRegex");
            display = new Display(spec.has("key") ? spec.nonBlank("key") : null, blocks, regex,
                spec.has("tileNbt") ? spec.nonBlank("tileNbt") : null, spec);
        }
        return new Cell(position, options, predicates, display);
    }

    static Reference reference(StructureJsonParameters entry) {
        var ref = entry.at("ref");
        return new Reference(ref.id(), ref);
    }

    static Option option(StructureJsonParameters entry, boolean checkFields) {
        if (checkFields) entry.fields("blockId", "meta", "nbt", "properties");
        var id = entry.at("blockId");
        return new Option(id.id(), entry.meta(), entry.stringMap("nbt"), entry.stringMap("properties"), id);
    }

    private static List<Spec> specs(StructureJsonParameters parent, String field) {
        var specs = new ObjectArrayList<Spec>();
        if (parent.has(field)) {
            var elements5 = parent.array(field);
            for (int index5 = 0; index5 < elements5.size(); index5++) {
                var entry = elements5.get(index5);
                entry.fields("id", "params");
                entry.id("id");
                specs.add(new Spec(entry.at("id"), entry.parameters("params")));
            }
        }
        return specs;
    }

    static StructurePredicate resolveOption(Option option, StructureBlockResolver blocks, int index) {
        try {
            return blocks.resolveState(option.id, option.meta, option.nbt, option.properties);
        } catch (RuntimeException failure) {
            StructureBlockFallback.report(option.location.atPatternIndex(index), option.id, failure);
            return blocks.resolveState(StructureBlockFallback.BEDROCK, 0, Map.of(), Map.of());
        }
    }

    private static StructureDefinition build(Data data, StructureVariables.Bindings variables, List<MachineStructure> children,
                                             StructurePredicateRegistry factories, StructureBlockResolver blocks,
                                             Map<List<StructurePredicate>, StructurePredicate> composites,
                                             Map<Spec, StructurePredicate> predicates) {
        var pattern = new BlockPos2ObjectMap<StructurePredicate>(data.pattern.size());
        var displays = new BlockPos2ObjectMap<StructureDisplay>(data.pattern.size());
        boolean compiled = data.location.source().endsWith(".bin");
        for (int cellIndex = 0; cellIndex < data.pattern.size(); cellIndex++) {
            var cell = data.pattern.get(cellIndex);
            var material = cell.options.isEmpty() ? null : variables.material(cell.options, cellIndex, compiled);
            if (material != null && cell.predicates.isEmpty()) {
                pattern.put(cell.position, material.predicate());
            } else {
                var parts = new ObjectArrayList<StructurePredicate>(cell.predicates.size() + 1);
                boolean reusable = material == null || material.reusable();
                if (material != null) parts.add(material.predicate());
                for (var spec : cell.predicates) {
                    boolean share = factories.reusable(spec.identifier.id());
                    reusable &= share;
                    var predicate = share ? predicates.get(spec) : null;
                    if (predicate == null) {
                        predicate = factories.create(spec.identifier.atPatternIndex(cellIndex), spec.parameters.atPatternIndex(cellIndex), blocks);
                        if (share) predicates.put(spec, predicate);
                    }
                    parts.add(predicate);
                }
                pattern.put(cell.position, reusable
                    ? composites.computeIfAbsent(parts, StructurePredicates::all) : StructurePredicates.all(parts));
            }
            if (cell.display != null) {
                String defaultKey = cell.display.key == null
                    ? data.id + "@" + cell.position.getX() + "," + cell.position.getY() + "," + cell.position.getZ() : cell.display.key;
                displays.put(cell.position, display(cell.display, defaultKey, blocks));
            }
        }
        var validators = new ObjectArrayList<StructurePredicate>();
        for (int index12 = 0; index12 < data.validators.size(); index12++) {
            var spec = data.validators.get(index12);
            validators.add(factories.create(spec.identifier, spec.parameters, blocks));
        }
        var orientation = BlockOrientation.get(EnumFacing.NORTH, EnumFacing.UP);
        MachineStructure shape = data.type.equals("template")
            ? TemplateStructure.create(data.id, orientation, data.offset, data.hide, new StructurePattern(pattern), validators, children)
            : SliceStructure.create(data.id, orientation, data.offset, data.hide, new StructurePattern(pattern), data.min, data.max, data.sliceOffset, validators, children);
        return new StructureDefinition(shape, data.translationKey, displays);
    }

    private static StructureDisplay display(Display data, String defaultKey, StructureBlockResolver blocks) {
        var choices = new ObjectLinkedOpenHashSet<StructureDisplay.BlockOption>(data.blocks.size());
        boolean replaced = false;
        for (int index15 = 0; index15 < data.blocks.size(); index15++) {
            var option = data.blocks.get(index15);
            try {
                choices.add(blocks.displayState(option.id, option.meta, option.nbt, option.properties));
            } catch (RuntimeException failure) {
                StructureBlockFallback.report(option.location, option.id, failure);
                choices.add(blocks.displayState(StructureBlockFallback.BEDROCK, 0, Map.of(), Map.of()));
                replaced = true;
            }
        }
        for (int index14 = 0; index14 < data.regex.size(); index14++) {
            var regex = data.regex.get(index14);
            try {
                choices.addAll(blocks.displayRegex(regex.string()));
            } catch (RuntimeException failure) {
                throw regex.error("Cannot resolve display regex", failure);
            }
        }
        if (choices.isEmpty()) throw data.location.error("Display has no registered block choices");
        if (data.tileNbt != null) {
            try {
                JsonToNBT.getTagFromJson(data.tileNbt);
            } catch (NBTException failure) {
                throw data.location.at("tileNbt").error("Invalid preview tile SNBT", failure);
            }
        }
        return new StructureDisplay(data.key == null ? defaultKey : data.key, new ObjectArrayList<>(choices), replaced ? null : data.tileNbt);
    }

    public StructureJsonLoader withResources(ModResources resources) {
        var combined = new Object2ObjectLinkedOpenHashMap<ResourceLocation, Data>();
        var merged = new StructureVariables();
        resources.visitStreams((source, location, input) -> {
            if (location.getPath().startsWith(ModResources.ROOT + StructureCompiler.VARIABLES + "/"))
                merged.read(source, input);
            else addData(combined, readDefinition(source, input));
        }, StructureCompiler.VARIABLES, "structures");
        merged.overrideWith(variables);
        for (int i = 0; i < definitions.size(); i++) {
            var definition = definitions.get(i);
            combined.put(definition.id, definition);
        }
        return new StructureJsonLoader(new ObjectArrayList<>(combined.values()), merged);
    }

    public StructureCatalog resolve(StructureCatalog javaDefinitions, StructurePredicateRegistry factories, StructureBlockResolver blocks) {
        try (var _ = StructureResolution.open(blocks)) {
            return resolveCandidate(javaDefinitions, factories, blocks);
        }
    }

    private StructureCatalog resolveCandidate(StructureCatalog javaDefinitions, StructurePredicateRegistry factories, StructureBlockResolver blocks) {
        var bindings = variables.bind(factories, blocks);
        var composites = new HashMap<List<StructurePredicate>, StructurePredicate>();
        var predicates = new IdentityHashMap<Spec, StructurePredicate>();
        var pending = new Object2ObjectLinkedOpenHashMap<ResourceLocation, Data>(definitions.size());
        var resolved = new Object2ObjectLinkedOpenHashMap<>(javaDefinitions.definitions());
        for (int index13 = 0; index13 < definitions.size(); index13++) {
            var definition = definitions.get(index13);
            if (resolved.containsKey(definition.id))
                throw definition.location.at("id").error("JSON/Java structure ID conflict: " + definition.id);
            pending.put(definition.id, definition);
        }
        for (int index18 = 0; index18 < definitions.size(); index18++) {
            var definition = definitions.get(index18);
            if (resolved.containsKey(definition.id)) continue;
            var stack = new ObjectArrayList<Frame>();
            var visiting = new ObjectLinkedOpenHashSet<ResourceLocation>();
            stack.add(new Frame(definition));
            visiting.add(definition.id);
            while (!stack.isEmpty()) {
                var frame = stack.getLast();
                if (frame.nextChild < frame.data.children.size()) {
                    var reference = frame.data.children.get(frame.nextChild);
                    var child = resolved.get(reference.id);
                    if (child != null) {
                        var shape = child.shape();
                        frame.children.add(reference.optional ? StructureDefinitions.optional(shape) : shape);
                        frame.nextChild++;
                    } else {
                        var childData = pending.get(reference.id);
                        if (childData == null)
                            throw reference.location.error("Unknown child structure: " + reference.id);
                        if (!visiting.add(reference.id)) {
                            var cycle = new StringBuilder();
                            for (var visited : visiting) {
                                if (!cycle.isEmpty()) cycle.append(" -> ");
                                cycle.append(visited);
                            }
                            cycle.append(" -> ").append(reference.id);
                            throw reference.location.error("Structure reference cycle: " + cycle);
                        }
                        stack.add(new Frame(childData));
                    }
                } else {
                    resolved.put(frame.data.id, build(frame.data, bindings, frame.children, factories, blocks, composites, predicates));
                    visiting.remove(frame.data.id);
                    stack.removeLast();
                }
            }
        }
        var ordered = new ObjectArrayList<>(javaDefinitions.definitions().values());
        for (int index1 = 0; index1 < definitions.size(); index1++) {
            var definition = definitions.get(index1);
            ordered.add(resolved.get(definition.id));
        }
        return new StructureCatalog(ordered);
    }

    private static final int BINARY_MAGIC = StructureCompiler.MAGIC;

    private static Data readDefinition(String source, InputStream stream) throws IOException {
        if (!source.endsWith(".bin"))
            return data(StructureJsonParameters.read(source, new InputStreamReader(stream, StandardCharsets.UTF_8)));
        var input = new DataInputStream(new BufferedInputStream(stream));
        if (input.readInt() != BINARY_MAGIC) throw new IOException("Unsupported compiled structure version: " + source);
        var palette = data(StructureJsonParameters.fromDocument(source, BinaryDocuments.readEmbedded(input)));
        int count = input.readInt();
        if (count < 0) throw new IOException("Negative compiled structure cell count");
        var cells = new ObjectArrayList<Cell>();
        var seen = new BlockPos2ObjectMap<Boolean>();
        for (int i = 0; i < count; i++) {
            var position = new BlockPos(input.readInt(), input.readInt(), input.readInt());
            int index = input.readInt();
            if (!BlockPos2ObjectMap.canPackY(position.getY()) || index < 0 || index >= palette.pattern.size())
                throw new IOException("Invalid compiled structure coordinate or palette index: " + source);
            if (seen.put(position, Boolean.TRUE) != null) throw new IOException("Duplicate compiled structure coordinate: " + position);
            var entry = palette.pattern.get(index);
            cells.add(new Cell(position, entry.options, entry.predicates, entry.display));
        }
        if (input.read() != -1) throw new IOException("Trailing compiled structure data: " + source);
        return new Data(palette.id, palette.translationKey, palette.type, palette.offset, palette.hide, cells,
            palette.validators, palette.children, palette.min, palette.max, palette.sliceOffset, palette.location);
    }

    public static void compileDocument(String source, InputStream input, Path output) throws IOException {
        if (!source.endsWith(".bin")) {
            var root = StructureJsonParameters.read(source, new InputStreamReader(input, StandardCharsets.UTF_8));
            data(root);
            StructureCompiler.write(output, root.json());
            return;
        }
        Files.createDirectories(output.getParent());
        var temporary = Files.createTempFile(output.getParent(), ".pe-structure-", ".tmp");
        try {
            Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING);
            try (var compiled = Files.newInputStream(temporary)) {
                readDefinition(source, compiled);
            }
            Files.move(temporary, output, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporary); }
    }

    private record Data(ResourceLocation id, @Nullable String translationKey, String type, BlockPos offset,
                        boolean hide,
                        List<Cell> pattern, List<Spec> validators, List<ChildReference> children,
                        int min, int max, BlockPos sliceOffset, StructureJsonParameters location) {
    }

    private record ChildReference(ResourceLocation id, boolean optional, StructureJsonParameters location) {
    }

    public static void compileVariables(String source, InputStream input, Path output) throws IOException {
        var document = StructureVariables.document(source, input);
        StructureCompiler.validateVariables(document.json());
        BinaryDocuments.write(output, document.json());
    }

    sealed interface Alternative extends StructureVariables.Choice permits Option, Reference, Literal {}

    private record Cell(BlockPos position, List<Alternative> options, List<Spec> predicates, @Nullable Display display) {
    }

    record Option(ResourceLocation id, int meta, Map<String, String> nbt, Map<String, String> properties,
                  StructureJsonParameters location) implements Alternative {
    }

    private record Spec(StructureJsonParameters identifier, StructureJsonParameters parameters) {
    }

    record Reference(ResourceLocation id, StructureJsonParameters location) implements Alternative {
    }

    private record Display(@Nullable String key, List<Option> blocks, List<StructureJsonParameters> regex,
                           @Nullable String tileNbt, StructureJsonParameters location) {
    }

    private static final class Frame {
        private final Data data;
        private final ObjectArrayList<MachineStructure> children = new ObjectArrayList<>();
        private int nextChild;

        private Frame(Data data) {
            this.data = data;
        }
    }
}
