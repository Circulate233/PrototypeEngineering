package com.circulation.prototype_eng.integration.bloodmagic;

import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements.WillType;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.EnumMap;
import java.util.UUID;

public final class BloodMagicNetworks {
    private static final Object2ObjectOpenHashMap<UUID, BloodMagicBalance> SOULS = new Object2ObjectOpenHashMap<>();
    private static final Reference2ObjectOpenHashMap<World, Long2ObjectOpenHashMap<EnumMap<WillType, BloodMagicBalance>>> AURAS =
        new Reference2ObjectOpenHashMap<>();

    private BloodMagicNetworks() {
    }

    static BloodMagicBalance soul(UUID owner) {
        return SOULS.computeIfAbsent(owner, ignored -> new BloodMagicBalance());
    }

    static BloodMagicBalance aura(WorldServer world, int chunkX, int chunkZ, WillType type) {
        var chunks = AURAS.computeIfAbsent(world, ignored -> new Long2ObjectOpenHashMap<>());
        var aspects = chunks.computeIfAbsent(ChunkPos.asLong(chunkX, chunkZ), ignored -> new EnumMap<>(WillType.class));
        return aspects.computeIfAbsent(type, ignored -> new BloodMagicBalance());
    }

    public static void clear() {
        AURAS.clear();
        SOULS.clear();
    }
}
