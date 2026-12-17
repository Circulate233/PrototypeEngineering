package com.circulation.prototype_eng.api.resource;

import com.circulation.prototype_eng.structure.json.StructureJsonLoader;
import com.circulation.prototype_eng.api.structure.*;
import com.circulation.prototype_eng.structure.TemplateStructure;
import com.circulation.prototype_eng.api.structure.json.StructurePredicateRegistry;
import com.circulation.prototype_eng.structure.json.BuiltinStructurePredicates;
import com.circulation.prototype_eng.research.content.ResearchContentLoader;
import com.circulation.prototype_eng.api.research.content.ResearchContentResources;
import com.circulation.prototype_eng.testsupport.ModResourceJar;
import com.google.gson.*;
import com.circulation.prototype_eng.resource.BinaryDocuments;
import com.circulation.prototype_eng.resource.ResourceCompilerMain;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ResourceDocumentsTest {
    @TempDir Path temporary;

    private JsonObject document(String text) {
        return com.circulation.prototype_eng.api.structure.json.StructureJsonParameters.read("test.json", new StringReader(text)).json();
    }

    @Test void binaryPreservesNestedValuesAndRejectsTruncationAndVersions() throws Exception {
        var value = document("""
            {"text":"中文与🌟","bool":true,"off":false,"nil":null,
             "values":[1,-7,0.125,123456789012345678901234567890,{"text":"中文与🌟"}]}
            """);
        var file = temporary.resolve("data.bin");
        BinaryDocuments.write(file, value);
        assertEquals(value, BinaryDocuments.read(file));
        var bytes = Files.readAllBytes(file);
        for (int length : List.of(0, 3, bytes.length - 1)) {
            Files.write(file, Arrays.copyOf(bytes, length));
            assertThrows(IOException.class, () -> BinaryDocuments.read(file));
        }
        bytes[0] ^= 1;
        Files.write(file, bytes);
        assertThrows(IOException.class, () -> BinaryDocuments.read(file));
    }

    @Test void exportedConfigResearchCanReloadAndJsonEditsOverrideBinary() throws Exception {
        var config = temporary.resolve("source/config");
        var path = config.resolve("prototype_eng/research_content/data/test/basic.json");
        Files.createDirectories(path.getParent());
        Files.writeString(path, "{\"title\":\"编译研究\",\"description\":[\"正文\"]}");
        var page = config.resolve("prototype_eng/research_content/data/page.json");
        Files.writeString(page, "{\"title\":\"分页\",\"priority\":3,\"layout\":\"auto\"}");
        var output = temporary.resolve("export");
        assertEquals(2, ResourceCompiler.export(config, ModResources.EMPTY, output));
        var loaded = new ResearchContentLoader(output.resolve("config"), ResearchContentResources.EMPTY);
        var id = new ResourceLocation("test", "basic");
        assertTrue(loaded.readContentJson(id, null).contains("编译研究"));
        assertTrue(loaded.pageIds().contains("page"));
        assertEquals(3, loaded.loadPage("page").order());
        var edit = loaded.contentPath("data", id);
        Files.writeString(edit, "{\"title\":\"可编辑覆盖\"}");
        assertTrue(loaded.readContentJson(id, null).contains("可编辑覆盖"));
        Files.delete(edit);
        assertTrue(loaded.reloaded().readContentJson(id, null).contains("编译研究"));
    }

    @Test void declaredModBinaryResearchIsDiscoveredAndJsonWinsWithoutDuplicateIds() throws Exception {
        var root = temporary.resolve("addon");
        var file = root.resolve("assets/test/prototype_eng/research/data/basic.bin");
        BinaryDocuments.write(file, document("{\"title\":\"binary\"}"));
        var resources = new ModResources(List.of(root));
        var id = new ResourceLocation("test", "basic");
        assertEquals("binary", ResearchContentResources.read(resources).contentJson(id, "data").get("title").getAsString());
        Files.writeString(file.resolveSibling("basic.json"), "{\"title\":\"json\"}");
        assertEquals("json", ResearchContentResources.read(resources).contentJson(id, "data").get("title").getAsString());
        Files.delete(file.resolveSibling("basic.json"));
        Path jar = temporary.resolve("addon.jar");
        try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new java.util.zip.ZipEntry(root.relativize(file).toString().replace('\\', '/')));
            zip.write(Files.readAllBytes(file)); zip.closeEntry();
        }
        assertEquals("binary", ResearchContentResources.read(new ModResources(List.of(jar))).contentJson(id, "data").get("title").getAsString());
    }

    @Test void compiledStructureUsesPaletteAndRetainsAllPositionsAndCustomParameters() throws Exception {
        var json = document("""
            {"id":"test:large","type":"template","pattern":[]}
            """);
        int cells = 1024;
        for (int i = 0; i < cells; i++) {
            var cell = document("""
                {"pos":{"x":0,"y":0,"z":0},"predicates":[{"id":"test:custom","params":{"amount":7}}]}
                """);
            cell.getAsJsonObject("pos").addProperty("x", i);
            json.getAsJsonArray("pattern").add(cell);
        }
        var path = temporary.resolve("structures/large.bin");
        StructureJsonLoader.compileDocument("large.json", new ByteArrayInputStream(json.toString().getBytes(StandardCharsets.UTF_8)), path);
        byte[] gameCompiled = Files.readAllBytes(path);
        Path source = temporary.resolve("large.json");
        Files.writeString(source, json.toString());
        ResourceCompilerMain.compile(new String[]{"--structures", source.toString(), path.toString()});
        assertArrayEquals(gameCompiled, Files.readAllBytes(path));
        Path copy = temporary.resolve("copy.bin");
        try (var input = Files.newInputStream(path)) {
            StructureJsonLoader.compileDocument("large.bin", input, copy);
        }
        assertArrayEquals(gameCompiled, Files.readAllBytes(copy));
        assertTrue(Files.size(path) < json.toString().length() / 2);
        var indices = new ArrayList<String>();
        var registry = new StructurePredicateRegistry();
        registry.register(new ResourceLocation("test", "custom"), Set.of("amount"), (parameters, _) -> {
            assertEquals(7, parameters.at("amount").integer());
            indices.add(parameters.path());
            return StructurePredicates.all(List.of());
        });
        registry.freeze();
        var resolved = StructureJsonLoader.readDirectory(path.getParent()).resolve(new StructureCatalog(List.of()), registry, null);
        var shape = (TemplateStructure) resolved.get(new ResourceLocation("test", "large")).shape();
        assertEquals(cells, shape.pattern().blocks().size());
        for (int i = 0; i < cells; i++) {
            assertNotNull(shape.pattern().blocks().get(new BlockPos(i, 0, 0)));
            assertEquals("$.pattern[" + i + "].predicates[0].params", indices.get(i));
        }
        var jar = temporary.resolve("structures.jar");
        try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("assets/test/prototype_eng/structures/large.bin"));
            zip.write(Files.readAllBytes(path));
            zip.closeEntry();
        }
        var bundled = StructureJsonLoader.empty().withResources(new ModResources(List.of(jar)))
            .resolve(new StructureCatalog(List.of()), registry, null);
        assertEquals(cells, ((TemplateStructure) bundled.get(new ResourceLocation("test", "large")).shape()).pattern().blocks().size());
        var truncated = Files.readAllBytes(path);
        Files.write(path, Arrays.copyOf(truncated, truncated.length - 1));
        assertThrows(RuntimeException.class, () -> StructureJsonLoader.readDirectory(path.getParent()));
    }
    @Test void binaryPaletteSharesOnlyExplicitlyReusableFactoriesWithinEachResolution() throws Exception {
        var json = document("""
            {"id":"test:shared","type":"template","pattern":[
              {"pos":{"x":0,"y":0,"z":0},"predicates":[{"id":"test:shared"}]},
              {"pos":{"x":1,"y":0,"z":0},"predicates":[{"id":"test:shared"}]}]}
            """);
        var path = temporary.resolve("palette/shared.bin");
        StructureJsonLoader.compileDocument("shared.json", new ByteArrayInputStream(json.toString().getBytes(StandardCharsets.UTF_8)), path);
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var factories = new StructurePredicateRegistry();
        factories.registerReusable(new ResourceLocation("test:shared"), Set.of(), (_, _) -> {
            calls.incrementAndGet();
            return StructurePredicates.notAir();
        });
        factories.freeze();
        var data = StructureJsonLoader.readDirectory(path.getParent());
        var first = data.resolve(new StructureCatalog(List.of()), factories, null);
        var pattern = ((TemplateStructure) first.get(new ResourceLocation("test:shared")).shape()).pattern().blocks();
        assertSame(pattern.get(BlockPos.ORIGIN), pattern.get(new BlockPos(1, 0, 0)));
        assertEquals(1, calls.get());
        data.resolve(new StructureCatalog(List.of()), factories, null);
        assertEquals(2, calls.get());
    }

}
