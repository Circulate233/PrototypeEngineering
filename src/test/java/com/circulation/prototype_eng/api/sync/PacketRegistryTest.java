package com.circulation.prototype_eng.api.sync;

import com.circulation.prototype_eng.api.persistence.ProcessResultNbt;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import io.netty.buffer.Unpooled;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentKeybind;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PacketRegistryTest {
    @Test
    void nativeTextSurvivesPacketAndSavedFailureWithItsArgumentsAndEvents() {
        var nested = new TextComponentString("42");
        nested.setStyle(new Style().setColor(TextFormatting.GOLD).setBold(true));
        var message = new TextComponentTranslation("test.parameterized", nested, "world");
        message.getStyle().setClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/help"));
        message.getStyle().setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentString("details")));
        message.appendSibling(new TextComponentKeybind("key.jump"));
        var registry = new PacketRegistry();
        var type = registry.register(new ResourceLocation("tests", "native_text"), Payload.class, PacketDirection.CLIENTBOUND,
            new PacketCodec<>() {
                @Override
                public void encode(PacketBuffer buffer, Payload value) {
                    buffer.writeLong(value.sequence());
                    buffer.writeTextComponent(value.message());
                }

                @Override
                public Payload decode(PacketBuffer buffer) throws IOException {
                    return new Payload(buffer.readLong(), buffer.readTextComponent());
                }
            }, (_, _) -> {
            });
        registry.freeze();
        var bytes = type.encode(new Payload(Long.MAX_VALUE, message));
        var restored = type.decode(bytes);
        assertEquals(Long.MAX_VALUE, restored.sequence());
        assertEquals(ITextComponent.Serializer.componentToJson(message), ITextComponent.Serializer.componentToJson(restored.message()));
        var failure = new ProcessResult.Failure(message);
        var decoded = ProcessResultNbt.INSTANCE.decode(ProcessResultNbt.INSTANCE.encode(failure));
        assertEquals(failure, decoded);
        var retained = new ProcessResult.Blocked(message, true);
        var restoredRetained = ProcessResultNbt.INSTANCE.decode(ProcessResultNbt.INSTANCE.encode(retained));
        assertTrue(restoredRetained.failed());
        assertEquals(retained, restoredRetained);
        assertEquals(ITextComponent.Serializer.componentToJson(message), ITextComponent.Serializer.componentToJson(decoded.message()));
        assertThrows(RuntimeException.class, () -> type.decode(Arrays.copyOf(bytes, bytes.length - 1)));
        assertThrows(IllegalArgumentException.class, () -> type.decode(Arrays.copyOf(bytes, bytes.length + 1)));
        assertThrows(IllegalArgumentException.class, () -> registry.require(type.id(), PacketDirection.SERVERBOUND));
        assertThrows(IllegalStateException.class, () -> registry.register(type.id(), Payload.class, PacketDirection.CLIENTBOUND, null, null));
    }

    @Test
    void legacyReasonsKeepTheirNativeTranslationArgumentsThroughSaveAndWire() throws IOException {
        var result = new ProcessResult.Blocked("tests.reason", List.of("first", "second"));
        var buffer = new PacketBuffer(Unpooled.buffer());
        try {
            buffer.writeTextComponent(result.message());
            var component = assertInstanceOf(TextComponentTranslation.class, buffer.readTextComponent());
            assertEquals("tests.reason", component.getKey());
            assertArrayEquals(new Object[]{"first", "second"}, component.getFormatArgs());
            assertEquals(result, ProcessResultNbt.INSTANCE.decode(ProcessResultNbt.INSTANCE.encode(result)));
        } finally {
            buffer.release();
        }
    }

    private record Payload(long sequence, ITextComponent message) {
    }
}
