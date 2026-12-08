package com.circulation.prototype_eng.integration.top;

import com.circulation.prototype_eng.PrototypeEngineering;
import ae2.api.integrations.igtooltip.TooltipProvider;
import org.junit.jupiter.api.Test;

import java.net.URL;
import java.net.URLClassLoader;
import java.util.List;
import java.util.ServiceLoader;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OptionalTopLoadingTest {
    @Test
    void commonLifecycleClassesInitializeAndResolveTheirPublicSignaturesWithoutTop() throws Exception {
        var production = PrototypeEngineering.class.getProtectionDomain().getCodeSource().getLocation();
        try (var loader = new WithoutTop(new URL[]{production}, getClass().getClassLoader())) {
            for (var name : List.of("com.circulation.prototype_eng.PrototypeEngineering",
                "com.circulation.prototype_eng.proxy.CommonProxy", "com.circulation.prototype_eng.integration.top.TopIntegration",
                "com.circulation.prototype_eng.integration.top.PrototypeProbeInfoProvider",
                "com.circulation.prototype_eng.integration.top.DefaultProbeInfo",
                "com.circulation.prototype_eng.integration.crafttweaker.top.ZenProbeInformation",
                "com.circulation.prototype_eng.integration.crafttweaker.top.ZenProbeBuilder",
                "com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistry",
                "com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistrationEvent")) {
                var unloaded = Class.forName(name, false, loader);
                assertSame(loader, unloaded.getClassLoader());
                assertSame(unloaded, Class.forName(name, true, loader));
                assertTrue(unloaded.getDeclaredMethods().length > 0);
                assertTrue(unloaded.getDeclaredConstructors().length > 0);
            }
            var provider = ServiceLoader.load(TooltipProvider.class, loader).stream()
                                        .filter(entry -> entry.type().getName().equals("com.circulation.prototype_eng.integration.top.PrototypeProbeInfoProvider"))
                                        .findFirst().orElseThrow().get();
            assertSame(loader, provider.getClass().getClassLoader());
            assertEquals(0, loader.rejected.get());
        }
    }

    @Test
    void nativeTopConfigurationRequiresTheOptionalDependency() throws Exception {
        var production = PrototypeEngineering.class.getProtectionDomain().getCodeSource().getLocation();
        try (var loader = new WithoutTop(new URL[]{production}, getClass().getClassLoader())) {
            assertThrows(LinkageError.class, () -> Class.forName("com.circulation.prototype_eng.integration.top.TopRegistration", true, loader).getDeclaredMethods());
            assertTrue(loader.rejected.get() > 0);
        }
    }

    private static final class WithoutTop extends URLClassLoader {
        private final AtomicInteger rejected = new AtomicInteger();

        private WithoutTop(URL[] paths, ClassLoader parent) {
            super(paths, parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                if (name.startsWith("mcjty.theoneprobe.")) {
                    rejected.incrementAndGet();
                    throw new ClassNotFoundException("Optional TOP dependency excluded by test: " + name);
                }
                if (!name.startsWith("com.circulation.prototype_eng.")) return super.loadClass(name, resolve);
                var loaded = findLoadedClass(name);
                if (loaded == null) loaded = findClass(name);
                if (resolve) resolveClass(loaded);
                return loaded;
            }
        }
    }
}
