package com.circulation.prototype_eng.api.resource;
import com.circulation.prototype_eng.resource.BinaryDocuments;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.InputStream;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

/**
 * Scans only explicitly declared mod resource roots.
 */
public final class ModResources {
    public static final String ROOT = "prototype_eng/";
    public static final ModResources EMPTY = new ModResources(List.of());
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH = Pattern.compile("[a-z0-9_./-]+");
    private static final System.Logger LOGGER = System.getLogger("prototype_eng/resources");
    private final List<Path> roots;

    /**
     * The completed root list is borrowed read-only.
     */
    public ModResources(List<Path> roots) {
        this.roots = roots;
    }

    private static void visitDirectory(Path root, String prefix, boolean binary, SourceVisitor visitor) throws IOException {
        var assets = root.resolve("assets");
        if (Files.notExists(assets)) return;
        var names = new ObjectArrayList<String>();
        try (var namespaces = Files.newDirectoryStream(assets)) {
            for (var namespace : namespaces) {
                var directory = namespace.resolve(prefix);
                if (Files.notExists(directory)) continue;
                Files.walkFileTree(directory, new SimpleFileVisitor<>() {
                    @Override
                    public @NotNull FileVisitResult visitFile(@NotNull Path file, @NotNull BasicFileAttributes attributes) {
                        if (attributes.isRegularFile() && (binary ? BinaryDocuments.supported(file.getFileName().toString()) : file.getFileName().toString().endsWith(".json")))
                            names.add(root.relativize(file).toString().replace('\\', '/'));
                        return FileVisitResult.CONTINUE;
                    }
                });
            }
        }
        names.sort(null);
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            if (name.endsWith(".bin") && Files.exists(root.resolve(BinaryDocuments.stem(name) + ".json"))) continue;
            try (var input = Files.newInputStream(root.resolve(name))) {
                visitor.read(root + "!/" + name, location(name.endsWith(".bin") ? BinaryDocuments.stem(name) + ".json" : name), input);
            } catch (IOException | RuntimeException failure) {
                throw new IOException("Cannot read mod resource " + root + "!/" + name + ": " + failure.getMessage(), failure);
            }
        }
    }

    private static void visitJar(Path root, String[] prefixes, boolean binary, SourceVisitor visitor) throws IOException {
        try (var jar = new ZipFile(root.toFile())) {
            var names = new ObjectArrayList<String>();
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.startsWith("assets/") || !(binary ? BinaryDocuments.supported(name) : name.endsWith(".json"))) continue;
                int namespaceEnd = name.indexOf('/', 7);
                if (namespaceEnd < 0) continue;
                for (String prefix : prefixes) {
                    if (name.startsWith(prefix, namespaceEnd + 1)) {
                        names.add(name);
                        break;
                    }
                }
            }
            names.sort(null);
            for (int i = 0; i < names.size(); i++) {
                String name = names.get(i);
                if (name.endsWith(".bin") && jar.getEntry(BinaryDocuments.stem(name) + ".json") != null) continue;
                try (var input = jar.getInputStream(jar.getEntry(name))) {
                    visitor.read(root + "!/" + name, location(name.endsWith(".bin") ? BinaryDocuments.stem(name) + ".json" : name), input);
                } catch (IOException | RuntimeException failure) {
                    throw new IOException("Cannot read mod resource " + root + "!/" + name + ": " + failure.getMessage(), failure);
                }
            }
        }
    }

    private static ResourceLocation location(String name) {
        int namespaceEnd = name.indexOf('/', 7);
        String namespace = name.substring(7, namespaceEnd);
        String path = name.substring(namespaceEnd + 1);
        if (!NAMESPACE.matcher(namespace).matches() || namespace.equals(".") || namespace.equals("..")
            || !PATH.matcher(path).matches() || path.contains("//"))
            throw new IllegalArgumentException("Invalid mod resource path: " + name);
        for (String segment : path.split("/"))
            if (segment.equals(".") || segment.equals(".."))
                throw new IllegalArgumentException("Invalid mod resource path: " + name);
        return new ResourceLocation(namespace, path);
    }

    /**
     * Readers are valid during the callback only and are closed by the scanner.
     */
    public void visit(String directory, Visitor visitor) {
        visitSources(false, (source, location, input) ->
            visitor.read(source, location, new InputStreamReader(input, StandardCharsets.UTF_8)), directory);
    }

    public void visitStreams(String directory, SourceVisitor visitor) {
        visitSources(true, visitor, directory);
    }

    public void visitStreams(SourceVisitor visitor, String... directories) {
        visitSources(true, visitor, directories);
    }

    public void visitDocuments(String directory, DocumentVisitor visitor) {
        visitSources(true, (source, location, input) ->
            visitor.read(source, location, BinaryDocuments.read(source, input)), directory);
    }

    private void visitSources(boolean binary, SourceVisitor visitor, String... directories) {
        var prefixes = new String[directories.length];
        for (int i = 0; i < directories.length; i++) prefixes[i] = ROOT + directories[i] + "/";
        for (int i = 0; i < roots.size(); i++) {
            var root = roots.get(i);
            try {
                if (Files.isDirectory(root)) {
                    for (var prefix : prefixes) visitDirectory(root, prefix, binary, visitor);
                } else visitJar(root, prefixes, binary, visitor);
            } catch (IOException | RuntimeException failure) {
                String message = "Cannot discover mod resources at " + root + " / " + Arrays.toString(prefixes) + ": " + failure.getMessage();
                LOGGER.log(System.Logger.Level.ERROR, message, failure);
                throw new IllegalStateException(message, failure);
            }
        }
    }

    @FunctionalInterface
    public interface SourceVisitor {
        void read(String source, ResourceLocation location, InputStream input) throws IOException;
    }

    @FunctionalInterface
    public interface DocumentVisitor {
        void read(String source, ResourceLocation location, JsonObject document) throws IOException;
    }

    @FunctionalInterface
    public interface Visitor {
        void read(String source, ResourceLocation location, Reader reader) throws IOException;
    }
}
