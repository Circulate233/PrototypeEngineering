package com.circulation.prototype_eng.integration.bloodmagic;

import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements.WillType;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class BloodMagicNetworks {
    private static final ConcurrentHashMap<UUID, BloodMagicBalance> SOULS = new ConcurrentHashMap<>();
    private static final Reference2ObjectOpenHashMap<World, Long2ObjectOpenHashMap<Aura>> AURAS = new Reference2ObjectOpenHashMap<>();

    private BloodMagicNetworks() {
    }

    static BloodMagicBalance soul(UUID owner) {
        return SOULS.computeIfAbsent(owner, ignored -> new BloodMagicBalance());
    }

    static Aura aura(WorldServer world, int chunkX, int chunkZ) {
        var chunks = AURAS.computeIfAbsent(world, ignored -> new Long2ObjectOpenHashMap<>());
        return chunks.computeIfAbsent(ChunkPos.asLong(chunkX, chunkZ), ignored -> new Aura());
    }

    public static void clear() {
        AURAS.clear();
        SOULS.clear();
    }

    // The world/chunk index is server-owned; recipe workers only share the selected chunk's domains.
    static final class Aura {
        private static final VarHandle BALANCE = MethodHandles.arrayElementVarHandle(BloodMagicBalance[].class);
        private static final int TYPES = WillType.values().length;
        private final BloodMagicBalance[] balances = new BloodMagicBalance[TYPES];

        BloodMagicBalance balance(WillType type) {
            int index = type.ordinal();
            var current = (BloodMagicBalance) BALANCE.getAcquire(balances, index);
            if (current != null) return current;
            var fresh = new BloodMagicBalance();
            var previous = (BloodMagicBalance) BALANCE.compareAndExchange(balances, index, null, fresh);
            return previous == null ? fresh : previous;
        }
    }
}
