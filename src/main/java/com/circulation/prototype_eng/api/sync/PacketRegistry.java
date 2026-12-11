package com.circulation.prototype_eng.api.sync;

import net.minecraft.util.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;

public final class PacketRegistry {
    public static final PacketRegistry INSTANCE = new PacketRegistry();
    private final Map<ResourceLocation, PacketType<?>> types = new LinkedHashMap<>();
    private boolean frozen;

    public synchronized <T> PacketType<T> register(ResourceLocation id, Class<T> type, PacketDirection direction,
                                                   PacketCodec<T> codec, BiConsumer<T, PacketContext> handler) {
        if (frozen) throw new IllegalStateException("Packet registration is closed");
        var entry = new PacketType<>(id, type, direction, codec, handler);
        if (types.putIfAbsent(id, entry) != null) throw new IllegalArgumentException("Duplicate packet " + id);
        return entry;
    }

    public synchronized void freeze() {
        if (frozen) throw new IllegalStateException("Packet registry already frozen");
        frozen = true;
    }

    public synchronized PacketType<?> require(ResourceLocation id) {
        if (!frozen) throw new IllegalStateException("Packet registry is not frozen");
        return Objects.requireNonNull(types.get(id), "Unknown packet " + id);
    }

    public synchronized PacketType<?> require(ResourceLocation id, PacketDirection direction) {
        if (!frozen) throw new IllegalStateException("Packet registry is not frozen");
        var entry = Objects.requireNonNull(types.get(id), "Unknown packet " + id);
        if (entry.direction() != direction) throw new IllegalArgumentException("Incorrect direction for " + id);
        return entry;
    }

    public synchronized void requireRegistered(PacketType<?> type) {
        if (require(type.id(), type.direction()) != type)
            throw new IllegalArgumentException("Packet belongs to another registry");
    }
}
