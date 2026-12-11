package com.circulation.prototype_eng.integration.thaumcraft;

import ae2.api.behaviors.ExternalStorageStrategy;
import ae2.api.behaviors.StackExportStrategy;
import ae2.api.behaviors.StackImportStrategy;
import ae2.api.behaviors.StackTransferContext;
import ae2.api.config.Actionable;
import ae2.api.networking.security.IActionSource;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.KeyCounter;
import ae2.api.storage.MEStorage;
import ae2.api.storage.StorageHelper;
import com.circulation.prototype_eng.PrototypeEngineering;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.WorldServer;
import org.jetbrains.annotations.Nullable;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.common.tiles.essentia.TileJarFillable;

@SuppressWarnings("UnstableApiUsage")
record EssentiaWorldStorage(WorldServer world, BlockPos pos, EnumFacing side)
    implements StackImportStrategy, StackExportStrategy, ExternalStorageStrategy {

    private static int space(TileJarFillable jar, Aspect aspect, long amount) {
        return amount > 0 && (jar.amount == 0 || jar.aspect == aspect) && jar.doesContainerAccept(aspect)
            ? (int) Math.clamp(TileJarFillable.CAPACITY - jar.amount, 0L, amount) : 0;
    }

    private @Nullable TileJarFillable jar() {
        if (side != EnumFacing.UP || !world.isBlockLoaded(pos)) return null;
        return world.getTileEntity(pos) instanceof TileJarFillable jar && !jar.isInvalid() ? jar : null;
    }

    @Override
    public boolean transfer(StackTransferContext context) {
        if (!context.hasOperationsLeft() || !context.isKeyTypeEnabled(EssentiaKey.TYPE)) return false;
        var jar = jar();
        if (jar == null || jar.aspect == null || jar.amount <= 0) return false;
        var aspect = jar.aspect;
        var key = ThaumcraftIntegration.key(aspect);
        if (context.isInFilter(key) == context.isInverted()) return false;
        var network = context.getInternalStorage().getInventory();
        var source = context.getActionSource();
        long offered = Math.min(jar.amount, (long) context.getOperationsRemaining() * key.getAmountPerOperation());
        int moved = (int) network.insert(key, offered, Actionable.SIMULATE, source);
        if (moved <= 0 || !jar.takeFromContainer(aspect, moved)) return false;
        long accepted = network.insert(key, moved, Actionable.MODULATE, source);
        if (accepted < moved) {
            int remaining = jar.addToContainer(aspect, (int) (moved - accepted));
            if (remaining > 0)
                PrototypeEngineering.LOGGER.error("Failed to return {} essentia to jar at {}", remaining, pos);
        }
        if (accepted == 0) return false;
        context.reduceOperationsRemaining(Math.max(1, accepted / key.getAmountPerOperation()));
        return context.hasDoneWork();
    }

    @Override
    public long transfer(StackTransferContext context, AEKey key, long amount) {
        var jar = jar();
        if (jar == null || !(key instanceof EssentiaKey essentia)) return 0;
        int accepted = space(jar, essentia.aspect(), amount);
        if (accepted == 0) return 0;
        var network = context.getInternalStorage().getInventory();
        var source = context.getActionSource();
        long extracted = StorageHelper.poweredExtraction(context.getEnergySource(), network, key, accepted, source, Actionable.MODULATE);
        if (extracted == 0) return 0;
        int remainder = jar.addToContainer(essentia.aspect(), (int) extracted);
        if (remainder > 0) {
            long restored = network.insert(key, remainder, Actionable.MODULATE, source);
            if (restored != remainder)
                PrototypeEngineering.LOGGER.error("Failed to return {} essentia to AE after exporting to {}", remainder - restored, pos);
        }
        return extracted - remainder;
    }

    @Override
    public long push(AEKey key, long amount, Actionable mode) {
        var jar = jar();
        if (jar == null || !(key instanceof EssentiaKey essentia)) return 0;
        int accepted = space(jar, essentia.aspect(), amount);
        return accepted == 0 || mode == Actionable.SIMULATE ? accepted
            : accepted - jar.addToContainer(essentia.aspect(), accepted);
    }

    @Override
    public @Nullable MEStorage createWrapper(boolean extractableOnly, Runnable changed) {
        return jar() == null ? null : new JarPort(this, extractableOnly, changed);
    }

    private record JarPort(EssentiaWorldStorage target, boolean extractableOnly,
                           Runnable changed) implements MEStorage {
        @Override
        public long insert(AEKey key, long amount, Actionable mode, IActionSource source) {
            if (extractableOnly) return 0;
            long moved = target.push(key, amount, mode);
            if (moved > 0 && mode == Actionable.MODULATE) changed.run();
            return moved;
        }

        @Override
        public long extract(AEKey key, long amount, Actionable mode, IActionSource source) {
            var jar = target.jar();
            if (amount <= 0 || jar == null || !(key instanceof EssentiaKey essentia)) return 0;
            int moved = (int) Math.min(amount, jar.containerContains(essentia.aspect()));
            if (moved > 0 && mode == Actionable.MODULATE) {
                if (!jar.takeFromContainer(essentia.aspect(), moved)) return 0;
                changed.run();
            }
            return moved;
        }

        @Override
        public void getAvailableStacks(KeyCounter out) {
            var jar = target.jar();
            if (jar != null && jar.aspect != null && jar.amount > 0)
                out.add(ThaumcraftIntegration.key(jar.aspect), jar.amount);
        }

        @Override
        public ITextComponent getDescription() {
            return EssentiaKey.TYPE.getDescription();
        }
    }
}
