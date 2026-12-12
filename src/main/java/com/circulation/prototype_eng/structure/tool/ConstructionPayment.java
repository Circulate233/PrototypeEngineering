package com.circulation.prototype_eng.structure.tool;

import ae2.api.config.Actionable;
import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import ae2.items.misc.GenericResourcePackageItem;
import com.circulation.prototype_eng.PrototypeEngineering;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectList;
import it.unimi.dsi.fastutil.objects.ObjectLists;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.wrapper.PlayerInvWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

import static com.circulation.prototype_eng.structure.StructureMaterials.matchesItem;

final class ConstructionPayment {
    interface Network {
        long extract(AEKey key, long amount, Actionable action);
        long insert(AEKey key, long amount);
    }

    static final ConstructionPayment FREE = new ConstructionPayment(null, null, 0, null, ObjectLists.emptyList(), null);
    private final @Nullable GenericStack resource;
    private final @Nullable Network me;
    private final long networkAmount;
    private final @Nullable ItemTake item;
    private final ObjectList<FluidEdit> fluids;
    private final @Nullable Sources sources;
    private final Quote quote = new Quote(this, 0);
    private long networkTaken;
    private ItemStack itemTaken = ItemStack.EMPTY;
    private boolean splitInPlace;
    private int edited;

    private ConstructionPayment(@Nullable GenericStack resource, @Nullable Network me, long networkAmount,
                                @Nullable ItemTake item, ObjectList<FluidEdit> fluids, @Nullable Sources sources) {
        this.resource = resource;
        this.me = me;
        this.networkAmount = networkAmount;
        this.item = item;
        this.fluids = fluids;
        this.sources = sources;
    }

    private static void give(EntityPlayer player, ItemStack stack) {
        if (!stack.isEmpty() && !player.inventory.addItemStackToInventory(stack)) player.dropItem(stack, false);
    }

    private static boolean sourceCurrent(Sources current, FluidEdit edit) {
        return current.current(edit.inventory) && edit.slot < edit.inventory.getSlots()
            && ItemStack.areItemStacksEqual(edit.inventory.getStackInSlot(edit.slot), edit.before);
    }

    boolean canBatch() {
        return networkAmount == 1 && networkTaken == 0 && resource != null && resource.what() instanceof AEItemKey;
    }

    boolean commit() {
        return commit(1);
    }

    boolean commit(int consecutive) {
        if (resource == null || sources == null) return true;
        if (item != null && networkAmount == 0) return takeItem(sources, item, (AEItemKey) resource.what());
        if (!fluidsCurrent(sources)) return false;
        if (me != null && networkAmount > 0 && networkTaken == 0) {
            long request = consecutive > 1 && canBatch() ? consecutive : networkAmount;
            networkTaken = me.extract(resource.what(), request, Actionable.MODULATE);
            if (networkTaken < 0 || networkTaken > request)
                throw new IllegalStateException("Invalid construction network extraction amount");
            if (networkTaken < networkAmount) return false;
        }
        if (item != null) return takeItem(sources, item, (AEItemKey) resource.what());
        if (fluids.isEmpty()) return true;
        if (!fluidsCurrent(sources)) return false;
        for (int index = 0; index < fluids.size(); index++) {
            var edit = fluids.get(index);
            if (!sourceCurrent(sources, edit)) return false;
            edited++;
            edit.inventory.setStackInSlot(edit.slot, edit.after.copy());
            if (!ItemStack.areItemStacksEqual(edit.inventory.getStackInSlot(edit.slot), edit.after)) return false;
        }
        return true;
    }

    private boolean takeItem(Sources current, ItemTake take, AEItemKey key) {
        if (take.plainSlot) {
            var stack = current.owner.inventory.mainInventory.get(take.slot);
            if (stack.getCount() > 1 && stack.getTagCompound() == null) {
                if (!matchesItem(key, stack)) return false;
                // A plain split only shrinks the source. Materialize its independent copy only on rollback.
                stack.shrink(1);
                splitInPlace = true;
                current.owner.inventory.markDirty();
                return true;
            }
        }
        if (!current.current(take.inventory)) return false;
        itemTaken = take.inventory.extractItem(take.slot, 1, false);
        return itemTaken.getCount() == 1 && matchesItem(key, itemTaken);
    }

    private boolean fluidsCurrent(Sources current) {
        for (int index = 0; index < fluids.size(); index++) {
            if (!sourceCurrent(current, fluids.get(index))) return false;
        }
        return true;
    }

