package com.circulation.prototype_eng.api.resource;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.ResourceLocation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** A common-side UTF-8 resource in a mod's assets directory, available without a client resource manager. */
public record JsonResource(Class<?> owner, ResourceLocation location) {
    private static final System.Logger LOGGER = System.getLogger("prototype_eng/resources");
    private static final Gson GSON = new Gson();

    public JsonResource {
        Objects.requireNonNull(owner);
        Objects.requireNonNull(location);
        if (!location.getNamespace().matches("[a-z0-9_.-]+") || location.getNamespace().equals(".") || location.getNamespace().equals("..")
            || !location.getPath().matches("[a-z0-9_./-]+"))
            throw new IllegalArgumentException("Invalid JSON resource location: " + location);
        for (String segment : location.getPath().split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals(".."))
                throw new IllegalArgumentException("Invalid JSON resource path: " + location);
        }
        if (!location.getPath().endsWith(".json"))
            throw new IllegalArgumentException("Expected a JSON resource: " + location);
    }

    public String read() {
        String path = "/assets/" + location.getNamespace() + "/" + location.getPath();
        try (var stream = owner.getResourceAsStream(path)) {
            if (stream == null) throw new IOException("Missing mod resource " + location + " relative to " + owner.getName());
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            String message = "Cannot read mod JSON resource " + location + " from " + owner.getName();
            LOGGER.log(System.Logger.Level.ERROR, message, failure);
            throw new IllegalStateException(message, failure);
        }
    }

    public JsonObject readObject() {
        try {
            return GSON.fromJson(read(), JsonElement.class).getAsJsonObject();
        } catch (RuntimeException failure) {
            String message = "Cannot parse mod JSON object " + location;
            LOGGER.log(System.Logger.Level.ERROR, message, failure);
            throw new IllegalStateException(message, failure);
        }
    }
}
