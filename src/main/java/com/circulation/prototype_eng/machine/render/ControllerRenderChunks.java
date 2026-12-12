package com.circulation.prototype_eng.machine.render;

import com.circulation.prototype_eng.api.machine.render.MachineRenderSnapshot;
import com.circulation.prototype_eng.machine.ControllerDisplayData;
import com.circulation.prototype_eng.machine.data.MachineDataSnapshot;
import com.circulation.prototype_eng.machine.data.MachineDataSnapshotCodec;
import com.circulation.prototype_eng.network.PayloadGzip;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.nbt.NBTTagCompound;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * A bounded single pending payload; all native packets retain the original Display metadata.
 */
public final class ControllerRenderChunks {
    public static final int CHUNK_BYTES = 16 * 1024;
    @SuppressWarnings("unused") // Public allocation bound for native-channel consumers.
    public static final int MAX_CHUNKS = ControllerRenderSnapshotCodec.MAX_BYTES / CHUNK_BYTES;

    private ControllerRenderChunks() {
    }

    public static List<Part> split(MachineRenderSnapshot snapshot) {
        return split(ControllerRenderSnapshotCodec.encode(snapshot), snapshot.display(), snapshot.catalog());
    }

    /**
     * Independent Data sibling, sharing the exact render allocation/chunk/confirmation mechanics.
     */
    public static List<Part> split(MachineDataSnapshot snapshot, ControllerDisplayData display, UUID session) {
        if (snapshot.generation() != display.generation())
            throw new IllegalArgumentException("Foreign machine data attachment");
        return split(MachineDataSnapshotCodec.encode(snapshot), display, new MachineRenderSnapshot.CatalogToken(session, 0));
    }

    private static List<Part> split(byte[] bytes, ControllerDisplayData display, MachineRenderSnapshot.CatalogToken catalog) {
        int count = chunks(bytes.length);
        if (count == 1) return List.of(new Part(display, catalog, bytes.length, 0, bytes));
        var parts = new ObjectArrayList<Part>(count);
        for (int i = 0; i < count; i++)
            parts.add(new Part(display, catalog, bytes.length, i,
                Arrays.copyOfRange(bytes, i * CHUNK_BYTES, Math.min(bytes.length, (i + 1) * CHUNK_BYTES))));
        return parts;
    }

    private static int chunks(int bytes) {
        if (bytes <= 0 || bytes > ControllerRenderSnapshotCodec.MAX_BYTES)
            throw new IllegalArgumentException("Invalid machine render total byte length");
        return (bytes + CHUNK_BYTES - 1) / CHUNK_BYTES;
    }

    /**
     * Published payload bytes are borrowed read-only, including byte arrays exposed by encode().
     */
    public record Part(ControllerDisplayData display, MachineRenderSnapshot.CatalogToken catalog,
                       int totalBytes, int index, byte[] bytes) {
        public Part {
            if (bytes.length != expectedBytes(totalBytes, index))
                throw new IllegalArgumentException("Invalid machine render chunk size");
        }

        private static int expectedBytes(int total, int index) {
            if (index < 0 || index >= chunks(total))
                throw new IllegalArgumentException("Invalid machine render chunk index");
            return Math.min(CHUNK_BYTES, total - index * CHUNK_BYTES);
        }

        public static Part decode(ControllerDisplayData display, NBTTagCompound tag) {
            int total = tag.getInteger("Total");
            int index = tag.getInteger("Index");
            byte[] bytes;
            if (tag.hasKey("Gzip")) {
                if (tag.hasKey("Bytes")) throw new IllegalArgumentException("Ambiguous controller chunk encoding");
                bytes = PayloadGzip.decompress(tag.getByteArray("Gzip"), expectedBytes(total, index));
            } else bytes = tag.getByteArray("Bytes");
            return new Part(display, new MachineRenderSnapshot.CatalogToken(new UUID(tag.getLong("SessionMost"),
                tag.getLong("SessionLeast")), tag.getLong("CatalogSequence")), total, index, bytes);
        }

        public int count() {
            return chunks(totalBytes);
        }

        public NBTTagCompound encode() {
            var tag = new NBTTagCompound();
            tag.setLong("SessionMost", catalog.session().getMostSignificantBits());
            tag.setLong("SessionLeast", catalog.session().getLeastSignificantBits());
            tag.setLong("CatalogSequence", catalog.sequence());
            tag.setInteger("Total", totalBytes);
            tag.setInteger("Index", index);
            var encoded = PayloadGzip.compress(bytes);
            tag.setByteArray(encoded == bytes ? "Bytes" : "Gzip", encoded);
            return tag;
        }
    }

