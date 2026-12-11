package com.circulation.prototype_eng.research.content;

import com.circulation.prototype_eng.api.research.ResearchVisibility;
import com.circulation.prototype_eng.api.research.content.ResearchContent;
import com.circulation.prototype_eng.api.research.content.ResearchContentLoadResult;
import com.circulation.prototype_eng.api.research.content.ResearchContentResources;
import com.circulation.prototype_eng.api.research.content.ResearchPage;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

public final class ResearchContentLoader {
    private static final System.Logger LOGGER = System.getLogger("prototype_eng/research_content");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern LANGUAGE = Pattern.compile("[a-z0-9_]+");
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private final Path root;
    private final ResearchContentResources resources;
    private final TranslationSource translations;
    private final ObjectOpenHashSet<ResourceLocation> missing = new ObjectOpenHashSet<>();

    public ResearchContentLoader(Path configRoot) {
        this(configRoot, ResearchContentResources.current());
    }

    public ResearchContentLoader(Path configRoot, ResearchContentResources resources) {
        this(configRoot, resources, resources::contentJson);
    }

    public ResearchContentLoader(Path configRoot, ResearchContentResources resources, TranslationSource translations) {
        root = configRoot.toAbsolutePath().normalize().resolve("prototype_eng/research_content");
        this.resources = Objects.requireNonNull(resources);
        this.translations = translations;
    }

    private static BaseData baseData(ResourceLocation id, JsonObject data, ResearchVisibility defaultVisibility) {
        var parsed = parseContent(id, data);
        var visibility = !data.has("visibility") ? defaultVisibility : switch (data.get("visibility").getAsString()) {
            case "always" -> ResearchVisibility.ALWAYS;
            case "after_prerequisites" -> ResearchVisibility.AFTER_PREREQUISITES;
            case "after_completion" -> ResearchVisibility.AFTER_COMPLETION;
            default ->
                throw new IllegalArgumentException("Unknown visibility for " + id + ": " + data.get("visibility"));
        };
        return new BaseData(data.toString(), new ResearchOverviewLayout.Node(parsed.title(), parsed.icon()), visibility);
    }

    static String formatJson(String text) {
        return GSON.toJson(GSON.fromJson(text, JsonObject.class));
    }

    private static ResearchContent parseContent(ResourceLocation id, JsonObject data) {
        var description = new ObjectArrayList<String>();
        if (data.has("description")) {
            var lines = data.getAsJsonArray("description");
            for (int index = 0; index < lines.size(); index++) description.add(lines.get(index).getAsString());
        }
        var rewards = new Object2ObjectOpenHashMap<ResourceLocation, ResearchContent.Reward>();
        if (data.has("rewards")) {
            for (var entry : data.getAsJsonObject("rewards").entrySet()) {
                var rewardId = new ResourceLocation(entry.getKey());
                var reward = entry.getValue().getAsJsonObject();
                rewards.put(rewardId, new ResearchContent.Reward(text(reward, "title", rewardId.toString()), text(reward, "description", "")));
            }
        }
        return new ResearchContent(text(data, "title", id.toString()), text(data, "summary", ""),
            description, data.has("icon") ? data.getAsJsonObject("icon") : null, rewards);
    }

