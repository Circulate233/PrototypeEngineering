package com.circulation.prototype_eng.storage;

import ae2.api.AECapabilities;
import ae2.api.config.Actionable;
import ae2.api.networking.security.IActionSource;
import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.GenericStack;
import ae2.api.stacks.KeyCounter;
import ae2.api.storage.MEStorage;
import ae2.me.storage.ExternalStorageFacade;
import ae2.parts.automation.StackWorldBehaviors;
import com.circulation.prototype_eng.api.HatchCapabilities;
import com.circulation.prototype_eng.api.storage.ResourceHatch;
import com.circulation.prototype_eng.api.storage.SlottedResourceStorage;
import com.circulation.prototype_eng.api.storage.StorageContext;
import com.circulation.prototype_eng.energy.EnergyBuffer;
import com.circulation.prototype_eng.energy.EnergyCompatibility;
import com.circulation.prototype_eng.energy.EnergyHatchBlockEntity;
import com.circulation.prototype_eng.util.AEKeyLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.LongUnaryOperator;

/**
 * One tile's bounded automatic IO cursors. External capabilities are resolved anew for each tick.
 */
public final class HatchAutoTransfer {
    private static final int PROBES = 4;
    private static final int ENUMERATION_INTERVAL = 20;
    private static final IActionSource SOURCE = IActionSource.empty();
    private final ResourceCursor[] cursors = new ResourceCursor[EnumFacing.VALUES.length];
    private long tick;
    private long inputOrder = -1, outputOrder = -1;
    private int firstFace;
    private boolean enumeratedThisTick;

    private ResourceCursor cursor(int face) {
        var current = cursors[face];
        if (current == null) cursors[face] = current = new ResourceCursor();
        return current;
    }

    private static boolean current(WorldServer world, BlockPos position, @Nullable TileEntity tile) {
        return world.isBlockLoaded(position, false) && world.getTileEntity(position) == tile
            && (tile == null || !tile.isInvalid());
    }

    @SuppressWarnings("UnstableApiUsage")
    // AE's registered type-specific external storage bridge is the intended extension point.
    private static ResourceEndpoint resourceEndpoint(WorldServer world, BlockPos position, EnumFacing face,
                                                     @Nullable TileEntity neighbor, @Nullable ResourceHatch resource) {
        var direct = neighbor == null ? null : neighbor.getCapability(AECapabilities.ME_STORAGE, face);
        if (direct != null) {
            var output = resource != null && resource.output() instanceof SlottedResourceStorage slotted ? slotted : null;
            return new ResourceEndpoint(List.of(new ResourcePort(null, direct)), output, peerContexts(neighbor, face, resource));
        }
        var ports = new ObjectArrayList<ResourcePort>();
        for (var entry : StackWorldBehaviors.createExternalStorageStrategies(world, position, face).entrySet()) {
            var wrapper = entry.getValue().createWrapper(false, () -> {
            });
            if (wrapper != null) ports.add(new ResourcePort(entry.getKey(), wrapper));
        }
        return ports.isEmpty() ? ResourceEndpoint.EMPTY : new ResourceEndpoint(ports, null, peerContexts(neighbor, face, resource));
    }

    private static List<StorageContext> peerContexts(@Nullable TileEntity neighbor, EnumFacing face,
                                                     @Nullable ResourceHatch resource) {
        var contexts = new ObjectArrayList<StorageContext>(4);
        if (resource != null) {
            var input = resource.input();
            var output = resource.output();
            if (input != null) addContext(contexts, input.context());
            if (output != null) addContext(contexts, output.context());
        }
        var energyInput = HatchCapabilities.findEnergyInput(neighbor, face);
        var energyOutput = HatchCapabilities.findEnergyOutput(neighbor, face);
        if (energyInput != null) addContext(contexts, energyInput.context());
        if (energyOutput != null) addContext(contexts, energyOutput.context());
        return contexts;
    }

