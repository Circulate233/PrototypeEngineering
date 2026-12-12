package com.circulation.prototype_eng.network.clientbound;

import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.network.ConnectionClientboundPacket;
import com.circulation.prototype_eng.network.PayloadGzip;
import com.circulation.prototype_eng.storage.HatchConfigurationSnapshot;
import io.netty.buffer.ByteBuf;

import java.util.Arrays;
import java.util.UUID;

public final class HatchConfigurationPacket extends ConnectionClientboundPacket {
    public static final int CHUNK_BYTES = 16 * 1024;
    private UUID session;
    private long sequence;
    private int totalBytes;
    private int index;
    private byte[] bytes;

    public HatchConfigurationPacket() {
    }

    public HatchConfigurationPacket(UUID session, long sequence, int totalBytes, int index, byte[] bytes) {
        this.session = session;
        this.sequence = sequence;
        this.totalBytes = totalBytes;
        this.index = index;
        if (bytes == null || bytes.length != expectedLength())
            throw new IllegalArgumentException("Invalid hatch configuration chunk size");
        this.bytes = PayloadGzip.compress(bytes);
    }

    public static HatchConfigurationPacket[] split(HatchConfigurationSnapshot snapshot, byte[] payload) {
        var parts = new HatchConfigurationPacket[Math.ceilDiv(payload.length, CHUNK_BYTES)];
        for (int i = 0; i < parts.length; i++) parts[i] = part(snapshot, payload, i);
        return parts;
    }

    public static HatchConfigurationPacket part(HatchConfigurationSnapshot snapshot, byte[] payload, int index) {
        return new HatchConfigurationPacket(snapshot.session(), snapshot.revision(), payload.length, index,
            payload.length <= CHUNK_BYTES ? payload : Arrays.copyOfRange(payload, index * CHUNK_BYTES, Math.min(payload.length, (index + 1) * CHUNK_BYTES)));
    }

    public UUID session() {
        return session;
    }

    public long sequence() {
        return sequence;
    }

    public int totalBytes() {
        return totalBytes;
    }

    public int index() {
        return index;
    }

    public int chunks() {
        return (totalBytes + CHUNK_BYTES - 1) / CHUNK_BYTES;
    }

    public byte[] bytes() {
        int expected = expectedLength();
        return bytes.length == expected ? bytes : PayloadGzip.decompress(bytes, expected);
    }

    private int expectedLength() {
        if (session == null || sequence < 0 || totalBytes <= 0 || totalBytes > HatchConfigurationSnapshot.MAX_BYTES
            || index < 0 || index >= chunks())
            throw new IllegalArgumentException("Invalid hatch configuration chunk bounds");
        return Math.min(CHUNK_BYTES, totalBytes - index * CHUNK_BYTES);
    }

    @Override
    protected void read(ByteBuf buffer) {
        if (buffer.readableBytes() < 36 || buffer.readableBytes() > CHUNK_BYTES + 36)
            throw new IllegalArgumentException("Invalid hatch configuration message length");
        session = new UUID(buffer.readLong(), buffer.readLong());
        sequence = buffer.readLong();
        totalBytes = buffer.readInt();
        index = buffer.readInt();
        int expected = expectedLength();
        int length = buffer.readInt();
        int size = buffer.readableBytes();
        if (size == 0 || (length < 0 ? length != -size : length != size || length != expected))
            throw new IllegalArgumentException("Invalid hatch configuration chunk length");
        var encoded = new byte[size];
        buffer.readBytes(encoded);
        bytes = length < 0 ? PayloadGzip.decompress(encoded, expected) : encoded;
    }

    @Override
    protected void write(ByteBuf buffer) {
        int expected = expectedLength();
        buffer.writeLong(session.getMostSignificantBits());
        buffer.writeLong(session.getLeastSignificantBits());
        buffer.writeLong(sequence);
        buffer.writeInt(totalBytes);
        buffer.writeInt(index);
        // A negative length marks gzip. The validated part index determines the exact original size.
        buffer.writeInt(bytes.length == expected ? bytes.length : -bytes.length);
        buffer.writeBytes(bytes);
    }

    @Override
    protected void handleClientConnection(Object connection) {
        PrototypeEngineering.proxy.receiveHatchConfiguration(this, connection);
    }
}
