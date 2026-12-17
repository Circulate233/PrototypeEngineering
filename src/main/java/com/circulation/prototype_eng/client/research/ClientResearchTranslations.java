package com.circulation.prototype_eng.client.research;

import com.circulation.prototype_eng.api.resource.ModResources;
import com.circulation.prototype_eng.research.content.ResearchContentLoader;
import com.circulation.prototype_eng.resource.BinaryDocuments;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;

/**
 * Client-thread cache shared by node names, details and the language editor.
 */
public final class ClientResearchTranslations implements ResearchContentLoader.TranslationSource {
    private static final System.Logger LOGGER = System.getLogger("prototype_eng/research_content");
    private final IResourceManager resources;
    private final Object2ObjectOpenHashMap<String, Object2ObjectOpenHashMap<ResourceLocation, JsonObject>> languages = new Object2ObjectOpenHashMap<>();

    public ClientResearchTranslations(IResourceManager resources) {
        this.resources = resources;
    }

    public void clear() {
        languages.clear();
    }

    @Override
    public @Nullable JsonObject read(ResourceLocation id, String language) {
        var cached = languages.get(language);
        if (cached == null) {
            cached = new Object2ObjectOpenHashMap<>();
            languages.put(language, cached);
        }
        if (cached.containsKey(id)) return cached.get(id);
        var location = new ResourceLocation(id.getNamespace(), ModResources.ROOT + "research/" + language + "/" + id.getPath() + ".json");
        try {
            var binary = readPacks(new ResourceLocation(location.getNamespace(), BinaryDocuments.stem(location.getPath()) + ".bin"));
            var data = readPacks(location);
            if (binary != null) data = data == null ? binary : ResearchContentLoader.overlay(binary, data);
            cached.put(id, data);
            return data;
        } catch (IOException | RuntimeException failure) {
            String message = "Cannot read research translation " + location;
            LOGGER.log(System.Logger.Level.ERROR, message, failure);
            throw new IllegalStateException(message, failure);
        }
    }

    private @Nullable JsonObject readPacks(ResourceLocation location) throws IOException {
        List<IResource> matches;
        try {
            matches = resources.getAllResources(location);
        } catch (FileNotFoundException absent) {
            return null;
        }
        RuntimeException primary = null;
        try {
            JsonObject result = null;
            for (int i = 0; i < matches.size(); i++) {
                var resource = matches.get(i);
                JsonObject data;
                try {
                    data = BinaryDocuments.read(location.getPath(), resource.getInputStream());
                    if (data == null) throw new IllegalArgumentException("Expected a JSON object");
                } catch (RuntimeException failure) {
                    throw new IllegalArgumentException("Invalid research translation in " + resource.getResourcePackName() + " / " + location, failure);
                }
                result = result == null ? data : ResearchContentLoader.overlay(result, data);
            }
            return result;
        } catch (RuntimeException failure) {
            primary = failure;
            throw failure;
        } finally {
            IOException closeFailure = null;
            for (int i = 0; i < matches.size(); i++) {
                try {
                    matches.get(i).close();
                } catch (IOException failure) {
                    if (closeFailure == null) closeFailure = failure;
                    else closeFailure.addSuppressed(failure);
                }
            }
            if (closeFailure != null) {
                if (primary != null) primary.addSuppressed(closeFailure);
                else throw closeFailure;
            }
        }
    }
}