    private static void exportResources(SlottedResourceBuffer output, ResourceEndpoint peer, ResourceCursor cursor,
                                        long fluidRate, BooleanSupplier current) {
        for (int probe = 0; probe < PROBES && current.getAsBoolean() && output.isValid(); probe++) {
            int slot = Math.floorMod(cursor.outputSlot++, output.size());
            var stack = output.getStack(slot);
            if (stack == null) continue;
            var elements = peer.ports();
            for (int index5 = 0; index5 < elements.size(); index5++) {
                var port = elements.get(index5);
                if (port.type() != null && port.type() != stack.what().getType()) continue;
                long offered = output.extract(slot, stack.what(), fluidLimit(stack.what(), stack.amount(), fluidRate), Actionable.SIMULATE);
                var reservation = offered > 0 ? output.reserveTransfer(slot, stack.what(), offered, false) : null;
                if (reservation != null)
                    settle(output.context(), reservation, amount -> port.storage().insert(stack.what(), amount, Actionable.MODULATE, SOURCE));
                break;
            }
        }
    }

    private static long fluidLimit(AEKey key, long amount, long maximum) {
        return key instanceof AEFluidKey && maximum > 0 ? Math.min(amount, maximum) : amount;
    }

    static void energy(@Nullable EnergyBuffer input, @Nullable EnergyBuffer output, @Nullable IEnergyStorage forge,
                       @Nullable TileEntity neighbor, @Nullable EnumFacing face, @Nullable LongUnaryOperator fluxPlug,
                       List<StorageContext> peerContexts, boolean pull, boolean push, BooleanSupplier current) {
        var contexts = new ObjectArrayList<StorageContext>(4);
        if (input != null) addContext(contexts, input.context());
        if (output != null) addContext(contexts, output.context());
        if (!includePeer(contexts, peerContexts) || !tryLocks(contexts)) return;
        try {
            if (!current.getAsBoolean() || !validContexts(contexts)) return;
            IEnergyStorage rf = null;
            boolean triedRf = false;
            if (pull && input != null) {
                var source = forge != null && forge.canExtract() ? forge : null;
                if (source == null && neighbor != null && face != null) {
                    rf = EnergyCompatibility.redstoneFlux(neighbor, face);
                    triedRf = true;
                    if (rf != null && rf.canExtract()) source = rf;
                }
                if (source != null) {
                    long offered = input.receiveEnergy(Math.min(Integer.MAX_VALUE, input.externalReceiveLimit()), Actionable.SIMULATE);
                    var reservation = offered > 0 ? input.reserveTransfer(offered, true) : null;
                    if (reservation != null) {
                        var selected = source;
                        settle(input.context(), reservation, amount -> selected.extractEnergy((int) amount, false));
                    }
                }
            }
            if (push && output != null && current.getAsBoolean() && output.isValid()) {
                if (fluxPlug != null) pushEnergy(output, output.externalExtractLimit(), fluxPlug);
                else {
                    var sink = forge != null && forge.canReceive() ? forge : null;
                    if (sink == null && neighbor != null && face != null) {
                        if (!triedRf) rf = EnergyCompatibility.redstoneFlux(neighbor, face);
                        if (rf != null && rf.canReceive()) sink = rf;
                    }
                    if (sink != null) {
                        var selected = sink;
                        pushEnergy(output, Math.min(Integer.MAX_VALUE, output.externalExtractLimit()),
                            amount -> selected.receiveEnergy((int) amount, false));
                    }
                }
            }
        } finally {
            unlock(contexts);
        }
    }

    private static void pushEnergy(EnergyBuffer output, long limit, LongUnaryOperator receiver) {
        long offered = output.extractEnergy(limit, Actionable.SIMULATE);
        var reservation = offered > 0 ? output.reserveTransfer(offered, false) : null;
        if (reservation != null) settle(output.context(), reservation, receiver);
    }

    private static void settle(StorageContext context, NativeTransferReservation reservation, LongUnaryOperator external) {
        try {
            long actual = external.applyAsLong(reservation.amount());
            if (actual < 0 || actual > reservation.amount())
                throw new IllegalStateException("External storage returned an unknown transfer amount");
            reservation.complete(actual);
        } catch (RuntimeException | Error failure) {
            // Unknown external effects cannot be refunded. Retain the native hold and stop this lifetime.
            try {
                context.invalidate();
            } catch (RuntimeException | Error invalidation) {
                failure.addSuppressed(invalidation);
            }
            throw failure;
        }
    }

