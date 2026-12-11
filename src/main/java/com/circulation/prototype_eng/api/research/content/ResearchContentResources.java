package com.circulation.prototype_eng.api.research.content;

import com.circulation.prototype_eng.api.resource.ModResources;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Completed mod resources; returned JSON and lists are borrowed read-only.
 */
public final class ResearchContentResources {
    public static final ResearchContentResources EMPTY = new ResearchContentResources(ModResources.EMPTY);
    private static final Gson GSON = new Gson();
    private static final Pattern LANGUAGE = Pattern.compile("[a-z0-9_]+");
    private static final Pattern PAGE = Pattern.compile("[a-z0-9_.-]+");
    private static ResearchContentResources current = EMPTY;
    private final ModResources sources;
    private final Object2ObjectOpenHashMap<ResourceLocation, Object2ObjectOpenHashMap<String, JsonObject>> contents = new Object2ObjectOpenHashMap<>();
    private final Object2ObjectOpenHashMap<String, JsonObject> pages = new Object2ObjectOpenHashMap<>();
    private List<String> pageIds = List.of();

    private ResearchContentResources(ModResources sources) {
        this.sources = sources;
    }

    public static ResearchContentResources current() {
        return current;
    }

    public static void configure(ModResources sources) {
        current = read(sources);
    }

    public static ResearchContentResources read(ModResources sources) {
        var result = new ResearchContentResources(sources);
        sources.visit("research", (source, location, reader) -> {
            String relative = location.getPath().substring((ModResources.ROOT + "research/").length());
            int separator = relative.indexOf('/');
            if (separator == -1)
                throw new IllegalArgumentException(source + ": Expected a research language or pages directory");
            String language = relative.substring(0, separator);
            String id = relative.substring(separator + 1, relative.length() - 5);
            JsonObject data;
            try {
                data = GSON.fromJson(reader, JsonObject.class);
            } catch (RuntimeException failure) {
                throw new IllegalArgumentException(source + ": Cannot parse research JSON", failure);
            }
            if (data == null) throw new IllegalArgumentException(source + ": Expected a JSON object");
            if (language.equals("pages")) {
                if (!PAGE.matcher(id).matches() || id.equals(".") || id.equals(".."))
                    throw new IllegalArgumentException(source + ": Invalid research page ID: " + id);
                if (result.pages.putIfAbsent(id, data) != null)
                    throw new IllegalArgumentException(source + ": Duplicate research page ID: " + id);
            } else {
                if (!LANGUAGE.matcher(language).matches() || id.isEmpty())
                    throw new IllegalArgumentException(source + ": Invalid research language or ID");
                var research = new ResourceLocation(location.getNamespace(), id);
                var languages = result.contents.get(research);
                if (languages == null) {
                    languages = new Object2ObjectOpenHashMap<>();
                    result.contents.put(research, languages);
                }
                if (languages.putIfAbsent(language, data) != null)
                    throw new IllegalArgumentException(source + ": Duplicate research content: " + research + " / " + language);
            }
        });
        result.pageIds = List.copyOf(result.pages.keySet());
        return result;
    }

    public ResearchContentResources reloaded() {
        return read(sources);
    }

    public @Nullable JsonObject contentJson(ResourceLocation research, String language) {
        var languages = contents.get(research);
        return languages == null ? null : languages.get(language);
    }

    public @Nullable JsonObject pageJson(String page) {
        return pages.get(page);
    }

    public List<String> pageIds() {
        return pageIds;
    }
}
