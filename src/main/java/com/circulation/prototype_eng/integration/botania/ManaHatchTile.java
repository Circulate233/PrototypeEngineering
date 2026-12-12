package com.circulation.prototype_eng.integration.botania;

import ae2.api.config.Actionable;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import ae2.items.misc.GenericResourcePackageItem;
import ae2.tile.AEBaseTile;
import appbot.ae2.SafeMana;
import com.circulation.prototype_eng.api.HatchCapabilities;
import com.circulation.prototype_eng.api.storage.HatchMode;
import com.circulation.prototype_eng.api.storage.SlottedResourceHatch;
import com.circulation.prototype_eng.api.storage.SlottedResourceStorage;
import com.circulation.prototype_eng.storage.BufferedResourceHatch;
import com.circulation.prototype_eng.structure.tool.BuilderDropRecovery;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2LongMaps;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.Optional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import vazkii.botania.api.mana.IManaCollector;
import vazkii.botania.api.mana.IManaPool;
import vazkii.botania.api.mana.IManaReceiver;
import vazkii.botania.api.mana.IManaSpreader;
import vazkii.botania.api.mana.spark.ISparkAttachable;
import vazkii.botania.api.mana.spark.ISparkEntity;
import vazkii.botania.api.mana.spark.SparkHelper;
import vazkii.botania.api.wand.IWandBindable;
import vazkii.botania.common.entity.EntitySpark;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

@Optional.Interface(iface = "appbot.ae2.SafeMana", modid = "appbot")
public final class ManaHatchTile extends AEBaseTile implements ISparkAttachable, IWandBindable, SafeMana {
    private static final int BIND_RANGE = 6;
    private final AtomicBoolean dirty = new AtomicBoolean();
    private final AEKey key;
    private int tier;
    private HatchMode direction;
    private int clientMana;
    private int clientCapacity;
    private @Nullable BlockPos boundReceiver;
    private long emptyOutputRevision = -1;
    private BufferedResourceHatch hatch;
    private SlottedResourceHatch access;
    private SlottedResourceStorage buffer;

    @SuppressWarnings("unused") // Forge creates saved tiles through the registered no-argument constructor.
    public ManaHatchTile() {
        this(1, HatchMode.INPUT);
    }

    ManaHatchTile(int tier, HatchMode direction) {
        this(tier, direction, BotaniaIntegration.manaKey());
    }

    ManaHatchTile(int tier, HatchMode direction, AEKey key) {
        this.key = key;
        this.tier = tier;
        installHatch(direction, newHatch(direction, BotaniaIntegration.capacity(tier), 0));
    }

    private static void packageMana(List<GenericStack> contents, List<ItemStack> drops) {
        for (int i = 0; i < contents.size(); i++) {
            var stack = contents.get(i);
            GenericResourcePackageItem.addDrop(stack.what(), stack.amount(), drops);
        }
    }

    private BufferedResourceHatch newHatch(HatchMode mode, int capacity, int saved) {
        var side = mode == HatchMode.OUTPUT ? HatchMode.OUTPUT : HatchMode.INPUT;
        return new BufferedResourceHatch(side, 1, Reference2LongMaps.singleton(key.getType(), Math.max(capacity, saved)),
            capacity, () -> dirty.set(true));
    }

    private void installHatch(HatchMode mode, BufferedResourceHatch storage) {
        direction = mode;
        hatch = storage;
        emptyOutputRevision = -1;
        buffer = Objects.requireNonNull(mode.hasInput() ? storage.input() : storage.output());
        access = mode == HatchMode.MIXED ? new SharedManaStorage(buffer) : storage;
    }

    public int configuredCapacity() {
        return world != null && world.isRemote && clientCapacity > 0 ? clientCapacity : BotaniaIntegration.capacity(tier);
    }

    @Override
    public int getCurrentMana() {
        if (world != null && world.isRemote) return clientMana;
        return Math.toIntExact(buffer.amount(key));
    }

    @Override
    public boolean hasFastRenderer() {
        return true;
    }

    private int transferMana(long requested, Actionable mode, boolean insert) {
        if (requested <= 0 || isInvalid() || world != null && world.isRemote && mode == Actionable.MODULATE) return 0;
        var storage = buffer;
        var context = storage.context();
        if (!insert && context.current(emptyOutputRevision)) return 0;
        if (!context.tryOrdinaryLock()) return 0;
        try {
            if (insert) return Math.toIntExact(storage.insert(key, requested, mode));
            int available = Math.toIntExact(storage.extract(key, requested, mode));
            if (available == 0) emptyOutputRevision = context.revision();
            return available;
        } finally {
            context.unlock();
        }
    }

    int insertMana(long requested, Actionable mode) {
        return direction.hasInput() ? transferMana(requested, mode, true) : 0;
    }

    @Override
    public boolean isFull() {
        return getAvailableSpaceForMana() == 0;
    }

    @Override
    public boolean canRecieveManaFromBursts() {
        return direction.hasInput() && !isInvalid();
    }

    @Override
    public void recieveMana(int amount) {
        insertMana(amount, Actionable.MODULATE);
    }