    private static boolean validContexts(List<StorageContext> contexts) {
        for (int index2 = 0; index2 < contexts.size(); index2++) {
            var context = contexts.get(index2);
            if (!context.isValid()) return false;
        }
        return true;
    }

    private static void addContext(List<StorageContext> contexts, StorageContext context) {
        if (!contexts.contains(context)) contexts.add(context);
    }

    private static boolean includePeer(List<StorageContext> local, List<StorageContext> peer) {
        for (int index3 = 0; index3 < peer.size(); index3++) {
            var context = peer.get(index3);
            if (local.contains(context)) return false;
            local.add(context);
        }
        local.sort(Comparator.comparingLong(StorageContext::order));
        return true;
    }

    private static boolean tryLocks(List<StorageContext> contexts) {
        int acquired = 0;
        for (int index4 = 0; index4 < contexts.size(); index4++) {
            var context = contexts.get(index4);
            if (!context.tryOrdinaryLock()) {
                for (int i = acquired - 1; i >= 0; i--) contexts.get(i).unlockDeferred();
                return false;
            }
            acquired++;
        }
        return true;
    }

    private static void unlock(List<StorageContext> contexts) {
        for (int i = contexts.size() - 1; i >= 0; i--) contexts.get(i).unlockDeferred();
        contexts.forEach(StorageContext::publishChanges);
    }

    public void tickResources(ResourceHatchBlockEntity host) {
        if (!(host.getWorld() instanceof WorldServer world) || !world.isCallingFromMinecraftThread()
            || !current(world, host.getPos(), host)) return;
        if (!host.autoInput() && !host.autoOutput()) return;
        var hatch = host.storage();
        beginTick();
        for (int offset = 0; offset < EnumFacing.VALUES.length; offset++) {
            int faceIndex = (firstFace + offset) % EnumFacing.VALUES.length;
            var direction = EnumFacing.VALUES[faceIndex];
            var position = host.getPos().offset(direction);
            if (!world.isBlockLoaded(position, false)) {
                if (cursors[faceIndex] != null) cursors[faceIndex].clear();
                continue;
            }
            var neighbor = world.getTileEntity(position);
            observeNeighbor(faceIndex, neighbor);
            if (neighbor != null && neighbor.isInvalid()) continue;
            var face = direction.getOpposite();
            var resource = HatchCapabilities.findResource(neighbor, face);
            var peer = resourceEndpoint(world, position, face, neighbor, resource);
            if (peer.ports().isEmpty()) {
                if (cursors[faceIndex] != null) cursors[faceIndex].clear();
                continue;
            }
            boolean input = host.autoInput();
            boolean output = host.autoOutput();
            long fluidInput = host.maxFluidInputRate(), fluidOutput = host.maxFluidOutputRate();
            resources(hatch, peer, faceIndex, host.mode().hasInput() && input, host.mode().hasOutput() && output, fluidInput, fluidOutput,
                () -> current(world, host.getPos(), host) && host.storage() == hatch
                    && current(world, position, neighbor) && (resource == null || resource.isValid())
                    && host.autoInput() == input && host.autoOutput() == output
                    && host.maxFluidInputRate() == fluidInput && host.maxFluidOutputRate() == fluidOutput);
        }
    }

