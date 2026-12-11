package com.circulation.prototype_eng.api.sync;

import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.network.InitNetwork;
import io.netty.buffer.Unpooled;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.network.NetworkRegistry;

import java.io.IOException;
import java.util.Objects;
import java.util.function.BiConsumer;

public final class PacketType<T> {
    private final ResourceLocation id;
    private final Class<T> type;
    private final PacketDirection direction;
    private final PacketCodec<T> codec;
    private final BiConsumer<T, PacketContext> handler;

    PacketType(ResourceLocation id, Class<T> type, PacketDirection direction, PacketCodec<T> codec, BiConsumer<T, PacketContext> handler) {
        this.id = Objects.requireNonNull(id);
        this.type = Objects.requireNonNull(type);
        this.direction = Objects.requireNonNull(direction);
        this.codec = Objects.requireNonNull(codec);
        this.handler = Objects.requireNonNull(handler);
    }

    public ResourceLocation id() {
        return id;
    }

    public Class<T> payloadType() {
        return type;
    }

    public PacketDirection direction() {
        return direction;
    }

    public byte[] encode(T value) {
        type.cast(Objects.requireNonNull(value));
        var buffer = new PacketBuffer(Unpooled.buffer());
        try {
            codec.encode(buffer, value);
            var bytes = new byte[buffer.readableBytes()];
            buffer.readBytes(bytes);
            return bytes;
        } catch (IOException failure) {
            throw new IllegalArgumentException("Cannot encode packet " + id, failure);
        } finally {
            buffer.release();
        }
    }

    public T decode(byte[] bytes) {
        var buffer = new PacketBuffer(Unpooled.wrappedBuffer(bytes));
        try {
            var value = type.cast(Objects.requireNonNull(codec.decode(buffer), "Decoded packet"));
            if (buffer.isReadable()) throw new IllegalArgumentException("Unread bytes in packet " + id);
            return value;
        } catch (IOException failure) {
            throw new IllegalArgumentException("Cannot decode packet " + id, failure);
        } finally {
            buffer.release();
        }
    }

    public void receive(byte[] bytes, PacketContext context) {
        try {
            if (context.direction() != direction)
                throw new IllegalArgumentException("Incorrect direction for packet " + id);
            handler.accept(decode(bytes), context);
        } catch (RuntimeException | Error failure) {
            PrototypeEngineering.LOGGER.error("Custom packet {} failed on {}", id, direction, failure);
            throw failure;
        }
    }

    public void sendToServer(T value) {
        requireDirection(PacketDirection.SERVERBOUND);
        InitNetwork.sendCustomToServer(id, encode(value));
    }

    public void sendTo(EntityPlayerMP player, T value) {
        requireDirection(PacketDirection.CLIENTBOUND);
        InitNetwork.sendCustomTo(player, id, encode(value));
    }

    public void sendToAll(T value) {
        requireDirection(PacketDirection.CLIENTBOUND);
        InitNetwork.sendCustomToAll(id, encode(value));
    }

    public void sendToDimension(int dimension, T value) {
        requireDirection(PacketDirection.CLIENTBOUND);
        InitNetwork.sendCustomToDimension(dimension, id, encode(value));
    }

    public void sendToAllAround(NetworkRegistry.TargetPoint target, T value) {
        requireDirection(PacketDirection.CLIENTBOUND);
        InitNetwork.sendCustomAround(target, id, encode(value));
    }

    public void sendToTracking(Entity entity, T value) {
        requireDirection(PacketDirection.CLIENTBOUND);
        InitNetwork.sendCustomTracking(entity, id, encode(value));
    }

    private void requireDirection(PacketDirection expected) {
        if (direction != expected) throw new IllegalStateException("Incorrect send direction for " + id);
        PacketRegistry.INSTANCE.requireRegistered(this);
    }
}
