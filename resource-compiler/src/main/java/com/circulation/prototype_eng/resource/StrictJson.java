package com.circulation.prototype_eng.resource;
import com.google.gson.*;
import com.google.gson.stream.*;
import java.io.*;
import java.math.BigDecimal;

public final class StrictJson {
    private static final java.util.regex.Pattern FIELD_NAME = java.util.regex.Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private StrictJson() {}
    @SuppressWarnings("deprecation")
    public static JsonObject read(String source, Reader input) throws IOException {
        var reader = new JsonReader(new LiteralCheckedReader(input));
        reader.setLenient(false);
        var value = readValue(reader, source, "$", 0);
        if (reader.peek() != JsonToken.END_DOCUMENT || !value.isJsonObject())
            throw new IOException("Expected one object document: " + source);
        return value.getAsJsonObject();
    }
    private static final class JsonFailure extends IllegalArgumentException {
        JsonFailure(String source, String path, String message) { super(source + " " + path + ": " + message); }
        JsonFailure(String source, String path, String message, Throwable cause) { super(source + " " + path + ": " + message, cause); }
    }
    private static JsonElement readValue(JsonReader reader, String source, String path, int depth) {
        if (depth > 256) throw new JsonFailure(source, path, "JSON nesting is too deep");
        try {
            return switch (reader.peek()) {
                case BEGIN_OBJECT -> {
                    reader.beginObject();
                    var result = new JsonObject();
                    while (reader.hasNext()) {
                        String name = reader.nextName();
                        String child = childPath(path, name);
                        if (result.has(name)) throw new JsonFailure(source, child, "Duplicate JSON member");
                        result.add(name, readValue(reader, source, child, depth + 1));
                    }
                    reader.endObject();
                    yield result;
                }
                case BEGIN_ARRAY -> {
                    reader.beginArray();
                    var result = new JsonArray();
                    while (reader.hasNext())
                        result.add(readValue(reader, source, path + "[" + result.size() + "]", depth + 1));
                    reader.endArray();
                    yield result;
                }
                case STRING -> new JsonPrimitive(reader.nextString());
                case NUMBER -> new JsonPrimitive(new BigDecimal(reader.nextString()));
                case BOOLEAN -> new JsonPrimitive(reader.nextBoolean());
                case NULL -> {
                    reader.nextNull();
                    yield JsonNull.INSTANCE;
                }
                default -> throw new JsonFailure(source, path, "Expected JSON value");
            };
        } catch (IOException | NumberFormatException failure) {
            throw new JsonFailure(source, path, "Cannot read strict JSON: " + failure.getMessage(), failure);
        }
    }

    private static String childPath(String parent, String field) {
        return FIELD_NAME.matcher(field).matches() ? parent + "." + field
            : parent + "['" + field.replace("\\", "\\\\").replace("'", "\\'") + "']";
    }

    private static final class LiteralCheckedReader extends Reader {
        private final Reader input;
        private final StringBuilder token = new StringBuilder();
        private boolean string;
        private boolean escape;
        private int unicode;
        private int line = 1;
        private int column;

        private LiteralCheckedReader(Reader input) {
            this.input = input;
        }

        @Override
        public int read(char[] buffer, int offset, int length) throws IOException {
            int count = input.read(buffer, offset, length);
            if (count == -1) finishToken();
            for (int i = offset; i < offset + count; i++) {
                char c = buffer[i];
                column++;
                if (string) {
                    if (unicode != 0) {
                        if (!(c >= '0' && c <= '9' || c >= 'a' && c <= 'f' || c >= 'A' && c <= 'F'))
                            throw invalid("Invalid Unicode escape");
                        unicode--;
                    } else if (escape) {
                        if (c == 'u') unicode = 4;
                        else if ("\"\\/bfnrt".indexOf(c) < 0) throw invalid("Invalid JSON string escape");
                        escape = false;
                    } else if (c < 0x20) throw invalid("Unescaped JSON string control character");
                    else if (c == '\\') escape = true;
                    else if (c == '"') string = false;
                } else if (c == '"') {
                    finishToken();
                    string = true;
                } else if ("{}[],: \t\r\n".indexOf(c) >= 0) finishToken();
                else token.append(c);
                if (c == '\n') {
                    line++;
                    column = 0;
                }
            }
            return count;
        }

        private IOException invalid(String message) {
            return new IOException(message + " at line " + line + " column " + column);
        }

        private void finishToken() throws IOException {
            if (token.isEmpty()) return;
            String keyword = switch (token.charAt(0)) {
                case 't', 'T' -> "true";
                case 'f', 'F' -> "false";
                case 'n', 'N' -> "null";
                default -> "";
            };
            if (token.length() == keyword.length() && !keyword.contentEquals(token)) {
                boolean matches = true;
                for (int i = 0; i < keyword.length(); i++) {
                    if (Character.toLowerCase(token.charAt(i)) != keyword.charAt(i)) {
                        matches = false;
                        break;
                    }
                }
                if (matches) throw invalid("JSON literal must be lowercase");
            }
            token.setLength(0);
        }

        @Override
        public void close() throws IOException {
            input.close();
        }
    }

}