    public void tickEnergy(EnergyHatchBlockEntity host) {
        if (!(host.getWorld() instanceof WorldServer world) || !world.isCallingFromMinecraftThread()
            || !current(world, host.getPos(), host)) return;
        if (!host.autoInput() && !host.autoOutput()) return;
        var input = host.inputStorage();
        var output = host.outputStorage();
        for (var direction : EnumFacing.VALUES) {
            var position = host.getPos().offset(direction);
            if (!world.isBlockLoaded(position, false)) continue;
            var neighbor = world.getTileEntity(position);
            if (neighbor == null || neighbor.isInvalid()) continue;
            var face = direction.getOpposite();
            boolean inputEnabled = host.autoInput(), outputEnabled = host.autoOutput();
            boolean pull = input != null && inputEnabled, push = output != null && outputEnabled;
            var fluxPlug = push ? EnergyCompatibility.fluxPlug(neighbor, face) : null;
            boolean checkLegacy = pull || push && fluxPlug == null;
            var forge = checkLegacy ? neighbor.getCapability(CapabilityEnergy.ENERGY, face) : null;
            if (forge == null && fluxPlug == null && !EnergyCompatibility.hasRedstoneFlux(neighbor)) continue;
            var contexts = peerContexts(neighbor, face, HatchCapabilities.findResource(neighbor, face));
            energy(input, output, forge, neighbor, face, fluxPlug, contexts, pull, push,
                () -> current(world, host.getPos(), host) && current(world, position, neighbor)
                    && host.inputStorage() == input && host.outputStorage() == output
                    && host.autoInput() == inputEnabled && host.autoOutput() == outputEnabled);
        }
    }

    void beginTick() {
        tick++;
        firstFace = (firstFace + 1) % EnumFacing.VALUES.length;
        enumeratedThisTick = false;
    }

    void observeNeighbor(int face, @Nullable TileEntity neighbor) {
        if (neighbor == null && cursors[face] == null) return;
        var cursor = cursor(face);
        if (cursor.neighbor.get() != neighbor || neighbor != null && neighbor.isInvalid()) {
            cursor.clear();
            cursor.neighbor = new WeakReference<>(neighbor);
        }
    }

    void resources(BufferedResourceHatch hatch, ResourceEndpoint peer, int face, boolean inputEnabled,
                   boolean outputEnabled, long fluidInputRate, long fluidOutputRate, BooleanSupplier current) {
        if (peer.ports().isEmpty()) return;
        long nextInputOrder = hatch.input() == null ? -1 : hatch.input().context().order();
        long nextOutputOrder = hatch.output() == null ? -1 : hatch.output().context().order();
        if (nextInputOrder != inputOrder || nextOutputOrder != outputOrder) {
            for (var cursor : cursors) if (cursor != null) cursor.clear();
            inputOrder = nextInputOrder;
            outputOrder = nextOutputOrder;
        }
        var contexts = new ObjectArrayList<StorageContext>(4);
        if (hatch.input() != null) addContext(contexts, hatch.input().context());
        if (hatch.output() != null) addContext(contexts, hatch.output().context());
        if (!includePeer(contexts, peer.contexts()) || !tryLocks(contexts)) return;
        try {
            if (!current.getAsBoolean() || !validContexts(contexts)) return;
            var cursor = cursor(face);
            if (inputEnabled && hatch.input() instanceof SlottedResourceBuffer input)
                importResources(input, peer, cursor, fluidInputRate, current);
            if (outputEnabled && hatch.output() instanceof SlottedResourceBuffer output)
                exportResources(output, peer, cursor, fluidOutputRate, current);
        } finally {
            unlock(contexts);
        }
    }

    private void importResources(SlottedResourceBuffer input, ResourceEndpoint peer, ResourceCursor cursor,
                                 long fluidRate, BooleanSupplier current) {
        for (int probe = 0; probe < PROBES && current.getAsBoolean() && input.isValid(); probe++) {
            if (cursor.pending == null) {
                cursor.port = Math.floorMod(cursor.nextPort++, peer.ports().size());
                cursor.pending = candidate(peer, cursor, cursor.port);
                cursor.remainingTargets = input.size();
                if (cursor.pending == null || !input.isSupportedType(cursor.pending.what().getType())) {
                    cursor.pending = null;
                    continue;
                }
            }
            var key = cursor.pending.what();
            var port = peer.ports().get(Math.floorMod(cursor.port, peer.ports().size()));
            if (port.type() != null && port.type() != key.getType()) {
                cursor.pending = null;
                continue;
            }
            if (cursor.pendingSource != null && peer.slots() == null && !(port.storage() instanceof ExternalStorageFacade)) {
                refreshGeneric(port.storage(), cursor.pendingSource, cursor);
                if (cursor.pending == null) continue;
            }
            if (!current.getAsBoolean() || !input.isValid()) return;
            int slot = Math.floorMod(cursor.inputSlot++, input.size());
            long maximum = fluidLimit(key, cursor.pending.amount(), fluidRate);
            long offered = input.insert(slot, key, maximum, Actionable.SIMULATE);
            var reservation = offered > 0 ? input.reserveTransfer(slot, key, offered, true) : null;
            if (reservation != null) {
                settle(input.context(), reservation, amount -> port.storage().extract(key, amount, Actionable.MODULATE, SOURCE));
                cursor.pending = null;
            } else if (--cursor.remainingTargets == 0) {
                cursor.pending = null;
            }
        }
    }

