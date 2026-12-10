package com.circulation.prototype_eng.api.research.content;

import com.circulation.prototype_eng.api.resource.JsonResource;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/** Mod-owned presentation resources. Gameplay research definitions still use ResearchRegistry. */
public final class ResearchContentResources {
    public static final ResearchContentResources INSTANCE = new ResearchContentResources();
    private final Object2ObjectLinkedOpenHashMap<Content, JsonResource> contents = new Object2ObjectLinkedOpenHashMap<>();
    private final Object2ObjectLinkedOpenHashMap<String, JsonResource> pages = new Object2ObjectLinkedOpenHashMap<>();
    private boolean frozen;

    public void content(ResourceLocation research, String language, Class<?> owner, ResourceLocation resource) {
        requireOpen();
        var key = new Content(Objects.requireNonNull(research), requireLanguage(language));
        if (contents.putIfAbsent(key, new JsonResource(owner, resource)) != null)
            throw new IllegalArgumentException("Duplicate research content resource: " + research + " / " + language);
    }

    public void page(String page, Class<?> owner, ResourceLocation resource) {
        requireOpen();
        requirePage(page);
        if (pages.putIfAbsent(page, new JsonResource(owner, resource)) != null)
            throw new IllegalArgumentException("Duplicate research page resource: " + page);
    }

    public @Nullable JsonResource content(ResourceLocation research, String language) {
        return contents.get(new Content(research, requireLanguage(language)));
    }

    public @Nullable JsonResource page(String page) {
        return pages.get(requirePage(page));
    }

    public List<String> pageIds() {
        return List.copyOf(pages.keySet());
    }

    public void freeze() {
        requireOpen();
        for (var resource : contents.values()) resource.readObject();
        for (var resource : pages.values()) resource.readObject();
        frozen = true;
    }

    private void requireOpen() {
        if (frozen) throw new IllegalStateException("Research content resource registration has ended");
    }

    private static String requireLanguage(String language) {
        if (!language.matches("[a-z0-9_]+")) throw new IllegalArgumentException("Invalid research content language: " + language);
        return language;
    }

    private static String requirePage(String page) {
        if (!page.matches("[a-z0-9_.-]+") || page.equals(".") || page.equals(".."))
            throw new IllegalArgumentException("Invalid research page ID: " + page);
        return page;
    }

    private record Content(ResourceLocation research, String language) {}
}