    public static final class Assembler {
        @Nullable
        private Part header;
        @Nullable
        private ControllerDisplayData withdrawnThrough;
        private byte @Nullable [][] parts;
        private byte @Nullable [][] acceptedParts;
        private int received;
        private boolean retired;
        private long generationFloor;

        /**
         * A sibling's valid native attachment header revokes older data without borrowing its sequence clock.
         */
        public void observeGeneration(long generation) {
            if (generation <= 0) throw new IllegalArgumentException("Invalid controller attachment generation");
            if (retired || generation <= generationFloor) return;
            generationFloor = generation;
            if (header != null && header.display().generation() < generationFloor) {
                parts = null;
                acceptedParts = null;
            }
        }

        public @Nullable Part header() {
            return header;
        }

        /**
         * Metadata-only revocation still establishes a sequence floor; late Render cannot revive it.
         */
        public boolean withdraw(ControllerDisplayData display) {
            if (retired) return false;
            if (withdrawnThrough != null && !display.follows(withdrawnThrough)) return false;
            if (header != null && !display.follows(header.display())) return false;
            withdrawnThrough = display;
            parts = null;
            acceptedParts = null;
            return true;
        }

        public boolean current(MachineRenderSnapshot snapshot) {
            return current(snapshot.display(), snapshot.catalog());
        }

        public boolean current(ControllerDisplayData display, MachineRenderSnapshot.CatalogToken token) {
            return !retired && display.generation() >= generationFloor && acceptedParts != null && header != null && header.display().equals(display) && header.catalog().equals(token);
        }

        public void retire() {
            retired = true;
            acceptedParts = null;
            parts = null;
            header = null;
            withdrawnThrough = null;
        }

        public @Nullable MachineRenderSnapshot receive(Part part) {
            return receive(part, false, ControllerRenderSnapshotCodec::decode,
                (snapshot, frozen) -> snapshot.display().equals(frozen.display()) && snapshot.catalog().equals(frozen.catalog()));
        }

        public @Nullable MachineDataSnapshot receiveData(Part part) {
            return receive(part, true, MachineDataSnapshotCodec::decode,
                (snapshot, frozen) -> snapshot.generation() == frozen.display().generation() && frozen.catalog().sequence() == 0);
        }

        private <T> @Nullable T receive(Part part, boolean replaceDataSession, Function<byte[], T> decode, BiPredicate<T, Part> matches) {
            if (retired || part.display().generation() < generationFloor) return null;
            if (withdrawnThrough != null && !part.display().follows(withdrawnThrough)) return null;
            if (header != null) {
                // Only Data may come from a new server TE while the exact client TE stays attached.
                // Its strictly newer generation revokes the old TE session; Render retains its session lock.
                if (!header.display().type().equals(part.display().type()) ||
                    !header.catalog().session().equals(part.catalog().session()) &&
                        (!replaceDataSession || part.display().generation() <= header.display().generation()))
                    return null;
                if (part.display().equals(header.display())) {
                    if (!part.catalog().equals(header.catalog()) || part.totalBytes() != header.totalBytes()) {
                        parts = null;
                        acceptedParts = null;
                        throw new IllegalArgumentException("Conflicting machine render chunk headers");
                    }
                    if (parts == null) {
                        if (acceptedParts != null) {
                            var frozen = acceptedParts;
                            if (!Arrays.equals(frozen[part.index()], part.bytes())) {
                                acceptedParts = null;
                                throw new IllegalArgumentException("Conflicting repeated completed machine render chunk");
                            }
                        }
                        return null; // Complete/poisoned sequence cannot be revived by replay.
                    }
                } else {
                    if (!part.display().follows(header.display()) || part.catalog().sequence() < header.catalog().sequence())
                        return null;
                    parts = null;
                    acceptedParts = null;
                }
            }
            if (parts == null) {
                header = part;
                parts = new byte[part.count()][];
                received = 0;
                acceptedParts = null;
            }
            byte[] bytes = part.bytes();
            byte[] previous = parts[part.index()];
            if (previous != null) {
                if (!Arrays.equals(previous, bytes)) {
                    parts = null;
                    acceptedParts = null;
                    throw new IllegalArgumentException("Conflicting repeated machine render chunk");
                }
                return null;
            }
            parts[part.index()] = bytes;
            if (++received != parts.length) return null;
            byte[] complete = bytes;
            if (parts.length > 1) {
                complete = new byte[part.totalBytes()];
                int offset = 0;
                for (var chunk : parts) {
                    System.arraycopy(chunk, 0, complete, offset, chunk.length);
                    offset += chunk.length;
                }
            }
            var completedParts = parts;
            parts = null;
            var snapshot = decode.apply(complete);
            if (!matches.test(snapshot, part))
                throw new IllegalArgumentException("Machine render payload differs from its frozen chunk header");
            acceptedParts = completedParts;
            return snapshot;
        }
    }
}
