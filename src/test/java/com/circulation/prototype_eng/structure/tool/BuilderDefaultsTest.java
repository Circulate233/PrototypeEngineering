package com.circulation.prototype_eng.structure.tool;

import ae2.api.orientation.BlockOrientation;
import com.circulation.prototype_eng.api.structure.StructureDisplay;
import com.circulation.prototype_eng.api.structure.StructureTransform;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class BuilderDefaultsTest {
    private static final StructureDisplay DISPLAY = new StructureDisplay("material", List.of(
        new StructureDisplay.BlockOption(new ResourceLocation("minecraft:stone"), 0, Map.of()),
        new StructureDisplay.BlockOption(new ResourceLocation("minecraft:dirt"), 0, Map.of()),
        new StructureDisplay.BlockOption(new ResourceLocation("minecraft:glass"), 0, Map.of())), null);

    @BeforeAll static void bootstrap() { Bootstrap.register(); }
    private static String option(int index) { return BuilderState.optionKey(DISPLAY.options().get(index)); }

    @Test void quickModeSwitchPreservesTheToolAndStoresOnlyTheEnabledFlag() {
        var tag = new NBTTagCompound();
        tag.setString("BuilderIdentity", "a-tool");
        tag.setString("BoundMachineId", "test:machine");
        var before = tag.copy();
        assertTrue(BuilderState.toggleQuickMode(tag));
        assertTrue(BuilderState.quickMode(tag));
        assertFalse(BuilderState.toggleQuickMode(tag));
        assertFalse(BuilderState.quickMode(tag));
        assertEquals(before, tag);
    }

    @Test void defaultsAreTransientAndExplicitToolChoicesHavePriority() {
        var original = new NBTTagCompound();
        var before = original.copy();
        var task = original.copy();
        var first = new BlockPos(1, 0, 0);
        var second = new BlockPos(2, 0, 0);
        var defaults = new BuilderDefaults(Map.of(DISPLAY.key(), option(1)),
            List.of(new BuilderDefaults.Cell(first, DISPLAY.key(), option(0)))).selection(BlockOrientation.NORTH_UP);
        assertSame(DISPLAY.options().get(0), defaults.choice(DISPLAY, first));
        assertSame(DISPLAY.options().get(1), defaults.choice(DISPLAY, second));
        var palette = new StructureBuildPlan.Palette(task, BlockOrientation.NORTH_UP, StructureTransform.of(BlockOrientation.NORTH_UP), defaults);
        assertSame(Blocks.STONE, palette.resolve(DISPLAY, first).getBlock());
        assertSame(Blocks.DIRT, palette.resolve(DISPLAY, second).getBlock());
        BuilderState.choose(task, DISPLAY.key(), option(2));
        var manual = new StructureBuildPlan.Palette(task, BlockOrientation.NORTH_UP, StructureTransform.of(BlockOrientation.NORTH_UP), defaults);
        assertSame(Blocks.GLASS, manual.resolve(DISPLAY, first).getBlock());
        BuilderState.chooseCell(task, first, DISPLAY.key(), option(0), BlockOrientation.NORTH_UP);
        var local = new StructureBuildPlan.Palette(task, BlockOrientation.NORTH_UP, StructureTransform.of(BlockOrientation.NORTH_UP), defaults);
        assertSame(Blocks.STONE, local.resolve(DISPLAY, first).getBlock());
        assertEquals(before, original);
    }

    @Test void defaultKeysSurviveAlternativeReorderingAndInvalidChoicesFail() {
        var defaults = new BuilderDefaults(Map.of(DISPLAY.key(), option(1)), List.of()).selection(BlockOrientation.NORTH_UP);
        var reordered = new StructureDisplay(DISPLAY.key(), List.of(DISPLAY.options().get(2), DISPLAY.options().get(0), DISPLAY.options().get(1)), null);
        assertSame(DISPLAY.options().get(1), defaults.choice(reordered, null));
        var invalid = new BuilderDefaults(Map.of(DISPLAY.key(), "unknown:block@0"), List.of()).selection(BlockOrientation.NORTH_UP);
        assertThrows(IllegalArgumentException.class, () -> invalid.choice(DISPLAY, null));
    }

    @Test void cellPreferencesOnlyApplyToTheirOwnMaterialAfterTheLayoutChanges() {
        var position = new BlockPos(1, 0, 0);
        var other = new StructureDisplay("another_material", DISPLAY.options(), null);
        var defaults = new BuilderDefaults(Map.of(other.key(), option(1)),
            List.of(new BuilderDefaults.Cell(position, DISPLAY.key(), option(2)))).selection(BlockOrientation.NORTH_UP);
        assertSame(DISPLAY.options().get(2), defaults.choice(DISPLAY, position));
        assertSame(DISPLAY.options().get(1), defaults.choice(other, position));
    }

    @Test void cellDefaultsRotateFromClientPreviewIntoTheServerOrientation() {
        var source = new BlockPos(2, 1, -3);
        var target = StructureTransform.between(BlockOrientation.NORTH_UP, BlockOrientation.EAST_UP).apply(source);
        var defaults = new BuilderDefaults(Map.of(), List.of(new BuilderDefaults.Cell(source, DISPLAY.key(), option(2))),
            BlockOrientation.NORTH_UP).selection(BlockOrientation.EAST_UP);
        assertSame(DISPLAY.options().get(2), defaults.choice(DISPLAY, target));
        assertSame(DISPLAY.options().get(0), defaults.choice(DISPLAY, source));
    }
}
