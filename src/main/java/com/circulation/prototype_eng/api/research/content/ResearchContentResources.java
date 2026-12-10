package com.circulation.prototype_eng.api.research.content;

import com.circulation.prototype_eng.api.resource.JsonResource;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/** Mod-owned presentation resources. Gameplay research definitions still use ResearchRegistry. */
public final class ResearchContentResources {
    public static final ResearchContentResources INSTANCE = new ResearchContentResources();
    private static final Pattern LANGUAGE = Pattern.compile("[a-z0-9_]+");
    private static final Pattern PAGE = Pattern.compile("[a-z0-9_.-]+");
    private final Object2ObjectLinkedOpenHashMap<ResourceLocation, Object2ObjectLinkedOpenHashMap<String, Entry>> contents = new Object2ObjectLinkedOpenHashMap<>();
    private final Object2ObjectLinkedOpenHashMap<String, Entry> pages = new Object2ObjectLinkedOpenHashMap<>();
    private List<String> pageIds;
    private boolean frozen;

    public void content(ResourceLocation research, String language, Class<?> owner, ResourceLocation resource) {
        requireOpen();
        Objects.requireNonNull(research);
        requireLanguage(language);
        var languages = contents.get(research);
        if (languages == null) {
            languages = new Object2ObjectLinkedOpenHashMap<>();
            contents.put(research, languages);
        }
        if (languages.putIfAbsent(language, new Entry(new JsonResource(owner, resource))) != null)
            throw new IllegalArgumentException("Duplicate research content resource: " + research + " / " + language);
    }

    public void page(String page, Class<?> owner, ResourceLocation resource) {
        requireOpen();
        requirePage(page);
        if (pages.putIfAbsent(page, new Entry(new JsonResource(owner, resource))) != null)
            throw new IllegalArgumentException("Duplicate research page resource: " + page);
        pageIds = null;
    }

    public @Nullable JsonResource content(ResourceLocation research, String language) {
        var entry = contentEntry(research, language);
        return entry == null ? null : entry.resource;
    }

    public @Nullable JsonResource page(String page) {
        var entry = pages.get(page);
        return entry == null ? null : entry.resource;
    }

    /** Parsed resource data is shared read-only for the lifetime of this registry. */
    public @Nullable JsonObject contentJson(ResourceLocation research, String language) {
        var entry = contentEntry(research, language);
        return entry == null ? null : entry.json();
    }

    /** Parsed resource data is shared read-only for the lifetime of this registry. */
    public @Nullable JsonObject pageJson(String page) {
        var entry = pages.get(page);
        return entry == null ? null : entry.json();
    }

    private @Nullable Entry contentEntry(ResourceLocation research, String language) {
        var languages = contents.get(research);
        return languages == null ? null : languages.get(language);
    }

    public List<String> pageIds() {
        if (pageIds == null) pageIds = List.copyOf(pages.keySet());
        return pageIds;
    }

    public void freeze() {
        requireOpen();
        for (var languages : contents.values())
            for (var entry : languages.values()) entry.json();
        for (var entry : pages.values()) entry.json();
        frozen = true;
    }

    private void requireOpen() {
        if (frozen) throw new IllegalStateException("Research content resource registration has ended");
    }

    private static void requireLanguage(String language) {
        if (!LANGUAGE.matcher(language).matches()) throw new IllegalArgumentException("Invalid research content language: " + language);
    }

    private static void requirePage(String page) {
        if (!PAGE.matcher(page).matches() || page.equals(".") || page.equals(".."))
            throw new IllegalArgumentException("Invalid research page ID: " + page);
    }

    private static final class Entry {
        private final JsonResource resource;
        private JsonObject data;

        private Entry(JsonResource resource) {
            this.resource = resource;
        }

        private JsonObject json() {
            if (data == null) data = resource.readObject();
            return data;
        }
    }
}
