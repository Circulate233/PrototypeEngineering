package com.circulation.prototype_eng.structure.json;

import com.circulation.prototype_eng.api.structure.*;
import com.circulation.prototype_eng.api.structure.json.*;
import com.circulation.prototype_eng.structure.TemplateStructure;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.*;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ForgeStructureBlocksTest {
    @TempDir Path temporary;
    static final ResourceLocation ID = new ResourceLocation("cache_test", "block");

    @BeforeAll static void bootstrap() { Bootstrap.register(); }

    static class CountingBlock extends Block {
        static final PropertyBool ENABLED = PropertyBool.create("enabled");
        int reads;
        CountingBlock() {
            super(Material.ROCK);
            setRegistryName(ID);
            setDefaultState(blockState.getBaseState().withProperty(ENABLED, false));
        }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, ENABLED); }
        @Override public IBlockState getStateFromMeta(int meta) { reads++; return getDefaultState(); }
        @Override public int getMetaFromState(IBlockState state) { return 0; }
    }

    @Test void allNativeEntryPointsShareStatesPredicatesAndPresentationsWithinOneCycle() {
        var block = new CountingBlock();
        int[] lookups = {0}, snapshots = {0};
        var resolver = new ForgeStructureBlocks(id -> { lookups[0]++; return block; },
            () -> { snapshots[0]++; return new ArrayList<>(List.of(ID)); });
        try (var scope = StructureResolution.open(resolver)) {
            var matching = resolver.state(ID, 0, Map.of());
            assertSame(matching, resolver.resolveState(ID, 0, Map.of(), Map.of()));
            assertSame(matching, resolver.state(block.getDefaultState()));
            assertSame(matching, resolver.state(ID, 0, Map.of(), Map.of("enabled", "false")));
            var display = resolver.displayState(ID, 0, Map.of());
            assertSame(display, resolver.displayState(ID, 0, Map.of(), Map.of("enabled", "false")));
            assertSame(resolver.block(ID), resolver.regex("cache_test:.*"));
            assertSame(resolver.regex("cache_test:.*"), resolver.regex("cache_test:block"));
            var regexDisplay = resolver.displayRegex("cache_test:.*");
            assertSame(regexDisplay, resolver.displayRegex("cache_test:.*"));
            assertSame(display, regexDisplay.getFirst());
            assertEquals(1, snapshots[0]);
            assertEquals(1, lookups[0]);
            assertEquals(1, block.reads);
            assertNotSame(matching, resolver.state(ID, 0, Map.of("value", "1")));
            assertNotSame(resolver.state(ID, 0, Map.of("value", "1")), resolver.state(ID, 0, Map.of("value", "2")));
            var changed = resolver.displayState(ID, 0, Map.of(), Map.of("enabled", "true"));
            assertEquals("true", changed.properties().get("enabled"));
            assertNotSame(display, changed);
            assertEquals(1, block.reads);
        }
        assertNull(StructureResolution.current());
        try (var scope = StructureResolution.open(resolver)) {
            resolver.state(ID, 0, Map.of());
            assertEquals(2, lookups[0]);
            assertEquals(2, block.reads);
        }
    }

    @Test void failedDefinitionsAreNotRetriedAndDoNotSurviveTheCycle() {
        int[] lookups = {0};
        var resolver = new ForgeStructureBlocks(id -> { lookups[0]++; throw new IllegalArgumentException("Unavailable " + id); },
            ArrayList::new);
        try (var scope = StructureResolution.open(resolver)) {
            var failure = assertThrows(IllegalArgumentException.class, () -> resolver.state(ID, 0, Map.of()));
            assertSame(failure, assertThrows(IllegalArgumentException.class, () -> resolver.displayState(ID, 0, Map.of())));
            assertSame(failure, assertThrows(IllegalArgumentException.class, () -> resolver.block(ID)));
            assertEquals(1, lookups[0]);
        }
        assertThrows(IllegalArgumentException.class, () -> resolver.block(ID));
        assertEquals(2, lookups[0]);
        resolver.resolutionFinished();
    }

    @Test void jsonAndCompiledFilesShareTheRegistrationCycleAndFailureReleasesIt() throws Exception {
        var block = new CountingBlock();
        var resolver = new ForgeStructureBlocks(_ -> block, () -> new ArrayList<>(List.of(ID)));
        var source = """
            {"id":"cache_test:json","type":"template","pattern":[
              {"pos":{"x":0,"y":0,"z":0},"blockId":"cache_test:block",
               "display":{"blocks":[{"blockId":"cache_test:block"}]}}]}
            """;
        Files.writeString(temporary.resolve("json.json"), source);
        var binSource = source.replace("cache_test:json", "cache_test:binary");
        StructureJsonLoader.compileDocument("binary.json", new ByteArrayInputStream(binSource.getBytes(StandardCharsets.UTF_8)),
            temporary.resolve("binary.bin"));
        var factories = new StructurePredicateRegistry();
        BuiltinStructurePredicates.register(factories);
        factories.freeze();
        try (var registration = StructureResolution.open(resolver)) {
            var javaPredicate = resolver.state(ID, 0, Map.of());
            var catalog = StructureJsonLoader.readDirectory(temporary).resolve(new StructureCatalog(List.of()), factories, resolver);
            var first = ((TemplateStructure) catalog.get(new ResourceLocation("cache_test", "json")).shape()).pattern().blocks().get(net.minecraft.util.math.BlockPos.ORIGIN);
            var second = ((TemplateStructure) catalog.get(new ResourceLocation("cache_test", "binary")).shape()).pattern().blocks().get(net.minecraft.util.math.BlockPos.ORIGIN);
            assertSame(first, second);
            assertSame(javaPredicate, resolver.state(ID, 0, Map.of()));
            assertEquals(1, block.reads);
        }
        var failingFactories = new StructurePredicateRegistry();
        failingFactories.register(new ResourceLocation("cache_test", "fail"), Set.of(), (_, blocks) -> {
            blocks.state(ID, 0, Map.of());
            throw new IllegalArgumentException("Factory failure after block resolution");
        });
        failingFactories.freeze();
        var broken = StructureJsonLoader.readSources(Map.of("broken.json", """
            {"id":"cache_test:broken","type":"template","pattern":[],"validators":[{"id":"cache_test:fail"}]}
            """));
        assertThrows(RuntimeException.class, () -> broken.resolve(new StructureCatalog(List.of()), failingFactories, resolver));
        assertNull(StructureResolution.current());
        assertEquals(2, block.reads);
        resolver.state(ID, 0, Map.of());
        assertEquals(3, block.reads);
        resolver.resolutionFinished();
    }
    @Test void workerCyclesDoNotShareCachesOrLeaveThreadLocalOwners() throws Exception {
        var first = new CountingBlock();
        var second = new CountingBlock();
        var main = new ForgeStructureBlocks(_ -> first, ArrayList::new);
        var worker = new ForgeStructureBlocks(_ -> second, ArrayList::new);
        try (var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
             var scope = StructureResolution.open(main)) {
            main.state(ID, 0, Map.of());
            executor.submit(() -> {
                assertNull(StructureResolution.current());
                try (var nested = StructureResolution.open(worker)) {
                    assertSame(worker, StructureResolution.current());
                    worker.state(ID, 0, Map.of());
                    worker.state(ID, 0, Map.of());
                    assertEquals(1, second.reads);
                }
                assertNull(StructureResolution.current());
            }).get(30, java.util.concurrent.TimeUnit.SECONDS);
            assertSame(main, StructureResolution.current());
            main.state(ID, 0, Map.of());
            assertEquals(1, first.reads);
            assertTrue(executor.submit(() -> StructureResolution.current() == null).get(30, java.util.concurrent.TimeUnit.SECONDS));
        }
        assertNull(StructureResolution.current());
    }

    @Test void reenteringAnOuterResolverDoesNotEndItsCycle() {
        var first = new CountingBlock();
        var second = new CountingBlock();
        var outer = new ForgeStructureBlocks(_ -> first, ArrayList::new);
        var inner = new ForgeStructureBlocks(_ -> second, ArrayList::new);
        try (var scope = StructureResolution.open(outer)) {
            var predicate = outer.state(ID, 0, Map.of());
            try (var nested = StructureResolution.open(inner)) {
                inner.state(ID, 0, Map.of());
                assertSame(predicate, outer.state(ID, 0, Map.of()));
                assertSame(inner, StructureResolution.current());
            }
            assertSame(outer, StructureResolution.current());
            assertSame(predicate, outer.state(ID, 0, Map.of()));
            assertEquals(1, first.reads);
            assertEquals(1, second.reads);
        }
        assertNull(StructureResolution.current());
    }

    @Test void differentRegexesKeepFullMatchingAndSortedDisplaysAcrossCycles() {
        var stone = net.minecraft.init.Blocks.STONE;
        var dirt = net.minecraft.init.Blocks.DIRT;
        var sid = new ResourceLocation("minecraft:stone");
        var did = new ResourceLocation("minecraft:dirt");
        var ids = new ArrayList<>(List.of(sid, did, new ResourceLocation("minecraft:air")));
        var blocks = Map.of(sid, stone, did, dirt, new ResourceLocation("minecraft:air"), net.minecraft.init.Blocks.AIR);
        var resolver = new ForgeStructureBlocks(blocks::get, () -> new ArrayList<>(ids));
        try (var scope = StructureResolution.open(resolver)) {
            assertEquals(List.of(did, sid), resolver.displayRegex("minecraft:.*").stream().map(StructureDisplay.BlockOption::blockId).toList());
            assertEquals(List.of(sid), resolver.displayRegex("minecraft:(stone|missing)").stream().map(StructureDisplay.BlockOption::blockId).toList());
            assertTrue(resolver.displayRegex("stone").isEmpty());
        }
        ids.remove(sid);
        try (var scope = StructureResolution.open(resolver)) {
            assertEquals(List.of(did), resolver.displayRegex("minecraft:.*").stream().map(StructureDisplay.BlockOption::blockId).toList());
        }
    }

}
