package com.circulation.prototype_eng.integration.crafttweaker.text;

import ae2.mixins.TextComponentSerializerMixin;
import ae2.text.CustomTextComponents;
import ae2.text.ICustomTextComponent;
import ae2.text.TextComponentItemStack;
import ae2.text.TextComponents;
import com.circulation.prototype_eng.integration.crafttweaker.sync.ZenPacketBuffer;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import crafttweaker.api.data.DataInt;
import crafttweaker.api.data.DataMap;
import crafttweaker.api.data.DataString;
import crafttweaker.api.minecraft.CraftTweakerMC;
import io.netty.buffer.Unpooled;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZenCustomTextsTest {
    private static Gson aeSerializer() throws Exception {
        var hooks = new TextComponentSerializerMixin();
        var encode = hooks.getClass().getDeclaredMethod("ae2_serializeCustom",
            ITextComponent.class, Type.class,
            JsonSerializationContext.class,
            CallbackInfoReturnable.class);
        var decode = hooks.getClass().getDeclaredMethod("ae2_deserializeCustom",
            JsonElement.class, Type.class,
            JsonDeserializationContext.class,
            CallbackInfoReturnable.class);
        encode.setAccessible(true);
        decode.setAccessible(true);
        class Adapter extends ITextComponent.Serializer {
            @Override
            public JsonElement serialize(ITextComponent value,
                                         Type type, JsonSerializationContext context) {
                var callback = new CallbackInfoReturnable<JsonElement>("serialize", true);
                invoke(encode, value, type, context, callback);
                return callback.isCancelled() ? callback.getReturnValue() : super.serialize(value, type, context);
            }

            @Override
            public ITextComponent deserialize(JsonElement value,
                                              Type type, JsonDeserializationContext context) {
                var callback = new CallbackInfoReturnable<ITextComponent>("deserialize", true);
                invoke(decode, value, type, context, callback);
                return callback.isCancelled() ? callback.getReturnValue() : super.deserialize(value, type, context);
            }

            private void invoke(Method method, Object... args) {
                try {
                    method.invoke(hooks, args);
                } catch (ReflectiveOperationException failure) {
                    throw new AssertionError("AE serializer hook failed", failure);
                }
            }
        }
        return new GsonBuilder()
            .registerTypeHierarchyAdapter(ITextComponent.class, new Adapter())
            .registerTypeHierarchyAdapter(Style.class, new Style.Serializer()).create();
    }

    @Test
    void compoundStateSnapshotsAndDecorationsSurviveAeJsonAndPacketCodecs() {
        var type = ZenCustomTexts.register("script_text:compound",
            data -> ZenText.literal("n=" + data.memberGet("count").asInt()));
        var mutable = new DataMap(new HashMap<>(Map.of("count", new DataInt(7))), false);
        var text = type.create(mutable).color("RED").append(ZenText.literal("!"));
        mutable.memberSet("count", new DataInt(99));
        assertEquals("n=7!", text.plain());
        assertThrows(UnsupportedOperationException.class, () -> text.customData().memberSet("count", new DataInt(11)));
        var component = assertInstanceOf(ICustomTextComponent.class, text.value());
        var jsonCopy = CustomTextComponents.decodeJson(type.id(), component.writeJson());
        assertEquals("n=7", jsonCopy.getUnformattedText());
        assertSame(type, ZenCustomTexts.get(type.id()));

        var buffer = new PacketBuffer(Unpooled.buffer());
        try {
            TextComponents.writeToPacket(buffer, component);
            buffer.writeInt(1234);
            var decoded = Objects.requireNonNull(TextComponents.readFromPacket(buffer));
            assertEquals("n=7!", decoded.getUnformattedText());
            assertEquals(TextFormatting.RED, decoded.getStyle().getColor());
            assertEquals(1234, buffer.readInt());
            assertEquals(1, buffer.refCnt());
        } finally {
            buffer.release();
        }
    }

    @Test
    void builtinItemTextKeepsItsNativeTypeNbtAndDecorations() {
        Bootstrap.register();
        var stack = new ItemStack(Items.IRON_INGOT);
        stack.setStackDisplayName("Named ingot");
        var text = ZenText.item(CraftTweakerMC.getIItemStack(stack))
                          .bold(true).append(ZenText.literal("!"));
        stack.setStackDisplayName("Changed");
        assertEquals("item_stack", text.customType());
        assertEquals("Named ingot!", text.plain());
        var buffer = new PacketBuffer(Unpooled.buffer());
        try {
            TextComponents.writeToPacket(buffer, text.value());
            var decoded = Objects.requireNonNull(TextComponents.readFromPacket(buffer));
            assertInstanceOf(TextComponentItemStack.class, decoded);
            assertEquals("Named ingot!", decoded.getUnformattedText());
            assertTrue(decoded.getStyle().getBold());
        } finally {
            buffer.release();
        }
    }

    @Test
    void customCodecsUseTheAeRegistryAndReleaseOnlyTheirBorrowedScope() {
        var writes = new AtomicInteger();
        var reads = new AtomicInteger();
        var writeScope = new AtomicReference<ZenPacketBuffer>();
        var readScope = new AtomicReference<ZenPacketBuffer>();
        var type = ZenCustomTexts.register("script_text:codec", data -> ZenText.literal(data.asString()),
            data -> {
                var json = new JsonObject();
                json.addProperty("label", data.asString());
                return json.toString();
            },
            json -> new DataString(ZenCustomTexts.object(json).get("label").getAsString()),
            (buffer, data) -> {
                writeScope.set(buffer);
                writes.incrementAndGet();
                buffer.writeString(data.asString());
            },
            buffer -> {
                readScope.set(buffer);
                reads.incrementAndGet();
                return new DataString(buffer.readString(1024));
            });
        var text = type.create(new DataString("payload"));
        var component = assertInstanceOf(ICustomTextComponent.class, text.value());
        assertEquals("payload", ZenCustomTexts.decodeJson(type.id(), component.writeJson().toString()).plain());
        var buffer = new PacketBuffer(Unpooled.buffer());
        try {
            TextComponents.writeToPacket(buffer, component);
            var decoded = Objects.requireNonNull(TextComponents.readFromPacket(buffer));
            assertEquals("payload", decoded.getUnformattedText());
            assertEquals(1, writes.get());
            assertEquals(1, reads.get());
            assertEquals(1, buffer.refCnt());
            assertThrows(IllegalStateException.class, () -> writeScope.get().writeInt(1));
            assertThrows(IllegalStateException.class, () -> readScope.get().readInt());
            buffer.writeInt(9);
            assertEquals(9, buffer.readInt());
        } finally {
            buffer.release();
        }
    }

    @Test
    void actualAeSerializerHooksPreserveNestedCustomComponentsStylesAndTranslationArguments() throws Exception {
        var type = ZenCustomTexts.register("script_text:nested", data -> ZenText.literal("n=" + data.memberGet("count").asInt()));
        var first = type.create(new DataMap(Map.of("count", new DataInt(7)), true)).color("RED");
        var second = type.create(new DataMap(Map.of("count", new DataInt(8)), true));
        var input = ZenText.translateComponents("script_text.message", new ZenText[]{first})
                           .append(second).hover("SHOW_TEXT", first);
        var gson = aeSerializer();
        var json = gson.toJson(input.value(), ITextComponent.class);
        var decoded = assertInstanceOf(TextComponentTranslation.class,
            gson.fromJson(json, ITextComponent.class));
        var argument = assertInstanceOf(ICustomTextComponent.class, decoded.getFormatArgs()[0]);
        assertEquals(type.id(), argument.getTypeId());
        assertEquals("n=7", argument.getUnformattedText());
        assertEquals(TextFormatting.RED, argument.getStyle().getColor());
        assertEquals("n=8", assertInstanceOf(ICustomTextComponent.class, decoded.getSiblings().getFirst()).getUnformattedText());
        assertEquals("n=7", Objects.requireNonNull(decoded.getStyle().getHoverEvent()).getValue().getUnformattedText());
    }

    @Test
    void invalidRegistrationsAndBrokenCallbacksFailWithoutChangingTheRegisteredType() {
        var original = ZenCustomTexts.register("script_text:duplicate", data -> ZenText.literal("original"));
        assertThrows(IllegalArgumentException.class,
            () -> ZenCustomTexts.register("script_text:duplicate", data -> ZenText.literal("replacement")));
        assertSame(original, ZenCustomTexts.get("script_text:duplicate"));
        assertThrows(NullPointerException.class, () -> ZenCustomTexts.get("script_text:missing"));
        assertThrows(IllegalArgumentException.class, () -> ZenCustomTexts.decodeJson(original.id(), "[]"));
        assertThrows(IllegalArgumentException.class, () ->
            ((ICustomTextComponent) original.create(new DataString("wrong state")).value()).writeJson());
        var broken = ZenCustomTexts.register("script_text:broken", data -> {
            throw new IllegalStateException("Renderer failed");
        });
        assertThrows(IllegalStateException.class, () -> broken.create(new DataMap(Map.of(), true)).plain());
        assertThrows(IllegalStateException.class, () -> ZenText.literal("plain").customData());
    }
}