    private static int pagePriority(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Research page priority must be an integer");
        }
        return value.getAsBigDecimal().intValueExact();
    }

    private static JsonObject pageJson(String namespace, ResearchPage page) {
        var data = new JsonObject();
        data.addProperty("priority", page.order());
        data.addProperty("layout", page.manual() ? "manual" : "auto");
        if (page.title() != null) data.addProperty("title", page.title());
        if (page.researches() != null) {
            var members = new JsonArray();
            for (int i = 0; i < page.researches().size(); i++) members.add(page.researches().get(i).toString());
            data.add("researches", members);
        }
        var positions = new JsonObject();
        for (var entry : page.positions().object2ObjectEntrySet()) {
            var point = new JsonArray();
            point.add(entry.getValue().x());
            point.add(entry.getValue().y());
            var id = entry.getKey().contains(":") ? new ResourceLocation(entry.getKey()) : new ResourceLocation(namespace, entry.getKey());
            positions.add(id.toString(), point);
        }
        data.add("positions", positions);
        return data;
    }

    private static void write(Path path, JsonObject data) throws IOException {
        Files.createDirectories(path.getParent());
        var temporary = Files.createTempFile(path.getParent(), ".research-", ".tmp");
        try {
            Files.writeString(temporary, GSON.toJson(data) + System.lineSeparator(), StandardCharsets.UTF_8);
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static String text(JsonObject data, String name, String fallback) {
        return data.has(name) ? data.get(name).getAsString() : fallback;
    }

    public static JsonObject overlay(JsonObject target, JsonObject source) {
        if (target == source || source.entrySet().isEmpty()) return target;
        var result = new JsonObject();
        for (var entry : target.entrySet()) result.add(entry.getKey(), entry.getValue());
        for (var entry : source.entrySet()) {
            var existing = target.get(entry.getKey());
            if (existing instanceof JsonObject object && entry.getValue() instanceof JsonObject replacement)
                result.add(entry.getKey(), overlay(object, replacement));
            else result.add(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private static void overlayText(JsonObject target, JsonObject source) {
        for (var entry : source.entrySet()) {
            switch (entry.getKey()) {
                case "title", "summary", "description" -> target.add(entry.getKey(), entry.getValue());
                case "rewards" -> {
                    var current = target.getAsJsonObject("rewards");
                    if (current == null) {
                        current = new JsonObject();
                        target.add("rewards", current);
                    }
                    target.add("rewards", overlay(current, entry.getValue().getAsJsonObject()));
                }
                default -> {
                }
            }
        }
    }

    private static JsonObject read(Path path) {
        try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            var data = GSON.fromJson(reader, JsonObject.class);
            if (data == null) throw new IllegalArgumentException("Expected a JSON object");
            return data;
        } catch (IOException | RuntimeException failure) {
            throw failed(path, failure);
        }
    }

    private static @Nullable JsonObject readEffective(Path configured, @Nullable JsonObject data) {
        if (Files.exists(configured)) {
            var override = read(configured);
            if (data == null) data = override;
            else data = overlay(data, override);
        }
        return data;
    }

    private static IllegalStateException failed(Path path, Throwable failure) {
        var message = "Research content operation failed at " + path;
        LOGGER.log(System.Logger.Level.ERROR, message, failure);
        return new IllegalStateException(message, failure);
    }

    public ResearchContentLoader reloaded() {
        return new ResearchContentLoader(root.getParent().getParent(), resources.reloaded());
    }

    public ResearchContentLoadResult load(ResourceLocation id, String language) {
        var base = contentPath("data", id);
        var data = readContent(id, "data");
        if (data == null) {
            if (missing.add(id)) LOGGER.log(System.Logger.Level.WARNING, "Research content is missing at " + base);
            return ResearchContentLoadResult.missing(id);
        }
        var localized = contentPath(language, id);
        var translation = readContent(id, language);
        if (translation != null) data = overlay(data, translation);
        try {
            return ResearchContentLoadResult.loaded(id, parseContent(id, data));
        } catch (RuntimeException failure) {
            throw failed(translation != null ? localized : base, failure);
        }
    }

    public ResearchContent loadLocalized(ResourceLocation id, String language, String baseText) {
        var localized = contentPath(language, id);
        try {
            var data = GSON.fromJson(baseText, JsonObject.class);
            var translation = readContent(id, language);
            if (translation != null) overlayText(data, translation);
            return parseContent(id, data);
        } catch (RuntimeException failure) {
            throw failed(localized, failure);
        }
    }

    public String localizedTitle(ResourceLocation id, String language, String baseTitle) {
        var localized = contentPath(language, id);
        try {
            var data = readContent(id, language);
            return data == null ? baseTitle : text(data, "title", baseTitle);
        } catch (RuntimeException failure) {
            throw failed(localized, failure);
        }
    }

    public ResearchOverviewLayout.Node localNode(ResourceLocation id) {
        var data = readContent(id, "data");
        if (data == null) return new ResearchOverviewLayout.Node(id.toString(), null);
        return new ResearchOverviewLayout.Node(text(data, "title", id.toString()),
            data.has("icon") ? data.getAsJsonObject("icon") : null);
    }

    BaseData loadBase(ResourceLocation id, ResearchVisibility defaultVisibility) {
        var file = contentPath("data", id);
        var data = readContent(id, "data");
        if (data == null) {
            if (missing.add(id)) LOGGER.log(System.Logger.Level.WARNING, "Research content is missing at " + file);
            return baseData(id, new JsonObject(), defaultVisibility);
        }
        try {
            return baseData(id, data, defaultVisibility);
        } catch (RuntimeException failure) {
            throw failed(file, failure);
        }
    }

    BaseData saveBase(ResourceLocation id, String text, ResearchVisibility defaultVisibility) {
        var file = contentPath("data", id);
        try {
            var data = GSON.fromJson(text, JsonObject.class);
            var bundled = resources.contentJson(id, "data");
            var effective = bundled == null ? data : overlay(bundled, data);
            var base = baseData(id, effective, defaultVisibility);
            write(file, data);
            missing.remove(id);
            return base;
        } catch (IOException | RuntimeException failure) {
            throw failed(file, failure);
        }
    }

    public Path contentPath(String language, ResourceLocation id) {
        var directory = root.resolve(language).resolve(id.getNamespace());
        var path = directory.resolve(id.getPath() + ".json").normalize();
        if (!path.startsWith(directory) || !LANGUAGE.matcher(language).matches()
            || !NAMESPACE.matcher(id.getNamespace()).matches() || id.getNamespace().equals(".") || id.getNamespace().equals(".."))
            throw new IllegalArgumentException("Research content path is outside its configured directory: " + id);
        return path;
    }

    public ResearchPage loadPage(String namespace) {
        var file = pagePath(namespace);
        var positions = new Object2ObjectOpenHashMap<String, ResearchPage.Position>();
        var data = readEffective(file, resources.pageJson(namespace));
        if (data == null) return new ResearchPage(0, false, positions);
        try {
            boolean manual = "manual".equals(text(data, "layout", "auto"));
            if (manual && data.has("positions")) {
                for (var entry : data.getAsJsonObject("positions").entrySet()) {
                    var position = entry.getValue().getAsJsonArray();
                    var id = entry.getKey().contains(":") ? new ResourceLocation(entry.getKey()) : new ResourceLocation(namespace, entry.getKey());
                    positions.put(id.toString(), new ResearchPage.Position(position.get(0).getAsInt(), position.get(1).getAsInt()));
                }
            }
            List<ResourceLocation> members = null;
            if (data.has("researches")) {
                members = new ObjectArrayList<>();
                var array = data.getAsJsonArray("researches");
                for (int i = 0; i < array.size(); i++) members.add(new ResourceLocation(array.get(i).getAsString()));
            }
            var priorityValue = data.has("priority") ? data.get("priority") : data.get("order");
            int priority = priorityValue == null ? 0 : pagePriority(priorityValue);
            return new ResearchPage(priority, manual,
                data.has("title") ? data.get("title").getAsString() : null, members, positions);
        } catch (RuntimeException failure) {
            throw failed(file, failure);
        }
    }

    public void exportPage(String namespace, ResearchPage page) {
        var file = pagePath(namespace);
        try {
            write(file, pageJson(namespace, page));
        } catch (IOException failure) {
            throw failed(file, failure);
        }
    }

    void exportPages(Map<String, ResearchPage> updated, List<String> changed) {
        var originals = new Object2ObjectOpenHashMap<String, byte[]>();
        for (var id : changed) {
            var path = pagePath(id);
            try {
                if (Files.exists(path)) originals.put(id, Files.readAllBytes(path));
            } catch (IOException failure) {
                throw failed(path, failure);
            }
        }
        int saved = 0;
        try {
            for (; saved < changed.size(); saved++) {
                var id = changed.get(saved);
                exportPage(id, updated.get(id));
            }
        } catch (RuntimeException failure) {
            for (int i = saved - 1; i >= 0; i--) {
                var id = changed.get(i);
                try {
                    var prior = originals.get(id);
                    if (prior == null) Files.deleteIfExists(pagePath(id));
                    else Files.write(pagePath(id), prior);
                } catch (IOException | RuntimeException recoveryFailure) {
                    failure.addSuppressed(recoveryFailure);
                    LOGGER.log(System.Logger.Level.ERROR, "Cannot restore research page " + id, recoveryFailure);
                }
            }
            throw failure;
        }
    }

    /**
     * Includes bundled and configured pages, even when a page has no research namespace.
     */
    public List<String> pageIds() {
        var directory = root.resolve("data");
        var ids = new ObjectArrayList<>(resources.pageIds());
        if (Files.exists(directory)) {
            try (var files = Files.newDirectoryStream(directory, "*.json")) {
                for (var file : files) {
                    if (!Files.isRegularFile(file)) continue;
                    String name = file.getFileName().toString();
                    if (!name.endsWith(".json")) continue;
                    ids.add(name.substring(0, name.length() - 5));
                }
            } catch (IOException failure) {
                throw failed(directory, failure);
            }
        }
        ids.sort(null);
        int unique = 0;
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            if (unique == 0 || !ids.get(unique - 1).equals(id)) ids.set(unique++, id);
        }
        ids.size(unique);
        return ids;
    }

    public String readContentJson(ResourceLocation id, @Nullable String language) {
        var data = readContent(id, language == null ? "data" : language);
        if (data != null) return GSON.toJson(data);
        var initial = new JsonObject();
        if (language == null) {
            initial.addProperty("title", id.toString());
            initial.addProperty("summary", "");
            initial.add("description", new JsonArray());
        }
        return GSON.toJson(initial);
    }

    /**
     * Validates the edited object and its effective overlay before replacing the requested file.
     */
    public void saveContentJson(ResourceLocation id, @Nullable String language, String text) {
        var file = contentPath(language == null ? "data" : language, id);
        try {
            var data = GSON.fromJson(text, JsonObject.class);
            var bundled = resources.contentJson(id, language == null ? "data" : language);
            var effective = bundled == null ? data : overlay(bundled, data);
            if (language != null) {
                var base = contentPath("data", id);
                var baseContent = readContent(id, "data");
                if (baseContent == null)
                    throw new IllegalStateException("Save the data content before editing a language: " + base);
                effective = overlay(baseContent, effective);
            }
            parseContent(id, effective);
            write(file, data);
            missing.remove(id);
        } catch (IOException | RuntimeException failure) {
            throw failed(file, failure);
        }
    }

    public void saveLocalized(ResourceLocation id, String language, String text, String baseText) {
        var file = contentPath(language, id);
        try {
            var data = GSON.fromJson(text, JsonObject.class);
            var effective = GSON.fromJson(baseText, JsonObject.class);
            var bundled = translations.read(id, language);
            var translation = bundled == null ? data : overlay(bundled, data);
            overlayText(effective, translation);
            parseContent(id, effective);
            write(file, data);
        } catch (IOException | RuntimeException failure) {
            throw failed(file, failure);
        }
    }

    private Path pagePath(String namespace) {
        if (!NAMESPACE.matcher(namespace).matches() || namespace.equals(".") || namespace.equals(".."))
            throw new IllegalArgumentException("Invalid research page namespace: " + namespace);
        return root.resolve("data").resolve(namespace + ".json");
    }

    private @Nullable JsonObject readContent(ResourceLocation id, String language) {
        return readEffective(contentPath(language, id), language.equals("data") ? resources.contentJson(id, language) : translations.read(id, language));
    }

    @FunctionalInterface
    public interface TranslationSource {
        @Nullable JsonObject read(ResourceLocation id, String language);
    }

    record BaseData(String json, ResearchOverviewLayout.Node node, ResearchVisibility visibility) {
    }
}
