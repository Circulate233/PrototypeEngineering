package com.circulation.prototype_eng.api.resource;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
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

    private static void visitDirectory(Path root, String prefix, Visitor visitor) throws IOException {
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
                        if (attributes.isRegularFile() && file.getFileName().toString().endsWith(".json"))
                            names.add(root.relativize(file).toString().replace('\\', '/'));
                        return FileVisitResult.CONTINUE;
                    }
                });
            }
        }
        names.sort(null);
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            try (var reader = Files.newBufferedReader(root.resolve(name), StandardCharsets.UTF_8)) {
                visitor.read(root + "!/" + name, location(name), reader);
            }
        }
    }

    private static void visitJar(Path root, String prefix, Visitor visitor) throws IOException {
        try (var jar = new ZipFile(root.toFile())) {
            var names = new ObjectArrayList<String>();
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.startsWith("assets/") || !name.endsWith(".json")) continue;
                int namespaceEnd = name.indexOf('/', 7);
                if (namespaceEnd != -1 && name.startsWith(prefix, namespaceEnd + 1)) names.add(name);
            }
            names.sort(null);
            for (int i = 0; i < names.size(); i++) {
                String name = names.get(i);
                try (var reader = new InputStreamReader(jar.getInputStream(jar.getEntry(name)), StandardCharsets.UTF_8)) {
                    visitor.read(root + "!/" + name, location(name), reader);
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
        String prefix = ROOT + directory + "/";
        for (int i = 0; i < roots.size(); i++) {
            var root = roots.get(i);
            try {
                if (Files.isDirectory(root)) visitDirectory(root, prefix, visitor);
                else visitJar(root, prefix, visitor);
            } catch (IOException | RuntimeException failure) {
                String message = "Cannot discover mod resources at " + root + " / " + prefix + ": " + failure.getMessage();
                LOGGER.log(System.Logger.Level.ERROR, message, failure);
                throw new IllegalStateException(message, failure);
            }
        }
    }

    @FunctionalInterface
    public interface Visitor {
        void read(String source, ResourceLocation location, Reader reader) throws IOException;
    }
}
