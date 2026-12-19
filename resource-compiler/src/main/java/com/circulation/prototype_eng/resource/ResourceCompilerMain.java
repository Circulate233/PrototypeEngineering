package com.circulation.prototype_eng.resource;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class ResourceCompilerMain {
    private ResourceCompilerMain() {}

    public static void main(String[] args) {
        try {
            int count = compile(args);
            System.out.println("Compiled " + count + " resources.");
        } catch (IOException | RuntimeException failure) {
            failure.printStackTrace(System.err);
            System.exit(1);
        }
    }

    public static int compile(String[] args) throws IOException {
        String mode = "auto";
        int offset = 0;
        if (args.length != 0 && args[0].startsWith("--")) {
            mode = args[0].substring(2);
            offset = 1;
        }
        if (args.length - offset != 2 || !Set.of("auto", "structures", "variables", "documents").contains(mode))
            throw new IllegalArgumentException("Usage: pe-resource-compiler [--auto|--structures|--variables|--documents] <input.json|directory> <output.bin|directory>");
        Path input = Path.of(args[offset]).toAbsolutePath().normalize();
        Path output = Path.of(args[offset + 1]).toAbsolutePath().normalize();
        if (Files.isDirectory(input)) {
            if (output.startsWith(input)) throw new IllegalArgumentException("Output directory must be outside the input tree");
            int count = 0;
            try (var files = Files.walk(input)) {
                var iterator = files.filter(Files::isRegularFile).filter(p -> p.toString().endsWith(".json")).iterator();
                while (iterator.hasNext()) {
                    var file = iterator.next();
                    Path target = output.resolve(input.relativize(file));
                    target = target.resolveSibling(BinaryDocuments.stem(file.getFileName().toString()) + ".bin");
                    compile(file, target, mode);
                    count++;
                }
            }
            return count;
        }
        if (!Files.isRegularFile(input) || !input.toString().endsWith(".json"))
            throw new IllegalArgumentException("Input must be an existing JSON file or directory: " + input);
        if (!output.toString().endsWith(".bin")) output = output.resolve(BinaryDocuments.stem(input.getFileName().toString()) + ".bin");
        compile(input, output, mode);
        return 1;
    }

    private static void compile(Path input, Path output, String mode) throws IOException {
        try {
            String path = input.toString().replace('\\', '/');
            boolean auto = mode.equals("auto");
            boolean variables = mode.equals("variables") || auto && path.contains("/" + StructureCompiler.VARIABLES + "/");
            if (variables || mode.equals("structures") || auto && path.contains("/structures/")) {
                try (var reader = Files.newBufferedReader(input)) {
                    var document = StrictJson.read(input.toString(), reader);
                    if (variables) {
                        StructureCompiler.validateVariables(document);
                        BinaryDocuments.write(output, document);
                    } else StructureCompiler.write(output, document);
                }
            } else {
                var document = BinaryDocuments.read(input);
                if (auto && document.has("type") && document.has("pattern") && document.has("id")) {
                    try (var reader = Files.newBufferedReader(input)) {
                        StructureCompiler.write(output, StrictJson.read(input.toString(), reader));
                    }
                } else BinaryDocuments.write(output, document);
            }
        } catch (IOException failure) {
            throw new IOException("Cannot compile resource " + input, failure);
        } catch (RuntimeException failure) {
            throw new IllegalArgumentException("Cannot compile resource " + input + ": " + failure.getMessage(), failure);
        }
    }
}
