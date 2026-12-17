package com.circulation.prototype_eng.structure.tool;

import ae2.api.config.Actionable;
import ae2.api.orientation.BlockOrientation;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.AmountFormat;
import ae2.api.stacks.GenericStack;
import ae2.core.gui.locator.GuiHostLocators;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.machine.MachineTypeRegistry;
import com.circulation.prototype_eng.api.structure.StructureCatalogView;
import com.circulation.prototype_eng.item.BuilderInstrumentItem;
import com.circulation.prototype_eng.localization.StructureToolText;
import com.circulation.prototype_eng.machine.ControllerStructureUpdates;
import com.circulation.prototype_eng.structure.StructureMaterials;
import com.circulation.prototype_eng.structure.StructurePickWorld;
import com.circulation.prototype_eng.structure.WorldStructureSource;
import com.circulation.prototype_eng.structure.reload.ServerStructureReloads;
import com.circulation.prototype_eng.structure.tool.ConstructionPlacement.Removal;
import com.circulation.prototype_eng.structure.tool.ConstructionProgress.Phase;
import com.circulation.prototype_eng.structure.tool.ConstructionProgress.Step;
import com.circulation.prototype_eng.structure.tool.effect.ConstructionChunkPlan;
import com.circulation.prototype_eng.structure.tool.effect.ServerConstructionEffects;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Enchantments;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.IFluidBlock;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.BitSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

@Mod.EventBusSubscriber(modid = Tags.MOD_ID)
public final class StructureBuildTasks {
    private static final int RECOVERY_RETRY_TICKS = 20;
    private static final Object2ObjectLinkedOpenHashMap<UUID, Task> TASKS = new Object2ObjectLinkedOpenHashMap<>();
    private static final ObjectArrayList<Task> RUNNABLE = new ObjectArrayList<>();
    private static final ObjectArrayList<Task> ACTIVE = new ObjectArrayList<>();
    private static final ConstructionBudget BUDGET = new ConstructionBudget(System::nanoTime);
    private static final ConstructionLightingBatch LIGHTING = new ConstructionLightingBatch();
    private static final ReferenceLinkedOpenHashSet<ServerConstructionEffects.Effect> SETTLING = new ReferenceLinkedOpenHashSet<>();
    private static final StructureBuildPlan.LayoutCache LAYOUTS = new StructureBuildPlan.LayoutCache();

    private StructureBuildTasks() {
    }

    public static boolean controlsTask(EntityPlayer player, NBTTagCompound builder) {
        var task = TASKS.get(player.getUniqueID());
        return task != null && task.controls(builder);
    }

    public static void writeStatus(EntityPlayer player, NBTTagCompound snapshot) {
        snapshot.removeTag("Task");
        var task = TASKS.get(player.getUniqueID());
        if (task == null || !task.controls(snapshot)) return;
        BuilderState.state(snapshot, task.state());
        BuilderState.progress(snapshot, task.progress.done(), task.effectStarted ? task.workCount : 0);
    }

    public static void toggle(EntityPlayer player, int slot, ItemStack tool) {
        toggle(player, slot, tool, null);
    }

    public static boolean toggleOwnedTask(EntityPlayerMP player, NBTTagCompound builder) {
        var task = TASKS.get(player.getUniqueID());
        if (task == null || !task.valid() || !task.controls(builder)) return false;
        task.setPaused(!task.paused);
        return true;
    }

    public static boolean taskAt(EntityPlayerMP player, ConstructionTarget target) {
        var task = TASKS.get(player.getUniqueID());
        return task == null || !task.valid() || task.controller.position().equals(target.position())
            && task.controller.binding().equals(target.binding()) && task.controller.structure().equals(target.structure());
    }

    public static void toggle(EntityPlayer player, int slot, ItemStack tool, @Nullable BuilderDefaults defaults) {
        if (!(player instanceof EntityPlayerMP owner) || !(owner.world instanceof WorldServer world)) return;
        var previous = TASKS.get(owner.getUniqueID());
        var tag = BuilderState.data(tool);
        if (previous != null && previous.valid()) {
            if (previous.controls(tag)) previous.setPaused(!previous.paused);
            else owner.sendStatusMessage(StructureToolText.BuilderTaskOwned.text(), true);
            return;
        }
        var pos = BuilderState.position(tag);
        var anchor = ConstructionTarget.resolve(world, pos);
        if (!tag.getBoolean("Bound") || tag.getInteger("BoundDim") != world.provider.getDimension() || anchor == null) {
            owner.sendStatusMessage(StructureToolText.Unavailable.text(), true);
            return;
        }
        var open = owner.openContainer;
        anchor.atBoundary(() -> {
            var host = ConstructionTarget.resolve(world, pos);
            if (host == null || !anchor.current() || !host.binding().toString().equals(tag.getString("BoundMachineId"))
                || !host.structure().toString().equals(tag.getString("BoundStructureId"))) return;
            if (owner.world != world || owner.openContainer != open || owner.inventory.getStackInSlot(slot) != tool
                || !open.canInteractWith(owner) || !BuilderState.position(tag).equals(pos) || !ConstructionPlacement.accepts(world)
                || !world.isBlockModifiable(owner, pos) || !owner.canPlayerEdit(pos, EnumFacing.UP, tool)) return;
            var server = owner.getServer();
            if (server == null) return;
            var view = ServerStructureReloads.view(server, MachineTypeRegistry.INSTANCE.structureCatalog());
            if (view == null || !view.entries().containsKey(host.structure())) {
                owner.sendStatusMessage(StructureToolText.Unavailable.text(), true);
                return;
            }
            var active = TASKS.get(owner.getUniqueID());
            if (active != null && active.valid()) return;
            boolean dismantle;
            try {
                dismantle = host.formedForConstruction();
            } catch (RuntimeException failure) {
                PrototypeEngineering.LOGGER.error("Cannot check construction formation for {} at {}", host.binding(), pos, failure);
                owner.sendStatusMessage(StructureToolText.Unavailable.text(), true);
                return;
            }
            if (active != null) cancel(active);
            TASKS.put(owner.getUniqueID(), new Task(owner, world, slot, tool.copy(), host, view, open, dismantle,
                defaults));
        });
    }

