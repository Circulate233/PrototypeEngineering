package com.circulation.prototype_eng.integration.bloodmagic;

import WayofTime.bloodmagic.core.data.SoulNetwork;
import WayofTime.bloodmagic.demonAura.WorldDemonWillHandler;
import WayofTime.bloodmagic.demonAura.WillChunk;
import WayofTime.bloodmagic.iface.IBindable;
import WayofTime.bloodmagic.orb.IBloodOrb;
import WayofTime.bloodmagic.soul.EnumDemonWillType;
import WayofTime.bloodmagic.util.helper.NetworkHelper;
import ae2.tile.AEBaseTile;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.component.ComponentType;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements.WillType;
import com.circulation.prototype_eng.api.structure.StructureComponentProvider;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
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
import java.util.UUID;

public final class BloodMagicHatchTile extends AEBaseTile implements StructureComponentProvider {
    static final ComponentType<MachineInstance, BloodMagicHatchTile> TYPE = new ComponentType<>(
        new ResourceLocation(Tags.MOD_ID, "blood_magic_hatch"), _ -> {
            throw new UnsupportedOperationException("Blood Magic hatch ports are discovered in the structure");
        }, List.of());

    private Kind kind;
    private @Nullable OrbInventory inventory;
    private @Nullable OrbLink link;
    private @Nullable SoulAccess connectedSoul;
    private final List<Entry<?>> ports = List.of(new Entry<>(TYPE, "blood_magic", this));

    @SuppressWarnings("unused") // Forge constructs a tile before reading the saved kind.
    public BloodMagicHatchTile() {
        this(Kind.LIFE_ESSENCE);
    }

    BloodMagicHatchTile(Kind kind) {
        configure(kind);
    }

    private void configure(Kind type) {
        kind = type;
        inventory = type == Kind.LIFE_ESSENCE ? new OrbInventory() : null;
        link = null;
        connectedSoul = null;
    }

    Kind kind() { return kind; }

    @Override public boolean canBeRotated() { return false; }

    @Override
    public Collection<Entry<?>> createStructureComponents(Context context) {
        return ports;
    }

    private @Nullable WorldServer usableWorld() {
        return !isInvalid() && world instanceof WorldServer server && server.isBlockLoaded(pos) ? server : null;
    }

    @Nullable BloodMagicBalance balance(@Nullable WillType type) {
        var server = usableWorld();
        if (server == null) return null;
        if (type == null) return link == null ? null : BloodMagicNetworks.soul(link.owner());
        if (kind == Kind.LIFE_ESSENCE) return null;
        return BloodMagicNetworks.aura(server, pos.getX() >> 4, pos.getZ() >> 4, type);
    }

    @Nullable SoulAccess soul() {
        var current = link;
        if (current == null || usableWorld() == null) return null;
        if (connectedSoul == null) connectedSoul = new SoulAccess(this, current, NetworkHelper.getSoulNetwork(current.owner()));
        return connectedSoul;
    }

    @Nullable WillAccess will(WillType type) {
        return kind == Kind.LIFE_ESSENCE || usableWorld() == null ? null
            : new WillAccess(this, EnumDemonWillType.valueOf(type.name()), WorldDemonWillHandler.getWillChunk(world, pos));
    }

    record SoulAccess(BloodMagicHatchTile tile, OrbLink link, SoulNetwork network) implements BloodMagicBalance.Access {
        int capacity() { return link.capacity(); }
        BloodMagicBalance balance() { return BloodMagicNetworks.soul(link.owner()); }

        @Override public boolean valid() { return tile.usableWorld() != null && link.equals(tile.link); }
        @Override public double read() { return network.getCurrentEssence(); }
        @Override public void write(double amount) {
            if (amount > Integer.MAX_VALUE) throw new IllegalStateException("Soul Network cannot store " + amount + " LP");
            network.setCurrentEssence((int) amount);
        }
    }

    record WillAccess(BloodMagicHatchTile tile, EnumDemonWillType type, WillChunk chunk) implements BloodMagicBalance.Access {
        @Override public boolean valid() {
            return !tile.isInvalid() && tile.world instanceof WorldServer server && currentChunk(server);
        }

        @Override
        public double read() {
            return chunk.getCurrentWill().getWill(type);
        }

        private boolean currentChunk(World world) {
            return world.isBlockLoaded(tile.pos) && WorldDemonWillHandler.getWillChunk(world, tile.pos) == chunk;
        }

        @Override
        public void write(double amount) {
            // A held reservation may need to roll back after the hatch was invalidated.
            var world = tile.world;
            if (world == null || !currentChunk(world)) throw new IllegalStateException("Demon Will chunk changed at " + tile.pos);
            var current = read();
            if (amount > current) WorldDemonWillHandler.fillWill(world, tile.pos, type, amount - current, true);
            else if (amount < current) WorldDemonWillHandler.drainWill(world, tile.pos, type, current - amount, true);
        }
    }

    private record OrbLink(UUID owner, int capacity) {
        static @Nullable OrbLink from(ItemStack stack) {
            if (stack.isEmpty() || !(stack.getItem() instanceof IBloodOrb item) || !(item instanceof IBindable bindable)) return null;
            var orb = item.getOrb(stack);
            var binding = bindable.getBinding(stack);
            return orb == null || binding == null || binding.getOwnerId() == null ? null : new OrbLink(binding.getOwnerId(), orb.getCapacity());
        }
    }

    @SuppressWarnings("ReturnOfInnerClass") // The GUI and Forge automation share the installed slot.
    @Nullable ItemStackHandler orbSlot() { return inventory; }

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
        if (inventory != null) inventory.setStackInSlot(0, new ItemStack(tag.getCompoundTag("Orb")));
    }

    @Override
    public void addAdditionalDrops(List<ItemStack> drops) {
        super.addAdditionalDrops(drops);
        if (inventory != null) {
            var orb = inventory.removeOrb();
            if (!orb.isEmpty()) drops.add(orb);
        }
    }

    private final class OrbInventory extends ItemStackHandler {
        OrbInventory() { super(1); }

        @Override public int getSlotLimit(int slot) { return 1; }
        @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) { return available() && OrbLink.from(stack) != null; }

        private boolean available() { return inventory == this && !isInvalid(); }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? super.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return available() ? super.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }

        private ItemStack removeOrb() { return super.extractItem(0, 1, false); }

        @Override
        protected void onContentsChanged(int slot) {
            if (inventory != this) return;
            link = OrbLink.from(getStackInSlot(slot));
            connectedSoul = null;
            if (world instanceof WorldServer) markDirty();
        }
    }

    public enum Kind { LIFE_ESSENCE, WILL_INPUT, WILL_OUTPUT }
}
