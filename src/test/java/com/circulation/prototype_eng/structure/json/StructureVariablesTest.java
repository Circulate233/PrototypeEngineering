package com.circulation.prototype_eng.structure.json;

import ae2.api.orientation.BlockOrientation;
import com.circulation.prototype_eng.api.resource.ModResources;
import com.circulation.prototype_eng.api.resource.ResourceCompiler;
import com.circulation.prototype_eng.api.structure.*;
import com.circulation.prototype_eng.api.structure.json.StructureJsonException;
import com.circulation.prototype_eng.api.structure.json.StructurePredicateRegistry;
import com.circulation.prototype_eng.api.structure.json.StructureResolution;
import com.circulation.prototype_eng.resource.ResourceCompilerMain;
import com.circulation.prototype_eng.structure.TemplateStructure;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class StructureVariablesTest {
    @TempDir Path root;
    private static final ResourceLocation MACHINE = new ResourceLocation("test:machine");
    private static final String STRUCTURE = """
        {"type":"template","id":"test:machine","pattern":[
          {"pos":{"x":0,"y":0,"z":0},"ref":"test:outer"},
          {"pos":{"x":1,"y":0,"z":0},"ref":"test:outer"},
          {"pos":{"x":2,"y":0,"z":0},"alternatives":["minecraft:dirt",{"ref":"test:inner"},{"blockId":"minecraft:stone","meta":1}]}
        ]}
        """;
    private static final String VARIABLES = """
        {"test:outer":["minecraft:stone",{"ref":"test:inner"},{"blockId":"minecraft:wool","meta":3}],
         "test:inner":["minecraft:sand","minecraft:gravel"]}
        """;

    @BeforeAll static void bootstrap() {
        Bootstrap.register();
    }

    private static StructureDefinition resolve(StructureJsonLoader loader) {
        var factories = new StructurePredicateRegistry();
        BuiltinStructurePredicates.register(factories);
        factories.freeze();
        return loader.resolve(new StructureCatalog(List.of()), factories, new ForgeStructureBlocks()).get(MACHINE);
    }

    private static List<String> ids(StructureDefinition machine, int x) {
        return machine.displays().get(new BlockPos(x, 0, 0)).options().stream()
            .map(option -> option.blockId().toString()).toList();
    }

    @Test void binaryAndJsonUseTheSameNestedChoicesAndLateOverrides() throws IOException {
        var source = root.resolve("source");
        var assets = source.resolve("assets/test/prototype_eng");
        var structures = Files.createDirectories(assets.resolve("structures"));
        var groups = Files.createDirectories(assets.resolve("structure_variables"));
        Files.writeString(structures.resolve("machine.json"), STRUCTURE);
        Files.writeString(groups.resolve("group.json"), VARIABLES);
        var offline = root.resolve("offline");
        ResourceCompilerMain.compile(new String[]{source.toString(), offline.toString()});
        var config = root.resolve("config");
        var configGroups = Files.createDirectories(config.resolve("prototype_eng/structure_variables"));
        var exported = root.resolve("export");
        ResourceCompiler.export(config, new ModResources(List.of(source)), exported);
        for (var path : List.of("structures/machine.bin", "structure_variables/group.bin")) {
            var relative = "assets/test/prototype_eng/" + path;
            assertArrayEquals(Files.readAllBytes(offline.resolve(relative)), Files.readAllBytes(exported.resolve(relative)));
        }
        var jar = root.resolve("mod.jar");
        try (var zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (var name : List.of("structures/machine.bin", "structure_variables/group.bin")) {
                var path = "assets/test/prototype_eng/" + name;
                zip.putNextEntry(new ZipEntry(path));
                Files.copy(offline.resolve(path), zip);
                zip.closeEntry();
            }
        }
        for (var directory : List.of(source, offline, exported, jar)) {
            var machine = resolve(StructureJsonLoader.empty().withResources(new ModResources(List.of(directory))));
            var pattern = ((TemplateStructure) machine.shape()).pattern().blocks();
            assertSame(pattern.get(BlockPos.ORIGIN), pattern.get(new BlockPos(1, 0, 0)));
            assertEquals(List.of("minecraft:stone", "minecraft:sand", "minecraft:gravel", "minecraft:wool"), ids(machine, 0));
            assertEquals(List.of("minecraft:dirt", "minecraft:sand", "minecraft:gravel", "minecraft:stone"), ids(machine, 2));
        }
        var override = configGroups.resolve("override.json");
        Files.writeString(override, """
            {"test:inner":["minecraft:gold_block"]}
            """);
        var mod = new ModResources(List.of(jar));
        ResourceCompiler.export(config, mod, exported);
        var compiled = exported.resolve("config/prototype_eng/structures");
        assertEquals(List.of("minecraft:stone", "minecraft:gold_block", "minecraft:wool"),
            ids(resolve(StructureJsonLoader.readDirectory(compiled).withResources(mod)), 0));
        Files.writeString(compiled.resolveSibling("structure_variables/override.json"), """
            {"test:inner":["minecraft:iron_block"]}
            """);
        assertEquals(List.of("minecraft:stone", "minecraft:iron_block", "minecraft:wool"),
            ids(resolve(StructureJsonLoader.readDirectory(compiled).withResources(mod)), 0));
    }

    @SuppressWarnings("deprecation")
    @Test void plainArraysMatchAnyMetadataAndStateObjectsRestrictIt() {
        var machine = resolve(StructureJsonLoader.readSources(Map.of("machine.json", """
            {"type":"template","id":"test:machine","pattern":[
              {"pos":{"x":1,"y":0,"z":0},"alternatives":["minecraft:stone","minecraft:sand",{"blockId":"minecraft:wool","meta":3}]}]}
            """)));
        var plan = new StructurePlan(machine.shape(), BlockPos.ORIGIN, BlockOrientation.NORTH_UP);
        assertTrue(matches(plan, Blocks.STONE.getStateFromMeta(1)));
        assertTrue(matches(plan, Blocks.SAND.getStateFromMeta(1)));
        assertTrue(matches(plan, Blocks.WOOL.getStateFromMeta(3)));
        assertFalse(matches(plan, Blocks.WOOL.getDefaultState()));
        assertFalse(matches(plan, Blocks.DIRT.getDefaultState()));
    }

    private static boolean matches(StructurePlan plan, IBlockState state) {
        var source = new StructureReadSource() {
            @Override public void requireServerThread() {}
            @Override public boolean isAreaLoaded(StructureBounds bounds) { return true; }
            @Override @SuppressWarnings("unchecked")
            public <T> T read(StructureQuery<T> query, BlockPos position) {
                assertSame(StructureQueries.BLOCK_STATE, query);
                return (T) state;
            }
        };
        return plan.match(StructureSnapshot.capture(plan.reads(), source)) != null;
    }

    @Test void literalRegexAndBuiltinsAvoidRegistryEnumeration() {
        var lookedUp = new LinkedHashSet<String>();
        var resolver = new ForgeStructureBlocks(id -> {
            lookedUp.add(id.toString());
            return switch (id.toString()) {
                case "minecraft:stone" -> Blocks.STONE;
                case "minecraft:air" -> Blocks.AIR;
                case "minecraft:missing" -> null;
                default -> Blocks.DIRT;
            };
        }, () -> fail("Enumerated the block registry"));
        try (var _ = StructureResolution.open(resolver)) {
            var options = resolver.displayRegex("^(?:minecraft:stone|minecraft:air|minecraft:dirt|minecraft:missing|minecraft:stone)$");
            assertEquals(List.of(Blocks.DIRT.getRegistryName(), Blocks.STONE.getRegistryName()),
                options.stream().map(StructureDisplay.BlockOption::blockId).toList());
        }
        lookedUp.clear();
        var loader = StructureJsonLoader.readSources(Map.of("machine.json", """
            {"type":"template","id":"test:machine","pattern":[
              {"pos":{"x":0,"y":0,"z":0},"ref":"prototype_eng:output_hatches"}]}
            """));
        loader.resolve(new StructureCatalog(List.of()), new StructurePredicateRegistry(), resolver);
        assertEquals("prototype_eng:output_hatch_1", lookedUp.getFirst());
        assertEquals("prototype_eng:me_output_assembly", lookedUp.getLast());
        assertTrue(lookedUp.contains("prototype_eng:output_hatch_10"));
    }

    @Test void malformedReferencesAreRejectedBeforePublication() {
        var source = Map.of("machine.json", STRUCTURE);
        var cycle = Map.of("cycle.json", """
            {"test:inner":[{"ref":"test:outer"}],"test:outer":[{"ref":"test:inner"}]}
            """);
        var error = assertThrows(StructureJsonException.class, () -> resolve(StructureJsonLoader.readSources(source, cycle)));
        assertEquals("cycle.json", error.source());
        assertEquals("$['test:outer'][0].ref", error.path());
        assertThrows(StructureJsonException.class, () -> resolve(StructureJsonLoader.readSources(source)));
        assertThrows(StructureJsonException.class, () -> StructureJsonLoader.readSources(source, Map.of("a", VARIABLES, "b", VARIABLES)));
    }

    @Test void variableFactoriesFollowTheirRegisteredLifetime() {
        var loader = StructureJsonLoader.readSources(Map.of("machine.json", STRUCTURE), Map.of("variables.json", """
            {"test:outer":[{"ref":"test:inner"},{"id":"test:unique"}],"test:inner":[{"id":"test:shared"}]}
            """));
        var factories = new StructurePredicateRegistry();
        var unique = new AtomicInteger();
        var shared = new AtomicInteger();
        factories.register(new ResourceLocation("test:unique"), Set.of(), (_, _) -> {
            unique.incrementAndGet();
            return StructurePredicates.notAir();
        });
        factories.registerReusable(new ResourceLocation("test:shared"), Set.of(), (_, _) -> {
            shared.incrementAndGet();
            return StructurePredicates.notAir();
        });
        factories.freeze();
        for (int i = 1; i <= 2; i++) {
            loader.resolve(new StructureCatalog(List.of()), factories, new ForgeStructureBlocks());
            assertEquals(2 * i, unique.get());
            assertEquals(i, shared.get());
        }
    }
}
