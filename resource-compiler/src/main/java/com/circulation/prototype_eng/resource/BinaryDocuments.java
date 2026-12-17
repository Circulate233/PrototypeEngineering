package com.circulation.prototype_eng.resource;

import com.google.gson.*;
import java.io.*;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public final class BinaryDocuments {
    private static final Gson JSON = new Gson();
    private static final int MAGIC = 0x50454231;
    private BinaryDocuments() {}

    public static boolean supported(String name) {
        return name.endsWith(".json") || name.endsWith(".bin");
    }

    public static String stem(String name) {
        return name.substring(0, name.lastIndexOf('.'));
    }

    public static Path effective(Path json) {
        return Files.exists(json) ? json : json.resolveSibling(stem(json.getFileName().toString()) + ".bin");
    }

    public static JsonObject read(Path file) throws IOException {
        try (var input = Files.newInputStream(file)) { return read(file.toString(), input); }
    }

    public static JsonObject read(String source, InputStream stream) throws IOException {
        if (!source.endsWith(".bin")) {
            var document = JSON.fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), JsonObject.class);
            if (document == null) throw new IOException("Expected an object document: " + source);
            return document;
        }
        var input = new DataInputStream(new BufferedInputStream(stream));
        var value = readEmbedded(input);
        if (!value.isJsonObject() || input.read() != -1) throw new IOException("Invalid binary resource root or trailing data: " + source);
        return value.getAsJsonObject();
    }

    public static JsonObject readEmbedded(DataInputStream input) throws IOException {
        if (input.readInt() != MAGIC) throw new IOException("Unsupported PE binary resource version");
        var value = readValue(input, new ArrayList<>(), 0);
        if (!value.isJsonObject()) throw new IOException("Invalid binary resource root");
        return value.getAsJsonObject();
    }

    public static void writeEmbedded(DataOutputStream output, JsonObject value) throws IOException {
        output.writeInt(MAGIC);
        writeValue(output, value, new HashMap<>(), 0);
    }

    public static void write(Path file, JsonObject value) throws IOException {
        Files.createDirectories(file.getParent());
        var temporary = Files.createTempFile(file.getParent(), ".pe-resource-", ".tmp");
        try {
            try (var output = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temporary)))) {
                output.writeInt(MAGIC);
                writeValue(output, value, new HashMap<>(), 0);
            }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporary); }
    }

    private static void size(DataOutputStream out, int value) throws IOException {
        while ((value & ~127) != 0) { out.writeByte((value & 127) | 128); value >>>= 7; }
        out.writeByte(value);
    }

    private static int size(DataInputStream in) throws IOException {
        int value = 0;
        for (int shift = 0; shift <= 28; shift += 7) {
            int next = in.readUnsignedByte();
            if (shift == 28 && (next & 248) != 0) throw new IOException("Invalid binary resource length");
            value |= (next & 127) << shift;
            if ((next & 128) == 0) return value;
        }
        throw new IOException("Invalid binary resource length");
    }

    private static void text(DataOutputStream out, String value, Map<String, Integer> strings) throws IOException {
        var existing = strings.get(value);
        if (existing != null) { size(out, existing + 1); return; }
        size(out, 0);
        var bytes = value.getBytes(StandardCharsets.UTF_8);
        size(out, bytes.length);
        out.write(bytes);
        strings.put(value, strings.size());
    }

    private static byte[] bytes(DataInputStream in) throws IOException {
        int count = size(in);
        var bytes = in.readNBytes(count);
        if (bytes.length != count) throw new EOFException("Truncated binary resource");
        return bytes;
    }

    private static String text(DataInputStream in, List<String> strings) throws IOException {
        int reference = size(in);
        if (reference != 0) {
            if (reference > strings.size()) throw new IOException("Invalid binary resource string reference");
            return strings.get(reference - 1);
        }
        var value = new String(bytes(in), StandardCharsets.UTF_8);
        strings.add(value);
        return value;
    }

    private static void writeValue(DataOutputStream out, JsonElement value, Map<String, Integer> strings, int depth) throws IOException {
        if (depth > 256) throw new IOException("Resource nesting exceeds 256");
        if (value.isJsonNull()) out.writeByte(0);
        else if (value.isJsonObject()) {
            out.writeByte(1);
            var entries = value.getAsJsonObject().entrySet();
            size(out, entries.size());
            for (var entry : entries) { text(out, entry.getKey(), strings); writeValue(out, entry.getValue(), strings, depth + 1); }
        } else if (value.isJsonArray()) {
            out.writeByte(2);
            size(out, value.getAsJsonArray().size());
            for (var child : value.getAsJsonArray()) writeValue(out, child, strings, depth + 1);
        } else {
            var primitive = value.getAsJsonPrimitive();
            if (primitive.isBoolean()) out.writeByte(primitive.getAsBoolean() ? 3 : 4);
            else if (primitive.isString()) { out.writeByte(5); text(out, primitive.getAsString(), strings); }
            else {
                var number = primitive.getAsBigDecimal();
                try { int exact = number.intValueExact(); out.writeByte(6); out.writeInt(exact); }
                catch (ArithmeticException fractional) {
                    out.writeByte(7);
                    out.writeInt(number.scale());
                    var bytes = number.unscaledValue().toByteArray();
                    size(out, bytes.length); out.write(bytes);
                }
            }
        }
    }

    private static JsonElement readValue(DataInputStream in, List<String> strings, int depth) throws IOException {
        if (depth > 256) throw new IOException("Resource nesting exceeds 256");
        return switch (in.readUnsignedByte()) {
            case 0 -> JsonNull.INSTANCE;
            case 1 -> {
                var object = new JsonObject();
                int count = size(in);
                for (int i = 0; i < count; i++) {
                    String key = text(in, strings);
                    if (object.has(key)) throw new IOException("Duplicate binary resource member: " + key);
                    object.add(key, readValue(in, strings, depth + 1));
                }
                yield object;
            }
            case 2 -> {
                var array = new JsonArray();
                int count = size(in);
                for (int i = 0; i < count; i++) array.add(readValue(in, strings, depth + 1));
                yield array;
            }
            case 3 -> new JsonPrimitive(true);
            case 4 -> new JsonPrimitive(false);
            case 5 -> new JsonPrimitive(text(in, strings));
            case 6 -> new JsonPrimitive(in.readInt());
            case 7 -> {
                int scale = in.readInt();
                var unscaled = bytes(in);
                if (unscaled.length == 0) throw new IOException("Empty binary number");
                yield new JsonPrimitive(new BigDecimal(new BigInteger(unscaled), scale));
            }
            default -> throw new IOException("Unknown binary resource value tag");
        };
    }
}
