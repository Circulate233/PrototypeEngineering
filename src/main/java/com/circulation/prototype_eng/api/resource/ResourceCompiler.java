package com.circulation.prototype_eng.api.resource;
import com.circulation.prototype_eng.resource.BinaryDocuments;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;

public final class ResourceCompiler {
    private ResourceCompiler() {}

    public static int export(Path configRoot, ModResources resources, Path output) throws IOException {
        int[] count = {0};
        for (String directory : List.of("structures", "research")) {
            resources.visitStreams(directory, (source, location, input) -> {
                var path = output.resolve("assets").resolve(location.getNamespace())
                    .resolve(BinaryDocuments.stem(location.getPath()) + ".bin");
                if (directory.equals("structures"))
                    com.circulation.prototype_eng.structure.json.StructureJsonLoader.compileDocument(source, input, path);
                else BinaryDocuments.write(path, BinaryDocuments.read(source, input));
                count[0]++;
            });
        }
        for (String directory : List.of("structures", "research_content")) {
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
                    if (directory.equals("structures")) {
                        try (var stream = Files.newInputStream(file)) {
                            com.circulation.prototype_eng.structure.json.StructureJsonLoader.compileDocument(file.toString(), stream, path);
                        }
                    } else BinaryDocuments.write(path, BinaryDocuments.read(file));
                    count[0]++;
                }
            }
        }
        return count[0];
    }
}