    void finish() {
        if (sources == null) return;
        if (networkTaken > 0) {
            networkTaken -= networkAmount;
            if (networkTaken > 0) {
                sources.release();
                sources.reserved = this;
            }
        }
        if (item != null && networkAmount == 0) {
            itemTaken = ItemStack.EMPTY;
            splitInPlace = false;
            sources.completedItem = this;
            return;
        }
        var owner = sources.owner;
        for (int index = 0; index < fluids.size(); index++) {
            var edit = fluids.get(index);
            for (int containerIndex = 0; containerIndex < edit.returned.size(); containerIndex++)
                give(owner, edit.returned.get(containerIndex));
        }
    }

    void refund(EntityPlayer player) {
        while (edited > 0) {
            var edit = fluids.get(--edited);
            boolean restored;
            try {
                var current = edit.inventory.getStackInSlot(edit.slot);
                if (ItemStack.areItemStacksEqual(current, edit.after))
                    edit.inventory.setStackInSlot(edit.slot, edit.before);
                restored = ItemStack.areItemStacksEqual(edit.inventory.getStackInSlot(edit.slot), edit.before);
            } catch (RuntimeException failure) {
                PrototypeEngineering.LOGGER.error("Failed to restore construction fluid container", failure);
                restored = ItemStack.areItemStacksEqual(edit.inventory.getStackInSlot(edit.slot), edit.before);
            }
            if (!restored && resource != null)
                give(player, GenericResourcePackageItem.wrap(resource.what(), edit.amount));
        }
        if (splitInPlace) {
            itemTaken = ((AEItemKey) Objects.requireNonNull(resource).what()).toStack(1);
            splitInPlace = false;
        }
        if (item != null && !itemTaken.isEmpty()) {
            give(player, sources != null && sources.current(item.inventory) && item.slot < item.inventory.getSlots()
                ? item.inventory.insertItem(item.slot, itemTaken, false) : itemTaken);
            itemTaken = ItemStack.EMPTY;
        }
        if (resource != null && networkTaken > 0) {
            long balance = networkTaken;
            networkTaken = 0;
            long restored = me == null ? 0 : me.insert(resource.what(), balance);
            if (restored < balance) {
                long rest = balance - restored;
                if (resource.what() instanceof AEItemKey key) {
                    give(player, key.toStack(Math.toIntExact(rest)));
                } else give(player, GenericResourcePackageItem.wrap(resource.what(), rest));
            }
        }
    }

    static final class Sources {
        private final EntityPlayer owner;
        final PlayerInvWrapper direct;
        private final Object2ObjectOpenHashMap<AEKey, ItemTake> verified = new Object2ObjectOpenHashMap<>();
        private final Reference2IntOpenHashMap<IItemHandler> origins = new Reference2IntOpenHashMap<>();
        private final ObjectArrayList<IItemHandler> inventories = new ObjectArrayList<>();
        private boolean enumerated;
        private @Nullable ConstructionPayment completedItem;
        private @Nullable ConstructionPayment reserved;

        void release() {
            var unused = reserved;
            if (unused == null) return;
            reserved = null;
            unused.refund(owner);
        }

        Sources(EntityPlayer owner) {
            this.owner = owner;
            direct = new PlayerInvWrapper(owner.inventory);
            inventories.add(direct);
            origins.defaultReturnValue(-1);
        }

        private static boolean canTake(IItemHandler handler, int slot, AEItemKey key) {
            if (!matchesItem(key, handler.getStackInSlot(slot))) return false;
            var take = handler.extractItem(slot, 1, true);
            return take.getCount() == 1 && matchesItem(key, take);
        }

        private boolean valid(ItemTake take, AEItemKey key) {
            var inventory = take.inventory;
            if (inventory == direct) return matchesItem(key, direct.getStackInSlot(take.slot));
            return current(inventory) && take.slot < inventory.getSlots() && canTake(inventory, take.slot, key);
        }

        void beginSlice() {
            enumerated = false;
        }

        ObjectArrayList<IItemHandler> inventories() {
            if (!enumerated) rescan();
            return inventories;
        }

        private void rescan() {
            inventories.size(1);
            origins.clear();
            for (int slot = 0; slot < direct.getSlots(); slot++) {
                var nested = direct.getStackInSlot(slot).getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
                if (nested != null && !origins.containsKey(nested)) {
                    origins.put(nested, slot);
                    inventories.add(nested);
                }
            }
            enumerated = true;
        }

        private boolean current(IItemHandler handler) {
            if (handler == direct) return true;
            int anchor = origins.getInt(handler);
            return anchor >= 0 && direct.getStackInSlot(anchor).getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null) == handler;
        }

