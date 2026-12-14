package com.circulation.prototype_eng.structure.tool;

import ae2.api.orientation.BlockOrientation;
import com.circulation.prototype_eng.api.client.structure.StructurePreviewModel;
import com.circulation.prototype_eng.api.client.structure.StructurePreviewPath;
import com.circulation.prototype_eng.api.client.structure.StructurePreviewSettings;
import com.circulation.prototype_eng.api.structure.StructureAnchorRotation;
import com.circulation.prototype_eng.api.structure.StructureCatalog;
import com.circulation.prototype_eng.api.structure.StructureCatalogView;
import com.circulation.prototype_eng.api.structure.StructureConstructionRegistry;
import com.circulation.prototype_eng.api.structure.StructureDefinitions;
import com.circulation.prototype_eng.api.structure.StructureDisplay;
import com.circulation.prototype_eng.api.structure.StructurePattern;
import com.circulation.prototype_eng.api.structure.StructurePreviewProvider;
import com.circulation.prototype_eng.api.structure.StructureTransform;
import com.circulation.prototype_eng.client.preview.StructurePreviewExpansion;
import com.circulation.prototype_eng.util.BlockPos2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.objects.Object2IntMaps;
import net.minecraft.block.BlockFurnace;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureBuildPlanTest {
    private static final ResourceLocation ROOT = new ResourceLocation("test", "root"), CHILD = new ResourceLocation("test", "child");

    @Test
    void paletteKeepsPositionAndOrientationOverridesSeparateFromSharedMaterials() {
        Bootstrap.register();
        var stone = StructureDisplay.BlockOption.of(Blocks.STONE.getDefaultState(), Map.of());
        var glass = StructureDisplay.BlockOption.of(Blocks.GLASS.getDefaultState(), Map.of());
        var display = new StructureDisplay("wall", List.of(stone, glass), null);
        var settings = new NBTTagCompound();
        var north = BlockOrientation.NORTH_UP;
        var west = BlockOrientation.WEST_UP;
        BuilderState.choose(settings, display.key(), BuilderState.optionKey(glass));
        BuilderState.chooseCell(settings, BlockPos.ORIGIN, display.key(), BuilderState.optionKey(stone), north);
        var palette = new StructureBuildPlan.Palette(settings, north, StructureTransform.between(north, north));
        assertEquals(Blocks.GLASS.getDefaultState(), palette.resolve(display, BlockPos.ORIGIN.up()));
        assertEquals(Blocks.STONE.getDefaultState(), palette.resolve(display, BlockPos.ORIGIN));
        assertEquals(Blocks.GLASS.getDefaultState(), palette.resolve(display, BlockPos.ORIGIN.down()));
        var rotated = new StructureBuildPlan.Palette(settings, west, StructureTransform.between(north, west));
        assertEquals(Blocks.GLASS.getDefaultState(), rotated.resolve(display, BlockPos.ORIGIN));
        var missing = new StructureDisplay.BlockOption(new ResourceLocation("test", "missing"), 0, Map.of());
        assertNull(palette.resolve(new StructureDisplay("unknown", List.of(missing), null), BlockPos.ORIGIN));
    }

    @Test
    void groupedWorkPreservesSupportsAndReversesHeightAndGroupsForDismantling() {
        var shape = new StructureBuildPlan.LayoutCache().request(view(), ROOT, BlockOrientation.NORTH_UP,
            Object2IntMaps.singleton("0", 3)).join();
        var cells = shape.cells();
        var build = new StructureBuildPlan.GroupedOrder<Integer>(2, false);
        var remove = new StructureBuildPlan.GroupedOrder<Integer>(2, true);
        assertEquals(List.of(0, 2, 2, 4, 4, 4), Arrays.stream(cells).map(c -> c.position().getY()).toList());
        for (int index : shape.columns()) {
            if (cells[index].position().getX() == 0) build.add(0, index);
        }
        for (int index = 0; index < cells.length; index++) {
            var pos = cells[index].position();
            if (pos.getX() != 0) build.add(pos.getZ(), index);
            remove.add(pos.getZ(), index);
        }
        assertEquals(List.of(3, 1, 0, 2, 4, 5), drain(build));
        assertEquals(List.of(5, 4, 3, 2, 1, 0), drain(remove));
    }

    @Test
    void aTallLayoutKeepsVerticalSupportAndDoesNotJoinOppositeHeightLimits() {
        var low = new BlockPos(1, 0, 0);
        var step = new BlockPos(0, BlockPos2ObjectMap.MAX_Y - BlockPos2ObjectMap.MIN_Y - 1, 0);
        var node = new StructureCatalogView.Node(ROOT, BlockOrientation.NORTH_UP, false, StructurePreviewProvider.Kind.SLICE,
            BlockPos.ORIGIN, 2, 2, step, List.of(low.up(), low), IntList.of());
        var catalog = new StructureCatalogView(UUID.randomUUID(), 1, List.of(node),
            Map.of(ROOT, new StructureCatalogView.Entry(0, null, BlockPos2ObjectMap.emptyMap())));
        var layout = StructureBuildPlan.Layout.calculate(catalog, ROOT, BlockOrientation.NORTH_UP, Object2IntMaps.emptyMap());
        var relative = Objects.requireNonNull(layout.plan());
        var absolute = StructureBuildPlan.Layout.clippedPlan(layout.cells(), null, new BlockPos(0, BlockPos2ObjectMap.MIN_Y, 0));
        for (var plan : List.of(relative, absolute)) {
            assertEquals(plan.chunkAt(0), plan.chunkAt(1));
            assertTrue(plan.chunkAt(1) < plan.chunkAt(2));
            assertEquals(plan.chunkAt(2), plan.chunkAt(3));
        }
    }

    @Test
    void layoutReuseRespectsSliceSelectionRotationAndCatalogReplacement() {
        var cache = new StructureBuildPlan.LayoutCache();
        var catalog = view();
        var replacement = new StructureCatalogView(UUID.randomUUID(), 1, catalog.nodes(),
            Map.of(ROOT, catalog.entries().get(CHILD)));
        for (var facing : BlockOrientation.values()) {
            for (int count : List.of(1, 3)) {
                var slices = Object2IntMaps.singleton("0", count);
                for (var current : List.of(catalog, catalog, replacement)) {
                    var layout = cache.request(current, ROOT, facing, slices).join();
                    var expected = StructureBuildPlan.expand(current, ROOT, facing, slices);
                    assertEquals(new HashSet<>(expected.cells()), new HashSet<>(Arrays.asList(layout.cells())));
                }
            }
        }
    }

    private static List<Integer> drain(StructureBuildPlan.GroupedOrder<Integer> grouped) {
        var result = new ArrayList<Integer>();
        for (Integer next; (next = grouped.poll()) != null; ) result.add(next);
        return result;
    }

    private static StructureCatalogView view() {
        var display = new StructureDisplay("stone", List.of(new StructureDisplay.BlockOption(new ResourceLocation("minecraft", "stone"), 0, Map.of())), null);
        var nodes = List.of(new StructureCatalogView.Node(ROOT, BlockOrientation.NORTH_UP, false, StructurePreviewProvider.Kind.SLICE, BlockPos.ORIGIN, 0, 5, new BlockPos(0, 2, 0), List.of(BlockPos.ORIGIN, new BlockPos(1, 0, 0)), IntList.of(1)),
            new StructureCatalogView.Node(CHILD, BlockOrientation.NORTH_UP, false, StructurePreviewProvider.Kind.TEMPLATE, new BlockPos(0, 0, 1), 1, 1, BlockPos.ORIGIN, List.of(new BlockPos(1, 0, 0)), IntList.of()));
        return new StructureCatalogView(UUID.randomUUID(), 0, nodes, Map.of(ROOT, new StructureCatalogView.Entry(0, null, new BlockPos2ObjectMap<>(Map.of(BlockPos.ORIGIN, display, new BlockPos(1, 0, 0), display))), CHILD, new StructureCatalogView.Entry(1, null, new BlockPos2ObjectMap<>(Map.of(new BlockPos(1, 0, 0), display)))));
    }

    @Test
    void suspendingExpansionKeepsNestedVisitsInTheirOriginalOrderAndDoesNotExposePartialCells() {
        var catalog = view();
        var expansion = new StructureBuildPlan.Expansion(catalog, ROOT, BlockOrientation.NORTH_UP,
            Object2IntMaps.singleton("0", 3));
        assertTrue(expansion.step());
        do {
            assertThrows(IllegalStateException.class, expansion::cells);
        } while (expansion.step());
        var cells = new ArrayList<BlockPos>();
        expansion.cells().forEachRemaining(cell -> cells.add(cell.position()));
        assertEquals(List.of(new BlockPos(1, 0, 0), new BlockPos(0, 2, 0), new BlockPos(1, 2, 0),
            new BlockPos(0, 4, 0), new BlockPos(1, 4, 0), new BlockPos(1, 4, 1)), cells);
    }

    @Test
    void constructionAndPreviewAgreeForZeroAndRepeatedSlicesInEveryOrientation() {
        var catalog = view();
        for (var orientation : BlockOrientation.values())
            for (int count : List.of(0, 1, 4)) {
                var construction = StructureBuildPlan.expand(catalog, ROOT, orientation, Object2IntMaps.singleton("0", count));
                var preview = new StructurePreviewExpansion(catalog, ROOT, new StructurePreviewSettings(orientation, Object2IntMaps.singleton(StructurePreviewPath.ROOT, count), 100, 1000));
                while (preview.model() == null) preview.advance(32);
                assertEquals(preview.model().cells().stream().map(StructurePreviewModel.Cell::position).toList(), construction.cells().stream().map(StructureBuildPlan.Cell::position).toList());
                assertTrue(construction.cells().stream().noneMatch(cell -> cell.position().equals(BlockPos.ORIGIN)));
            }
    }

    @Test
    void fixedAndRotatingAnchorsUseTheCurrentStructureBasisForPlacement() {
        Bootstrap.register();
        var anchor = Blocks.FURNACE.getDefaultState().withProperty(BlockFurnace.FACING, EnumFacing.EAST);
        var registryCatalog = StructureCatalog.fromShapes(Map.of(ROOT, StructureDefinitions.template(ROOT,
            BlockOrientation.NORTH_UP, BlockPos.ORIGIN, false, new StructurePattern(BlockPos2ObjectMap.emptyMap()), List.of(), List.of())));
        var declaredCell = BlockPos.ORIGIN.west();
        var node = new StructureCatalogView.Node(ROOT, BlockOrientation.WEST_UP, false, StructurePreviewProvider.Kind.TEMPLATE,
            BlockPos.ORIGIN, 1, 1, BlockPos.ORIGIN, List.of(declaredCell), IntList.of());
        var reloadedCatalog = new StructureCatalogView(UUID.randomUUID(), 1, List.of(node),
            Map.of(ROOT, new StructureCatalogView.Entry(0, null, BlockPos2ObjectMap.emptyMap())));
        var fixedRegistry = new StructureConstructionRegistry();
        fixedRegistry.register(anchor, ROOT, () -> "test.fixed");
        fixedRegistry.freeze(registryCatalog);
        var rotatingRegistry = new StructureConstructionRegistry();
        rotatingRegistry.register(anchor, ROOT, () -> "test.rotating", StructureAnchorRotation.fourWay(BlockFurnace.FACING));
        rotatingRegistry.freeze(registryCatalog);

        var fixed = Objects.requireNonNull(fixedRegistry.find(anchor));
        var free = Objects.requireNonNull(rotatingRegistry.find(anchor));
        var blockId = anchor.getBlock().getRegistryName();
        var fixedTarget = new ConstructionTarget(null, BlockPos.ORIGIN, blockId, ROOT, fixed.name(), fixed.orientation(anchor, null), null, anchor, fixed);
        var rotatingTarget = new ConstructionTarget(null, BlockPos.ORIGIN, blockId, ROOT, free.name(), free.orientation(anchor, null), null, anchor, free);
        assertEquals(declaredCell, StructureBuildPlan.expand(reloadedCatalog, ROOT, fixedTarget.orientation(reloadedCatalog),
            Object2IntMaps.emptyMap()).cells().getFirst().position());
        assertEquals(BlockPos.ORIGIN.east(), StructureBuildPlan.expand(reloadedCatalog, ROOT, rotatingTarget.orientation(reloadedCatalog),
            Object2IntMaps.emptyMap()).cells().getFirst().position());
    }

}
