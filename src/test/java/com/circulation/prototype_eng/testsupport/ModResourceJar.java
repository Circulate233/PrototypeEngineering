package com.circulation.prototype_eng.testsupport;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

/** An isolated addon class loader; resources can only come from the generated Jar. */
public final class ModResourceJar implements AutoCloseable {
    private final URLClassLoader loader;
    private final Class<?> owner;

    public ModResourceJar(Path path, Map<String, String> resources) throws IOException, ClassNotFoundException {
        String name = Owner.class.getName().replace('.', '/') + ".class";
        try (var output = new JarOutputStream(Files.newOutputStream(path));
             var classBytes = Objects.requireNonNull(Owner.class.getResourceAsStream("/" + name))) {
            output.putNextEntry(new JarEntry(name));
            classBytes.transferTo(output);
            output.closeEntry();
            for (var resource : resources.entrySet()) {
                output.putNextEntry(new JarEntry(resource.getKey()));
                output.write(resource.getValue().getBytes(StandardCharsets.UTF_8));
                output.closeEntry();
            }
        }
        loader = new URLClassLoader(new URL[] {path.toUri().toURL()}, ClassLoader.getPlatformClassLoader());
        owner = Class.forName(Owner.class.getName(), false, loader);
    }

    public Class<?> owner() {
        return owner;
    }

    @Override
    public void close() throws IOException {
        loader.close();
    }

    public static final class Owner {}
}
