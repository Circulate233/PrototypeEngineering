package com.circulation.prototype_eng.client.gui;

import ae2.api.orientation.BlockOrientation;
import com.circulation.prototype_eng.api.client.structure.*;
import com.circulation.prototype_eng.api.structure.*;
import com.circulation.prototype_eng.client.preview.StructurePreviewView;
import com.circulation.prototype_eng.util.BlockPos2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class BuilderStructureTreeTest {
    @Test
    void treeCountsUseTheVisibleCellsAndSelectedAlternativesOfTheSharedPreview() {
        var id = new ResourceLocation("tree_test:root");
        var childId = new ResourceLocation("tree_test:child");
        var display = new StructureDisplay("choice", List.of(
            new StructureDisplay.BlockOption(new ResourceLocation("minecraft:stone"), 0, Map.of()),
            new StructureDisplay.BlockOption(new ResourceLocation("minecraft:dirt"), 0, Map.of())), null);
        var root = new StructureCatalogView.Node(id, BlockOrientation.NORTH_UP, false, StructurePreviewProvider.Kind.TEMPLATE,
            BlockPos.ORIGIN, 1, 1, BlockPos.ORIGIN, List.of(), IntList.of(1, 1));
        var child = new StructureCatalogView.Node(childId, BlockOrientation.NORTH_UP, false, StructurePreviewProvider.Kind.SLICE,
            new BlockPos(2, 0, 0), 1, 2, new BlockPos(0, 1, 0), List.of(BlockPos.ORIGIN), IntList.of(),
            new BlockPos2ObjectMap<>(Map.of(BlockPos.ORIGIN, display)));
        var catalog = ClientStructureCatalog.local(new StructureCatalogView(UUID.randomUUID(), 0, List.of(root, child),
            Map.of(id, new StructureCatalogView.Entry(0, null, BlockPos2ObjectMap.emptyMap()))));
        try (var service = new StructurePreviews(catalog)) {
            var view = new StructurePreviewView(service, id, new StructurePreviewSettings(BlockOrientation.NORTH_UP));
            view.shareConfiguration();
            view.advance(1000);
            var last = StructurePreviewPath.ROOT.child(1);
            assertTrue(view.slices(view.token(), last, 2));
            view.advance(1000);
            assertTrue(view.alternative(view.token(), display, 1));
            view.advance(1000);
            var cell = view.model().cells().getFirst();
            assertTrue(view.alternativeCell(view.token(), cell, 0));
            view.advance(1000);
            var model = view.model();
            var counts = BuilderStructureTree.materialCounts(model);
            assertEquals(2, model.cells().size());
            assertTrue(counts.get(StructurePreviewPath.ROOT.child(0)).isEmpty());
            assertEquals(1, counts.get(last).getLong(new BuilderStructureTree.MaterialChoice(display, display.options().get(0))));
            assertEquals(1, counts.get(last).getLong(new BuilderStructureTree.MaterialChoice(display, display.options().get(1))));
            assertEquals(counts.get(last), counts.get(StructurePreviewPath.ROOT));
        }
    }
}
