package com.circulation.prototype_eng.integration.botania;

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
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.WorldServer;
import org.jetbrains.annotations.Nullable;
import vazkii.botania.api.mana.IManaCollector;
import vazkii.botania.api.mana.IManaReceiver;
import vazkii.botania.api.mana.spark.ISparkAttachable;
import vazkii.botania.common.block.tile.mana.TilePool;

@SuppressWarnings("UnstableApiUsage") // AE's external storage SPI.
final class ManaWorldBehaviors implements StackImportStrategy, StackExportStrategy, ExternalStorageStrategy {
    private final WorldServer world;
    private final BlockPos target;

    ManaWorldBehaviors(WorldServer world, BlockPos target) {
        this.world = world;
        this.target = target;
    }

    static int insert(@Nullable IManaReceiver receiver, long amount, Actionable mode) {
        if (receiver == null || amount <= 0 || receiver instanceof TileEntity tile && tile.isInvalid() || !receiver.canRecieveManaFromBursts())
            return 0;
        if (receiver instanceof ManaHatchTile hatch) return hatch.insertMana(amount, mode);
        int space = switch (receiver) {
            case TilePool pool -> pool.isOutputtingPower() ? 0 : pool.getAvailableSpaceForMana();
            case ISparkAttachable spark -> spark.getAvailableSpaceForMana();
            case IManaCollector collector -> collector.getMaxMana() - collector.getCurrentMana();
            default -> 0;
        };
        int offered = (int) Math.clamp(space, 0L, amount);
        if (offered == 0 || mode == Actionable.SIMULATE) return offered;
        int before = receiver.getCurrentMana();
        receiver.recieveMana(offered);
        return receiver.getCurrentMana() - before;
    }

    private @Nullable IManaReceiver receiver() {
        if (!world.isBlockLoaded(target)) return null;
        return world.getTileEntity(target) instanceof IManaReceiver receiver ? receiver : null;
    }

    @Override
    public boolean transfer(StackTransferContext context) {
        if (!context.hasOperationsLeft() || !context.isKeyTypeEnabled(ManaKey.TYPE)
            || context.isInFilter(ManaKey.INSTANCE) == context.isInverted()) return false;
        if (!(receiver() instanceof TilePool pool) || !pool.isOutputtingPower()) return false;
        var network = context.getInternalStorage().getInventory();
        var source = context.getActionSource();
        int perOperation = ManaKey.TYPE.getAmountPerOperation();
        long offered = Math.min(pool.getCurrentMana(), (long) context.getOperationsRemaining() * perOperation);
        int debit = (int) network.insert(ManaKey.INSTANCE, offered, Actionable.SIMULATE, source);
        if (debit == 0) return false;
        pool.recieveMana(-debit);
        long moved = network.insert(ManaKey.INSTANCE, debit, Actionable.MODULATE, source);
        if (moved < debit) pool.recieveMana(debit - (int) moved);
        if (moved == 0) return false;
        context.reduceOperationsRemaining(Math.max(1, moved / perOperation));
        return context.hasDoneWork();
    }

    @Override
    public long transfer(StackTransferContext context, AEKey what, long amount) {
        if (what != ManaKey.INSTANCE || amount <= 0) return 0;
        var targetReceiver = receiver();
        int accepted = insert(targetReceiver, amount, Actionable.SIMULATE);
        if (accepted == 0) return 0;
        var network = context.getInternalStorage().getInventory();
        var source = context.getActionSource();
        long extracted = StorageHelper.poweredExtraction(context.getEnergySource(), network, what, accepted, source, Actionable.MODULATE);
        if (extracted == 0) return 0;
        int moved = insert(targetReceiver, extracted, Actionable.MODULATE);
        long remainder = extracted - moved;
        if (remainder > 0) {
            long restored = network.insert(what, remainder, Actionable.MODULATE, source);
            if (restored != remainder)
                PrototypeEngineering.LOGGER.error("ME network could not restore {} mana after export", remainder - restored);
        }
        return moved;
    }

    @Override
    public long push(AEKey what, long amount, Actionable mode) {
        return what == ManaKey.INSTANCE ? insert(receiver(), amount, mode) : 0;
    }

    @Override
    public @Nullable MEStorage createWrapper(boolean extractableOnly, Runnable changed) {
        var targetReceiver = receiver();
        return targetReceiver == null ? null : new Storage(targetReceiver, changed);
    }

    private record Storage(IManaReceiver target, Runnable changed) implements MEStorage {
        @Override
        public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
            if (what != ManaKey.INSTANCE) return 0;
            int moved = ManaWorldBehaviors.insert(target, amount, mode);
            if (moved > 0 && mode == Actionable.MODULATE) changed.run();
            return moved;
        }

        @Override
        public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
            if (what != ManaKey.INSTANCE || amount <= 0 || !(target instanceof TilePool pool) || pool.isInvalid() || !pool.isOutputtingPower())
                return 0;
            int moved = (int) Math.min(amount, pool.getCurrentMana());
            if (moved > 0 && mode == Actionable.MODULATE) {
                pool.recieveMana(-moved);
                changed.run();
            }
            return moved;
        }

        @Override
        public void getAvailableStacks(KeyCounter out) {
            if (target instanceof TilePool pool && !pool.isInvalid() && pool.isOutputtingPower()) {
                int amount = pool.getCurrentMana();
                if (amount > 0) out.add(ManaKey.INSTANCE, amount);
            }
        }

        @Override
        public ITextComponent getDescription() {
            return ManaKey.NAME;
        }
    }
}
