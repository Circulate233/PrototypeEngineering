package com.circulation.prototype_eng.resource;

import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

public final class StructureCompiler {
    public static final int MAGIC = 0x50455331;
    private static final Pattern RESOURCE_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9/._-]+");
    public static final String VARIABLES = "structure_variables";
    private StructureCompiler() {}

    public static void write(Path output, JsonObject root) throws IOException {
        validate(root);
        String type = root.get("type").getAsString();
        if (!type.equals("template") && !type.equals("slice")) throw new IllegalArgumentException("Unknown structure type: " + type);
        if (root.get("id").getAsString().isBlank()) throw new IllegalArgumentException("Empty structure ID");
        var pattern = root.getAsJsonArray("pattern");
        var document = new JsonObject();
        for (var entry : root.entrySet()) if (!entry.getKey().equals("pattern")) document.add(entry.getKey(), entry.getValue());
        var palette = new JsonArray();
        var indices = new HashMap<JsonObject, Integer>();
        var references = new int[pattern.size()];
        var positions = new HashSet<List<Integer>>();
        int n = 0;
        for (var entry : pattern) {
            var cell = entry.getAsJsonObject();
            var pos = cell.getAsJsonObject("pos");
            int x = coordinate(pos, "x"), y = coordinate(pos, "y"), z = coordinate(pos, "z");
            if (y < -2048 || y > 2047) throw new IllegalArgumentException("Structure Y exceeds packed BlockPos range");
            if (!positions.add(List.of(x, y, z))) throw new IllegalArgumentException("Duplicate structure coordinate: " + pos);
            var specification = new JsonObject();
            for (var field : cell.entrySet()) if (!field.getKey().equals("pos")) specification.add(field.getKey(), field.getValue());
            var index = indices.get(specification);
            if (index == null) {
                index = palette.size();
                indices.put(specification, index);
                var stored = new JsonObject();
                for (var field : specification.entrySet()) stored.add(field.getKey(), field.getValue());
                stored.add("pos", pos);
                palette.add(stored);
            }
            references[n++] = index;
        }
        document.add("pattern", palette);
        Files.createDirectories(output.getParent());
        var temporary = Files.createTempFile(output.getParent(), ".pe-structure-", ".tmp");
        try {
            try (var stream = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temporary)))) {
                stream.writeInt(MAGIC);
                BinaryDocuments.writeEmbedded(stream, document);
                stream.writeInt(references.length);
                for (int i = 0; i < references.length; i++) {
                    var position = pattern.get(i).getAsJsonObject().getAsJsonObject("pos");
                    stream.writeInt(coordinate(position, "x")); stream.writeInt(coordinate(position, "y"));
                    stream.writeInt(coordinate(position, "z")); stream.writeInt(references[i]);
                }
            }
            Files.move(temporary, output, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporary); }
    }

    private static void fields(JsonObject object, String... allowed) {
        var names = Set.of(allowed);
        for (var entry : object.entrySet()) if (!names.contains(entry.getKey()))
            throw new IllegalArgumentException("Unknown structure field: " + entry.getKey());
    }

    private static void string(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString() || value.getAsString().isBlank())
            throw new IllegalArgumentException("Expected a nonempty string: " + value);
    }

    private static void id(JsonElement value) {
        string(value);
        if (!RESOURCE_ID.matcher(value.getAsString()).matches())
            throw new IllegalArgumentException("Invalid resource ID: " + value);
    }

    private static void position(JsonObject value) {
        fields(value, "x", "y", "z");
        coordinate(value, "x"); coordinate(value, "y"); coordinate(value, "z");
    }

    private static void option(JsonObject value, boolean strict) {
        if (strict) fields(value, "blockId", "meta", "nbt", "properties");
        id(value.get("blockId"));
        if (value.has("meta")) {
            int meta = coordinate(value, "meta");
            if (meta < 0 || meta > 15) throw new IllegalArgumentException("Block metadata must be in 0..15");
        }
        for (String field : List.of("nbt", "properties")) if (value.has(field))
            for (var entry : value.getAsJsonObject(field).entrySet()) {
                if (entry.getKey().isEmpty() || !entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isString())
                    throw new IllegalArgumentException("Expected string map: " + field);
            }
    }

    public static void validateVariables(JsonObject root) {
        for (var entry : root.entrySet()) {
            if (!RESOURCE_ID.matcher(entry.getKey()).matches())
                throw new IllegalArgumentException("Invalid structure variable ID: " + entry.getKey());
            if (!entry.getValue().isJsonArray() || entry.getValue().getAsJsonArray().size() == 0)
                throw new IllegalArgumentException("Expected nonempty block choices for " + entry.getKey());
            for (var value : entry.getValue().getAsJsonArray()) {
                if (value.isJsonPrimitive()) id(value);
                else {
                    var choice = value.getAsJsonObject();
                    if (choice.has("id")) predicate(choice);
                    else alternative(choice);
                }
            }
        }
    }

    private static void alternative(JsonObject choice) {
        if (choice.has("ref")) {
            fields(choice, "ref");
            id(choice.get("ref"));
        } else option(choice, true);
    }

    private static void predicate(JsonObject object) {
        fields(object, "id", "params");
        id(object.get("id"));
        if (object.has("params") && !object.get("params").isJsonObject())
            throw new IllegalArgumentException("Predicate parameters must be an object");
    }

    private static void specs(JsonObject parent, String name) {
        if (!parent.has(name)) return;
        for (var spec : parent.getAsJsonArray(name)) predicate(spec.getAsJsonObject());
    }

    private static void validate(JsonObject root) {
        fields(root, "id", "translationKey", "type", "offset", "hideWorldBlocks", "pattern", "validators", "children", "minCount", "maxCount", "sliceOffset");
        id(root.get("id")); string(root.get("type"));
        if (root.has("translationKey")) string(root.get("translationKey"));
        if (root.has("offset")) position(root.getAsJsonObject("offset"));
        if (root.has("hideWorldBlocks") && (!root.get("hideWorldBlocks").isJsonPrimitive()
            || !root.get("hideWorldBlocks").getAsJsonPrimitive().isBoolean()))
            throw new IllegalArgumentException("hideWorldBlocks must be a boolean");
        if (root.get("type").getAsString().equals("slice")) {
            int min = coordinate(root, "minCount");
            int max = coordinate(root, "maxCount");
            if (min < 0 || max < min) throw new IllegalArgumentException("Invalid slice count range");
            if (root.has("sliceOffset")) position(root.getAsJsonObject("sliceOffset"));
        } else if (root.has("minCount") || root.has("maxCount") || root.has("sliceOffset"))
            throw new IllegalArgumentException("Slice fields require slice structure type");
        for (var entry : root.getAsJsonArray("pattern")) {
            var cell = entry.getAsJsonObject();
            fields(cell, "pos", "ref", "blockId", "meta", "nbt", "properties", "alternatives", "predicates", "display");
            position(cell.getAsJsonObject("pos"));
            if (cell.has("blockId")) option(cell, false);
            else if (cell.has("meta") || cell.has("nbt") || cell.has("properties"))
                throw new IllegalArgumentException("meta/nbt/properties require blockId");
            if (cell.has("ref")) {
                if (cell.has("blockId")) throw new IllegalArgumentException("ref and blockId are mutually exclusive");
                id(cell.get("ref"));
            }
            boolean material = cell.has("blockId") || cell.has("ref");
            if (cell.has("alternatives")) for (var alternative : cell.getAsJsonArray("alternatives")) {
                if (alternative.isJsonPrimitive()) id(alternative);
                else alternative(alternative.getAsJsonObject());
                material = true;
            }
            specs(cell, "predicates");
            if (!material && (!cell.has("predicates") || cell.getAsJsonArray("predicates").size() == 0))
                throw new IllegalArgumentException("Pattern cell needs a block option or predicate");
            if (cell.has("display")) {
                var display = cell.getAsJsonObject("display");
                fields(display, "key", "blocks", "blockIdRegex", "tileNbt");
                if (display.has("key")) string(display.get("key"));
                if (display.has("tileNbt")) string(display.get("tileNbt"));
                boolean choices = false;
                if (display.has("blocks")) for (var block : display.getAsJsonArray("blocks")) {
                    if (block.isJsonPrimitive()) id(block);
                    else option(block.getAsJsonObject(), true);
                    choices = true;
                }
                if (display.has("blockIdRegex")) for (var regex : display.getAsJsonArray("blockIdRegex")) {
                    string(regex); Pattern.compile(regex.getAsString()); choices = true;
                }
                if (!choices) throw new IllegalArgumentException("Display needs blocks or blockIdRegex");
            }
        }
        specs(root, "validators");
        if (root.has("children")) {
            var children = root.get("children");
            if (!children.isJsonArray()) throw new IllegalArgumentException("children must be an array");
            for (var child : children.getAsJsonArray()) {
                if (!child.isJsonObject()) {
                    id(child);
                    continue;
                }
                var reference = child.getAsJsonObject();
                fields(reference, "id", "optional");
                id(reference.get("id"));
                if (reference.has("optional")) {
                    var optional = reference.get("optional");
                    if (!optional.isJsonPrimitive() || !optional.getAsJsonPrimitive().isBoolean())
                        throw new IllegalArgumentException("Child reference optional must be a boolean");
                }
            }
        }
    }

    private static int coordinate(JsonObject position, String name) {
        var value = position.get(name);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("Expected integer coordinate: " + name);
        return value.getAsBigDecimal().intValueExact();
    }
}
