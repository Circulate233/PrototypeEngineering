package com.circulation.prototype_eng.container;

import com.circulation.prototype_eng.api.gui.MachineGuiRegistry;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.machine.event.MachineGuiInfoEvent;
import io.netty.buffer.Unpooled;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MachineGuiInfoTest {
    @Test
    void publishesOrderedTextResultsAndOnlyChangesWhenTheWireContentChanges() {
        var id = new ResourceLocation("test", "gui_transport");
        var machine = new MachineInstance();
        var counter = new AtomicInteger();
        var first = new TextComponentString("first");
        var type = MachineType.builder(id, () -> "test.gui", id)
            .onEvent(MachineGuiInfoEvent.class, event -> event.addLine(first))
            .onEvent(MachineGuiInfoEvent.class, event -> {
                var text = new TextComponentTranslation("test.gui.counter", counter.get());
                text.getStyle().setColor(TextFormatting.AQUA);
                event.addLine(text);
            }).build();
        assertFalse(MachineType.builder(id, () -> "test.gui", id).build().hasGuiInfoHandlers());
        assertTrue(type.hasGuiInfoHandlers());
        MachineGuiRegistry.registerInfo(id, event -> event.addLine("extension"));
        var initial = MachineGuiInfo.capture(type, machine, null, MachineGuiInfo.EMPTY);
        assertEquals(initial, MachineGuiInfo.capture(type, machine, null, initial));
        first.getStyle().setColor(TextFormatting.RED);
        var recolored = MachineGuiInfo.capture(type, machine, null, initial);
        assertNotEquals(initial, recolored);
        counter.incrementAndGet();
        assertNotEquals(recolored, MachineGuiInfo.capture(type, machine, null, recolored));

        var buffer = Unpooled.buffer();
        try {
            initial.writeToPacket(buffer);
            buffer.writeInt(72);
            var client = new MachineGuiInfo(buffer);
            assertEquals(72, buffer.readInt());
            assertEquals(initial, client);
            var translated = assertInstanceOf(TextComponentTranslation.class, client.lines().get(1));
            assertEquals(List.of("first", "test.gui.counter", "extension"),
                List.of(client.lines().getFirst().getUnformattedText(), translated.getKey(), client.lines().getLast().getUnformattedText()));
            assertEquals(TextFormatting.AQUA, translated.getStyle().getColor());
            assertEquals("0", translated.getFormatArgs()[0].toString());
        } finally {
            buffer.release();
        }
    }
}
