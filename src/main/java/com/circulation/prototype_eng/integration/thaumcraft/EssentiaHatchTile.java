package com.circulation.prototype_eng.integration.thaumcraft;

import ae2.api.AECapabilities;
import ae2.api.config.Actionable;
import ae2.api.networking.security.IActionSource;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import ae2.api.stacks.KeyCounter;
import ae2.api.storage.MEStorage;
import ae2.items.misc.GenericResourcePackageItem;
import ae2.tile.AEBaseTile;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.HatchCapabilities;
import com.circulation.prototype_eng.api.persistence.ResourceKeyNbt;
import com.circulation.prototype_eng.api.storage.ResourceHatch;
import com.circulation.prototype_eng.storage.UnboundedResourceBuffer;
import com.circulation.prototype_eng.structure.tool.BuilderDropRecovery;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.aspects.IEssentiaTransport;
import thaumcraft.api.casters.IInteractWithCaster;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public final class EssentiaHatchTile extends AEBaseTile implements IEssentiaTransport, IInteractWithCaster, ResourceHatch {
    private static final ResourceKeyNbt KEYS = ResourceKeyNbt.INSTANCE;
    private static final String LABEL = "AspectFilter";
    private static final int RESERVOIR_SUCTION = 24;
    private static final int FILTERED_SUCTION = 64;
    private final AtomicBoolean dirty = new AtomicBoolean();
    private boolean input;
    private UnboundedResourceBuffer storage;
    private @Nullable Port port;
    private int clientAmount;
    private int clientOutletAmount;
    private int clientCapacity;
    private @Nullable Aspect clientAspect;
    private @Nullable Aspect clientLabel;

    @SuppressWarnings("unused") // Forge loads tiles through the no-argument constructor.
    public EssentiaHatchTile() {
        this(true);
    }

    EssentiaHatchTile(boolean input) {
        this.input = input;
        storage = createStorage();
    }

    private static @Nullable Aspect aspect(@Nullable AEKey key) {
        return key == null ? null : (Aspect) key.getReadOnlyStack();
    }

    private static void packageEssentia(List<GenericStack> stacks, List<ItemStack> drops) {
        for (var stack : stacks) GenericResourcePackageItem.addDrop(stack.what(), stack.amount(), drops);
    }

    private static void writeAspect(PacketBuffer data, @Nullable Aspect aspect) {
        data.writeString(aspect == null ? "" : aspect.getTag());
    }

    private UnboundedResourceBuffer createStorage() {
        return new UnboundedResourceBuffer(ThaumcraftIntegration.keyType(), ThaumcraftIntegration.capacity(), () -> dirty.set(true));
    }

    @Override
    public @Nullable UnboundedResourceBuffer input() {
        return input ? storage : null;
    }

    @Override
    public @Nullable UnboundedResourceBuffer output() {
        return input ? null : storage;
    }

    @Override
    public boolean isValid() {
        return !isInvalid() && storage.isValid();
    }

    int capacity() {
        return world != null && world.isRemote ? clientCapacity : ThaumcraftIntegration.capacity();
    }

    List<GenericStack> contents() {
        var context = storage.context();
        context.lock();
        try {
            return storage.committedContents();
        } finally {
            context.unlock();
        }
    }

    @Nullable Aspect label() {
        return world != null && world.isRemote ? clientLabel : aspect(storage.insertionFilter());
    }

    boolean setLabel(@Nullable Aspect aspect) {
        return !isInvalid() && storage.setInsertionFilter(aspect == null ? null : ThaumcraftIntegration.key(aspect));
    }

    @Override
    public boolean isConnectable(@Nullable EnumFacing face) {
        return face == getForward() && !isInvalid();
    }

    @Override
    public boolean canInputFrom(EnumFacing face) {
        return input && isConnectable(face);
    }

    @Override
    public boolean canOutputTo(EnumFacing face) {
        return !input && isConnectable(face);
    }

    @Override
    public void setSuction(Aspect aspect, int amount) {
    }

    @Override
    public int getMinimumSuction() {
        return RESERVOIR_SUCTION;
    }

    @Override
    public boolean onCasterRightClick(World world, ItemStack caster, EntityPlayer player, BlockPos clicked, EnumFacing face, EnumHand hand) {
        if (!world.isBlockModifiable(player, clicked) || !player.canPlayerEdit(clicked, face, caster)) return false;
        if (!world.isRemote) {
            var forward = player.isSneaking() ? face : face.getOpposite();
            setOrientation(forward, forward.getAxis().isVertical() ? EnumFacing.NORTH : EnumFacing.UP);
        }
        return true;
    }

    @Override
    public @Nullable Aspect getSuctionType(EnumFacing face) {
        return canInputFrom(face) ? label() : null;
    }

    @Override
    public int getSuctionAmount(EnumFacing face) {
        if (!canInputFrom(face)) return 0;
        if (world != null && world.isRemote) return clientAmount < capacity() ? reservoirSuction() : 0;
        var context = storage.context();
        if (!context.tryOrdinaryLock()) return 0;
        try {
            return storage.storedTotal() < capacity() ? reservoirSuction() : 0;
        } finally {
            context.unlock();
        }
    }

    private int reservoirSuction() {
        return label() == null ? RESERVOIR_SUCTION : FILTERED_SUCTION;
    }

    @Override
    public @Nullable Aspect getEssentiaType(EnumFacing face) {
        if (!canOutputTo(face)) return null;
        if (world != null && world.isRemote) return clientAspect;
        var neighbor = neighbor(face);
        var requested = neighbor == null ? null : neighbor.getSuctionType(face.getOpposite());
        var context = storage.context();
        if (!context.tryOrdinaryLock()) return null;
        try {
            var filter = storage.insertionFilter();
            if (filter != null) {
                return (requested == null || requested == aspect(filter)) && storage.availableAmount(filter) > 0 ? aspect(filter) : null;
            }
            if (requested != null)
                return storage.availableAmount(ThaumcraftIntegration.key(requested)) > 0 ? requested : null;
            return aspect(storage.firstAvailableKey());
        } finally {
            context.unlock();
        }
    }

    @Override
    public int getEssentiaAmount(EnumFacing face) {
        if (!canOutputTo(face)) return 0;
        if (world != null && world.isRemote) return clientOutletAmount;
        var context = storage.context();
        if (!context.tryOrdinaryLock()) return 0;
        try {
            var filter = storage.insertionFilter();
            return Math.toIntExact(filter == null ? storage.availableTotal() : storage.availableAmount(filter));
        } finally {
            context.unlock();
        }
    }

    @Override
    public int addEssentia(Aspect aspect, int amount, EnumFacing face) {
        return canInputFrom(face) && aspect != null
            ? transfer(ThaumcraftIntegration.key(aspect), amount, Actionable.MODULATE, true, false) : 0;
    }

    @Override
    public int takeEssentia(Aspect aspect, int amount, EnumFacing face) {
        return canOutputTo(face) && aspect != null
            ? transfer(ThaumcraftIntegration.key(aspect), amount, Actionable.MODULATE, false, true) : 0;
    }

    private int transfer(AEKey key, long amount, Actionable mode, boolean insert, boolean exact) {
        if (amount <= 0 || isInvalid() || input != insert || world != null && world.isRemote && mode == Actionable.MODULATE)
            return 0;
        var context = storage.context();
        if (!context.tryOrdinaryLock()) return 0;
        try {
            var filter = storage.insertionFilter();
            if (!insert && filter != null && !filter.equals(key)) return 0;
            if (exact && storage.availableAmount(key) < amount) return 0;
            return Math.toIntExact(insert ? storage.insert(key, amount, mode) : storage.extract(key, amount, mode));
        } finally {
            context.unlock();
        }
    }

    @Override
    public void update() {
        super.update();
        if (world.isRemote) return;
        if (input && (world.getTotalWorldTime() + pos.toLong()) % 5 == 0) pullFromTube();
        flushChanges();
    }

    private @Nullable IEssentiaTransport neighbor(EnumFacing face) {
        if (world == null) return null;
        var from = pos.offset(face);
        if (!world.isBlockLoaded(from)) return null;
        var tile = world.getTileEntity(from);
        return tile instanceof IEssentiaTransport transport && !tile.isInvalid() && transport.isConnectable(face.getOpposite())
            ? transport : null;
    }

    private void pullFromTube() {
        var side = getForward();
        int suction = getSuctionAmount(side);
        if (suction == 0) return;
        var source = neighbor(side);
        var outlet = side.getOpposite();
        if (source == null || !source.canOutputTo(outlet) || source.getEssentiaAmount(outlet) <= 0
            || source.getSuctionAmount(outlet) >= suction || source.getMinimumSuction() > suction) return;
        var aspect = getSuctionType(side);
        if (aspect == null) aspect = source.getEssentiaType(outlet);
        if (aspect == null) return;
        var key = ThaumcraftIntegration.key(aspect);
        var context = storage.context();
        if (!context.tryOrdinaryLock()) return;
        try {
            var receipt = storage.reserveTransfer(key, 1, true);
            if (receipt == null) return;
            int taken = 0;
            try {
                taken = source.takeEssentia(aspect, 1, outlet);
            } finally {
                receipt.complete(Math.clamp(taken, 0, 1));
            }
            if (taken < 0 || taken > 1)
                PrototypeEngineering.LOGGER.error("Essentia transport at {} returned {} after a request for one unit", pos.offset(side), taken);
        } finally {
            context.unlock();
        }
    }

    private void flushChanges() {
        if (dirty.get() && dirty.getAndSet(false) && world instanceof WorldServer) {
            markDirty();
            markForClientUpdate();
        }
    }

    @Override
    public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing side) {
        if (capability == HatchCapabilities.RESOURCE) return isValid();
        if (capability == AECapabilities.ME_STORAGE) return isConnectable(side);
        return super.hasCapability(capability, side);
    }

    @Override
    public <T> @Nullable T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing side) {
        if (capability == HatchCapabilities.RESOURCE) return isValid() ? HatchCapabilities.RESOURCE.cast(this) : null;
        if (capability == AECapabilities.ME_STORAGE) {
            if (side == null || !isConnectable(side)) return null;
            var current = port;
            if (current == null || current.side() != side) port = current = new Port(this, side);
            return AECapabilities.ME_STORAGE.cast(current);
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void saveAdditional(@NotNull NBTTagCompound tag) {
        super.saveAdditional(tag);
        tag.setBoolean("OutputMode", !input);
        saveLabel(tag);
        tag.setTag("Essentia", KEYS.writeStacks(contents()));
    }

    NBTTagCompound saveForItemDrop() {
        var tag = new NBTTagCompound();
        saveLabel(tag);
        return tag;
    }

    private void saveLabel(NBTTagCompound tag) {
        var filter = label();
        if (filter != null) tag.setString(LABEL, filter.getTag());
        else tag.removeTag(LABEL);
    }

    @Override
    public void loadTag(@NotNull NBTTagCompound tag) {
        super.loadTag(tag);
        var next = createStorage();
        next.restore(KEYS.readStacks(tag.getTagList("Essentia", 10)));
        if (tag.hasKey(LABEL) && !next.setInsertionFilter(ThaumcraftIntegration.key(EssentiaKey.requireAspect(tag.getString(LABEL)))))
            throw new IllegalStateException("Could not restore the essentia hatch label");
        if (isInvalid()) next.context().invalidate();
        storage.context().invalidate();
        input = tag.hasKey("OutputMode") ? !tag.getBoolean("OutputMode") : input;
        storage = next;
    }

    @Override
    public void addAdditionalDrops(List<ItemStack> drops) {
        super.addAdditionalDrops(drops);
        if (!(world instanceof WorldServer server)) return;
        var destination = BuilderDropRecovery.destination(server, pos.toImmutable());
        var context = storage.context();
        context.lock();
        try {
            var stacks = storage.removeForDrops(deferred -> {
                Runnable deliver = () -> {
                    var items = new ObjectArrayList<ItemStack>();
                    packageEssentia(deferred, items);
                    destination.accept(items);
                };
                if (server.isCallingFromMinecraftThread()) deliver.run();
                else server.addScheduledTask(deliver);
            });
            packageEssentia(stacks, drops);
        } finally {
            context.unlock();
        }
    }

    @Override
    protected void setRemoved() {
        storage.context().invalidate();
        flushChanges();
        super.setRemoved();
    }

    @Override
    protected void onChunkUnloaded() {
        storage.context().invalidate();
        flushChanges();
        super.onChunkUnloaded();
    }

    @Override
    protected void clearRemoved() {
        super.clearRemoved();
        if (!storage.isValid()) {
            var tag = new NBTTagCompound();
            saveAdditional(tag);
            loadTag(tag);
        }
    }

    @Override
    protected void writeToStream(ByteBuf data) {
        super.writeToStream(data);
        var packet = new PacketBuffer(data);
        var context = storage.context();
        context.lock();
        try {
            packet.writeBoolean(input).writeInt(Math.toIntExact(storage.storedTotal())).writeInt(capacity());
            var filter = storage.insertionFilter();
            long available = filter == null ? storage.availableTotal() : storage.availableAmount(filter);
            packet.writeInt(Math.toIntExact(available));
            writeAspect(packet, available == 0 ? null : aspect(filter != null ? filter : storage.firstAvailableKey()));
            writeAspect(packet, aspect(filter));
        } finally {
            context.unlock();
        }
    }

    @Override
    protected boolean readFromStream(ByteBuf data) {
        boolean redraw = super.readFromStream(data);
        var packet = new PacketBuffer(data);
        input = packet.readBoolean();
        clientAmount = packet.readInt();
        clientCapacity = packet.readInt();
        clientOutletAmount = packet.readInt();
        clientAspect = Aspect.getAspect(packet.readString(Short.MAX_VALUE));
        clientLabel = Aspect.getAspect(packet.readString(Short.MAX_VALUE));
        return redraw;
    }

    private record Port(EssentiaHatchTile tile, EnumFacing side) implements MEStorage {
        @Override
        public long insert(AEKey key, long amount, Actionable mode, IActionSource source) {
            return tile.canInputFrom(side) ? tile.transfer(key, amount, mode, true, false) : 0;
        }

        @Override
        public long extract(AEKey key, long amount, Actionable mode, IActionSource source) {
            return tile.canOutputTo(side) ? tile.transfer(key, amount, mode, false, false) : 0;
        }

        @Override
        public void getAvailableStacks(KeyCounter out) {
            var context = tile.storage.context();
            if (!tile.canOutputTo(side) || !context.tryOrdinaryLock()) return;
            try {
                var filter = tile.storage.insertionFilter();
                if (filter == null) {
                    for (var entry : tile.storage.snapshot().available().object2LongEntrySet())
                        out.add(entry.getKey(), entry.getLongValue());
                } else {
                    long amount = tile.storage.availableAmount(filter);
                    if (amount > 0) out.add(filter, amount);
                }
            } finally {
                context.unlock();
            }
        }

        @Override
        public ITextComponent getDescription() {
            return ThaumcraftIntegration.keyType().getDescription();
        }
    }
}