        private @Nullable ItemTake find(GenericStack resource, AEItemKey key) {
            var last = completedItem;
            var previous = last != null && last.resource == resource ? last.item : verified.get(key);
            if (previous != null && valid(previous, key)) return previous;
            // PlayerInvWrapper exposes the main inventory first. Its simulated extraction just copies the stack.
            var main = owner.inventory.mainInventory;
            int slot = 0;
            for (; slot < main.size(); slot++) {
                var stack = main.get(slot);
                if (!stack.isEmpty() && matchesItem(key, stack)) return remember(key, direct, slot);
            }
            for (; slot < direct.getSlots(); slot++) {
                if (matchesItem(key, direct.getStackInSlot(slot))) return remember(key, direct, slot);
            }
            var handlers = inventories();
            for (int index = 1; index < handlers.size(); index++) {
                var handler = handlers.get(index);
                if (!current(handler)) continue;
                for (int nested = 0; nested < handler.getSlots(); nested++) {
                    if (canTake(handler, nested, key)) return remember(key, handler, nested);
                }
            }
            if (previous != null) verified.remove(key);
            return null;
        }

        private ItemTake remember(AEItemKey key, IItemHandler handler, int slot) {
            var take = new ItemTake(handler, slot, handler == direct && owner.inventory.getClass() == InventoryPlayer.class
                && slot < owner.inventory.mainInventory.size() && key.getItem() instanceof ItemBlock
                && key.getItem().getClass().getPackageName().equals("net.minecraft.item"));
            verified.put(key, take);
            return take;
        }

        Quote prepare(GenericStack resource, @Nullable Network me) {
            var held = reserved;
            if (held != null) {
                reserved = null;
                if (held.me == me && resource.equals(held.resource)) return held.quote;
                held.refund(owner);
            }
            if (resource.what() instanceof AEItemKey key) {
                var item = find(resource, key);
                // Nested inventories can call back into payment preparation during simulated extraction.
                var prior = completedItem;
                if (prior != null && prior.item == item && resource.amount() == 1) {
                    completedItem = null;
                    return prior.quote;
                }
                return quote(resource, me, item == null ? 0 : 1, item, ObjectLists.emptyList());
            }
            var fluids = new ObjectArrayList<FluidEdit>();
            long local = 0;
            if (resource.what() instanceof AEFluidKey fluid) {
                var handlers = inventories();
                for (int index = 0; index < handlers.size() && local < resource.amount(); index++) {
                    var handler = handlers.get(index);
                    if (!(handler instanceof IItemHandlerModifiable writable) || !current(handler)) continue;
                    for (int slot = 0; slot < handler.getSlots() && local < resource.amount(); slot++) {
                        var stack = handler.getStackInSlot(slot);
                        if (stack.isEmpty()) continue;
                        int count = stack.getCount();
                        if (count == 1 && !stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) continue;
                        var after = ItemStack.EMPTY;
                        ObjectList<ItemStack> returned = ObjectLists.emptyList();
                        long taken = 0;
                        for (int container = 0; container < count && local + taken < resource.amount(); container++) {
                            var copy = stack.copy();
                            copy.setCount(1);
                            var fluidHandler = FluidUtil.getFluidHandler(copy);
                            if (fluidHandler == null) break;
                            int request = (int) Math.min(Integer.MAX_VALUE, resource.amount() - local - taken);
                            var drained = fluidHandler.drain(fluid.toStack(request), true);
                            if (drained == null || drained.amount <= 0 || !fluid.equals(AEFluidKey.of(drained))) break;
                            if (drained.amount > request)
                                throw new IllegalStateException("Construction container returned too much fluid");
                            taken += drained.amount;
                            if (count == 1) after = fluidHandler.getContainer();
                            else {
                                if (container == 0) {
                                    after = stack.copy();
                                    returned = new ObjectArrayList<>();
                                }
                                after.shrink(1);
                                returned.add(fluidHandler.getContainer());
                            }
                        }
                        if (taken > 0) {
                            fluids.add(new FluidEdit(writable, slot, stack.copy(), after, returned, taken));
                            local += taken;
                        }
                    }
                }
            }
            return quote(resource, me, local, null, fluids);
        }

        private Quote quote(GenericStack resource, @Nullable Network me, long local, @Nullable ItemTake item,
                            ObjectList<FluidEdit> fluids) {
            long remaining = resource.amount() - local;
            long available = me == null || remaining <= 0 ? 0 : me.extract(resource.what(), remaining, Actionable.SIMULATE);
            if (available < 0 || available > remaining)
                throw new IllegalStateException("Invalid construction network simulation");
            if (available != remaining) return new Quote(null, remaining - available);
            return new ConstructionPayment(resource, me, remaining, item, fluids, this).quote;
        }
    }

    record Quote(@Nullable ConstructionPayment payment, long missing) {
    }

    private record ItemTake(IItemHandler inventory, int slot, boolean plainSlot) {
    }

    private record FluidEdit(IItemHandlerModifiable inventory, int slot, ItemStack before, ItemStack after,
                             ObjectList<ItemStack> returned, long amount) {
    }
}