    public static void tick(MinecraftServer server) {
        var profiler = server.profiler;
        profiler.startSection("root");
        profiler.startSection("peConstruction");
        try {
            advanceQueues(server);
        } finally {
            profiler.endSection();
            profiler.endSection();
        }
    }

    private static void advanceQueues(MinecraftServer server) {
        var profiler = server.profiler;
        profiler.startSection("effects");
        try {
            ServerConstructionEffects.tick(server);
        } finally {
            profiler.endSection();
        }
        if (TASKS.isEmpty()) return;
        ACTIVE.addAll(TASKS.values());
        try {
            for (var task : ACTIVE) {
                try {
                    if (!task.valid()) cancel(task);
                    else if (task.runnable()) RUNNABLE.add(task);
                } catch (RuntimeException failure) {
                    fail(task, failure);
                }
            }
            if (RUNNABLE.isEmpty()) return;
            profiler.startSection("operations");
            try {
                BUDGET.run(System.nanoTime(), ConstructionConfig.tickBudgetNanos(), RUNNABLE, StructureBuildTasks::advance);
            } finally {
                profiler.endSection();
            }
        } finally {
            ACTIVE.clear();
            RUNNABLE.clear();
            settle(profiler);
            if (TASKS.isEmpty()) LIGHTING.releaseBuffers();
        }
    }

    private static boolean advance(Task task, ConstructionBudget.Slice slice) {
        if (TASKS.get(task.owner.getUniqueID()) != task || !task.runnable()) return false;
        try {
            return task.advance(slice);
        } catch (RuntimeException failure) {
            fail(task, failure);
            return false;
        }
    }

    private static void settle(Profiler profiler) {
        if (!LIGHTING.hasPending() && SETTLING.isEmpty()) return;
        profiler.startSection("lighting");
        try {
            LIGHTING.flushLighting();
        } finally {
            profiler.endSection();
        }
        profiler.startSection("notifications");
        try {
            LIGHTING.flushNotifications();
        } finally {
            profiler.endSection();
        }
        while (!SETTLING.isEmpty()) SETTLING.removeFirst().flushSettled();
    }

