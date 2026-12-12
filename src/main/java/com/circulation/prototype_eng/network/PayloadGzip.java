package com.circulation.prototype_eng.network;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** One independent gzip member per bounded network payload. */
public final class PayloadGzip {
    private static final int MIN_BYTES = 2 * 1024;
    private static final int MAX_BYTES = 64 * 1024;

    // RFC 1952, DEFLATE with no optional header fields. MTIME is zero and OS is unspecified.
    private static final byte[] HEADER = {0x1f, (byte) 0x8b, Deflater.DEFLATED, 0, 0, 0, 0, 0, 4, (byte) 0xff};
    private static final int TRAILER_BYTES = 8;
    private static final ThreadLocal<byte[]> SCRATCH = ThreadLocal.withInitial(() -> new byte[16 * 1024]);

    private PayloadGzip() {
    }

    private static int checksum(byte[] raw) {
        var crc = new CRC32();
        crc.update(raw);
        return (int) crc.getValue();
    }

    /** Returns the original array when the wire format should stay uncompressed. */
    public static byte[] compress(byte[] raw) {
        if (raw.length < MIN_BYTES || raw.length > MAX_BYTES) return raw;
        byte[] scratch = SCRATCH.get();
        if (scratch.length < raw.length) scratch = new byte[raw.length];
        // Leave room for the gzip envelope and the packet's length marker.
        int limit = raw.length - HEADER.length - TRAILER_BYTES - Integer.BYTES;
        int size;
        try (var compressor = new Deflater(Deflater.BEST_SPEED, true)) {
            compressor.setInput(raw);
            compressor.finish();
            size = compressor.deflate(scratch, HEADER.length, limit);
            if (!compressor.finished()) return raw;
        }
        byte[] encoded = Arrays.copyOf(scratch, HEADER.length + size + TRAILER_BYTES);
        System.arraycopy(HEADER, 0, encoded, 0, HEADER.length);
        ByteBuffer.wrap(encoded, HEADER.length + size, TRAILER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(checksum(raw)).putInt(raw.length);
        return encoded;
    }

    public static byte[] decompress(byte[] encoded, int expectedBytes) {
        if (expectedBytes > MAX_BYTES || encoded.length >= expectedBytes || encoded.length <= HEADER.length + TRAILER_BYTES
            || !Arrays.equals(encoded, 0, 4, HEADER, 0, 4))
            throw new IllegalArgumentException("Invalid gzip packet header or length");
        var trailer = ByteBuffer.wrap(encoded, encoded.length - TRAILER_BYTES, TRAILER_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        int crc = trailer.getInt();
        if (trailer.getInt() != expectedBytes) throw new IllegalArgumentException("Unexpected gzip packet size");

        var raw = new byte[expectedBytes];
        try (var inflater = new Inflater(true)) {
            // Include the trailer so the raw inflater can read ahead without allocating a padding byte.
            inflater.setInput(encoded, HEADER.length, encoded.length - HEADER.length);
            if (inflater.inflate(raw) != expectedBytes || !inflater.finished() || inflater.getRemaining() != TRAILER_BYTES
                || crc != checksum(raw))
                throw new IllegalArgumentException("Invalid gzip packet size, boundary or checksum");
        } catch (DataFormatException failure) {
            throw new IllegalArgumentException("Corrupt gzip packet payload", failure);
        }
        return raw;
    }
}
