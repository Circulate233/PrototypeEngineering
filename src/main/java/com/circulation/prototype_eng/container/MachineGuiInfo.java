package com.circulation.prototype_eng.container;

import ae2.container.guisync.PacketWritable;
import ae2.text.TextComponents;
import com.circulation.prototype_eng.api.gui.MachineGuiRegistry;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.machine.event.MachineGuiInfoEvent;
import com.circulation.prototype_eng.network.PayloadGzip;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.ITextComponent;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public final class MachineGuiInfo implements PacketWritable {
    private static final int MAX_BYTES = 64 * 1024;
    private static final int GZIP = 1 << 17;
    public static final MachineGuiInfo EMPTY = new MachineGuiInfo(new byte[0]);
    private final byte[] encoded;
    private final List<ITextComponent> lines;

    private MachineGuiInfo(byte[] encoded) {
        this.encoded = encoded;
        this.lines = List.of();
    }

    @SuppressWarnings("unused") // AE2 GuiSync constructs its client value from the packet.
    public MachineGuiInfo(ByteBuf data) {
        var packet = new PacketBuffer(data);
        int header = packet.readVarInt();
        boolean compressed = (header & GZIP) != 0;
        int length = header & ~GZIP;
        if (length < 0 || length > MAX_BYTES)
            throw new IllegalArgumentException("Invalid machine GUI information size: " + length);
        int size = compressed ? packet.readVarInt() : length;
        if (size > packet.readableBytes() || compressed && (size <= 0 || size >= length))
            throw new IllegalArgumentException("Invalid machine GUI payload size: " + size);
        byte[] bytes = new byte[size];
        packet.readBytes(bytes);
        this.encoded = compressed ? PayloadGzip.decompress(bytes, length) : bytes;
        if (length == 0) {
            this.lines = List.of();
        } else {
            var payload = new PacketBuffer(Unpooled.wrappedBuffer(encoded));
            try {
                var result = new ObjectArrayList<ITextComponent>();
                while (payload.isReadable())
                    result.add(Objects.requireNonNull(TextComponents.readFromPacket(payload), "Machine GUI information line"));
                this.lines = List.copyOf(result);
            } finally {
                payload.release();
            }
        }
    }

    static MachineGuiInfo capture(MachineType type, MachineInstance machine, EntityPlayer viewer, MachineGuiInfo previous) {
        var handlers = MachineGuiRegistry.infoHandlers(type.id());
        if (!type.hasGuiInfoHandlers() && handlers.isEmpty()) return EMPTY;
        machine.requirePersistenceBoundary();
        var lines = new ObjectArrayList<ITextComponent>();
        var event = new MachineGuiInfoEvent(machine, viewer, lines::add);
        if (type.hasGuiInfoHandlers()) type.dispatchEvent(event);
        for (int i = 0; i < handlers.size(); i++) handlers.get(i).accept(event);
        if (lines.isEmpty()) return EMPTY;
        var payload = new PacketBuffer(Unpooled.buffer(256, MAX_BYTES));
        try {
            for (int i = 0; i < lines.size(); i++) TextComponents.writeToPacket(payload, lines.get(i));
            int length = payload.readableBytes();
            int start = payload.arrayOffset() + payload.readerIndex();
            if (length == previous.encoded.length && Arrays.equals(previous.encoded, 0, length, payload.array(), start, start + length))
                return previous;
            byte[] encoded = new byte[length];
            payload.readBytes(encoded);
            return new MachineGuiInfo(encoded);
        } finally {
            payload.release();
        }
    }

    public List<ITextComponent> lines() {
        return lines;
    }

    @Override
    public void writeToPacket(ByteBuf data) {
        var packet = new PacketBuffer(data);
        byte[] payload = PayloadGzip.compress(encoded);
        if (payload != encoded) {
            packet.writeVarInt(GZIP | encoded.length);
            packet.writeVarInt(payload.length);
        } else packet.writeVarInt(encoded.length);
        packet.writeBytes(payload);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof MachineGuiInfo info && Arrays.equals(encoded, info.encoded);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(encoded);
    }
}
