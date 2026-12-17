package com.circulation.prototype_eng.resource;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class CompilerCliTest {
    @TempDir Path temporary;

    @Test void standaloneBatchPreservesTreeAndUsesTheRuntimeStructureFormat() throws Exception {
        Path source = temporary.resolve("input");
        Path structure = source.resolve("assets/test/prototype_eng/structures/core.json");
        Files.createDirectories(structure.getParent());
        Files.writeString(structure, """
            {"id":"test:core","type":"template","pattern":[
             {"pos":{"x":0,"y":0,"z":0},"predicates":[{"id":"prototype_eng:any"}]},
             {"pos":{"x":1,"y":0,"z":0},"predicates":[{"id":"prototype_eng:any"}]}]}
            """);
        Path research = source.resolve("assets/test/prototype_eng/research/data/core.json");
        Files.createDirectories(research.getParent());
        Files.writeString(research, """
            {"title":"中文标题","description":["正文🌟"],"rewards":{}}
            """);
        Path output = temporary.resolve("output");
        assertEquals(2, ResourceCompilerMain.compile(new String[]{source.toString(), output.toString()}));
        assertEquals("中文标题", BinaryDocuments.read(output.resolve(source.relativize(research)).resolveSibling("core.bin")).get("title").getAsString());
        try (var in = new DataInputStream(Files.newInputStream(output.resolve(source.relativize(structure)).resolveSibling("core.bin")))) {
            in.readInt();
            var metadata = BinaryDocuments.readEmbedded(in);
            assertEquals("test:core", metadata.get("id").getAsString());
            assertEquals(1, metadata.getAsJsonArray("pattern").size());
            int count = in.readInt();
            assertEquals(2, count);
            for (int i = 0; i < count; i++) {
                assertEquals(i, in.readInt());
                assertEquals(0, in.readInt());
                assertEquals(0, in.readInt());
                assertEquals(0, in.readInt());
            }
            assertEquals(-1, in.read());
        }
        assertThrows(IllegalArgumentException.class, () -> ResourceCompilerMain.compile(new String[]{source.toString(), source.resolve("out").toString()}));
    }

    @Test void strictInputAndDuplicateCoordinatesFailBeforeProducingBinary() throws Exception {
        Path source = temporary.resolve("bad.json");
        Path target = temporary.resolve("bad.bin");
        Files.writeString(source, "{\"x\":TRUE}");
        assertThrows(RuntimeException.class, () -> ResourceCompilerMain.compile(new String[]{"--structures", source.toString(), target.toString()}));
        assertFalse(Files.exists(target));
        Files.writeString(source, """
            {"id":"test:bad","type":"template","pattern":[
              {"pos":{"x":0,"y":0,"z":0},"predicates":[{"id":"prototype_eng:any"}]},
              {"pos":{"x":0,"y":0,"z":0},"predicates":[{"id":"prototype_eng:any"}]}]}
            """);
        assertThrows(IllegalArgumentException.class, () -> ResourceCompilerMain.compile(new String[]{"--structures", source.toString(), target.toString()}));
        assertFalse(Files.exists(target));
    }
}