    private @Nullable GenericStack candidate(ResourceEndpoint peer, ResourceCursor cursor, int portIndex) {
        var port = peer.ports().get(portIndex);
        var source = cursor.sources.computeIfAbsent(port.type(), ignored -> new SourceCursor());
        cursor.pendingSource = null;
        if (peer.slots() != null) {
            int count = peer.slots().size();
            return count == 0 ? null : peer.slots().getStack(Math.floorMod(source.slot++, count));
        }
        if (port.storage() instanceof ExternalStorageFacade facade) {
            int count = facade.getSlots();
            return count <= 0 ? null : facade.getStackInSlot(Math.floorMod(source.slot++, count));
        }
        refreshGeneric(port.storage(), source, cursor);
        if (source.queued.isEmpty()) return null;
        cursor.pendingSource = source;
        var key = source.queued.firstKey();
        return new GenericStack(key, source.queued.removeLong(key));
    }

    private void refreshGeneric(MEStorage storage, SourceCursor source, ResourceCursor cursor) {
        if (enumeratedThisTick || tick < source.nextEnumeration) return;
        var reported = KeyCounter.checked();
        storage.getAvailableStacks(reported);
        var fresh = new AEKeyLinkedOpenHashMap(reported.size());
        reported.forEach((key, amount) -> {
            if (amount > 0) fresh.addTo(key, amount);
        });
        // Preserve unvisited keys ahead of previously visited/new keys, even across frequent reports.
        var queued = source.queued.object2LongEntrySet().iterator();
        while (queued.hasNext()) {
            var entry = queued.next();
            long amount = fresh.getLong(entry.getKey());
            if (amount <= 0) queued.remove();
            else entry.setValue(amount);
        }
        fresh.forEachEntry((key, amount) -> {
            if (!source.queued.containsKey(key)) source.queued.addTo(key, amount);
        });
        if (cursor.pending != null && cursor.pendingSource == source) {
            var key = cursor.pending.what();
            long amount = fresh.getLong(key);
            if (amount <= 0) {
                cursor.pending = null;
                cursor.pendingSource = null;
                cursor.remainingTargets = 0;
            } else {
                cursor.pending = new GenericStack(key, amount);
                source.queued.removeLong(key);
            }
        }
        source.nextEnumeration = tick + ENUMERATION_INTERVAL;
        enumeratedThisTick = true;
    }

    record ResourcePort(@Nullable AEKeyType type, MEStorage storage) {
    }

    record ResourceEndpoint(List<ResourcePort> ports, @Nullable SlottedResourceStorage slots,
                            List<StorageContext> contexts) {
        private static final ResourceEndpoint EMPTY = new ResourceEndpoint(List.of(), null, List.of());
    }

    private static final class ResourceCursor {
        private final Reference2ObjectOpenHashMap<AEKeyType, SourceCursor> sources = new Reference2ObjectOpenHashMap<>(1);
        private WeakReference<TileEntity> neighbor = new WeakReference<>(null);
        private int nextPort, port, inputSlot, outputSlot, remainingTargets;
        private @Nullable GenericStack pending;
        private @Nullable SourceCursor pendingSource;

        private void clear() {
            sources.clear();
            pending = null;
            pendingSource = null;
            nextPort = port = inputSlot = outputSlot = remainingTargets = 0;
        }
    }

    private static final class SourceCursor {
        private final AEKeyLinkedOpenHashMap queued = new AEKeyLinkedOpenHashMap(6);
        private int slot;
        private long nextEnumeration;
    }
}
