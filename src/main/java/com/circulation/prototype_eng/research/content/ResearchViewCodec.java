package com.circulation.prototype_eng.research.content;

import com.circulation.prototype_eng.api.research.content.ResearchPage;
import com.circulation.prototype_eng.network.ResearchPayload;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

public final class ResearchViewCodec {
    private static final Gson JSON = new Gson();

    private ResearchViewCodec() {
    }

    public static void writeLayout(DataOutputStream data, ResearchOverviewLayout value) throws IOException {
        data.writeInt(value.pages().size());
        for (var entry : value.pages()) {
            var page = entry.page();
            writeText(data, entry.id());
            data.writeInt(page.priority());
            data.writeBoolean(page.manual());
            writeNullableText(data, page.title());
            var members = page.researches();
            if (members == null)
                throw new IllegalArgumentException("Research layout page lacks resolved members: " + entry.id());
            data.writeInt(members.size());
            for (var id : members) writeText(data, id.toString());
            data.writeInt(page.positions().size());
            for (var position : page.positions().entrySet()) {
                writeText(data, position.getKey());
                data.writeInt(position.getValue().x());
                data.writeInt(position.getValue().y());
            }
        }
        data.writeInt(value.nodes().size());
        for (var entry : value.nodes().entrySet()) {
            writeText(data, entry.getKey().toString());
            writeText(data, entry.getValue().title());
            var icon = entry.getValue().icon();
            writeNullableText(data, icon == null ? null : icon.toString());
        }
    }

    public static ResearchOverviewLayout readLayout(DataInputStream data) throws IOException {
        int pageCount = count(data);
        var pages = new ObjectArrayList<ResearchOverviewLayout.Page>();
        for (int i = 0; i < pageCount; i++) {
            var id = readText(data);
            int priority = data.readInt();
            boolean manual = data.readBoolean();
            var title = readNullableText(data);
            int memberCount = count(data);
            var members = new ObjectArrayList<ResourceLocation>();
            for (int member = 0; member < memberCount; member++) members.add(new ResourceLocation(readText(data)));
            int positionCount = count(data);
            var positions = new Object2ObjectOpenHashMap<String, ResearchPage.Position>();
            for (int position = 0; position < positionCount; position++) {
                var positionId = readText(data);
                if (positions.put(positionId, new ResearchPage.Position(data.readInt(), data.readInt())) != null)
                    throw new IllegalArgumentException("Duplicate research position: " + positionId);
            }
            pages.add(new ResearchOverviewLayout.Page(id, new ResearchPage(priority, manual, title, List.copyOf(members), positions)));
        }
        int nodeCount = count(data);
        var nodes = new Object2ObjectOpenHashMap<ResourceLocation, ResearchOverviewLayout.Node>();
        for (int i = 0; i < nodeCount; i++) {
            var id = new ResourceLocation(readText(data));
            var title = readText(data);
            var rawIcon = readNullableText(data);
            JsonObject icon = rawIcon == null ? null : JSON.fromJson(rawIcon, JsonObject.class);
            if (nodes.put(id, new ResearchOverviewLayout.Node(title, icon)) != null)
                throw new IllegalArgumentException("Duplicate research node: " + id);
        }
        return new ResearchOverviewLayout(List.copyOf(pages), Map.copyOf(nodes));
    }

    private static void writeText(DataOutputStream data, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        data.writeInt(bytes.length);
        data.write(bytes);
    }

    private static String readText(DataInputStream data) throws IOException {
        int size = count(data);
        byte[] bytes = data.readNBytes(size);
        if (bytes.length != size) throw new EOFException("Incomplete research layout text");
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static void writeNullableText(DataOutputStream data, @Nullable String text) throws IOException {
        data.writeBoolean(text != null);
        if (text != null) writeText(data, text);
    }

    private static @Nullable String readNullableText(DataInputStream data) throws IOException {
        return data.readBoolean() ? readText(data) : null;
    }

    private static int count(DataInputStream data) throws IOException {
        int size = data.readInt();
        if (size < 0) throw new IllegalArgumentException("Invalid research layout count");
        return size;
    }

    public static void writePositions(PacketBuffer buffer, Map<String, ResearchPage.Position> positions) {
        buffer.writeVarInt(positions.size());
        for (var entry : positions.entrySet()) {
            buffer.writeString(entry.getKey());
            buffer.writeInt(entry.getValue().x());
            buffer.writeInt(entry.getValue().y());
        }
    }

    public static Object2ObjectOpenHashMap<String, ResearchPage.Position> readPositions(PacketBuffer buffer) {
        int size = count(buffer);
        var positions = new Object2ObjectOpenHashMap<String, ResearchPage.Position>(size);
        for (int i = 0; i < size; i++) {
            var id = buffer.readString(32767);
            if (positions.put(id, new ResearchPage.Position(buffer.readInt(), buffer.readInt())) != null)
                throw new IllegalArgumentException("Duplicate research position: " + id);
        }
        return positions;
    }

    public static void writeNullableText(PacketBuffer buffer, @Nullable String text) {
        buffer.writeBoolean(text != null);
        if (text != null) ResearchPayload.writeText(buffer, text);
    }

    public static @Nullable String readNullableText(PacketBuffer buffer) {
        return buffer.readBoolean() ? ResearchPayload.readText(buffer) : null;
    }

    private static int count(PacketBuffer buffer) {
        int count = buffer.readVarInt();
        if (count < 0 || count > buffer.readableBytes())
            throw new IllegalArgumentException("Invalid research catalog count");
        return count;
    }
}
