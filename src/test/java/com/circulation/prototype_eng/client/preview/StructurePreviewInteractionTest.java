package com.circulation.prototype_eng.client.preview;

import com.circulation.prototype_eng.api.structure.StructureTransform;

import ae2.api.orientation.BlockOrientation;
import com.circulation.prototype_eng.api.client.structure.ClientStructureCatalog;
import com.circulation.prototype_eng.api.client.structure.StructurePreviewModel;
import com.circulation.prototype_eng.api.client.structure.StructurePreviewPath;
import com.circulation.prototype_eng.api.client.structure.StructurePreviewSettings;
import com.circulation.prototype_eng.api.client.structure.StructurePreviews;
import com.circulation.prototype_eng.api.client.structure.StructureProjectionOptions;
import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.structure.StructureAnchorRotation;
import com.circulation.prototype_eng.api.structure.StructureCatalog;
import com.circulation.prototype_eng.api.structure.StructureCatalogView;
import com.circulation.prototype_eng.api.structure.StructureConstructionRegistry;
import com.circulation.prototype_eng.api.structure.StructureDefinition;
import com.circulation.prototype_eng.api.structure.StructureDefinitions;
import com.circulation.prototype_eng.api.structure.StructureDisplay;
import com.circulation.prototype_eng.api.structure.StructurePattern;
import com.circulation.prototype_eng.api.structure.StructurePredicates;
import com.circulation.prototype_eng.api.structure.StructurePreviewProvider;
import com.circulation.prototype_eng.localization.StructurePreviewText;
import com.circulation.prototype_eng.localization.StructureToolText;
import com.circulation.prototype_eng.structure.tool.BuilderState;
import com.circulation.prototype_eng.structure.tool.BuilderDefaults;
import com.circulation.prototype_eng.structure.tool.StructureBuildPlan;
import com.circulation.prototype_eng.util.BlockPos2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.objects.Object2IntMaps;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import net.minecraft.block.BlockStairs;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructurePreviewInteractionTest {
    private static final ResourceLocation ROOT = new ResourceLocation("preview_ui_test", "root");
    private static final ResourceLocation CHILD = new ResourceLocation("preview_ui_test", "shared");
    private static final StructureDisplay A = display("a"), B = display("b");

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    private static StructureDisplay display(String key) {
        return new StructureDisplay(key, List.of(new StructureDisplay.BlockOption(new ResourceLocation("preview_ui_test", key), 0, Map.of()),
            new StructureDisplay.BlockOption(new ResourceLocation("preview_ui_test", key + "_alternative"), 0, Map.of())), null);
    }

    private static StructureCatalogView view(UUID session, long sequence) {
        return view(session, sequence, BlockOrientation.NORTH_UP);
    }

    private static StructureCatalogView view(UUID session, long sequence, BlockOrientation orientation) {
        var root = new StructureCatalogView.Node(ROOT, orientation, false, StructurePreviewProvider.Kind.TEMPLATE, BlockPos.ORIGIN, 1, 1, BlockPos.ORIGIN, List.of(new BlockPos(1, 0, 0), new BlockPos(1, 1, 0)), IntList.of(1, 1));
        var child = new StructureCatalogView.Node(CHILD, BlockOrientation.NORTH_UP, false, StructurePreviewProvider.Kind.SLICE, new BlockPos(3, 0, 0), 0, 3, new BlockPos(0, 1, 0), List.of(new BlockPos(1, 0, 0)), IntList.of(2));
        var leafId = new ResourceLocation("preview_ui_test", "leaf");
        var leaf = new StructureCatalogView.Node(leafId, BlockOrientation.NORTH_UP, false, StructurePreviewProvider.Kind.TEMPLATE, new BlockPos(0, 0, 1), 1, 1, BlockPos.ORIGIN, List.of(new BlockPos(1, 0, 0)), IntList.of());
        return new StructureCatalogView(session, sequence, List.of(root, child, leaf), Map.of(
            ROOT, new StructureCatalogView.Entry(0, null, new BlockPos2ObjectMap<>(Map.of(new BlockPos(1, 0, 0), A, new BlockPos(1, 1, 0), B))),
            CHILD, new StructureCatalogView.Entry(1, null, new BlockPos2ObjectMap<>(Map.of(new BlockPos(1, 0, 0), A))),
            leafId, new StructureCatalogView.Entry(2, null, new BlockPos2ObjectMap<>(Map.of(new BlockPos(1, 0, 0), A)))));
    }

    static Fixture fixture() {
        var catalog = new ClientStructureCatalog();
        var connection = new Object();
        var session = UUID.randomUUID();
        catalog.connected(connection);
        catalog.install(view(session, 0));
        var service = new StructurePreviews(catalog);
        var settings = new StructurePreviewSettings(BlockOrientation.NORTH_UP);
        var first = new StructurePreviewView(service, ROOT, settings);
        var second = new StructurePreviewView(service, ROOT, settings);
        first.advance(1000);
        second.advance(1000);
        return new Fixture(catalog, session, service, first, second);
    }

    private static com.circulation.prototype_eng.structure.tool.BuilderDefaults builderMaterials(StructurePreviews service, ResourceLocation id, BlockOrientation orientation) {
        var request = service.builderMaterials(id, orientation);
        while (!request.complete()) request.advance(1000);
        return request.result();
    }

    @Test
    void builderMaterialsReadDeclarationsWithoutExpandingRepeatedCells() {
        var node = new StructureCatalogView.Node(ROOT, BlockOrientation.NORTH_UP, false, StructurePreviewProvider.Kind.SLICE,
            BlockPos.ORIGIN, 2_000_000, 2_000_000, new BlockPos(1, 0, 0), List.of(BlockPos.ORIGIN), IntList.of(),
            new BlockPos2ObjectMap<>(Map.of(BlockPos.ORIGIN, A)));
        var catalog = ClientStructureCatalog.local(new StructureCatalogView(UUID.randomUUID(), 0, List.of(node),
            Map.of(ROOT, new StructureCatalogView.Entry(0, null, new BlockPos2ObjectMap<>(Map.of(BlockPos.ORIGIN, A))))));
        try (var service = new StructurePreviews(catalog)) {
            var request = service.builderMaterials(ROOT, BlockOrientation.NORTH_UP);
            request.advance(16);
            assertTrue(request.complete());
            assertEquals(BuilderState.optionKey(A.options().getFirst()), request.result().materials().get(A.key()));
        }
    }

    @Test
    void builderMaterialsIncludeChildDefinitionOverrides() {
        var child = new StructureCatalogView.Node(CHILD, BlockOrientation.NORTH_UP, false, StructurePreviewProvider.Kind.TEMPLATE,
            BlockPos.ORIGIN, 1, 1, BlockPos.ORIGIN, List.of(new BlockPos(1, 0, 0)), IntList.of(),
            new BlockPos2ObjectMap<>(Map.of(new BlockPos(1, 0, 0), A)));
        var root = new StructureCatalogView.Node(ROOT, BlockOrientation.NORTH_UP, false, StructurePreviewProvider.Kind.TEMPLATE,
            BlockPos.ORIGIN, 1, 1, BlockPos.ORIGIN, List.of(), IntList.of(1, 1));
        var catalog = ClientStructureCatalog.local(new StructureCatalogView(UUID.randomUUID(), 0, List.of(root, child), Map.of(
            ROOT, new StructureCatalogView.Entry(0, null, BlockPos2ObjectMap.emptyMap()),
            CHILD, new StructureCatalogView.Entry(1, null, new BlockPos2ObjectMap<>(Map.of(new BlockPos(1, 0, 0), B))))));
        try (var service = new StructurePreviews(catalog)) {
            var request = service.builderMaterials(ROOT, BlockOrientation.NORTH_UP);
            request.advance(1);
            assertFalse(request.complete());
            while (!request.complete()) request.advance(1);
            assertEquals(Map.of(B.key(), BuilderState.optionKey(B.options().getFirst())), request.result().materials());
        }
    }

    @Test
    void untouchedJeiPreviewStillSuppliesTheClientsFirstAlternative() {
        try (var f = fixture()) {
            assertTrue(f.service.configuration(ROOT, new StructurePreviewSettings(BlockOrientation.NORTH_UP)).displayOptions().isEmpty());
            var defaults = builderMaterials(f.service, ROOT, BlockOrientation.NORTH_UP);
            assertEquals(BuilderState.optionKey(A.options().getFirst()), defaults.materials().get(A.key()));
            assertEquals(BuilderState.optionKey(B.options().getFirst()), defaults.materials().get(B.key()));
            assertTrue(defaults.cells().isEmpty());
        }
    }

    @Test
    void jeiMaterialChoicesBecomeSparseClientDefaultsAndExpireWithTheCatalog() {
        try (var f = fixture()) {
            f.first.shareConfiguration();
            f.second.shareConfiguration();
            assertTrue(f.first.alternative(f.first.token(), A, 1));
            f.first.advance(1000);
            var cell = f.first.model().cells().stream().filter(c -> A.equals(c.display())).findFirst().orElseThrow();
            assertTrue(f.first.alternativeCell(f.first.token(), cell, 0));
            f.first.advance(1000);
            var defaults = builderMaterials(f.service, ROOT, BlockOrientation.NORTH_UP);
            assertEquals(BuilderState.optionKey(A.options().get(1)), defaults.materials().get(A.key()));
            assertEquals(1, defaults.cells().size());
            assertEquals(cell.position().toLong(), defaults.cells().getFirst().position());
            assertEquals(BuilderState.optionKey(A.options().get(0)), defaults.cells().getFirst().option());
            assertTrue(f.service.configuration(CHILD, new StructurePreviewSettings(BlockOrientation.NORTH_UP)).displayOptions().isEmpty());
            var saved = f.service.configuration(ROOT, new StructurePreviewSettings(BlockOrientation.NORTH_UP));
            assertEquals(1, saved.displayOptions().getInt(A));
            assertTrue(saved.sliceCounts().isEmpty());
            f.catalog.install(view(f.session, 1));
            assertTrue(f.service.configuration(ROOT, new StructurePreviewSettings(BlockOrientation.NORTH_UP)).displayOptions().isEmpty());
            assertTrue(f.service.configuration(ROOT, new StructurePreviewSettings(BlockOrientation.NORTH_UP)).cellOptions().isEmpty());
        }
    }

    @Test
    void branchChoicesFollowPathsAcrossSharedPreviewsAndConstructionWithoutChangingSliceLengths() {
        var north = BlockOrientation.NORTH_UP;
        var empty = new StructurePattern(BlockPos2ObjectMap.emptyMap());
        var block = new StructurePattern(new BlockPos2ObjectMap<>(Map.of(BlockPos.ORIGIN, StructurePredicates.all(List.of()))));
        var end = StructureDefinitions.template(new ResourceLocation("test:cap"), north, BlockPos.ORIGIN.up(), false,
            block, List.of(), List.of());
        var column = StructureDefinitions.slice(CHILD, north, BlockPos.ORIGIN.up(), false, block, 0, 3,
            BlockPos.ORIGIN.up(), List.of(), List.of(StructureDefinitions.optional(end)));
        var left = StructureDefinitions.template(new ResourceLocation("test:left"), north, BlockPos.ORIGIN.west(), false,
            empty, List.of(), List.of(StructureDefinitions.optional(column)));
        var right = StructureDefinitions.template(new ResourceLocation("test:right"), north, BlockPos.ORIGIN.east(), false,
            empty, List.of(), List.of(column));
        var root = StructureDefinitions.template(ROOT, north, BlockPos.ORIGIN, false, empty, List.of(),
            List.of(StructureDefinitions.optional(left), right));
        var catalog = new StructureCatalog(List.of(new StructureDefinition(root),
            new StructureDefinition(column, null, new BlockPos2ObjectMap<>(Map.of(BlockPos.ORIGIN, A))),
            new StructureDefinition(end, null, new BlockPos2ObjectMap<>(Map.of(BlockPos.ORIGIN, B)))));
        var generation = StructureCatalogView.capture(catalog, UUID.randomUUID(), 1);
        var arm = StructurePreviewPath.ROOT.child(0);
        var optional = arm.child(0);
        var required = StructurePreviewPath.ROOT.child(1).child(0);
        try (var service = new StructurePreviews(ClientStructureCatalog.local(generation))) {
            var builder = new StructurePreviewView(service, ROOT, new StructurePreviewSettings(north));
            var jei = new StructurePreviewView(service, ROOT, new StructurePreviewSettings(BlockOrientation.EAST_UP));
            builder.shareConfiguration();
            jei.shareConfiguration();
            builder.advance(1000);
            assertFalse(builder.branch(builder.token(), StructurePreviewPath.ROOT, false));
            assertFalse(builder.branch(builder.token(), required, false));
            assertEquals(2, builder.model().cells().size(), "A zero-length slice retains its end cap");
            assertTrue(builder.slices(builder.token(), optional, 3));
            builder.advance(1000);
            var stale = builder.token();
            assertTrue(builder.branch(stale, optional.child(0), false));
            builder.advance(1000);
            assertFalse(builder.branch(stale, arm, false));
            assertTrue(builder.branch(builder.token(), arm, false));
            builder.advance(1000);
            jei.advance(1000);
            assertFalse(builder.slices(builder.token(), optional, 1));
            assertEquals(1, jei.model().cells().size());
            assertEquals(required.child(0), jei.model().cells().getFirst().occurrence());
            var request = builderMaterials(service, ROOT, BlockOrientation.EAST_UP);
            assertEquals(1, request.slices().size());
            var forged = new Object2IntOpenHashMap<>(request.slices());
            forged.put(BuilderState.sliceKey(required), BuilderDefaults.DISABLED_BRANCH);
            forged.put("0", BuilderDefaults.DISABLED_BRANCH);
            var plan = StructureBuildPlan.expand(generation, ROOT, BlockOrientation.EAST_UP, forged);
            assertEquals(jei.model().cells().getFirst().position(), plan.cells().getFirst().position());
            assertEquals(1, plan.cells().size());
            assertTrue(builder.branch(builder.token(), arm, true));
            jei.advance(1000);
            assertEquals(4, jei.model().cells().size());
            assertEquals(3, jei.settings().sliceCounts().getInt(optional));
            assertTrue(jei.settings().disabledBranches().contains(optional.child(0)));
            assertEquals(BuilderState.optionKey(A.options().getFirst()), builderMaterials(service, ROOT, north).materials().get(A.key()));
        }
    }

    @Test
    void sharedBuilderAndJeiViewsFollowSlicesAndCellChoicesInBothDirections() {
        try (var f = fixture()) {
            f.first.shareConfiguration();
            f.second.shareConfiguration();
            var path = com.circulation.prototype_eng.api.client.structure.StructurePreviewPath.ROOT.child(0);
            assertTrue(f.first.slices(f.first.token(), path, 2));
            f.first.advance(1000);
            f.second.advance(1000);
            assertEquals(2, f.second.settings().sliceCounts().getInt(path));
            assertEquals(f.first.model().cells(), f.second.model().cells());
            assertTrue(f.second.alternative(f.second.token(), A, 1));
            f.second.advance(1000);
            f.first.advance(1000);
            assertEquals(1, f.first.settings().displayOptions().getInt(A));
            var cell = f.first.model().cells().stream().filter(c -> A.equals(c.display())).findFirst().orElseThrow();
            assertTrue(f.first.alternativeCell(f.first.token(), cell, 0));
            f.first.advance(1000);
            f.second.advance(1000);
            assertEquals(0, f.second.settings().cellOptions().get(cell.position()).option());
            var request = builderMaterials(f.service, ROOT, BlockOrientation.NORTH_UP);
            assertEquals(2, request.slices().getInt(BuilderState.sliceKey(path)));
            assertEquals(BuilderState.optionKey(A.options().get(1)), request.materials().get(A.key()));
            assertEquals(cell.position().toLong(), request.cells().getFirst().position());
        }
    }

    @Test
    void sharedCellChoicesRotateAcrossViewsAndReloadClearsTheEntireConfiguration() {
        try (var f = fixture()) {
            f.first.shareConfiguration();
            var rotated = new StructurePreviewView(f.service, ROOT, new StructurePreviewSettings(BlockOrientation.EAST_UP));
            rotated.shareConfiguration();
            assertTrue(f.first.alternative(f.first.token(), A, 1));
            f.first.advance(1000);
            var cell = f.first.model().cells().stream().filter(c -> A.equals(c.display())).findFirst().orElseThrow();
            assertTrue(f.first.alternativeCell(f.first.token(), cell, 0));
            var position = StructureTransform.between(BlockOrientation.NORTH_UP, BlockOrientation.EAST_UP).apply(cell.position());
            assertEquals(0, rotated.settings().cellOptions().get(position).option());
            rotated.advance(1000);
            assertEquals(0, rotated.alternative(rotated.at(position)));
            f.catalog.install(view(f.session, 1));
            assertTrue(f.first.settings().displayOptions().isEmpty());
            assertTrue(rotated.settings().cellOptions().isEmpty());
        }
    }

    @Test
    void choicesOutsideTheCurrentSliceLayoutDoNotPreventFurtherEditing() {
        try (var f = fixture()) {
            f.first.shareConfiguration();
            var path = com.circulation.prototype_eng.api.client.structure.StructurePreviewPath.ROOT.child(0);
            assertTrue(f.first.slices(f.first.token(), path, 2));
            f.first.advance(1000);
            var cell = f.first.model().cells().stream()
                .filter(c -> c.occurrence().equals(path) && c.slice() == 1).findFirst().orElseThrow();
            assertTrue(f.first.alternativeCell(f.first.token(), cell, 1));
            f.first.advance(1000);
            assertTrue(f.first.slices(f.first.token(), path, 0));
            f.first.advance(1000);
            assertTrue(f.first.alternative(f.first.token(), B, 1));
            f.first.advance(1000);
            assertTrue(f.first.settings().cellOptions().containsKey(cell.position()));
            assertTrue(f.first.slices(f.first.token(), path, 2));
            f.first.advance(1000);
            assertEquals(1, f.first.alternative(f.first.at(cell.position())));
        }
    }

    @Test
    void fixedExternalPreviewAndProjectionFollowTheDeclaredRootAfterReload() {
        try (var f = fixture()) {
            var anchor = Blocks.OAK_STAIRS.getDefaultState().withProperty(BlockStairs.FACING, EnumFacing.NORTH);
            var registry = new StructureConstructionRegistry();
            registry.register(anchor, ROOT, StructurePreviewText.Title);
            var binding = Objects.requireNonNull(registry.find(anchor));
            var settings = f.first.settings();
            var options = new StructureProjectionOptions();
            f.catalog.install(view(f.session, 1, BlockOrientation.EAST_UP));
            var ui = new StructurePreviewView(f.service, settings, anchor, binding);
            ui.advance(1000);
            assertSame(BlockOrientation.EAST_UP, Objects.requireNonNull(ui.model()).settings().orientation());
            assertSame(anchor, ui.externalMainBlock());

            assertTrue(f.service.project(ROOT, settings, BlockPos.ORIGIN, options, binding));
            var active = Objects.requireNonNull(f.service.projection());
            assertFalse(active.rotatable());
            assertSame(BlockOrientation.EAST_UP, active.settings().orientation());
            assertFalse(f.service.replaceProjection(active, settings, options));
            assertTrue(f.service.replaceProjection(active, active.settings(), options.withLayer(new StructurePreviewModel.Layer(1))));

            f.catalog.install(view(f.session, 2, BlockOrientation.WEST_UP));
            ui.advance(1000);
            assertSame(BlockOrientation.WEST_UP, Objects.requireNonNull(ui.model()).settings().orientation());
            assertNull(f.service.projection());
            assertTrue(f.service.project(ROOT, settings, BlockPos.ORIGIN, options, binding));
            assertSame(BlockOrientation.WEST_UP, Objects.requireNonNull(f.service.projection()).settings().orientation());
        }
    }

    @Test
    void externalPreviewDisplaysThePredictedStateAndKeepsProjectedRotationsInRange() {
        try (var f = fixture()) {
            var anchor = Blocks.OAK_STAIRS.getDefaultState().withProperty(BlockStairs.FACING, EnumFacing.NORTH);
            var registry = new StructureConstructionRegistry();
            var rotation = StructureAnchorRotation.fourWay(BlockStairs.FACING).withCallback((_, _, _, _, _, _) -> {
                throw new AssertionError("Client preview invoked the world rotation callback");
            });
            registry.register(anchor, ROOT, StructurePreviewText.Title, rotation);
            var binding = Objects.requireNonNull(registry.find(anchor));
            var settings = f.first.settings().withOrientation(BlockOrientation.EAST_UP);
            var ui = new StructurePreviewView(f.service, settings, anchor, binding);
            ui.advance(1000);
            var expected = anchor.withProperty(BlockStairs.FACING, EnumFacing.EAST);
            assertSame(expected, ui.externalMainBlock());
            var cell = Objects.requireNonNull(ui.controllerCell());
            assertTrue(ui.choose(new StructurePreviewView.Click(ui.token(), cell)));
            var selected = Objects.requireNonNull(ui.selected());
            assertEquals(StructureDisplay.BlockOption.of(expected, Map.of()), selected.options().getFirst());

            var options = new StructureProjectionOptions();
            assertTrue(f.service.project(ROOT, settings, BlockPos.ORIGIN, options, binding));
            var active = Objects.requireNonNull(f.service.projection());
            assertTrue(active.rotatable());
            assertFalse(f.service.replaceProjection(active, settings.withOrientation(BlockOrientation.get(EnumFacing.UP)), options));
            assertSame(active, f.service.projection());
            var rolled = settings.withOrientation(BlockOrientation.get(EnumFacing.SOUTH, EnumFacing.EAST));
            assertTrue(f.service.replaceProjection(active, rolled, options));
            assertSame(BlockOrientation.SOUTH_UP, Objects.requireNonNull(f.service.projection()).settings().orientation());
        }
    }

    @Test
    void structureTitleUsesItsDeclarationThenTheExplicitMachineLocalization() {
        try (var f = fixture()) {
            var machine = MachineType.builder(new ResourceLocation("preview_ui_test", "named"), StructureToolText.BuilderTitle, ROOT).build();
            var ui = new StructurePreviewView(f.service, ROOT, new StructurePreviewSettings(BlockOrientation.NORTH_UP), machine);
            ui.advance(1000);
            assertSame(StructureToolText.BuilderTitle, ui.title());
            var old = Objects.requireNonNull(ui.model()).generation();
            var entries = new Object2ObjectLinkedOpenHashMap<>(old.entries());
            entries.compute(ROOT, (_, root) -> new StructureCatalogView.Entry(Objects.requireNonNull(root).node(), StructurePreviewText.Title.getTranslationKey(), new BlockPos2ObjectMap<>(root.displays())));
            f.catalog.install(new StructureCatalogView(old.session(), old.sequence() + 1, old.nodes(), entries));
            ui.advance(1000);
            assertEquals(StructurePreviewText.Title.getTranslationKey(), Objects.requireNonNull(ui.title()).getTranslationKey());
        }
    }

    @Test
    void controllerAtOriginIsPickedOnceAndUsesItsOwnDisplay() {
        try (var f = fixture()) {
            var ui = f.first;
            ui.controllerDisplay(B);
            var controller = Objects.requireNonNull(ui.controllerCell());
            var camera = new StructurePreviewCamera();
            var viewport = new StructurePreviewCamera.Viewport(0, 0, 171, 200);
            camera.prepare(Objects.requireNonNull(ui.sceneBounds()));
            var click = Objects.requireNonNull(camera.pick(ui, viewport, 85.5, 100));
            assertSame(controller, click.cell());
            assertTrue(ui.choose(click));
            assertSame(B, ui.selected());
            assertTrue(ui.choose(new StructurePreviewView.Click(ui.token(), controller)));
            assertSame(controller, ui.picked());
            assertTrue(ui.clearPicked(ui.token()));
            assertNull(ui.picked());
            ui.threeDimensional = false;
            ui.layer = 1;
            assertFalse(ui.visible(controller));
        }
    }

    @Test
    void changingAnAlternativeRestoresTheSelectedPositionAfterRebuild() {
        try (var f = fixture()) {
            var ui = f.first;
            var cell = Objects.requireNonNull(ui.model()).cells().getFirst();
            assertTrue(ui.choose(new StructurePreviewView.Click(ui.token(), cell)));
            assertTrue(ui.alternative(ui.token(), Objects.requireNonNull(cell.display()), 1));
            ui.advance(1000);
            assertEquals(cell.position(), Objects.requireNonNull(ui.picked()).position());
            assertEquals(1, ui.alternative(cell.display()));
        }
    }

    @Test
    void longCountsIssuesSearchAndFiltersKeepExactOrdering() {
        try (var f = fixture()) {
            var first = new StructurePreviewView.Material(A, "Zinc", 3_000_000_000L, 1, 0, 0);
            var second = new StructurePreviewView.Material(B, "Copper", 4_000_000_000L, 0, 1, 0);
            var ready = new StructurePreviewView.Material(null, "Other", 1, 0, 0, 0);
            var rows = List.of(second, ready, first);
            assertEquals(List.of(first, second, ready), f.first.filterAndSort(rows));
            f.first.sort = StructurePreviewView.Sort.COUNT;
            assertEquals(List.of(second, first, ready), f.first.filterAndSort(rows));
            f.first.search = "zInC";
            assertEquals(List.of(first), f.first.filterAndSort(rows));
            f.first.search = "";
            f.first.showMismatch = false;
            f.first.showUnloaded = false;
            assertEquals(List.of(second, first, ready), f.first.filterAndSort(rows), "Mixed rows still contain matching cells");
            f.first.showMatch = false;
            assertTrue(f.first.filterAndSort(rows).isEmpty());
        }
    }

    @Test
    void layerKeepsWholeBomAndScanVisitsOnlyItsBudget() {
        try (var f = fixture()) {
            var ui = f.first;
            var whole = ui.materials(StructureDisplay::key, "unknown");
            ui.threeDimensional = false;
            ui.layer = 0;
            assertEquals(whole, ui.materials(StructureDisplay::key, "unknown"));
            assertTrue(ui.sceneSamples(100).stream().allMatch(cell -> cell.position().getY() == 0));
            ui.scan = true;
            var visits = new AtomicInteger();
            var world = new Object();
            ui.scan(world, (_, _, _) -> {
                visits.incrementAndGet();
                return StructureProjectionState.Status.MISSING;
            }, 1);
            assertEquals(1, visits.get());
            assertEquals(1L, ui.materials(StructureDisplay::key, "unknown").stream().mapToLong(StructurePreviewView.Material::mismatch).sum());
            assertEquals(whole.stream().mapToLong(StructurePreviewView.Material::count).sum(), ui.materials(StructureDisplay::key, "unknown").stream().mapToLong(StructurePreviewView.Material::count).sum());
        }
    }

    @Test
    void occurrenceChoicesAndZeroSliceAnchorsStaySeparate() {
        try (var f = fixture()) {
            var left = StructurePreviewPath.ROOT.child(0);
            var right = StructurePreviewPath.ROOT.child(1);
            assertTrue(f.first.slices(f.first.token(), left, 0));
            f.first.advance(1000);
            assertTrue(f.first.slices(f.first.token(), right, 3));
            f.first.advance(1000);
            var occurrences = Objects.requireNonNull(f.first.model()).occurrences();
            assertEquals(0, occurrences.stream().filter(o -> o.path().equals(left)).findFirst().orElseThrow().selectedSlices());
            assertEquals(3, occurrences.stream().filter(o -> o.path().equals(right)).findFirst().orElseThrow().selectedSlices());
            assertEquals(new BlockPos(3, 0, 0), occurrences.stream().filter(o -> o.path().equals(left)).findFirst().orElseThrow().origin());
            assertEquals(new BlockPos(3, -1, 1), occurrences.stream().filter(o -> o.path().equals(left.child(0))).findFirst().orElseThrow().origin());
        }
    }

    @Test
    void persistedBuilderCountsDriveTheSameOccurrencesAsPreviewAndConstruction() {
        try (var f = fixture()) {
            var tag = new NBTTagCompound();
            BuilderState.chooseSlice(tag, "0/0", 1);
            BuilderState.chooseSlice(tag, "0/1", 3);
            var copied = tag.copy();
            var ui = f.first;
            var old = ui.token();
            assertTrue(ui.replaceSelections(old, Object2IntMaps.singleton(A, 1), new BlockPos2ObjectMap<>(), BuilderState.previewSlices(copied)));
            assertFalse(ui.replaceSelections(old, Object2IntMaps.emptyMap(), new BlockPos2ObjectMap<>(), Object2IntMaps.emptyMap()), "A stale response cannot reset current counts");
            ui.advance(1000);
            var model = Objects.requireNonNull(ui.model());
            var construction = StructureBuildPlan.expand(model.generation(), ROOT, ui.settings().orientation(), BuilderState.sliceCounts(copied));
            assertEquals(model.cells().stream().map(StructurePreviewModel.Cell::position).collect(Collectors.toSet()),
                construction.cells().stream().map(StructureBuildPlan.Cell::position).collect(Collectors.toSet()));
            for (var occurrence : model.occurrences()) {
                var path = BuilderState.sliceKey(occurrence.path());
                var actual = construction.nodes().stream().filter(node -> node.path().equals(path)).findFirst().orElseThrow();
                assertEquals(occurrence.selectedSlices(), actual.count());
                assertEquals(occurrence.origin(), actual.origin());
            }
            assertEquals(1, ui.alternative(A));
            assertEquals(0, f.second.alternative(A));
            assertEquals(1, ui.settings().sliceCounts().getInt(StructurePreviewPath.ROOT.child(0)));
            assertEquals(3, ui.settings().sliceCounts().getInt(StructurePreviewPath.ROOT.child(1)));
            assertTrue(f.second.settings().sliceCounts().isEmpty());
        }
    }

    @Test
    void alternativeInvalidatesDrawnClickAndDoesNotMutateOtherWrapperOrWorldIntent() {
        try (var f = fixture()) {
            var options = new StructureProjectionOptions();
            f.service.project(ROOT, f.first.settings(), new BlockPos(8, 9, 10), options);
            var projection = f.service.projection();
            var old = new StructurePreviewView.Click(f.first.token(), Objects.requireNonNull(f.first.model()).cells().getFirst());
            assertTrue(f.first.alternative(f.first.token(), A, 1));
            f.first.advance(1000);
            assertFalse(f.first.choose(old));
            assertSame(projection, f.service.projection());
            assertTrue(Objects.requireNonNull(f.first.model()).settings().displayOptions().containsKey(A));
            assertTrue(Objects.requireNonNull(f.second.model()).settings().displayOptions().isEmpty());
        }
    }

    @Test
    void catalogReplacementRejectsOldClicksBeforeAdvance() {
        try (var f = fixture()) {
            var click = new StructurePreviewView.Click(f.first.token(), Objects.requireNonNull(f.first.model()).cells().getFirst());
            f.catalog.install(view(f.session, 1));
            assertFalse(f.first.inputCurrent(), "Embedded/native input must reject the replaced catalog before the next draw");
            assertFalse(f.first.choose(click));
            f.first.advance(1000);
            assertFalse(f.first.choose(click));
        }
    }

    @Test
    void orbitRayPickingScissorAndOutsideInputUseSameViewport() {
        try (var f = fixture()) {
            var camera = new StructurePreviewCamera();
            var bounds = Objects.requireNonNull(f.first.model()).bounds();
            var viewport = new StructurePreviewCamera.Viewport(50, 30, 180, 150);
            assertArrayEquals(new int[]{100, 440, 360, 300}, viewport.scissor(2, 800));
            assertNull(camera.ray(viewport, 49, 60, bounds));
            assertFalse(camera.press(viewport, 49, 60, 0));
            assertFalse(camera.wheel(viewport, 49, 60, 120));
            assertTrue(camera.press(viewport, 80, 60, 0));
            assertTrue(camera.drag(90, 62, bounds, viewport));
            assertFalse(camera.release(0));
            var ray = new StructurePreviewCamera.Ray(new Vec3d(1.5, 0.5, 4), new Vec3d(0, 0, -1));
            assertEquals(3, StructurePreviewCamera.intersect(ray, 1, 0, 0));
            assertEquals(Double.POSITIVE_INFINITY, StructurePreviewCamera.intersect(ray, 5, 0, 0));
        }
    }

    @Test
    void ddaStartsAtNegativeIntegerAndChargesEmptyVoxels() {
        var visits = new AtomicInteger();
        assertEquals(new BlockPos(-3, 0, 0), ProjectionRayMarcher.pick(BlockPos.ORIGIN, new Vec3d(-1, .5, .5), new Vec3d(-1, 0, 0), 8, 10,
            pos -> {
                visits.incrementAndGet();
                return pos.getX() == -3;
            }));
        assertEquals(3, visits.get());
        assertNull(ProjectionRayMarcher.pick(BlockPos.ORIGIN, new Vec3d(-1, .5, .5), new Vec3d(-1, 0, 0), 8, 2, pos -> pos.getX() == -3));
    }

    @Test
    void embeddedDragKeepsDeliveringAcrossDrawsPastItsOriginalExpiry() {
        try (var f = fixture()) {
            var camera = new StructurePreviewCamera();
            var bounds = Objects.requireNonNull(f.first.model()).bounds();
            var viewport = new StructurePreviewCamera.Viewport(4, 22, 180, 150);
            var drag = new PreviewEmbeddedInput.Drag();
            var host = new Object();
            var control = new Object();
            assertTrue(camera.press(viewport, 30, 40, 0));
            drag.capture(host, control, 100, 50, 0, 0);
            for (int frame = 1; frame <= 5; frame++) {
                long now = frame * 100L;
                drag.mark(host, control, 100 + frame, 50, now);
                assertTrue(drag.fresh(host, now));
                assertTrue(drag.move(130 + frame * 3, 90, (x, y) -> camera.drag(x, y, bounds, viewport)));
            }
            var releases = new AtomicInteger();
            drag.release(160, 90, (_, _) -> {
                releases.incrementAndGet();
                return camera.release(0);
            });
            assertEquals(1, releases.get());
            assertFalse(drag.fresh(host, 500));
            assertFalse(camera.drag(60, 40, bounds, viewport));
            drag.capture(host, control, 0, 0, 0, 500);
            drag.mark(new Object(), control, 0, 0, 800);
            assertFalse(drag.fresh(host, 800), "A foreign draw cannot refresh the original drag");
        }
    }

    @Test
    void lowBudgetIndexesContinueWithoutPublishingPartialCellsOrBom() {
        try (var f = fixture()) {
            var complete = Objects.requireNonNull(f.first.model());
            var ui = new StructurePreviewView(f.service, ROOT, f.first.settings());
            int work = complete.cells().size() + complete.bom().size();
            ui.advance(0);
            for (int step = 1; step < work; step++) {
                ui.advance(1);
                assertNull(ui.model());
                assertEquals(StructurePreviews.State.BUILDING, ui.state());
                assertNull(ui.at(complete.cells().getFirst().position()));
                assertTrue(ui.materials(StructureDisplay::key, "unknown").isEmpty());
            }
            ui.advance(1);
            assertSame(complete, ui.model());
            for (var cell : complete.cells()) assertTrue(ui.choose(new StructurePreviewView.Click(ui.token(), cell)));
            assertEquals(complete.bom().stream().mapToLong(StructurePreviewModel.BomLine::count).sum(),
                ui.materials(StructureDisplay::key, "unknown").stream().mapToLong(StructurePreviewView.Material::count).sum());
        }
    }

    @Test
    void consumedEmbeddedPressOwnsExactlyOneReleaseAfterClosingOrLeavingHost() {
        var drag = new PreviewEmbeddedInput.Drag();
        var host = new Object();
        var panel = new Object();
        drag.capture(host, panel, 0, 0, 0, 100);
        drag.clear(); // HEI Esc closes/removes the panel before the mouse button comes up.
        assertFalse(drag.fresh(host, 110));
        assertFalse(drag.consumeRelease(1, false), "An unrelated button release still reaches the parent");
        assertTrue(drag.consumeRelease(0, false), "The parent cannot receive up for a down owned by the closed preview");
        assertFalse(drag.consumeRelease(0, false), "Release ownership is exactly once");
        drag.capture(host, panel, 0, 0, 0, 200);
        drag.clear();
        assertFalse(drag.consumeRelease(0, true), "A new same-button down retires an old drained-release token");
        assertFalse(drag.consumeRelease(0, false), "The new parent press owns its own release");
        drag.capture(host, panel, 0, 0, 1, 300);
        assertFalse(drag.fresh(new Object(), 310));
        assertTrue(drag.consumeRelease(1, false), "Host changes preserve the consumed press's release ownership");
    }

    @Test
    void stableMaterialsReuseRowsAndNativeNamesAcrossLayerQueryAndStatusFrames() {
        try (var f = fixture()) {
            var ui = f.first;
            var calls = new AtomicInteger();
            Function<StructureDisplay, String> names = display -> {
                calls.incrementAndGet();
                return display.key();
            };
            var initial = ui.materials(names, "unknown");
            assertEquals(2, calls.get());
            assertSame(initial, ui.materials(names, "unknown"));
            ui.threeDimensional = false;
            ui.layer = 1;
            assertSame(initial, ui.materials(names, "unknown"));
            ui.search = "a";
            assertEquals(1, ui.materials(names, "unknown").size());
            assertEquals(2, calls.get());
            ui.search = "";
            ui.scan = true;
            var world = new Object();
            ui.scan(world, (_, _, _) -> StructureProjectionState.Status.MISSING, 100);
            var observed = ui.materials(names, "unknown");
            assertTrue(observed.stream().allMatch(row -> row.mismatch() == row.count() && row.unknown() == 0));
            ui.scan(world, (_, _, _) -> StructureProjectionState.Status.MISSING, 100);
            assertSame(observed, ui.materials(names, "unknown"));
            assertEquals(2, calls.get());
            ui.showMismatch = false;
            assertTrue(ui.materials(names, "unknown").isEmpty());
            ui.showMismatch = true;
            ui.sort = StructurePreviewView.Sort.NAME;
            assertEquals(2, ui.materials(names, "unknown").size());
            assertEquals(2, calls.get());
        }
    }

    @Test
    void materialNamesRefreshForRepresentativeResourceLanguageAndGenerationChanges() {
        try (var f = fixture()) {
            var ui = f.first;
            var calls = new AtomicInteger();
            var language = new String[]{"en"};
            Function<StructureDisplay, String> names = display -> {
                calls.incrementAndGet();
                return language[0] + display.key() + ui.alternative(display);
            };
            var first = ui.materials(names, "unknown");
            ui.invalidateMaterials();
            assertNotSame(first, ui.materials(names, "unknown"));
            assertEquals(4, calls.get());
            language[0] = "zh";
            ui.invalidateMaterials();
            assertTrue(ui.materials(names, "unknown").stream().allMatch(row -> row.name().startsWith("zh")));
            assertEquals(6, calls.get());
            assertTrue(ui.alternative(ui.token(), A, 1));
            ui.advance(1000);
            assertTrue(ui.materials(names, "unknown").stream().anyMatch(row -> row.name().equals("zha1")));
            assertEquals(8, calls.get());
            f.catalog.install(view(f.session, 1));
            assertTrue(ui.materials(names, "unknown").isEmpty());
            ui.advance(1000);
            ui.materials(names, "unknown");
            assertEquals(10, calls.get());
        }
    }

    @Test
    void meshAndOverlaySamplesAdvanceIndependently() {
        try (var f = fixture()) {
            var cells = Objects.requireNonNull(f.first.model()).cells();
            assertEquals(cells.subList(0, 1), f.first.sceneSamples(1));
            assertEquals(cells.subList(0, 1), f.first.overlaySamples(1));
            assertEquals(cells.subList(1, 2), f.first.sceneSamples(1));
            assertEquals(cells.subList(1, 2), f.first.overlaySamples(1));
        }
    }

    @Test
    void automaticRotationUsesElapsedTimeAndPausesWhileDragging() {
        var camera = new StructurePreviewCamera();
        camera.frame(0, true);
        camera.frame(100, true);
        assertTrue(camera.yaw() > -45);
        var viewport = new StructurePreviewCamera.Viewport(0, 0, 180, 150);
        camera.press(viewport, 30, 30, 0);
        camera.frame(200, true);
        var paused = camera.yaw();
        camera.frame(1000, true);
        assertTrue(camera.yaw() - paused < 4, "Held drag stops adding auto rotation targets");
    }

    record Fixture(ClientStructureCatalog catalog, UUID session, StructurePreviews service,
                   StructurePreviewView first, StructurePreviewView second) implements AutoCloseable {
        @Override
        public void close() {
            service.close();
        }
    }
}
