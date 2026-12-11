package com.circulation.prototype_eng.structure.reload;

import ae2.api.orientation.BlockOrientation;
import com.circulation.prototype_eng.api.client.structure.ClientStructureCatalog;
import com.circulation.prototype_eng.api.client.structure.StructurePreviewCache;
import com.circulation.prototype_eng.api.structure.StructureCatalog;
import com.circulation.prototype_eng.api.structure.StructureCatalogView;
import com.circulation.prototype_eng.api.structure.StructureDefinition;
import com.circulation.prototype_eng.api.structure.StructureDisplay;
import com.circulation.prototype_eng.api.structure.StructurePattern;
import com.circulation.prototype_eng.api.structure.StructurePredicates;
import com.circulation.prototype_eng.api.structure.StructurePreviewProvider;
import com.circulation.prototype_eng.structure.SliceStructure;
import com.circulation.prototype_eng.structure.TemplateStructure;
import com.circulation.prototype_eng.util.BlockPos2ObjectMap;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class LocalStructureCatalogTest {
    private static ResourceLocation id(String name) {
        return new ResourceLocation("sync_test", name);
    }

    private static StructureCatalog catalog() {
        var child = new SliceStructure(id("child"), BlockOrientation.NORTH_UP, new BlockPos(1, 0, 0), true,
            new StructurePattern(new BlockPos2ObjectMap<>(Map.of(new BlockPos(2, 0, 0), StructurePredicates.all(List.of())))), 0, 5, new BlockPos(0, 1, 0), List.of(), List.of());
        var parent = new TemplateStructure(id("parent"), BlockOrientation.NORTH_UP, BlockPos.ORIGIN, false,
            new StructurePattern(BlockPos2ObjectMap.emptyMap()), List.of(), List.of(child, child));
        var display = new StructureDisplay("bom/key", List.of(new StructureDisplay.BlockOption(id("block"), 3, Map.of("amount", "7"))), "{amount:7}");
        return new StructureCatalog(List.of(new StructureDefinition(parent, "addon.structure.parent", BlockPos2ObjectMap.emptyMap()),
            new StructureDefinition(child, "addon.structure.child", new BlockPos2ObjectMap<>(Map.of(new BlockPos(2, 0, 0), display)))));
    }

    @Test
    void localHierarchyPreservesSharedNodesAndPresentation() {
        var view = StructureCatalogView.capture(catalog(), UUID.randomUUID(), 2);
        assertEquals(2, view.sequence());
        assertEquals(2, view.nodes().size());
        var parent = view.nodes().get(view.entries().get(id("parent")).node());
        assertEquals(parent.children().getInt(0), parent.children().getInt(1));
        var child = view.nodes().get(parent.children().getFirst());
        assertEquals(StructurePreviewProvider.Kind.SLICE, child.kind());
        assertEquals(5, child.maxCount());
        assertEquals(new BlockPos(0, 1, 0), child.sliceOffset());
        assertTrue(child.hideWorldBlocks());
        var display = view.entries().get(id("child")).displays().get(new BlockPos(2, 0, 0));
        assertEquals("bom/key", display.key());
        assertEquals("7", display.options().getFirst().nbt().get("amount"));
        assertEquals("addon.structure.parent", view.entries().get(id("parent")).translationKey());
    }

    @Test
    void repeatedConnectionNotificationPreservesTheCompletedGenerationAndItsPreviewCache() {
        var directory = new ClientStructureCatalog();
        var connection = new Object();
        directory.connected(connection);
        directory.install(StructureCatalogView.capture(catalog(), UUID.randomUUID(), 0));
        var current = directory.view();
        try (var cache = new StructurePreviewCache<String>(directory)) {
            var before = cache.get(id("parent"), "north", (_, _) -> "preview");
            directory.connected(connection);
            assertSame(current, directory.view());
            assertSame(before, cache.get(id("parent"), "north", (_, _) -> fail("Same connection must retain cache")));
        }
    }

    @Test
    @SuppressWarnings("TryFinallyCanBeTryWithResources")
        // Explicit repeated closes are the behavior under test.
    void identicalCallbacksHaveIndependentSubscriptionIdentities() throws Exception {
        var directory = new ClientStructureCatalog();
        var connection = new Object();
        var session = UUID.randomUUID();
        directory.connected(connection);
        var calls = new AtomicInteger();
        Runnable callback = calls::incrementAndGet;
        var old = directory.onInvalidated(callback);
        var replacement = directory.onInvalidated(callback);
        try {
            old.close();
            old.close();
            directory.install(StructureCatalogView.capture(catalog(), session, 0));
            assertEquals(1, calls.get());
            replacement.close();
            directory.install(StructureCatalogView.capture(catalog(), session, 1));
            assertEquals(1, calls.get());
        } finally {
            old.close();
            replacement.close();
        }
    }
}
