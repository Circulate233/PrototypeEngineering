package com.circulation.prototype_eng.api.resource;

import com.circulation.prototype_eng.resource.BinaryDocuments;
import com.circulation.prototype_eng.resource.StructureCompiler;
import com.circulation.prototype_eng.structure.json.StructureJsonLoader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.List;

public final class ResourceCompiler {
    private ResourceCompiler() {}

    public static int export(Path configRoot, ModResources resources, Path output) throws IOException {
        int[] count = {0};
        resources.visitStreams((source, location, input) -> {
            String resource = location.getPath();
            var path = output.resolve("assets").resolve(location.getNamespace()).resolve(BinaryDocuments.stem(resource) + ".bin");
            int start = ModResources.ROOT.length();
            compile(resource.substring(start, resource.indexOf('/', start)), source, input, path);
            count[0]++;
        }, "structures", StructureCompiler.VARIABLES, "research");
        for (String directory : List.of("structures", StructureCompiler.VARIABLES, "research_content")) {
            Path input = configRoot.resolve("prototype_eng").resolve(directory);
            if (!Files.isDirectory(input)) continue;
            try (var files = Files.walk(input)) {
                var iterator = files.filter(Files::isRegularFile).iterator();
                while (iterator.hasNext()) {
                    var file = iterator.next();
                    String name = file.getFileName().toString();
                    if (!BinaryDocuments.supported(name)) continue;
                    if (name.endsWith(".bin") && Files.exists(file.resolveSibling(BinaryDocuments.stem(name) + ".json"))) continue;
                    var relative = input.relativize(file);
                    var path = output.resolve("config/prototype_eng").resolve(directory).resolve(relative);
                    path = path.resolveSibling(BinaryDocuments.stem(name) + ".bin");
                    try (var stream = Files.newInputStream(file)) {
                        compile(directory, file.toString(), stream, path);
                    }
                    count[0]++;
                }
            }
        }
        return count[0];
    }

    private static void compile(String directory, String source, InputStream input, Path output) throws IOException {
        switch (directory) {
            case "structures" -> StructureJsonLoader.compileDocument(source, input, output);
            case StructureCompiler.VARIABLES -> StructureJsonLoader.compileVariables(source, input, output);
            default -> BinaryDocuments.write(output, BinaryDocuments.read(source, input));
        }
    }
}
