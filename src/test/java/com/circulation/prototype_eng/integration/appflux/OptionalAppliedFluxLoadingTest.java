package com.circulation.prototype_eng.integration.appflux;

import ae2.api.config.Actionable;
import com.circulation.prototype_eng.PrototypeEngineering;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import org.junit.jupiter.api.Test;

import java.net.URL;
import java.net.URLClassLoader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OptionalAppliedFluxLoadingTest {
    @Test
    void commonLifecycleAndNativeEnergyRemainUsableWithoutAppliedFluxClasses() throws Exception {
        var production = PrototypeEngineering.class.getProtectionDomain().getCodeSource().getLocation();
        try (var loader = new WithoutAppliedFlux(new URL[]{production}, getClass().getClassLoader())) {
            for (var name : List.of("com.circulation.prototype_eng.PrototypeEngineering",
                "com.circulation.prototype_eng.proxy.CommonProxy", "com.circulation.prototype_eng.api.HatchCapabilities",
                "com.circulation.prototype_eng.energy.EnergyHatchBlockEntity")) {
                var loaded = Class.forName(name, true, loader);
                assertSame(loader, loaded.getClassLoader());
                assertTrue(loaded.getDeclaredMethods().length > 0);
                assertTrue(loaded.getDeclaredConstructors().length > 0);
            }
            var capabilities = loader.loadClass("com.circulation.prototype_eng.api.HatchCapabilities");
            assertNull(capabilities.getMethod("findEnergyInput", TileEntity.class,
                EnumFacing.class).invoke(null, null, null));
            var type = loader.loadClass("com.circulation.prototype_eng.energy.EnergyBuffer");
            var buffer = type.getConstructor(long.class, Runnable.class).newInstance(100L, (Runnable) () -> {
            });
            assertEquals(40L, type.getMethod("receiveEnergy", long.class, Actionable.class).invoke(buffer, 40L, Actionable.MODULATE));
            assertEquals(13L, type.getMethod("extractEnergy", long.class, Actionable.class).invoke(buffer, 13L, Actionable.MODULATE));
            assertEquals(27L, type.getMethod("storedEnergy").invoke(buffer));
            assertEquals(0, loader.rejected);
        }
    }

    private static final class WithoutAppliedFlux extends URLClassLoader {
        private int rejected;

        private WithoutAppliedFlux(URL[] paths, ClassLoader parent) {
            super(paths, parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                if (name.startsWith("com.glodblock.github.appflux.")) {
                    rejected++;
                    throw new ClassNotFoundException("Applied Flux excluded by test: " + name);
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
