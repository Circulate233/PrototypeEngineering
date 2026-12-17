package com.circulation.prototype_eng.network;

import com.circulation.prototype_eng.structure.tool.*;
import com.circulation.prototype_eng.api.structure.StructureDisplay;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class BuilderTaskRequestTest {
    @Test void largeDefaultSelectionsRoundTripThroughCompressedPartsWithoutMutatingTheTool() {
        var tag = new NBTTagCompound();
        BuilderState.bind(tag, -2, new BlockPos(3, -64, 4), "test:machine", "test:structure");
        var before = tag.copy();
        String option = BuilderState.optionKey(new StructureDisplay.BlockOption(new ResourceLocation("minecraft:stone"), 0, Map.of()));
        var materials = new HashMap<String, String>();
        for (int i = 0; i < 5000; i++) materials.put("structure:material@" + i + ",0,0", option);
        var slices = new it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<String>();
        slices.put("0/1", 5);
        var defaults = new BuilderDefaults(materials, List.of(new BuilderDefaults.Cell(new BlockPos(2, 3, 4), "local", option)),
            ae2.api.orientation.BlockOrientation.EAST_UP, slices);
        var request = new BuilderTaskRequest(2, tag, "", defaults);
        var parts = new ArrayList<ResearchViewTransfer.Part>();
        ResearchViewTransfer.send(request::toBytes, parts::add);
        assertTrue(parts.size() > 1);
        var assembly = new ResearchViewTransfer.Assembly();
        var received = new ArrayList<BuilderTaskRequest>();
        for (var part : parts) {
            var wire = Unpooled.buffer();
            try {
                part.write(wire);
                var decoded = ResearchViewTransfer.Part.read(wire);
                assembly.accept(decoded, body -> {
                    var restored = new BuilderTaskRequest();
                    restored.fromBytes(body);
                    received.add(restored);
                });
            } finally { wire.release(); }
        }
        assertEquals(1, received.size());
        var gson = new Gson();
        assertEquals(gson.fromJson(gson.toJson(request), JsonObject.class), gson.fromJson(gson.toJson(received.getFirst()), JsonObject.class));
        assertEquals(before, tag);
    }

    @Test void malformedOrTrailingPayloadNeverProducesAnAcceptedRequest() {
        var tag = new NBTTagCompound();
        BuilderState.bind(tag, 0, BlockPos.ORIGIN, "test:machine", "test:structure");
        var request = new BuilderTaskRequest(0, tag, "", BuilderDefaults.EMPTY);
        var body = Unpooled.buffer();
        try {
            request.toBytes(body);
            body.writeByte(1);
            assertThrows(IllegalArgumentException.class, () -> new BuilderTaskRequest().fromBytes(body));
            body.clear();
            body.writeInt(0);
            assertThrows(IndexOutOfBoundsException.class, () -> new BuilderTaskRequest().fromBytes(body));
        } finally { body.release(); }
    }
}