    private static void fail(Task task, RuntimeException failure) {
        PrototypeEngineering.LOGGER.error("Construction at {} for {} failed", task.controller.position(), task.owner.getName(), failure);
        task.owner.sendStatusMessage(StructureToolText.Unavailable.text(), true);
        cancel(task);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP player) BuilderDismantleRecovery.load(player);
    }

    @SubscribeEvent
    public static void recoverAfterDismantle(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP player)
            || player.ticksExisted % RECOVERY_RETRY_TICKS != 0 || !player.isEntityAlive()) return;
        var uuid = player.getUniqueID();
        if (!BuilderDismantleRecovery.pending(uuid)) return;
        var task = TASKS.get(uuid);
        if (task != null && task.dismantle) return;
        int[] remaining = {64};
        BuilderDismantleRecovery.deliver(player, null, () -> remaining[0]-- > 0);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.player instanceof EntityPlayerMP)) return;
        var task = TASKS.get(event.player.getUniqueID());
        if (task != null) cancel(task);
    }

    @SubscribeEvent
    public static void unload(WorldEvent.Unload event) {
        if (event.getWorld().isRemote) return;
        LIGHTING.clear(event.getWorld());
        TASKS.values().removeIf(task -> {
            if (task.world != event.getWorld()) return false;
            task.stop();
            return true;
        });
    }

    public static void stop() {
        for (var task : TASKS.values()) task.stop();
        TASKS.clear();
        LIGHTING.clear();
        LAYOUTS.clear();
        SETTLING.clear();
        BuilderDismantleRecovery.stop();
        ServerConstructionEffects.stop();
    }

    private static void cancel(Task task) {
        if (TASKS.remove(task.owner.getUniqueID(), task)) task.stop();
    }

    private static boolean blockPermission(Task task, BlockPos pos) {
        return task.world.isBlockModifiable(task.owner, pos) && task.owner.canPlayerEdit(pos, EnumFacing.UP, task.tool);
    }

    private static boolean air(World world, BlockPos pos, IBlockState state) {
        return state.getBlock() == Blocks.AIR || state.getBlock().isAir(state, world, pos);
    }

    private static boolean spaceAvailable(Task task, BlockPos pos, IBlockState current) {
        return air(task.world, pos, current) || (task.requireSpace ? task.replaceFluids && fluid(current)
            : current.getBlockHardness(task.world, pos) >= 0 && (task.owner.isCreative() || fluid(current)
            || canHarvest(task, pos, current, task.miningProfile())));
    }

    private static boolean canHarvest(Task task, BlockPos pos, IBlockState state, ItemStack profile) {
        @SuppressWarnings("deprecation")
        var actual = state.getBlock().getActualState(state, task.world, pos);
        return BuilderMiningTool.canHarvestWithProfile(profile, actual, task.owner);
    }

    private static boolean fluid(IBlockState state) {
        return state.getBlock() instanceof IFluidBlock || state.getBlock() instanceof BlockLiquid || state.getMaterial().isLiquid();
    }

    private static Step operate(Task task, int index, Phase phase) {
        var target = task.targets.get(index);
        if (phase == Phase.SKIP_FLUIDS) {
            if (!task.reportedFluidsSkipped) {
                task.reportedFluidsSkipped = true;
                task.owner.sendMessage(StructureToolText.BuilderFluidsSkipped.text());
            }
            return task.outcome(target, State.BLOCKED, true);
        }
        var world = task.world;
        var pos = target.pos;
        var chunk = task.chunk(pos);
        if (chunk == null) return task.outcome(target, State.UNLOADED, !task.dismantle && !task.requireSpace);
        if (!ConstructionPlacement.accepts(world)) return Step.WAIT;
        var current = chunk.getBlockState(pos);
        var desired = target.desired;
        if ((task.dismantle && air(world, pos, current)) || current.equals(desired))
            return task.outcome(target, State.MATCHED, true);
        boolean clear = phase == Phase.CLEAR_FLUIDS;
        if (clear && !fluid(current)) {
            task.setOutcome(target, State.PENDING);
            return Step.CONTINUE;
        }
        if (!blockPermission(task, pos))
            return task.outcome(target, State.BLOCKED, !task.dismantle && !task.requireSpace);
        if (desired == null || clear) {
            var removal = remove(task, pos, chunk, current);
            if (removal != Removal.REMOVED)
                return task.outcome(target, State.BLOCKED, removal == Removal.UNCHANGED || !task.dismantle && !task.requireSpace);
            if (task.dismantle) return task.outcome(target, State.COMMITTED, true);
            task.setOutcome(target, State.PENDING);
            return Step.CONTINUE;
        }
        if (!spaceAvailable(task, pos, current)) return task.outcome(target, State.BLOCKED, !task.requireSpace);
        ConstructionPayment payment;
        if (task.owner.isCreative()) payment = ConstructionPayment.FREE;
        else {
            var resource = target.resource;
            if (resource == null) resource = target.resource = task.resource(target);
            if (resource == null)
                return task.outcome(target, State.BLOCKED, !task.requireMaterials && !task.waitMaterials);
            var quote = task.sources.prepare(resource, task.me);
            payment = quote.payment();
            if (payment == null) {
                if (task.requireMaterials || task.waitMaterials) {
                    task.waitingMaterial = resource;
                    task.setOutcome(target, State.MISSING);
                    return Step.WAIT;
                }
                task.reportMissing(resource.what(), quote.missing());
                return task.outcome(target, State.MISSING, true);
            }
        }
        BlockSnapshot snapshot = null;
        boolean finished = false;
        try {
            if (payment != ConstructionPayment.FREE && (!payment.commit(payment.canBatch() ? task.consecutive(index) : 1)
                || !task.authorized(pos, chunk, current)))
                return Step.RETRY;
            if (!air(world, pos, current)) {
                if (!task.requireSpace) {
                    if (remove(task, pos, chunk, current) != Removal.REMOVED)
                        return task.outcome(target, State.BLOCKED, true);
                    current = chunk.getBlockState(pos);
                    if (!task.authorized(pos, chunk, current) || !air(world, pos, current)) return Step.RETRY;
                } else {
                    var event = new BlockEvent.BreakEvent(world, pos, current, task.owner);
                    event.setExpToDrop(0);
                    if (MinecraftForge.EVENT_BUS.post(event) || !task.authorized(pos, chunk, current))
                        return task.outcome(target, State.BLOCKED, false);
                }
            }
            snapshot = ConstructionPlacement.snapshot(world, pos, current);
            var placement = ConstructionPlacement.route(current, desired, target.staticBlock);
            if (!placement.write(world, pos, chunk, current, desired, LIGHTING)
                || ForgeEventFactory.onPlayerBlockPlace(task.owner, snapshot, EnumFacing.UP, task.hand).isCanceled()
                || !task.authorized(pos, chunk, desired))
                return task.outcome(target, State.ROLLED_BACK, !task.requireSpace);
            finished = true;
            try {
                payment.finish();
            } finally {
                placement.notify(world, pos, chunk, current, desired, LIGHTING);
            }
            return task.outcome(target, State.COMMITTED, true);
        } finally {
            if (!finished) {
                try {
                    if (snapshot != null) ConstructionPlacement.restore(world, chunk, snapshot, desired, LIGHTING);
                } finally {
                    payment.refund(task.owner);
                }
            }
        }
    }

    private static Removal remove(Task task, BlockPos pos, Chunk chunk, IBlockState state) {
        var player = task.owner;
        var world = task.world;
        var block = state.getBlock();
        boolean fluid = fluid(state);
        if (state.getBlockHardness(world, pos) < 0) return Removal.BLOCKED;
        boolean creative = player.isCreative();
        var harvestedWith = creative || fluid ? ItemStack.EMPTY : task.miningProfile();
        if (!creative && !fluid && !canHarvest(task, pos, state, harvestedWith)) return Removal.BLOCKED;
        var event = new BlockEvent.BreakEvent(world, pos, state, player);
        event.setExpToDrop(creative || fluid
            || EnchantmentHelper.getEnchantmentLevel(Enchantments.SILK_TOUCH, harvestedWith) > 0 && block.canSilkHarvest(world, pos, state, player)
            ? 0 : block.getExpDrop(state, world, pos, EnchantmentHelper.getEnchantmentLevel(Enchantments.FORTUNE, harvestedWith)));
        if (MinecraftForge.EVENT_BUS.post(event) || !task.authorized(pos, chunk, state))
            return Removal.BLOCKED;
        if (creative && ConstructionPlacement.isStatic(state)) {
            if (!ConstructionPlacement.removeStatic(world, pos, chunk, state, player, LIGHTING)) return Removal.BLOCKED;
            block.onPlayerDestroy(world, pos, state);
            return Removal.REMOVED;
        }
        if (fluid && !creative) {
            var source = FluidUtil.getFluidHandler(world, pos, EnumFacing.UP);
            if (source == null) return Removal.BLOCKED;
            var available = source.drain(Integer.MAX_VALUE, false);
            if (!task.authorized(pos, chunk, state)) return Removal.BLOCKED;
            if (available == null || available.amount <= 0)
                return world.setBlockToAir(pos) && air(world, pos, chunk.getBlockState(pos)) ? Removal.REMOVED : Removal.BLOCKED;
            var drained = source.drain(available, true);
            if (drained == null || drained.amount <= 0) return Removal.BLOCKED;
            var actual = chunk.getBlockState(pos);
            boolean removed = air(world, pos, actual) || !fluid(actual);
            BuilderFluidRecovery.deliver(player, task.sources.direct, drained, task.me, task.overflow);
            return removed ? Removal.REMOVED : Removal.BLOCKED;
        }
        try (var drops = task.drops()) {
            var batch = task.dismantle && !creative && ConstructionConfig.directHarvest()
                && ConstructionPlacement.isStatic(state) && !state.getBlock().hasTileEntity(state) ? drops.batch() : null;
            drops.capture();
            return ConstructionPlacement.removeWithCallbacks(world, pos, chunk, state, player, !creative, harvestedWith,
                event.getExpToDrop(), task.dismantle, batch);
        }
    }

    private enum State {PENDING, MATCHED, COMMITTED, MISSING, BLOCKED, UNLOADED, ROLLED_BACK}

    private static final class Target {
        final BlockPos pos;
        final @Nullable IBlockState desired;
        final @Nullable String tileNbt;
        final boolean staticBlock;
        @Nullable GenericStack resource;
        State outcome = State.PENDING;
        int layoutIndex, columnIndex;
        int group;
        boolean first, fluid;

        Target(BlockPos pos, @Nullable IBlockState desired, @Nullable String tileNbt) {
            this.pos = pos;
            this.desired = desired;
            this.tileNbt = tileNbt;
            fluid = desired != null && fluid(desired);
            staticBlock = desired != null && ConstructionPlacement.isStatic(desired);
        }
    }

    private static final class Task {
        final EntityPlayerMP owner;
        final WorldServer world;
        final int confirmationSlot;
        final ItemStack tool;
        final BuilderDefaults.Selection materialDefaults;
        final it.unimi.dsi.fastutil.objects.Object2IntMap<String> sliceCounts;
        final NBTTagCompound settings;
        final EnumHand hand;
        final ConstructionTarget controller;
        final BlockOrientation orientation;
        final String builderIdentity;
        final boolean dismantle, requireSpace, replaceFluids, requireMaterials, waitMaterials, autoCraft;
        final @Nullable Consumer<ItemStack> overflow;
        final ConstructionPayment.Sources sources;
        @Nullable StructureBuildPlan.GroupedOrder<Target> pendingOrder;
        int workCount;
        final int meMode;
        final long queuedAtNanos = System.nanoTime();
        final ConstructionProgress progress = new ConstructionProgress();
        final ObjectArrayList<Target> targets = new ObjectArrayList<>();
        @Nullable ConstructionMEAccess me;
        @Nullable ItemStack miningProfile;
        @Nullable BuilderDropRecovery dropRecovery;
        @Nullable ServerConstructionEffects.Effect projection;
        @Nullable ControllerStructureUpdates dismantlingController;
        @Nullable StructurePickWorld pickWorld;
        @Nullable Preparation prepare;
        @Nullable Container builderWindow;
        @Nullable Container craftingWindow;
        @Nullable GenericStack waitingMaterial;
        @Nullable Chunk lastChunk;
        int lastChunkX, lastChunkZ;
        long lastWriteTick = Long.MIN_VALUE;
        int matched, committed, missing, errors, unloaded, total;
        long nextMissingReport;
        long retryRecoveryTick;
        long controllerUnformedTick = -1;
        boolean startingDismantle;
        boolean initialized, effectStarted, paused, reportedFluidsSkipped;

        Task(EntityPlayerMP owner, WorldServer world, int slot, ItemStack tool, ConstructionTarget controller,
             StructureCatalogView view, @Nullable Container window, boolean dismantle, @Nullable BuilderDefaults defaults) {
            this.owner = owner;
            this.world = world;
            confirmationSlot = slot;
            this.tool = tool;
            settings = BuilderState.data(tool);
            settings.removeTag("Task");
            if (defaults == null) {
                materialDefaults = BuilderDefaults.Selection.EMPTY;
                sliceCounts = BuilderState.sliceCounts(settings);
            } else {
                materialDefaults = defaults.selection(controller.orientation(view));
                sliceCounts = defaults.slices();
                settings.removeTag("MaterialSelections");
                settings.removeTag("CellMaterialSelections");
                settings.removeTag("SliceSelections");
            }
            hand = slot == owner.inventory.getSizeInventory() - 1 ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND;
            this.controller = controller;
            orientation = controller.orientation(view);
            builderIdentity = BuilderState.identity(settings);
            this.dismantle = dismantle;
            overflow = dismantle ? this::retainDrop : null;
            requireSpace = BuilderState.Setting.REQUIRE_SPACE.enabled(settings);
            replaceFluids = BuilderState.Setting.REPLACE_FLUIDS.enabled(settings);
            requireMaterials = BuilderState.Setting.REQUIRE_MATERIALS.enabled(settings);
            waitMaterials = BuilderState.Setting.WAIT_MATERIALS.enabled(settings);
            meMode = BuilderState.meMode(settings);
            autoCraft = meMode == 2;
            sources = new ConstructionPayment.Sources(owner);
            prepare = new Preparation(this, view);
            builderWindow = window;
        }

        boolean valid() {
            return owner.isEntityAlive() && owner.world == world && controller.current();
        }

        ItemStack miningProfile() {
            var profile = miningProfile;
            if (profile == null) miningProfile = profile = BuilderMiningTool.profile(tool);
            return profile.copy();
        }

        BuilderDropRecovery drops() {
            // Replacement drops use the player's position at the time of each removal.
            if (!dismantle) return new BuilderDropRecovery(owner, me, null);
            if (dropRecovery == null) dropRecovery = new BuilderDropRecovery(owner, me, overflow);
            return dropRecovery;
        }

        boolean controls(NBTTagCompound builder) {
            return builderIdentity.equals(BuilderState.identity(builder));
        }

        BuilderState.State state() {
            return dismantle ? (paused ? BuilderState.State.PAUSED_DISASSEMBLING : BuilderState.State.DISASSEMBLING)
                : (paused ? BuilderState.State.PAUSED_BUILDING : BuilderState.State.BUILDING);
        }

        boolean authorized(BlockPos pos, Chunk chunk, IBlockState expected) {
            if (!owner.isEntityAlive() || owner.world != world || !blockPermission(this, pos) || !ConstructionPlacement.accepts(world)
                || world.getChunkProvider().getLoadedChunk(pos.getX() >> 4, pos.getZ() >> 4) != chunk) return false;
            var anchor = controller.position();
            boolean sameChunk = chunk.x == (anchor.getX() >> 4) && chunk.z == (anchor.getZ() >> 4);
            return (sameChunk ? controller.current(chunk) : controller.current()) && chunk.getBlockState(pos).equals(expected);
        }

        boolean runnable() {
            return !paused && (!dismantle || world.getTotalWorldTime() >= retryRecoveryTick)
                && (!startingDismantle || controllerUnformedTick >= 0 && world.getTotalWorldTime() > controllerUnformedTick)
                && (craftingWindow == null || owner.openContainer != craftingWindow)
                && (!effectStarted || pendingOrder != null || effect().ready());
        }

        private boolean awaitingRecovery() {
            return dismantle && BuilderDismantleRecovery.pending(owner.getUniqueID());
        }

        private void retainDrop(ItemStack stack) {
            var uuid = owner.getUniqueID();
            BuilderDismantleRecovery.keep(world, uuid, stack);
            var active = TASKS.get(uuid);
            if (active != null && active.dismantle && active.world.getTotalWorldTime() >= active.retryRecoveryTick)
                active.waitForSpace();
        }

        private void waitForSpace() {
            retryRecoveryTick = world.getTotalWorldTime() + RECOVERY_RETRY_TICKS;
            owner.sendStatusMessage(StructureToolText.BuilderRecoveryFull.text(), true);
            status();
        }

        void setPaused(boolean paused) {
            this.paused = paused;
            status();
        }

        @Nullable Chunk chunk(BlockPos pos) {
            if (!inBuildBounds(pos)) return null;
            int x = pos.getX() >> 4;
            int z = pos.getZ() >> 4;
            var cached = lastChunk;
            if (cached != null && x == lastChunkX && z == lastChunkZ && cached.isLoaded()) return cached;
            var chunk = world.getChunkProvider().getLoadedChunk(x, z);
            if (chunk == null || chunk.isEmpty()) return null;
            lastChunk = chunk;
            lastChunkX = x;
            lastChunkZ = z;
            return chunk;
        }

        boolean inBuildBounds(BlockPos pos) {
            return WorldStructureSource.inBuildHeight(world, pos) && pos.getX() >= -30000000 && pos.getX() < 30000000
                && pos.getZ() >= -30000000 && pos.getZ() < 30000000;
        }

        IBlockState state(BlockPos pos) {
            var chunk = chunk(pos);
            return chunk == null ? Blocks.AIR.getDefaultState() : chunk.getBlockState(pos);
        }

        @Nullable GenericStack resource(Target target) {
            var picks = pickWorld;
            if (picks == null) pickWorld = picks = new StructurePickWorld(world, this::state);
            return StructureMaterials.resource(picks, Objects.requireNonNull(target.desired), target.pos, owner, target.tileNbt);
        }

        ServerConstructionEffects.Effect effect() {
            return Objects.requireNonNull(projection);
        }

        private int consecutive(int index) {
            var resource = Objects.requireNonNull(targets.get(index).resource);
            int limit = Math.min(targets.size() - index, ((AEItemKey) resource.what()).getMaxStackSize());
            int count = 1;
            while (count < limit && resource.equals(targets.get(index + count).resource)) count++;
            return count;
        }

        boolean advance(ConstructionBudget.Slice slice) {
            long now = world.getTotalWorldTime();
            if (startingDismantle) {
                startingDismantle = false;
                startEffect();
                return false;
            }
            if (lastWriteTick != now) {
                lastChunk = null;
                sources.beginSlice();
                lastWriteTick = now;
            }
            if (!initialized) {
                me = meMode == 0 ? null
                    : ((BuilderInstrumentItem) tool.getItem()).getGuiHost(owner, _ -> tool, null);
                projection = ServerConstructionEffects.create(owner, controller.position(), dismantle);
                initialized = true;
            }
            if (awaitingRecovery()) {
                var recovery = BuilderDismantleRecovery.deliver(owner, me, slice::available);
                if (recovery == BuilderDismantleRecovery.Result.FULL) {
                    waitForSpace();
                    return false;
                }
                if (recovery == BuilderDismantleRecovery.Result.PENDING) return true;
            }
            if (craftingWindow != null) {
                craftingWindow = null;
                start();
                return false;
            }
            var planning = prepare;
            if (planning != null) {
                while (slice.available()) {
                    if (!planning.step()) return false;
                }
                return true;
            }
            var order = pendingOrder;
            if (order != null) {
                while (slice.available()) {
                    var next = order.poll();
                    if (next == null) {
                        pendingOrder = null;
                        if (!effect().ready()) return false;
                        break;
                    }
                    targets.add(next);
                    progress.add(targets.size() - 1, next.first, !dismantle && next.fluid);
                }
                if (pendingOrder != null) return true;
            }
            var phase = progress.nextPhase();
            waitingMaterial = null;
            boolean again = false;
            if (phase != Phase.DONE) {
                try {
                    again = progress.advance(now, phase, () -> now >= retryRecoveryTick && slice.available(),
                        index -> operate(this, index, phase));
                } finally {
                    sources.release();
                    if (dropRecovery != null) dropRecovery.flush();
                }
            }
            status();
            if (awaitingRecovery()) return false;
            if (progress.nextPhase() == Phase.DONE) {
                if (TASKS.remove(owner.getUniqueID(), this)) {
                    releaseController();
                    boolean successful = matched + committed == total;
                    effect().finish(successful);
                    String seconds = String.format(Locale.ROOT, "%.2f", (System.nanoTime() - queuedAtNanos) / 1_000_000_000.0);
                    var message = dismantle
                        ? (successful ? StructureToolText.BuilderDismantleElapsed : StructureToolText.BuilderPartialDismantleElapsed)
                        : (successful ? StructureToolText.BuilderBuildElapsed : StructureToolText.BuilderPartialBuildElapsed);
                    owner.sendMessage(message.text(seconds));
                }
                return false;
            }
            if (progress.waiting() && waitingMaterial != null && now % 40 == 0 && effect().ownerWithinRenderDistance()) {
                owner.sendStatusMessage(StructureToolText.BuilderWaitingMaterial.text(waitingMaterial.what().getDisplayName()), true);
            }
            return again;
        }

        void status() {
            if (effectStarted) {
                int stillNeeded = total - matched - committed - errors - unloaded;
                effect().status(Math.max(stillNeeded, missing), errors, unloaded, paused || awaitingRecovery());
            }
        }

        void reportMissing(AEKey key, long amount) {
            long now = world.getTotalWorldTime();
            if (now < nextMissingReport) return;
            nextMissingReport = now + 40;
            owner.sendMessage(StructureToolText.BuilderMissingEntry.text(key.getDisplayName(), key.formatAmount(amount, AmountFormat.FULL)));
        }

        Step outcome(Target target, State state, boolean terminal) {
            setOutcome(target, state);
            if (terminal) {
                boolean changed = state == State.COMMITTED;
                if (!dismantle && !target.fluid && !changed && state != State.MATCHED) progress.missSolid();
                var active = effect();
                if (active.resolved(target.pos, target.group, target.fluid, changed)) SETTLING.add(active);
            }
            return terminal ? Step.COMPLETE : dismantle ? Step.WAIT : Step.RETRY;
        }

        void setOutcome(Target target, State state) {
            if (target.outcome == state) return;
            switch (target.outcome) {
                case MISSING -> missing--;
                case BLOCKED, ROLLED_BACK -> errors--;
                case UNLOADED -> unloaded--;
                case PENDING -> {
                }
                case MATCHED, COMMITTED -> throw new IllegalStateException("Construction changed a completed position");
            }
            switch (state) {
                case MATCHED -> matched++;
                case COMMITTED -> committed++;
                case MISSING -> missing++;
                case BLOCKED, ROLLED_BACK -> errors++;
                case UNLOADED -> unloaded++;
                case PENDING -> {
                }
            }
            target.outcome = state;
        }

        void start() {
            var window = builderWindow;
            if (window != null && owner.openContainer == window) owner.closeScreen();
            builderWindow = null;
            prepare = null;
            if (dismantle && controller.controller() != null) {
                startingDismantle = true;
                controller.atBoundary(() -> {
                    if (TASKS.get(owner.getUniqueID()) != this) return;
                    try {
                        if (!valid()) {
                            cancel(this);
                            return;
                        }
                        var host = Objects.requireNonNull(controller.controller());
                        var updates = ServerStructureReloads.updates(owner.server, Objects.requireNonNull(host.machine()));
                        updates.beginDismantling();
                        dismantlingController = updates;
                        // The native chunk update must publish the unformed display before construction geometry.
                        controllerUnformedTick = world.getTotalWorldTime();
                    } catch (RuntimeException failure) {
                        fail(this, failure);
                    }
                });
                return;
            }
            startEffect();
        }

        private void startEffect() {
            effect().start();
            effectStarted = true;
            status();
        }

        @SuppressWarnings("resource") // The server owns this borrowed scheduler.
        private void releaseController() {
            var updates = dismantlingController;
            if (updates == null) return;
            dismantlingController = null;
            updates.scheduler().runAtBoundary(updates::endDismantling);
        }

        void stop() {
            releaseController();
            var effect = projection;
            if (effect != null) effect.cancel();
        }
    }

    private static final class Preparation {
        private final Task task;
        private final CompletableFuture<StructureBuildPlan.Layout> layout;
        private StructureBuildPlan.Palette palette;
        private StructureBuildPlan.Cell[] cells;
        private int[] columnOrder;
        private BitSet clipped;
        private int included;
        private CompletableFuture<ConstructionChunkPlan> planning;
        private ConstructionChunkPlan groups;
        private Target[] columns;
        private int cursor;
        private StructureBuildPlan.GroupedOrder<Target> grouped;
        private int admitted;
        private final ObjectArrayList<Target> candidates = new ObjectArrayList<>();
        private @Nullable ConstructionInventory inventory;
        private final ConstructionPreflight.Stock allocations = new ConstructionPreflight.Stock();
        private final ObjectArrayList<GenericStack> craft = new ObjectArrayList<>();
        private @Nullable Iterator<AEKey> materialKeys;
        private @Nullable ConstructionInventory.Request stock;
        private @Nullable GenericStack material;
        private Phase phase = Phase.EXPAND;
        private int[] workByGroup;
        private int scan, slot, source, invalid, skipped;
        private boolean unavailable, missing;

        Preparation(Task task, StructureCatalogView view) {
            this.task = task;
            layout = LAYOUTS.request(view, task.controller.structure(), task.orientation, task.sliceCounts);
        }

        boolean step() {
            switch (phase) {
                case EXPAND -> {
                    if (!layout.isDone()) return false;
                    var shape = layout.join();
                    if (!task.dismantle) palette = new StructureBuildPlan.Palette(task.settings, task.orientation, shape.rotation(), task.materialDefaults);
                    cells = shape.cells();
                    columnOrder = shape.columns();
                    groups = shape.plan();
                    phase = Phase.RESOLVE;
                }
                case RESOLVE -> resolve();
                case INVENTORY -> inventory();
                case MATERIALS -> materials();
                case PLAN -> {
                    if (planning != null) {
                        if (!planning.isDone()) return false;
                        groups = planning.join();
                    }
                    workByGroup = new int[groups.size()];
                    phase = Phase.ADMIT;
                }
                case ADMIT -> admit();
                case GROUP -> group();
                case COLUMNS -> column();
                case START -> {
                    start();
                    return false;
                }
            }
            return task.prepare == this;
        }

        private void resolve() {
            if (cursor == cells.length) {
                palette = null;
                task.pickWorld = null;
                if (invalid > 0 || unavailable)
                    task.owner.sendMessage(StructureToolText.BuildInstrumentReqUnknown.text());
                int blocked = task.errors + task.unloaded - invalid;
                if (blocked > 0) task.owner.sendMessage(StructureToolText.BuilderBlocked.text(blocked));
                if (unavailable || invalid > 0 && (task.requireMaterials || candidates.isEmpty())
                    || !task.dismantle && task.requireSpace && blocked > 0) {
                    cancel(task);
                    task.prepare = null;
                    return;
                }
                if (groups == null || clipped != null) {
                    var input = cells;
                    var excluded = clipped;
                    var anchor = task.controller.position();
                    planning = CompletableFuture.supplyAsync(() -> StructureBuildPlan.Layout.clippedPlan(input, excluded, anchor));
                }
                if (task.me != null && task.me.connect() == null && !task.owner.isCreative() && !task.dismantle)
                    task.owner.sendMessage(task.me.unavailableReason());
                if (!allocations.itemsOnly()) inventory = new ConstructionInventory();
                phase = allocations.isEmpty() ? Phase.PLAN : Phase.INVENTORY;
                return;
            }
            var cell = cells[cursor++];
            var pos = StructureBuildPlan.add(task.controller.position(), cell.position());
            task.total++;
            if (!task.inBuildBounds(pos)) {
                if (clipped == null) clipped = new BitSet();
                clipped.set(cursor - 1);
                task.progress.missSolid();
                task.errors++;
                return;
            }
            task.effect().includeInArea(pos);
            int index = included++;
            var display = cell.display();
            Target target;
            if (task.dismantle) target = new Target(pos, null, null);
            else {
                var state = display != null && display.complete() ? palette.resolve(display, cell.position()) : null;
                if (state == null) {
                    invalid++;
                    task.errors++;
                    task.progress.missSolid();
                    return;
                }
                target = new Target(pos, state, display.tileNbt());
            }
            target.layoutIndex = index;
            target.columnIndex = cursor - 1;
            var chunk = task.chunk(target.pos);
            if (chunk == null) {
                task.setOutcome(target, State.UNLOADED);
                if (task.dismantle) candidates.add(target);
                else if (!target.fluid) task.progress.missSolid();
                return;
            }
            var current = chunk.getBlockState(target.pos);
            if (task.dismantle ? air(task.world, target.pos, current) : current.equals(target.desired)) {
                task.setOutcome(target, State.MATCHED);
                return;
            }
            if (!task.dismantle && (!blockPermission(task, target.pos) || !spaceAvailable(task, target.pos, current))) {
                task.setOutcome(target, State.BLOCKED);
                if (!target.fluid) task.progress.missSolid();
                return;
            }
            target.first = (task.dismantle || !task.requireSpace) && fluid(current);
            if (task.dismantle) target.fluid = target.first;
            if (!task.dismantle && !task.owner.isCreative()) {
                var resource = task.resource(target);
                if (resource == null) {
                    unavailable = true;
                    return;
                }
                target.resource = resource;
                allocations.require(resource);
            }
            candidates.add(target);
        }

        private void inventory() {
            var handlers = task.sources.inventories();
            if (source >= handlers.size()) {
                materialKeys = allocations.requirements();
                phase = Phase.MATERIALS;
                return;
            }
            var handler = handlers.get(source);
            if (slot >= handler.getSlots()) {
                source++;
                slot = 0;
            } else if (inventory == null) allocations.countItems(handler, slot++, handler == task.sources.direct);
            else inventory.capture(handler, slot++);
        }

        private void materials() {
            var request = stock;
            var me = task.me;
            var resource = material;
            if (resource != null) {
                if (request != null && request.step()) return;
                long local = request == null ? allocations.localItems(resource.what()) : request.taken();
                long remaining = resource.amount() - local;
                long network = me == null || remaining == 0 ? 0 : me.extract(resource.what(), remaining, Actionable.SIMULATE);
                if (network < 0 || network > remaining)
                    throw new IllegalStateException("Invalid construction network simulation");
                long absent = allocations.reserve(resource, local + network);
                if (absent > 0) {
                    if (!missing) task.owner.sendMessage(StructureToolText.BuilderMissing.text());
                    missing = true;
                    var key = resource.what();
                    task.owner.sendMessage(StructureToolText.BuilderMissingEntry.text(key.getDisplayName(), key.formatAmount(absent, AmountFormat.FULL)));
                    if (task.autoCraft && me != null && me.craftable(key)) craft.add(new GenericStack(key, absent));
                }
                material = null;
                stock = null;
                return;
            }
            var iterator = Objects.requireNonNull(materialKeys);
            if (iterator.hasNext()) {
                material = allocations.requirement(iterator.next());
                if (inventory != null) stock = inventory.new Request(material);
            } else {
                phase = Phase.PLAN;
                materialKeys = null;
                inventory = null;
            }
        }

        private void admit() {
            if (scan == candidates.size()) {
                task.effect().planFades(workByGroup);
                grouped = new StructureBuildPlan.GroupedOrder<>(workByGroup.length, task.dismantle);
                phase = columns == null ? Phase.GROUP : Phase.COLUMNS;
                if (skipped > 0) task.owner.sendMessage(StructureToolText.BuilderSkipped.text(skipped));
                scan = 0;
                return;
            }
            var target = candidates.get(scan++);
            var material = target.resource;
            if (material != null && !allocations.admit(material) && !task.waitMaterials) {
                task.setOutcome(target, State.MISSING);
                if (!target.fluid) task.progress.missSolid();
                skipped++;
                return;
            }
            target.group = groups.chunkAt(target.layoutIndex);
            if (target.staticBlock) {
                if (columns == null) columns = new Target[cells.length];
                columns[target.columnIndex] = target;
            }
            workByGroup[target.group]++;
            candidates.set(admitted++, target);
        }

        private void column() {
            var target = columns[columnOrder[scan++]];
            if (target != null) grouped.add(target.group, target);
            if (scan == columnOrder.length) {
                columns = null;
                scan = 0;
                phase = Phase.GROUP;
            }
        }

        private void group() {
            if (scan == admitted) {
                task.pendingOrder = grouped;
                task.workCount = admitted;
                phase = Phase.START;
                return;
            }
            var target = candidates.get(scan++);
            task.effect().add(target.pos, target.fluid, target.group);
            if (!target.staticBlock) grouped.add(target.group, target);
        }

        private void start() {
            var me = task.me;
            if (!craft.isEmpty() && me != null && task.owner.openContainer == task.builderWindow) {
                if (me.openCrafting(craft, GuiHostLocators.forInventorySlot(task.confirmationSlot)))
                    task.craftingWindow = task.owner.openContainer;
                else task.owner.sendMessage(StructureToolText.BuilderMeUnavailable.text());
            }
            if (missing && task.requireMaterials) {
                cancel(task);
                return;
            }
            if (task.craftingWindow != null) {
                task.prepare = null;
                return;
            }
            task.start();
        }

        private enum Phase {EXPAND, RESOLVE, INVENTORY, MATERIALS, PLAN, ADMIT, COLUMNS, GROUP, START}
    }
}
