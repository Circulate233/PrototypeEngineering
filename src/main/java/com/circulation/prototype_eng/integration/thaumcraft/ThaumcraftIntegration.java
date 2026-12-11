package com.circulation.prototype_eng.integration.thaumcraft;

import ae2.api.behaviors.ContainerItemStrategy;
import ae2.api.behaviors.ExternalStorageStrategy;
import ae2.api.behaviors.GenericSlotCapacities;
import ae2.api.behaviors.StackExportStrategy;
import ae2.api.behaviors.StackImportStrategy;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.AEKeyTypes;
import com.circulation.prototype_eng.Tags;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.common.Loader;
import org.jetbrains.annotations.Nullable;
import thaumcraft.api.aspects.Aspect;
import thaumicenergistics.common.me.key.AEEssentiaKey;
import thaumicenergistics.common.me.key.AEEssentiaKeys;

import java.io.File;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@SuppressWarnings("UnstableApiUsage")
public final class ThaumcraftIntegration {
    private static final int DEFAULT_CAPACITY = 256;
    private static final ConcurrentHashMap<Aspect, AEKey> KEYS = new ConcurrentHashMap<>();
    private static int capacity = DEFAULT_CAPACITY;

    private ThaumcraftIntegration() {
    }

    public static boolean hasThaumicEnergistics() {
        return Loader.isModLoaded("thaumicenergistics");
    }

    static int capacity() {
        return capacity;
    }

    public static @Nullable AEKey essentiaKey(String name) {
        String tag = name.startsWith("thaumcraft:") ? name.substring("thaumcraft:".length()) : name;
        var aspect = Aspect.getAspect(tag);
        return aspect == null ? null : key(aspect);
    }

    static AEKey key(Aspect aspect) {
        return KEYS.computeIfAbsent(aspect, value -> hasThaumicEnergistics()
            ? LoadedThaumicEnergistics.key(value) : new EssentiaKey(value));
    }

    static AEKeyType keyType() {
        return hasThaumicEnergistics() ? LoadedThaumicEnergistics.type() : EssentiaKey.TYPE;
    }

    public static void preInit(File directory) {
        var config = new Configuration(new File(directory, Tags.MOD_ID + "/essentia_hatches.cfg"));
        config.load();
        capacity = config.getInt("capacity", "general", DEFAULT_CAPACITY, 1, Integer.MAX_VALUE, "Capacity in Thaumcraft essentia units.");
        if (config.hasChanged()) config.save();
        if (!hasThaumicEnergistics()) {
            AEKeyTypes.register(EssentiaKey.TYPE);
            GenericSlotCapacities.register(EssentiaKey.TYPE, DEFAULT_CAPACITY);
            ContainerItemStrategy.register(EssentiaKey.TYPE, EssentiaKey.class, new EssentiaPhials());
        }
    }

    public static void postInit() {
        if (hasThaumicEnergistics()) return;
        StackImportStrategy.register(EssentiaKey.TYPE, EssentiaWorldStorage::new);
        StackExportStrategy.register(EssentiaKey.TYPE, EssentiaWorldStorage::new);
        ExternalStorageStrategy.register(EssentiaKey.TYPE, EssentiaWorldStorage::new);
    }

    private static final class LoadedThaumicEnergistics {
        static AEKey key(Aspect aspect) {
            return Objects.requireNonNull(AEEssentiaKey.of(aspect));
        }

        static AEKeyType type() {
            return AEEssentiaKeys.INSTANCE;
        }
    }
}
