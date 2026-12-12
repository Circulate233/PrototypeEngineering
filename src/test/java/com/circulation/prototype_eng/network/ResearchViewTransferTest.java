package com.circulation.prototype_eng.network;

import com.circulation.prototype_eng.research.content.ResearchOverviewLayout;
import com.circulation.prototype_eng.research.content.ResearchViewCodec;
import io.netty.buffer.Unpooled;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResearchViewTransferTest {
    private static final int PREVIOUS_LIMIT = 8 * 1024 * 1024;

    @Test
    void gzipInteroperatesWithJdkAndRejectsIncorrectSizesChecksumsAndExtraMembers() throws IOException {
        var raw = "研究页面".repeat(800).getBytes(StandardCharsets.UTF_8);
        byte[] encoded = PayloadGzip.compress(raw);
        try (var input = new GZIPInputStream(new ByteArrayInputStream(encoded))) {
            assertArrayEquals(raw, input.readAllBytes());
        }
        var bytes = new ByteArrayOutputStream();
        try (var output = new GZIPOutputStream(bytes)) {
            output.write(raw);
        }
        assertArrayEquals(raw, PayloadGzip.decompress(bytes.toByteArray(), raw.length));
        bytes.write(encoded);
        assertThrows(IllegalArgumentException.class, () -> PayloadGzip.decompress(bytes.toByteArray(), raw.length));
        assertThrows(IllegalArgumentException.class, () -> PayloadGzip.decompress(encoded, raw.length - 1));
        encoded[encoded.length - 8] ^= 1;
        assertThrows(IllegalArgumentException.class, () -> PayloadGzip.decompress(encoded, raw.length));
    }

    @Test
    void delayedDeliveryPreservesCrossPartLengthPatchesAndNeverPublishesFailedEncodes() {
        checkDelayedDelivery(true);
        checkDelayedDelivery(false);
    }

    private static void checkDelayedDelivery(boolean segmented) {
        var parts = new ArrayList<ResearchViewTransfer.Part>();
        byte[] payload = new byte[ResearchViewTransfer.PART_BYTES * 3 - 2];
        new Random(27).nextBytes(payload);
        assertThrows(IllegalStateException.class, () -> ResearchViewTransfer.send(segmented, bytes -> {
            bytes.writeBytes(payload);
            throw new IllegalStateException("Failed to encode the final field");
        }, parts::add));
        assertTrue(parts.isEmpty());

        int prefix = ResearchViewTransfer.PART_BYTES - 2;
        ResearchViewTransfer.send(segmented, bytes -> {
            bytes.writeZero(prefix);
            bytes.writeInt(0);
            bytes.writeBytes(payload);
            bytes.setInt(prefix, payload.length);
        }, parts::add);
        var result = new AtomicReference<byte[]>();
        var incoming = new ResearchViewTransfer.Assembly();
        for (var part : parts) incoming.accept(part, bytes -> {
            bytes.skipBytes(prefix);
            var copy = new byte[bytes.readInt()];
            bytes.readBytes(copy);
            result.set(copy);
        });
        assertArrayEquals(payload, result.get());
    }

    @Test
    void largeResearchLayoutAppearsOnlyAfterTheFinalPart() {
        var research = new ResourceLocation("test", "large");
        var layout = new ResearchOverviewLayout(List.of(), Map.of(research,
            new ResearchOverviewLayout.Node("研究".repeat(PREVIOUS_LIMIT / 6 + 1), null)));
        var incoming = new ResearchViewTransfer.Assembly();
        var received = new AtomicReference<ResearchOverviewLayout>();
        var buffer = Unpooled.buffer();
        try {
            ResearchViewTransfer.sendStream(data -> ResearchViewCodec.writeLayout(data, layout), part -> {
                part.write(buffer.clear());
                incoming.acceptStream(ResearchViewTransfer.Part.read(buffer), data -> received.set(ResearchViewCodec.readLayout(data)));
                if (!part.last()) assertNull(received.get());
            });
        } finally {
            buffer.release();
        }
        assertEquals(layout, received.get());
    }

    @Test
    void interfaceRepliesHaveNoDirectorySizeLimit() {
        byte[] detail = new byte[PREVIOUS_LIMIT + 1];
        detail[detail.length - 1] = 23;
        var incoming = new ResearchViewTransfer.Assembly();
        var received = new AtomicReference<Integer>();
        ResearchViewTransfer.send(data -> data.writeBytes(detail), part -> incoming.accept(part, data -> {
            data.skipBytes(detail.length - 1);
            received.set((int) data.readUnsignedByte());
        }));
        assertEquals(23, received.get());
    }
}
