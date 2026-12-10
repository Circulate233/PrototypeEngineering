package com.circulation.prototype_eng.integration.botania;

import ae2.api.config.Actionable;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import ae2.items.misc.GenericResourcePackageItem;
import ae2.tile.AEBaseTile;
import appbot.ae2.SafeMana;
import com.circulation.prototype_eng.api.HatchCapabilities;
import com.circulation.prototype_eng.api.storage.HatchMode;
import com.circulation.prototype_eng.storage.BufferedResourceHatch;
import com.circulation.prototype_eng.structure.tool.BuilderDropRecovery;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2LongMaps;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.Optional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import vazkii.botania.api.mana.IManaPool;
import vazkii.botania.api.mana.spark.ISparkAttachable;
import vazkii.botania.api.mana.spark.ISparkEntity;
import vazkii.botania.api.mana.spark.SparkHelper;
import vazkii.botania.common.entity.EntitySpark;

import java.util.Objects;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

@Optional.Interface(iface = "appbot.ae2.SafeMana", modid = "appbot")
public final class ManaHatchTile extends AEBaseTile implements ISparkAttachable, SafeMana {
    private final AtomicBoolean dirty = new AtomicBoolean();
    private final AEKey key;
    private int tier;
    private int clientMana;
    private int clientCapacity;
    private BufferedResourceHatch hatch;

    @SuppressWarnings("unused") // Forge creates saved tiles through the registered no-argument constructor.
    public ManaHatchTile() { this(1); }

    ManaHatchTile(int tier) {
        this(tier, BotaniaIntegration.manaKey());
    }

    ManaHatchTile(int tier, AEKey key) {
        this.key = key;
        this.tier = tier;
        hatch = newHatch(BotaniaIntegration.capacity(tier));
    }

    private BufferedResourceHatch newHatch(int capacity) {
        return new BufferedResourceHatch(HatchMode.INPUT, 1, Reference2LongMaps.singleton(key.getType(), capacity),
            () -> dirty.set(true));
    }

    public int configuredCapacity() {
        return world != null && world.isRemote && clientCapacity > 0 ? clientCapacity : BotaniaIntegration.capacity(tier);
    }

    @Override
    public int getCurrentMana() {
        if (world != null && world.isRemote) return clientMana;
        return Math.toIntExact(Objects.requireNonNull(hatch.input()).amount(key));
    }

    int insertMana(long requested, Actionable mode) {
        if (requested <= 0 || isInvalid() || world != null && world.isRemote && mode == Actionable.MODULATE) return 0;
        var input = Objects.requireNonNull(hatch.input());
        var context = input.context();
        if (!context.tryOrdinaryLock()) return 0;
        try {
            long limit = Math.max(0, configuredCapacity() - input.amount(key));
            return Math.toIntExact(input.insert(key, Math.min(requested, limit), mode));
        } finally {
            context.unlock();
        }
    }

    @Override public boolean isFull() { return getAvailableSpaceForMana() == 0; }
    @Override public boolean canRecieveManaFromBursts() { return !isInvalid(); }
    @Override public void recieveMana(int amount) { insertMana(amount, Actionable.MODULATE); }
    @Override public int appbot$insert(int amount, @NotNull Actionable mode) { return insertMana(amount, mode); }
    @Override public int appbot$extract(int amount, @NotNull Actionable mode) { return 0; }
    @Override public boolean canAttachSpark(ItemStack stack) { return !isInvalid(); }
    @Override public void attachSpark(ISparkEntity spark) { }

    @Override
    public @Nullable ISparkEntity getAttachedSpark() {
        if (world == null || isInvalid()) return null;
        var sparks = world.getEntitiesWithinAABB(EntitySpark.class, new AxisAlignedBB(pos.up()));
        return sparks.size() == 1 ? sparks.getFirst() : null;
    }

    @Override
    public int getAvailableSpaceForMana() {
        if (world != null && world.isRemote) return Math.max(0, configuredCapacity() - clientMana);
        return insertMana(Integer.MAX_VALUE, Actionable.SIMULATE);
    }

    @Override public boolean areIncomingTranfersDone() { return isFull(); }

    @Override
    public void update() {
        super.update();
        if (world.isRemote) return;
        if ((world.getTotalWorldTime() + pos.toLong()) % 20 == 0 && !isFull()) {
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

    private boolean flushStorageChanges() {
        if (!(world instanceof WorldServer) || !dirty.getAndSet(false)) return false;
        markDirty();
        return true;
    }

    @Override public boolean canBeRotated() { return false; }

    @Override
    public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing side) {
        return capability == HatchCapabilities.RESOURCE && !isInvalid() || super.hasCapability(capability, side);
    }

    @Override
    public <T> @Nullable T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing side) {
        return capability == HatchCapabilities.RESOURCE && !isInvalid() ? HatchCapabilities.RESOURCE.cast(hatch) : super.getCapability(capability, side);
    }

    @Override
    public void saveAdditional(@NotNull NBTTagCompound tag) {
        super.saveAdditional(tag);
        tag.setInteger("Tier", tier);
        hatch.save(tag);
    }

    NBTTagCompound saveForItemDrop() {
        var tag = new NBTTagCompound();
        tag.setInteger("Tier", tier);
        return tag;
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

    private static void packageMana(List<GenericStack> contents, List<ItemStack> drops) {
        for (int i = 0; i < contents.size(); i++) {
            var stack = contents.get(i);
            GenericResourcePackageItem.addDrop(stack.what(), stack.amount(), drops);
        }
    }

    @Override
    public void loadTag(@NotNull NBTTagCompound tag) {
        super.loadTag(tag);
        int nextTier = tag.hasKey("Tier") ? tag.getInteger("Tier") : tier;
        if (nextTier < 1 || nextTier > 4) throw new IllegalArgumentException("Invalid mana hatch tier: " + nextTier);
        var entries = tag.getTagList("Input", 10);
        long saved = entries.getCompoundTagAt(0).getLong("Quantity");
        // A lower configured capacity prevents new insertions above the limit while retaining existing mana.
        var next = newHatch(Math.toIntExact(Math.max(saved, BotaniaIntegration.capacity(nextTier))));
        next.load(tag);
        if (isInvalid()) next.invalidate();
        hatch.invalidate();
        tier = nextTier;
        hatch = next;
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
        buffer.writeInt(getCurrentMana()).writeInt(configuredCapacity());
    }

    @Override
    protected boolean readFromStream(ByteBuf buffer) {
        boolean redraw = super.readFromStream(buffer);
        clientMana = buffer.readInt();
        clientCapacity = buffer.readInt();
        return redraw;
    }
}