    @Override
    public int appbot$insert(int amount, @NotNull Actionable mode) {
        return insertMana(amount, mode);
    }

    @Override
    public int appbot$extract(int amount, @NotNull Actionable mode) {
        return 0;
    }

    @Override
    public boolean canAttachSpark(ItemStack stack) {
        return canRecieveManaFromBursts();
    }

    @Override
    public void attachSpark(ISparkEntity spark) {
    }

    @Override
    public @Nullable ISparkEntity getAttachedSpark() {
        if (world == null || !canRecieveManaFromBursts()) return null;
        int x = pos.getX(), y = pos.getY() + 1, z = pos.getZ();
        var sparks = world.getEntitiesWithinAABB(EntitySpark.class, new AxisAlignedBB(x, y, z, x + 1, y + 1, z + 1));
        return sparks.size() == 1 ? sparks.getFirst() : null;
    }

    @Override
    public int getAvailableSpaceForMana() {
        if (!direction.hasInput()) return 0;
        if (world != null && world.isRemote) return Math.max(0, configuredCapacity() - clientMana);
        return insertMana(Integer.MAX_VALUE, Actionable.SIMULATE);
    }

    @Override
    public boolean areIncomingTranfersDone() {
        return isFull();
    }

    @Override
    public boolean canSelect(EntityPlayer player, ItemStack wand, BlockPos target, EnumFacing face) {
        return pos.equals(target) && canEditBinding(player, wand, face);
    }

    private boolean canEditBinding(EntityPlayer player, ItemStack wand, EnumFacing face) {
        return direction.hasOutput() && !isInvalid() && world == player.world
            && world.isBlockModifiable(player, pos) && player.canPlayerEdit(pos, face, wand);
    }

    @Override
    public boolean bindTo(EntityPlayer player, ItemStack wand, BlockPos target, EnumFacing face) {
        if (!canEditBinding(player, wand, face) || pos.equals(target) || pos.distanceSq(target) > BIND_RANGE * BIND_RANGE
            || !world.isBlockModifiable(player, target) || !player.canPlayerEdit(target, face, wand) || findReceiver(target) == null)
            return false;
        if (!world.isRemote) setBinding(target.toImmutable());
        return true;
    }

    boolean clearBinding(EntityPlayer player, ItemStack wand, EnumFacing face) {
        if (boundReceiver == null || !canEditBinding(player, wand, face)) return false;
        if (!world.isRemote) setBinding(null);
        return true;
    }

    @Override
    public @Nullable BlockPos getBinding() {
        return boundReceiver != null && world != null && findReceiver(boundReceiver) != null ? boundReceiver : null;
    }

    private void setBinding(@Nullable BlockPos target) {
        if (Objects.equals(boundReceiver, target)) return;
        boundReceiver = target;
        markDirty();
        markForClientUpdate();
    }

    private @Nullable TileEntity findReceiver(BlockPos target) {
        if (!world.isBlockLoaded(target)) return null;
        var tile = world.getTileEntity(target);
        if (tile instanceof IManaReceiver receiver && (tile instanceof IManaCollector || tile instanceof ISparkAttachable)
            && !tile.isInvalid() && receiver.canRecieveManaFromBursts()) return tile;
        return null;
    }

    @Override
    public void update() {
        super.update();
        if (world.isRemote) return;
        if (direction.hasOutput()) supplyReceivers();
        if (direction.hasInput() && (world.getTotalWorldTime() + pos.toLong()) % 20 == 0 && !isFull()) {
            var spark = getAttachedSpark();
            if (spark != null) {
                var sources = SparkHelper.getSparksAround(world, pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5);
                for (int i = 0; i < sources.size(); i++) {
                    var source = sources.get(i);
                    if (source.getAttachedTile() instanceof IManaPool) source.registerTransfer(spark);
                }
            }
        }
        if (flushStorageChanges()) markForClientUpdate();
    }

    private void supplyReceivers() {
        int remaining = transferMana(Integer.MAX_VALUE, Actionable.SIMULATE, false);
        if (remaining == 0) return;
        var target = boundReceiver;
        var bound = target == null ? null : findReceiver(target);
        if (bound instanceof IManaReceiver receiver) {
            remaining -= supplyReceiver(bound, target, receiver, remaining);
            if (remaining == 0) return;
        }
        var neighbor = BlockPos.PooledMutableBlockPos.retain();
        try {
            for (var face : EnumFacing.VALUES) {
                neighbor.setPos(pos).move(face);
                if (bound != null && neighbor.equals(target)) continue;
                if (!world.isBlockLoaded(neighbor)) continue;
                var tile = world.getTileEntity(neighbor);
                if (tile != bound && tile instanceof IManaSpreader && tile instanceof IManaCollector collector && !tile.isInvalid()) {
                    remaining -= supplyReceiver(tile, neighbor, collector, remaining);
                    if (remaining == 0) return;
                }
            }
        } finally {
            neighbor.release();
        }
    }

