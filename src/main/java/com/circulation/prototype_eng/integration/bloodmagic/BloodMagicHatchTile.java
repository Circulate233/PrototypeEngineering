package com.circulation.prototype_eng.integration.bloodmagic;

import WayofTime.bloodmagic.core.data.SoulNetwork;
import WayofTime.bloodmagic.demonAura.WillChunk;
import WayofTime.bloodmagic.demonAura.WorldDemonWillHandler;
import WayofTime.bloodmagic.iface.IBindable;
import WayofTime.bloodmagic.orb.BloodOrb;
import WayofTime.bloodmagic.orb.IBloodOrb;
import WayofTime.bloodmagic.soul.EnumDemonWillType;
import WayofTime.bloodmagic.util.helper.NetworkHelper;
import ae2.tile.AEBaseTile;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.component.ComponentType;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements.WillType;
import com.circulation.prototype_eng.api.structure.StructureComponentProvider;
import io.netty.buffer.ByteBuf;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class BloodMagicHatchTile extends AEBaseTile implements StructureComponentProvider {
    static final ComponentType<MachineInstance, RecipePort> TYPE = new ComponentType<>(
        new ResourceLocation(Tags.MOD_ID, "blood_magic_hatch"), _ -> {
        throw new UnsupportedOperationException("Blood Magic hatch ports are discovered in the structure");
    }, List.of());
    private volatile @Nullable RecipePort port;
    private Kind kind;
    private @Nullable OrbInventory inventory;
    private volatile @Nullable OrbLink link;
    private @Nullable SoulAccess connectedSoul;
    private volatile OrbAppearance orbAppearance = OrbAppearance.EMPTY;

    @SuppressWarnings("unused") // Forge constructs a tile before reading the saved kind.
    public BloodMagicHatchTile() {
        this(Kind.LIFE_ESSENCE);
    }

    BloodMagicHatchTile(Kind kind) {
        configure(kind);
    }

    private static @Nullable BloodOrb orbOf(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof IBloodOrb item ? item.getOrb(stack) : null;
    }

    private void configure(Kind type) {
        port = null;
        kind = type;
        inventory = type == Kind.LIFE_ESSENCE ? new OrbInventory() : null;
        link = null;
        connectedSoul = null;
        orbAppearance = OrbAppearance.EMPTY;
    }

    OrbAppearance orbAppearance() {
        return orbAppearance;
    }

    @Override
    public boolean canBeRotated() {
        return false;
    }

    @Override
    public Collection<Entry<?>> createStructureComponents(Context context) {
        var current = port;
        if (current == null) {
            var server = usableWorld();
            if (server == null) return List.of();
            var aura = kind == Kind.LIFE_ESSENCE ? null : BloodMagicNetworks.aura(server, pos.getX() >> 4, pos.getZ() >> 4);
            port = current = new RecipePort(this, kind, aura);
        }
        return current.entries;
    }

    @Override
    protected void onChunkUnloaded() {
        port = null;
        connectedSoul = null;
    }

    @Override
    protected void setRemoved() {
        port = null;
        connectedSoul = null;
    }

    private @Nullable WorldServer usableWorld() {
        return !isInvalid() && world instanceof WorldServer server && server.isBlockLoaded(pos) ? server : null;
    }

    @Nullable SoulAccess soul() {
        var current = link;
        if (current == null || usableWorld() == null) return null;
        if (connectedSoul == null)
            connectedSoul = new SoulAccess(this, current, NetworkHelper.getSoulNetwork(current.owner()), BloodMagicNetworks.soul(current.owner()));
        return connectedSoul;
    }

    private void refreshOrb(ItemStack stack) {
        var orb = orbOf(stack);
        link = OrbLink.from(stack, orb);
        connectedSoul = null;
        orbAppearance = orb == null ? OrbAppearance.EMPTY : OrbAppearance.forTier(orb.getTier());
    }

    @SuppressWarnings("ReturnOfInnerClass") // The GUI and Forge automation share the installed slot.
    @Nullable ItemStackHandler orbSlot() {
        return inventory;
    }

    @Override
    public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing side) {
        return capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? inventory != null && !isInvalid() : super.hasCapability(capability, side);
    }

    @Override
    public <T> @Nullable T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing side) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY)
            return inventory == null || isInvalid() ? null : CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(inventory);
        return super.getCapability(capability, side);
    }

    @Override
    public void saveAdditional(@NotNull NBTTagCompound tag) {
        super.saveAdditional(tag);
        tag.setString("BloodMagicKind", kind.name());
        if (inventory != null) tag.setTag("Orb", inventory.getStackInSlot(0).writeToNBT(new NBTTagCompound()));
    }

    @Override
    public void loadTag(@NotNull NBTTagCompound tag) {
        super.loadTag(tag);
        if (tag.hasKey("BloodMagicKind")) configure(Kind.valueOf(tag.getString("BloodMagicKind")));
        if (inventory != null) inventory.restore(new ItemStack(tag.getCompoundTag("Orb")));
    }

    @Override
    protected void writeToStream(ByteBuf buffer) {
        super.writeToStream(buffer);
        buffer.writeByte(orbAppearance.ordinal());
    }

    @Override
    protected boolean readFromStream(ByteBuf buffer) {
        boolean redraw = super.readFromStream(buffer);
        var next = OrbAppearance.VALUES[buffer.readUnsignedByte()];
        if (orbAppearance == next) return redraw;
        orbAppearance = next;
        return true;
    }

    @Override
    public void addAdditionalDrops(List<ItemStack> drops) {
        super.addAdditionalDrops(drops);
        if (inventory != null) {
            var orb = inventory.removeOrb();
            if (!orb.isEmpty()) drops.add(orb);
        }
    }

    enum OrbAppearance implements IStringSerializable {
        EMPTY, WEAK, APPRENTICE, MAGICIAN, MASTER, ARCHMAGE, TRANSCENDENT;

        private static final OrbAppearance[] VALUES = values();
        private final String name = name().toLowerCase(Locale.ROOT);

        static OrbAppearance forTier(int tier) {
            return VALUES[Math.clamp(tier, 1, VALUES.length - 1)];
        }

        @Override
        public @NotNull String getName() {
            return name;
        }
    }

    public enum Kind {LIFE_ESSENCE, WILL_INPUT, WILL_OUTPUT}

    static final class RecipePort {
        private final BloodMagicHatchTile tile;
        private final Kind kind;
        private final @Nullable BloodMagicNetworks.Aura aura;
        private final List<Entry<?>> entries = List.of(new Entry<>(TYPE, "blood_magic", this));

        private RecipePort(BloodMagicHatchTile tile, Kind kind, @Nullable BloodMagicNetworks.Aura aura) {
            this.tile = tile;
            this.kind = kind;
            this.aura = aura;
        }

        boolean available(Kind expected) {
            return kind == expected && tile.port == this && (kind != Kind.LIFE_ESSENCE || tile.link != null);
        }

        @Nullable BloodMagicBalance balance(@Nullable WillType type) {
            if (aura != null && type != null) return aura.balance(type);
            var current = tile.link;
            return current == null ? null : BloodMagicNetworks.soul(current.owner());
        }

        @Nullable SoulAccess soul() {
            return tile.soul();
        }

        @Nullable WillAccess will(WillType type) {
            var server = tile.usableWorld();
            return server == null || aura == null ? null : new WillAccess(this, EnumDemonWillType.valueOf(type.name()),
                WorldDemonWillHandler.getWillChunk(server, tile.pos), aura.balance(type));
        }
    }

    record SoulAccess(BloodMagicHatchTile tile, OrbLink link, SoulNetwork network, BloodMagicBalance balance) implements BloodMagicBalance.Access {
        int capacity() {
            return link.capacity();
        }

        @Override
        public boolean valid() {
            return tile.connectedSoul == this && tile.usableWorld() != null;
        }

        @Override
        public double read() {
            return network.getCurrentEssence();
        }

        @Override
        public void write(double amount) {
            if (amount > Integer.MAX_VALUE)
                throw new IllegalStateException("Soul Network cannot store " + amount + " LP");
            network.setCurrentEssence((int) amount);
        }
    }

    record WillAccess(RecipePort port, EnumDemonWillType type,
                      WillChunk chunk, BloodMagicBalance balance) implements BloodMagicBalance.Access {
        @Override
        public boolean valid() {
            var tile = port.tile;
            return tile.port == port && !tile.isInvalid() && tile.world instanceof WorldServer server && currentChunk(server);
        }

        @Override
        public double read() {
            return chunk.getCurrentWill().getWill(type);
        }

        private boolean currentChunk(World world) {
            var tile = port.tile;
            return world.isBlockLoaded(tile.pos) && WorldDemonWillHandler.getWillChunk(world, tile.pos) == chunk;
        }

        @Override
        public void write(double amount) {
            // A held reservation may need to roll back after the hatch was invalidated.
            var tile = port.tile;
            var world = tile.world;
            if (world == null || !currentChunk(world))
                throw new IllegalStateException("Demon Will chunk changed at " + tile.pos);
            var current = read();
            if (amount > current) WorldDemonWillHandler.fillWill(world, tile.pos, type, amount - current, true);
            else if (amount < current) WorldDemonWillHandler.drainWill(world, tile.pos, type, current - amount, true);
        }
    }

    private record OrbLink(UUID owner, int capacity) {
        static @Nullable OrbLink from(ItemStack stack, @Nullable BloodOrb orb) {
            if (orb == null || !(stack.getItem() instanceof IBindable bindable)) return null;
            var binding = bindable.getBinding(stack);
            return binding == null || binding.getOwnerId() == null ? null : new OrbLink(binding.getOwnerId(), orb.getCapacity());
        }
    }

    private final class OrbInventory extends ItemStackHandler {
        OrbInventory() {
            super(1);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return available() && OrbLink.from(stack, orbOf(stack)) != null;
        }

        private boolean available() {
            return inventory == this && !isInvalid();
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? super.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return available() ? super.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }

        private ItemStack removeOrb() {
            return super.extractItem(0, 1, false);
        }

        private void restore(ItemStack stack) {
            stacks.set(0, stack);
            refreshOrb(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            if (inventory != this) return;
            var previous = orbAppearance;
            refreshOrb(getStackInSlot(slot));
            if (world instanceof WorldServer) {
                markDirty();
                if (previous != orbAppearance) markForUpdate();
            }
        }
    }
}
