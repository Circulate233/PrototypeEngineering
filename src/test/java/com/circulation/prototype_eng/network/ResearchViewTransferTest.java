package com.circulation.prototype_eng.network;

import com.circulation.prototype_eng.research.content.ResearchOverviewLayout;
import com.circulation.prototype_eng.research.content.ResearchViewCodec;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ResearchViewTransferTest {
    private static final int PREVIOUS_LIMIT = 8 * 1024 * 1024;

    @Test
    void largeResearchLayoutAppearsOnlyAfterTheFinalPart() {
        var research = new ResourceLocation("test", "large");
        var layout = new ResearchOverviewLayout(List.of(), Map.of(research,
            new ResearchOverviewLayout.Node("研究".repeat(PREVIOUS_LIMIT / 6 + 1), null)));
        var incoming = new ResearchViewTransfer.Assembly();
        var received = new AtomicReference<ResearchOverviewLayout>();
        ResearchViewTransfer.sendStream(data -> ResearchViewCodec.writeLayout(data, layout), part -> {
            incoming.acceptStream(part, data -> received.set(ResearchViewCodec.readLayout(data)));
            if (!part.last()) assertNull(received.get());
        });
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