    private int supplyReceiver(TileEntity tile, BlockPos target, IManaReceiver receiver, int amount) {
        var storage = buffer;
        var context = storage.context();
        if (!context.tryOrdinaryLock()) return 0;
        int moved;
        try {
            long available = storage.extract(key, amount, Actionable.SIMULATE);
            moved = ManaWorldBehaviors.insert(receiver, available, Actionable.MODULATE);
            if (moved <= 0) return 0;
            storage.extract(key, moved, Actionable.MODULATE);
        } finally {
            context.unlock();
        }
        world.markChunkDirty(target, tile);
        tile.markDirty();
        return moved;
    }

    private boolean flushStorageChanges() {
        if (!(world instanceof WorldServer) || !dirty.get() || !dirty.getAndSet(false)) return false;
        markDirty();
        return true;
    }

    @Override
    public boolean canBeRotated() {
        return false;
    }

    @Override
    public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing side) {
        return capability == HatchCapabilities.RESOURCE && !isInvalid() || super.hasCapability(capability, side);
    }

    @Override
    public <T> @Nullable T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing side) {
        return capability == HatchCapabilities.RESOURCE && !isInvalid() ? HatchCapabilities.RESOURCE.cast(access) : super.getCapability(capability, side);
    }

    @Override
    public void saveAdditional(@NotNull NBTTagCompound tag) {
        super.saveAdditional(tag);
        saveLayout(tag);
        hatch.save(tag);
        if (boundReceiver != null) tag.setLong("BoundReceiver", boundReceiver.toLong());
        else tag.removeTag("BoundReceiver");
    }

    NBTTagCompound saveForItemDrop() {
        var tag = new NBTTagCompound();
        saveLayout(tag);
        return tag;
    }

    private void saveLayout(NBTTagCompound tag) {
        tag.setInteger("Tier", tier);
        tag.setString("Direction", direction.name());
    }

    @Override
    public void addAdditionalDrops(List<ItemStack> drops) {
        super.addAdditionalDrops(drops);
        if (!(world instanceof WorldServer serverWorld)) return;
        var destination = BuilderDropRecovery.destination(serverWorld, pos.toImmutable());
        var contents = hatch.removeForDrops(deferred -> {
            Runnable deliver = () -> {
                var items = new ObjectArrayList<ItemStack>();
                packageMana(deferred, items);
                destination.accept(items);
            };
            if (serverWorld.isCallingFromMinecraftThread()) deliver.run();
            else serverWorld.addScheduledTask(deliver);
        });
        packageMana(contents, drops);
    }

    @Override
    public void loadTag(@NotNull NBTTagCompound tag) {
        super.loadTag(tag);
        int nextTier = tag.hasKey("Tier") ? tag.getInteger("Tier") : tier;
        if (nextTier < 1 || nextTier > 4) throw new IllegalArgumentException("Invalid mana hatch tier: " + nextTier);
        var nextDirection = tag.hasKey("Direction") ? HatchMode.valueOf(tag.getString("Direction")) : direction;
        var entries = tag.getTagList(nextDirection.hasInput() ? "Input" : "Output", 10);
        int saved = entries.isEmpty() ? 0 : Math.toIntExact(entries.getCompoundTagAt(0).getLong("Quantity"));
        var next = newHatch(nextDirection, BotaniaIntegration.capacity(nextTier), saved);
        next.load(tag);
        if (isInvalid()) next.invalidate();
        hatch.invalidate();
        tier = nextTier;
        installHatch(nextDirection, next);
        boundReceiver = nextDirection.hasOutput() && tag.hasKey("BoundReceiver", 4)
            ? BlockPos.fromLong(tag.getLong("BoundReceiver")) : null;
    }

    @Override
    protected void setRemoved() {
        hatch.invalidate();
        flushStorageChanges();
        super.setRemoved();
    }

    @Override
    protected void onChunkUnloaded() {
        hatch.invalidate();
        flushStorageChanges();
        super.onChunkUnloaded();
    }

    @Override
    protected void clearRemoved() {
        super.clearRemoved();
        if (!hatch.isValid()) {
            var tag = new NBTTagCompound();
            saveAdditional(tag);
            loadTag(tag);
        }
    }

    @Override
    protected void writeToStream(ByteBuf buffer) {
        super.writeToStream(buffer);
        buffer.writeInt(getCurrentMana()).writeInt(configuredCapacity()).writeBoolean(boundReceiver != null);
        if (boundReceiver != null) buffer.writeLong(boundReceiver.toLong());
    }

    @Override
    protected boolean readFromStream(ByteBuf buffer) {
        boolean redraw = super.readFromStream(buffer);
        clientMana = buffer.readInt();
        clientCapacity = buffer.readInt();
        boundReceiver = buffer.readBoolean() ? BlockPos.fromLong(buffer.readLong()) : null;
        return redraw;
    }

    private record SharedManaStorage(SlottedResourceStorage buffer) implements SlottedResourceHatch {
        @Override
        public SlottedResourceStorage input() {
            return buffer;
        }

        @Override
        public SlottedResourceStorage output() {
            return buffer;
        }

        @Override
        public boolean isValid() {
            return buffer.isValid();
        }
    }
}
