package com.circulation.prototype_eng.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.CompositeByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.buffer.UnpooledByteBufAllocator;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.SequenceInputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.UUID;
import java.util.function.Consumer;

/** Ordered parts for research interface transfers. The final part terminates the transfer. */
public final class ResearchViewTransfer {
    static final int PART_BYTES = 16 * 1024;

    private ResearchViewTransfer() {
    }

    public static void send(Consumer<ByteBuf> encoder, Consumer<Part> recipient) {
        send(true, encoder, recipient);
    }

    static void send(boolean segmented, Consumer<ByteBuf> encoder, Consumer<Part> recipient) {
        var data = segmented ? new PartBuffer() : Unpooled.buffer(256);
        try {
            encoder.accept(data);
            var id = UUID.randomUUID();
            for (long index = 0; data.isReadable(); index++) {
                var bytes = readPart(data);
                recipient.accept(new Part(id, index, !data.isReadable(), bytes));
            }
        } finally {
            data.release();
        }
    }

    private static byte[] readPart(ByteBuf data) {
        int size = Math.min(data.readableBytes(), PART_BYTES);
        ByteBuf component = data;
        int start = 0;
        if (data instanceof PartBuffer parts) {
            int index = parts.toComponentIndex(data.readerIndex());
            component = parts.internalComponent(index);
            start = parts.toByteIndex(index);
        }
        if (component.capacity() == size && start == data.readerIndex() && component.array().length == size) {
            data.skipBytes(size);
            return component.array();
        }
        var bytes = new byte[size];
        data.readBytes(bytes);
        return bytes;
    }

    /** Keep random writes available until encoding succeeds, then hand off whole unpooled arrays. */
    private static final class PartBuffer extends CompositeByteBuf {
        private PartBuffer() {
            super(UnpooledByteBufAllocator.DEFAULT, false, Integer.MAX_VALUE);
        }

        @Override
        public CompositeByteBuf capacity(int newCapacity) {
            int size = capacity();
            if (newCapacity <= size) return super.capacity(newCapacity);
            while (size < newCapacity) {
                size += Math.min(newCapacity - size, PART_BYTES - size % PART_BYTES);
                super.capacity(size);
            }
            return this;
        }
    }

    public static void sendStream(StreamWriter encoder, Consumer<Part> recipient) {
        var parts = new PartOutput(recipient);
        try {
            encoder.write(new DataOutputStream(parts));
            parts.finish();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    @FunctionalInterface
    public interface StreamWriter {
        void write(DataOutputStream data) throws IOException;
    }

    @FunctionalInterface
    public interface StreamReader {
        void read(DataInputStream data) throws IOException;
    }

    private static final class PartOutput extends OutputStream {
        private final UUID id = UUID.randomUUID();
        private final Consumer<Part> recipient;
        private long index;
        private byte[] bytes = new byte[PART_BYTES];
        private int size;

        PartOutput(Consumer<Part> recipient) {
            this.recipient = recipient;
        }

        @Override
        public void write(int value) {
            flushFull();
            bytes[size++] = (byte) value;
        }

        @Override
        public void write(byte @NotNull [] source, int offset, int count) {
            while (count > 0) {
                flushFull();
                int available = Math.min(bytes.length - size, count);
                System.arraycopy(source, offset, bytes, size, available);
                size += available;
                offset += available;
                count -= available;
            }
        }

        private void flushFull() {
            if (size != bytes.length) return;
            recipient.accept(new Part(id, index++, false, bytes));
            bytes = new byte[PART_BYTES];
            size = 0;
        }

        private void finish() {
            recipient.accept(new Part(id, index, true, size == bytes.length ? bytes : Arrays.copyOf(bytes, size)));
        }
    }

    public record Part(UUID id, long index, boolean last, byte[] bytes) {
        public Part {
            if (index < 0 || bytes.length == 0 || bytes.length > PART_BYTES
                || !last && bytes.length != PART_BYTES)
                throw new IllegalArgumentException("Invalid research view part");
        }

        public static Part read(ByteBuf buffer) {
            final int header = 25;
            int size = buffer.readableBytes() - header;
            if (size <= 0 || size > PART_BYTES)
                throw new IllegalArgumentException("Invalid research view part length");
            var id = new UUID(buffer.readLong(), buffer.readLong());
            long index = buffer.readLong();
            int flags = buffer.readUnsignedByte();
            if (flags > 3 || (flags & 2) != 0 && size <= Short.BYTES) throw new IllegalArgumentException("Invalid research view part flags");
            boolean last = (flags & 1) != 0;
            boolean compressed = (flags & 2) != 0;
            int length = compressed ? buffer.readUnsignedShort() : size;
            if (length > PART_BYTES || !last && length != PART_BYTES)
                throw new IllegalArgumentException("Invalid research view part size");
            var bytes = new byte[buffer.readableBytes()];
            buffer.readBytes(bytes);
            return new Part(id, index, last, compressed ? PayloadGzip.decompress(bytes, length) : bytes);
        }

        public void write(ByteBuf buffer) {
            buffer.writeLong(id.getMostSignificantBits());
            buffer.writeLong(id.getLeastSignificantBits());
            buffer.writeLong(index);
            var encoded = PayloadGzip.compress(bytes);
            if (encoded == bytes) buffer.writeBoolean(last);
            else buffer.writeByte(last ? 3 : 2).writeShort(bytes.length);
            buffer.writeBytes(encoded);
        }
    }

    public static final class Assembly {
        private @Nullable UUID id;
        private long index;
        private @Nullable ObjectArrayList<byte[]> parts;

        public void clear() {
            parts = null;
            id = null;
            index = 0;
        }

        private @Nullable ObjectArrayList<byte[]> append(Part part) {
            if (part.index() == 0) {
                clear();
                id = part.id();
                parts = new ObjectArrayList<>();
            }
            var current = parts;
            if (current == null || !part.id().equals(id) || part.index() != index) {
                clear();
                throw new IllegalArgumentException("Out of order research view part");
            }
            current.add(part.bytes());
            index++;
            if (!part.last()) return null;
            clear();
            return current;
        }

        public void accept(Part part, Consumer<ByteBuf> complete) {
            if (part.index() == 0 && part.last()) {
                clear();
                var data = Unpooled.wrappedBuffer(part.bytes());
                try {
                    readView(complete, data);
                } finally {
                    data.release();
                }
                return;
            }
            var completed = append(part);
            if (completed == null) return;
            var data = Unpooled.compositeBuffer(completed.size());
            try {
                for (int i = 0; i < completed.size(); i++) data.addComponent(true, Unpooled.wrappedBuffer(completed.get(i)));
                readView(complete, data);
            } finally {
                data.release();
            }
        }

        private static void readView(Consumer<ByteBuf> complete, ByteBuf data) {
            complete.accept(data);
            if (data.isReadable()) throw new IllegalArgumentException("Trailing bytes in research view");
        }

        public void acceptStream(Part part, StreamReader complete) {
            var completed = append(part);
            if (completed == null) return;
            try (var data = new DataInputStream(new SequenceInputStream(new Enumeration<>() {
                private int cursor;

                @Override
                public boolean hasMoreElements() {
                    return cursor < completed.size();
                }

                @Override
                public InputStream nextElement() {
                    return new ByteArrayInputStream(completed.set(cursor++, null));
                }
            }))) {
                complete.read(data);
                if (data.read() != -1) throw new IllegalArgumentException("Trailing bytes in research view");
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}
