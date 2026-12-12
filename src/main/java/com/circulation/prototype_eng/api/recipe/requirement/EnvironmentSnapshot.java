package com.circulation.prototype_eng.api.recipe.requirement;

import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleHost;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

/** Controller environment sampled on the server. The snapshot contains no world or tile references. */
public record EnvironmentSnapshot(BlockPos position, int dimension, @Nullable ResourceLocation biome,
                                  long worldTime, boolean daytime, int moonPhase, boolean raining, boolean thundering) {
    public EnvironmentSnapshot {
        position = position.toImmutable();
    }

    public static EnvironmentSnapshot capture(MachineLifecycleHost host) {
        host.requireServerThread();
        var world = host.world();
        var pos = host.identity().controllerPos();
        return new EnvironmentSnapshot(pos, world.provider.getDimension(), world.getBiome(pos).getRegistryName(),
            world.getWorldTime(), world.isDaytime(), world.getMoonPhase(), world.isRaining(), world.isThundering());
    }

    public int dayTick() {
        return Math.floorMod(worldTime, 24000);
    }
}
