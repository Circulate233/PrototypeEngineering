package com.circulation.prototype_eng.integration.top;

import ae2.api.integrations.igtooltip.TooltipBuilder;
import ae2.api.integrations.igtooltip.TooltipContext;
import ae2.api.integrations.igtooltip.providers.BodyProvider;
import ae2.api.integrations.igtooltip.providers.ServerDataProvider;
import ae2.api.orientation.BlockOrientation;
import ae2.core.localization.LocalizationEnum;
import ae2.tile.AEBaseTile;
import com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistrationEvent;
import com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistry;
import com.circulation.prototype_eng.api.machine.MachineControllerHost;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.localization.MachineGuiText;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextFormatting;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.function.UnaryOperator;

import static com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistry.Mode.APPEND;
import static com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistry.Mode.REPLACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProbeInfoRegistryTest {
    private static NBTTagCompound roundTrip(NBTTagCompound source) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var output = new DataOutputStream(bytes)) {
            CompressedStreamTools.write(source, output);
        }
        try (var input = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            return CompressedStreamTools.read(input);
        }
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation("top_registry_test", path);
    }

    @Test
    void independentProviderScopesSurviveSerializationAndRenderCapturedValuesInRegistrationOrder() throws IOException {
        var registry = new ProbeInfoRegistry();
        var captured = new ObjectArrayList<String>();
        var tooltip = new RecordingTooltip();
        var hit = new Vec3d(0.25, 0.5, 0.75);
        registry.registerBlockEntity(BaseTile.class, APPEND, (_, tile, data) -> {
            captured.add("base");
            data.setLong("value", tile.value);
            data.setBoolean("ReplaceDefaults", true);
            var nested = new NBTTagCompound();
            nested.setString("text", "nested");
            data.setTag("nested", nested);
        }, (_, context, builder) -> {
            assertSame(hit, context.hitLocation());
            assertSame(tooltip, builder);
            assertEquals("nested", context.serverData().getCompoundTag("nested").getString("text"));
            builder.addLine("base:" + context.serverData().getLong("value"));
            context.serverData().setLong("value", -1);
        });
        registry.registerBlockEntity(TileEntity.class, APPEND, (_, _, data) -> {
            captured.add("all");
            data.setLong("value", 7);
        }, (_, context, builder) -> builder.addLine("all:" + context.serverData().getLong("value")));
        registry.registerBlockEntity(ChildTile.class, APPEND, (_, _, data) -> {
            captured.add("child");
            data.setLong("value", 9);
        }, (_, context, builder) -> builder.addLine("child:" + context.serverData().getLong("value")));
        registry.registerBlockEntity(OtherTile.class, REPLACE, (_, _, _) -> {
            throw new AssertionError("An unrelated tile provider must not capture");
        }, (_, _, _) -> {
            throw new AssertionError("An unrelated tile provider must not render");
        });
        registry.freeze();
        var tile = new ChildTile();
        tile.value = 5_000_000_007L;
        assertTrue(registry.hasProviders(tile));
        var result = registry.capture(tile, null);
        assertEquals(List.of("base", "all", "child"), captured);
        assertFalse(registry.replacesDefaults(result));
        assertTrue(tooltip.lines.isEmpty());
        var restored = roundTrip(result);
        assertEquals(result, restored);
        assertNotSame(result, restored);
        tile.value = 87;
        registry.buildTooltip(tile, new TooltipContext(restored, hit, null), tooltip);
        assertEquals(List.of("base:5000000007", "all:7", "child:9"), tooltip.lines);
    }

    @Test
    void replacementPreservesEveryOtherMatchingProviderAndDoesNotAffectUnmatchedEntities() {
        var registry = new ProbeInfoRegistry();
        var tooltip = new RecordingTooltip();
        registry.registerBlockEntity(BaseTile.class, APPEND, (_, _, _) -> {
        }, (_, _, builder) -> builder.addLine("before"));
        registry.registerBlockEntity(ChildTile.class, REPLACE, (_, _, _) -> {
        }, (_, _, builder) -> builder.addLine("replacement"));
        registry.registerBlockEntity(TileEntity.class, APPEND, (_, _, _) -> {
        }, (_, _, builder) -> builder.addLine("after"));
        registry.freeze();
        var tile = new ChildTile();
        var result = registry.capture(tile, null);
        assertTrue(registry.replacesDefaults(result));
        registry.buildTooltip(tile, new TooltipContext(result, Vec3d.ZERO, null), tooltip);
        assertEquals(List.of("before", "replacement", "after"), tooltip.lines);
        var unrelated = new OtherTile();
        var other = registry.capture(unrelated, null);
        assertFalse(registry.replacesDefaults(other));
        tooltip.lines.clear();
        registry.buildTooltip(unrelated, new TooltipContext(other, Vec3d.ZERO, null), tooltip);
        assertEquals(List.of("after"), tooltip.lines);
    }

    @Test
    void exactMachineProviderRunsAfterTileProvidersAndRenderingNeverReadsTheLiveMachineType() throws IOException {
        var registry = new ProbeInfoRegistry();
        var captured = new ObjectArrayList<String>();
        var tooltip = new RecordingTooltip();
        var type = MachineType.builder(id("machine"), MachineGuiText.MainPage, id("structure")).build();
        var tile = new ControllerTile(type);
        registry.registerMachine(type.id(), REPLACE, (_, host, data) -> {
            assertSame(tile, host);
            captured.add("machine");
            data.setString("value", "machine");
        }, (host, context, builder) -> {
            assertSame(tile, host);
            builder.addLine(context.serverData().getString("value"));
        });
        registry.registerBlockEntity(AEBaseTile.class, APPEND, (_, _, data) -> {
            captured.add("tile");
            data.setString("value", "tile");
        }, (_, context, builder) -> builder.addLine(context.serverData().getString("value")));
        registry.registerMachine(id("other"), REPLACE, (_, _, _) -> {
            throw new AssertionError("A different machine type must not capture");
        }, (_, _, _) -> {
            throw new AssertionError("A different machine type must not render");
        });
        registry.freeze();
        assertTrue(registry.hasProviders(tile));
        var result = roundTrip(registry.capture(tile, null));
        assertTrue(registry.replacesDefaults(result));
        assertEquals(List.of("tile", "machine"), captured);
        assertTrue(tooltip.lines.isEmpty());
        tile.forbidTypeRead = true;
        registry.buildTooltip(tile, new TooltipContext(result, Vec3d.ZERO, null), tooltip);
        assertEquals(List.of("tile", "machine"), tooltip.lines);
    }

    @Test
    void renderingRejectsAChangedMachineRegistrationAfterSerializedCapture() throws IOException {
        var type = MachineType.builder(id("server_machine"), MachineGuiText.MainPage, id("structure")).build();
        var tile = new ControllerTile(type);
        var server = new ProbeInfoRegistry();
        server.registerMachine(type.id(), APPEND, (_, _, data) -> data.setInteger("value", 31),
            (_, context, builder) -> builder.addLine(Integer.toString(context.serverData().getInteger("value"))));
        server.freeze();
        var captured = roundTrip(server.capture(tile, null));
        var client = new ProbeInfoRegistry();
        client.freeze();
        tile.forbidTypeRead = true;
        assertThrows(IllegalStateException.class,
            () -> client.buildTooltip(tile, new TooltipContext(captured, Vec3d.ZERO, null), new RecordingTooltip()));
    }

    @Test
    void hasProvidersRecognizesExactMachineIdsAndUnrelatedNonAeTileClasses() {
        var registry = new ProbeInfoRegistry();
        var registered = MachineType.builder(id("registered"), MachineGuiText.MainPage, id("structure")).build();
        var other = MachineType.builder(id("other"), MachineGuiText.MainPage, id("structure")).build();
        registry.registerMachine(registered.id(), APPEND, (_, _, _) -> {
        }, (_, _, _) -> {
        });
        registry.registerBlockEntity(BaseTile.class, APPEND, (_, _, _) -> {
        }, (_, _, _) -> {
        });
        registry.freeze();
        assertTrue(registry.hasProviders(new ControllerTile(registered)));
        assertFalse(registry.hasProviders(new ControllerTile(other)));
        assertTrue(registry.hasProviders(new ChildTile()));
        assertFalse(registry.hasProviders(new OtherTile()));
    }

    @Test
    void registrationFreezesBeforeUseAndRejectsDuplicateTargets() {
        var registry = new ProbeInfoRegistry();
        ServerDataProvider<Object> dataProvider = (_, _, _) -> {
        };
        BodyProvider<Object> bodyProvider = (_, _, _) -> {
        };
        var tile = new OtherTile();
        var context = new TooltipContext(new NBTTagCompound(), Vec3d.ZERO, null);
        var tooltip = new RecordingTooltip();
        assertThrows(IllegalStateException.class, () -> registry.hasProviders(tile));
        assertThrows(IllegalStateException.class, () -> registry.capture(tile, null));
        assertThrows(IllegalStateException.class, () -> registry.buildTooltip(tile, context, tooltip));
        registry.registerMachine(id("machine"), APPEND, dataProvider, bodyProvider);
        registry.registerBlockEntity(TileEntity.class, APPEND, dataProvider, bodyProvider);
        assertThrows(IllegalArgumentException.class, () -> registry.registerMachine(id("machine"), REPLACE, dataProvider, bodyProvider));
        assertThrows(IllegalArgumentException.class, () -> registry.registerBlockEntity(TileEntity.class, REPLACE, dataProvider, bodyProvider));
        registry.freeze();
        assertThrows(IllegalStateException.class, registry::freeze);
        assertThrows(IllegalStateException.class, () -> registry.registerMachine(id("later"), APPEND, dataProvider, bodyProvider));
        assertThrows(IllegalStateException.class, () -> registry.registerBlockEntity(OtherTile.class, APPEND, dataProvider, bodyProvider));
        assertTrue(registry.hasProviders(tile));
    }

    @Test
    void nullRegistrationInputsAndNullRequestInputsFailExplicitly() {
        var registry = new ProbeInfoRegistry();
        ServerDataProvider<Object> dataProvider = (_, _, _) -> {
        };
        BodyProvider<Object> bodyProvider = (_, _, _) -> {
        };
        assertThrows(NullPointerException.class, () -> registry.registerMachine(null, APPEND, dataProvider, bodyProvider));
        assertThrows(NullPointerException.class, () -> registry.registerMachine(id("mode"), null, dataProvider, bodyProvider));
        assertThrows(NullPointerException.class, () -> registry.registerMachine(id("data"), APPEND, null, bodyProvider));
        assertThrows(NullPointerException.class, () -> registry.registerMachine(id("body"), APPEND, dataProvider, null));
        assertThrows(NullPointerException.class, () -> registry.registerBlockEntity(null, APPEND, dataProvider, bodyProvider));
        assertThrows(NullPointerException.class, () -> registry.registerBlockEntity(TileEntity.class, null, dataProvider, bodyProvider));
        assertThrows(NullPointerException.class, () -> registry.registerBlockEntity(TileEntity.class, APPEND, null, bodyProvider));
        assertThrows(NullPointerException.class, () -> registry.registerBlockEntity(TileEntity.class, APPEND, dataProvider, null));
        registry.freeze();
        var tile = new OtherTile();
        var context = new TooltipContext(new NBTTagCompound(), Vec3d.ZERO, null);
        var tooltip = new RecordingTooltip();
        assertThrows(NullPointerException.class, () -> registry.hasProviders(null));
        assertThrows(NullPointerException.class, () -> registry.capture(null, null));
        assertThrows(NullPointerException.class, () -> registry.replacesDefaults(null));
        assertThrows(NullPointerException.class, () -> registry.buildTooltip(null, context, tooltip));
        assertThrows(NullPointerException.class, () -> registry.buildTooltip(tile, null, tooltip));
        assertThrows(NullPointerException.class, () -> registry.buildTooltip(tile, context, null));
    }

    @Test
    void emptyRegistryProducesIndependentDataAndTheEventExposesItsRegistry() {
        var registry = new ProbeInfoRegistry();
        assertSame(registry, new ProbeInfoRegistrationEvent(registry).registry());
        assertThrows(NullPointerException.class, () -> new ProbeInfoRegistrationEvent(null));
        registry.freeze();
        var tile = new OtherTile();
        assertFalse(registry.hasProviders(tile));
        var captured = registry.capture(tile, null);
        assertFalse(registry.replacesDefaults(captured));
        assertNotSame(captured, registry.capture(tile, null));
        var tooltip = new RecordingTooltip();
        registry.buildTooltip(tile, new TooltipContext(captured, Vec3d.ZERO, null), tooltip);
        assertTrue(tooltip.lines.isEmpty());
    }

    private static final class RecordingTooltip implements TooltipBuilder {
        private final ObjectArrayList<String> lines = new ObjectArrayList<>();

        @Override
        public String localize(LocalizationEnum text) {
            return localize(text.getTranslationKey());
        }

        @Override
        public String localize(String translationKey) {
            return "{" + translationKey + "}";
        }

        @Override
        public void addLine(String line) {
            lines.add(line);
        }

        @Override
        public void addLine(LocalizationEnum line) {
            addLine(localize(line));
        }

        @Override
        public void addLine(LocalizationEnum line, TextFormatting formatting) {
            addLine(formatting + localize(line));
        }

        @Override
        public void addLabel(LocalizationEnum label, String value) {
            addLine(localize(label) + ": " + value);
        }

        @Override
        public void addLabel(LocalizationEnum label, String value, TextFormatting valueFormatting) {
            addLabel(label, valueFormatting + value);
        }
    }

    private static class BaseTile extends TileEntity {
        long value;
    }

    private static final class ChildTile extends BaseTile {
    }

    private static final class OtherTile extends TileEntity {
    }

    private static final class ControllerTile extends AEBaseTile implements MachineControllerHost {
        private final MachineType type;
        private boolean forbidTypeRead;

        private ControllerTile(MachineType type) {
            this.type = type;
        }

        @Override
        public AEBaseTile blockEntity() {
            return this;
        }

        @Override
        public MachineType type() {
            if (forbidTypeRead) throw new AssertionError("Rendering must use the captured machine type");
            return type;
        }

        @Override
        public @Nullable MachineInstance machine() {
            throw new AssertionError("The registry must not read live machine state");
        }

        @Override
        public BlockOrientation orientation() {
            throw new AssertionError("The registry must not read controller orientation");
        }

        @Override
        public boolean formed() {
            throw new AssertionError("The registry must not read formation state");
        }

        @Override
        public void readGuiAtBoundary(Runnable read) {
            throw new AssertionError("The integration must establish the boundary before capture");
        }

        @Override
        public void transformOrientation(UnaryOperator<BlockOrientation> transformation) {
            throw new AssertionError("A display registry must not mutate its controller");
        }

        @Override
        public void placedBy(EntityLivingBase placer) {
            throw new AssertionError("A display registry must not place its controller");
        }

        @Override
        public void controllerBroken() {
            throw new AssertionError("A display registry must not break its controller");
        }
    }
}
