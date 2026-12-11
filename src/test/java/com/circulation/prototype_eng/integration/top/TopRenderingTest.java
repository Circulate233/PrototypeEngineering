package com.circulation.prototype_eng.integration.top;

import ae2.api.integrations.theoneprobe.TopBlockContext;
import ae2.integration.modules.theoneprobe.TopTooltipBuilder;
import ae2.text.TextComponents;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenCustomTexts;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenText;
import crafttweaker.api.data.DataMap;
import crafttweaker.api.data.DataString;
import io.netty.buffer.Unpooled;
import mcjty.theoneprobe.api.IElementFactory;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.IProgressStyle;
import mcjty.theoneprobe.api.ITheOneProbe;
import mcjty.theoneprobe.api.ProbeMode;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.ServiceLoader;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class TopRenderingTest {
    @Test
    void aeServicePlacesNativeMessagesInTheOriginalRowAndKeepsLongProgress() {
        var previous = TopIntegration.nativeText;
        var factory = new AtomicReference<IElementFactory>();
        ITheOneProbe top = (ITheOneProbe) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{ITheOneProbe.class},
            (_, method, args) -> switch (method.getName()) {
                case "registerProbeConfigProvider" -> null;
                case "registerElementFactory" -> {
                    factory.set((IElementFactory) args[0]);
                    yield 29;
                }
                default -> throw new AssertionError("Unexpected native registration: " + method.getName());
            });
        List<Object> calls = new ArrayList<>();
        IProgressStyle style = (IProgressStyle) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IProgressStyle.class},
            (proxy, method, _) -> method.getReturnType() == IProgressStyle.class ? proxy : null);
        IProbeInfo info = (IProbeInfo) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IProbeInfo.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "text", "element" -> {
                    calls.add(args[0]);
                    yield proxy;
                }
                case "defaultProgressStyle" -> style;
                case "progress" -> {
                    calls.add(List.of(args[0], args[1]));
                    yield proxy;
                }
                default -> throw new AssertionError("Unexpected native output: " + method.getName());
            });
        try {
            var service = ServiceLoader.load(ae2.api.integrations.theoneprobe.TopIntegration.class).stream()
                                       .filter(candidate -> candidate.type() == TopRegistration.class).findFirst().orElseThrow().get();
            service.register(top);
            var rows = new NBTTagList();
            var message = new NBTTagCompound();
            message.setString("Source", "test.slot");
            message.setString("Component", "{\"translate\":\"test.failure\",\"with\":[\"argument\"]}");
            rows.appendTag(message);
            var energy = new NBTTagCompound();
            energy.setLong("Current", Long.MAX_VALUE - 1);
            energy.setLong("Maximum", Long.MAX_VALUE);
            energy.setTag("Parts", new NBTTagList());
            rows.appendTag(energy);
            var data = new NBTTagCompound();
            data.setTag("Rows", rows);
            var builder = new TopTooltipBuilder(new TopBlockContext(ProbeMode.NORMAL, info, null, null, null, null));
            DefaultProbeInfo.buildTooltip(data, builder);
            assertEquals(2, calls.size());
            var element = assertInstanceOf(TopTextComponent.class, calls.getFirst());
            assertEquals(List.of(Long.MAX_VALUE - 1, Long.MAX_VALUE), calls.getLast());
            var buffer = new PacketBuffer(Unpooled.buffer());
            try {
                element.toBytes(buffer);
                var decoded = Objects.requireNonNull(TextComponents.readFromPacket(buffer));
                assertEquals("test.slot", assertInstanceOf(TextComponentTranslation.class, decoded).getKey());
                assertEquals(TextFormatting.RED, decoded.getStyle().getColor());
                var reason = assertInstanceOf(TextComponentTranslation.class, decoded.getSiblings().getLast());
                assertEquals("test.failure", reason.getKey());
                assertArrayEquals(new Object[]{"argument"}, reason.getFormatArgs());
                assertEquals(0, buffer.readableBytes());
            } finally {
                buffer.release();
            }
            var type = ZenCustomTexts.register("top_test:message", value -> ZenText.literal(value.memberGet("text").asString()));
            var custom = type.create(new DataMap(Map.of("text", new DataString("custom payload")), true)).color("GREEN");
            var customElement = new TopTextComponent(custom.value());
            var customBuffer = new PacketBuffer(Unpooled.buffer());
            try {
                customElement.toBytes(customBuffer);
                var restored = factory.get().createElement(customBuffer);
                assertEquals(customElement.getID(), restored.getID());
                var verify = new PacketBuffer(Unpooled.buffer());
                try {
                    restored.toBytes(verify);
                    var text = Objects.requireNonNull(TextComponents.readFromPacket(verify));
                    assertEquals("custom payload", text.getUnformattedText());
                    assertEquals(TextFormatting.GREEN, text.getStyle().getColor());
                } finally {
                    verify.release();
                }
            } finally {
                customBuffer.release();
            }
        } finally {
            TopIntegration.nativeText = previous;
        }
    }
}
