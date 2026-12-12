package com.circulation.prototype_eng.container;

import ae2.container.guisync.PacketWritable;
import ae2.text.TextComponents;
import com.circulation.prototype_eng.api.machine.CrossRecipeController;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.attribute.StandardMachineAttributes;
import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlots;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlot;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlotStatus;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.scheduler.ControllerExecutionPolicy;
import com.circulation.prototype_eng.api.scheduler.ExecutionMode;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Immutable, bounded display data. Capture only after scheduler join; never retain runtime objects.
 * Entry lists are borrowed read-only for the snapshot's lifetime; callers must not mutate them.
 */
public record MachineGuiSnapshot(boolean formed, boolean active, int totalSlots, int offset,
                                 List<Entry> entries, WorkSlotStatus overallStatus,
                                 Details details) implements PacketWritable {
    public static final int MAX_ROWS = 7;
    public static final MachineGuiSnapshot EMPTY = new MachineGuiSnapshot(false, false, 0, 0, List.of());
    private static final int MAX_TEXT = 1024;
    private static final int MAX_ARGUMENTS = 16;

    public MachineGuiSnapshot {
        if (offset < 0 || offset > totalSlots || entries.size() > MAX_ROWS || entries.size() > totalSlots - offset) {
            throw new IllegalArgumentException("Invalid machine GUI page");
        }
    }

    public MachineGuiSnapshot(boolean formed, boolean active, int totalSlots, int offset, List<Entry> entries) {
        this(formed, active, totalSlots, offset, entries, overall(entries), Details.EMPTY);
    }

    @SuppressWarnings("unused") // AE2 GuiSync invokes the public ByteBuf constructor.
    public MachineGuiSnapshot(ByteBuf data) {
        this(data.readBoolean(), data.readBoolean(), data.readInt(), data.readInt(), readEntries(new PacketBuffer(data)), readStatus(data), readDetails(new PacketBuffer(data)));
    }

    private static WorkSlotStatus overall(List<Entry> entries) {
        var status = WorkSlotStatus.IDLE;
        for (int index1 = 0; index1 < entries.size(); index1++) {
            var entry = entries.get(index1);
            status = combine(status, entry.status());
        }
        return status;
    }

    public static MachineGuiSnapshot unavailable(boolean formed, String structure) {
        return unavailable(formed, structure, null);
    }

    public static MachineGuiSnapshot unavailable(boolean formed, String structure, @Nullable BlockPos mismatchPosition) {
        return new MachineGuiSnapshot(formed, false, 0, 0, List.of(), WorkSlotStatus.IDLE,
            new Details(false, false, 0, 0, 0, 0, ExecutionMode.MAIN_THREAD, structure, null, mismatchPosition));
    }

    public static MachineGuiSnapshot capture(MachineInstance machine, int requestedOffset, int rows) {
        return new Capture(false).read(machine, requestedOffset, rows);
    }

    /** Per open container. Only display values survive the scheduler boundary. */
    static final class Capture {
        private final WorkSlot[] visible = new WorkSlot[MAX_ROWS];
        private final int[] parallelism = new int[MAX_ROWS];
        private final CachedRow @Nullable [] cache;
        private List<Entry> entries = List.of();

        Capture() {
            this(true);
        }

        private Capture(boolean reusable) {
            cache = reusable ? new CachedRow[MAX_ROWS] : null;
        }

        void clear() {
            if (cache != null) Arrays.fill(cache, null);
            entries = List.of();
        }

        MachineGuiSnapshot read(MachineInstance machine, int requestedOffset, int rows) {
            machine.requirePersistenceBoundary();
            if (rows < 1 || rows > MAX_ROWS) throw new IllegalArgumentException("Invalid visible row count");
            boolean crossRecipe = machine instanceof CrossRecipeController;
            int target = Math.max(0, requestedOffset);
            int total = 0;
            int running = 0;
            int threads = 0;
            long usedParallelism = 0;
            var overall = WorkSlotStatus.IDLE;
            try {
                var bindings = machine.components().orderedBindings();
                for (int i = 0; i < bindings.size(); i++) {
                    if (!(bindings.get(i).component() instanceof MachineWorkSlots host)) continue;
                    host.requireQuiescent();
                    if (host.owner() != machine) throw new IllegalArgumentException("Foreign work-slot host");
                    if (!crossRecipe) threads = Math.addExact(threads, host.capacity());
                    var slots = host.slots();
                    for (int j = 0; j < slots.size(); j++) {
                        var slot = slots.get(j);
                        overall = combine(overall, slot.status());
                        var process = slot.process();
                        if (crossRecipe && process == null) continue;
                        int amount = 0;
                        if (process != null) {
                            amount = RecipeParallelism.effective(process);
                            running = Math.incrementExact(running);
                            usedParallelism = Math.addExact(usedParallelism, amount);
                        }
                        // Keep the last full page if the roster shrank past the requested offset.
                        if (total - target < rows) {
                            int index = total % rows;
                            visible[index] = slot;
                            parallelism[index] = amount;
                        }
                        total = Math.incrementExact(total);
                    }
                }
                int start = Math.clamp(total - rows, 0, target);
                entries = page(start, rows, Math.min(rows, total - start));
                var lifecycle = machine.lifecycle();
                var type = machine.type();
                return new MachineGuiSnapshot(lifecycle == null || lifecycle.formed(), machine.active(), total, start, entries, overall,
                    new Details(crossRecipe, lifecycle == null ? machine.active() : lifecycle.processingAllowed(), running, threads,
                        usedParallelism, Math.max(0L, (long) Math.floor(machine.attributes().value(StandardMachineAttributes.PROCESS_PARALLELISM, 1))),
                        machine.executionMode(), type == null ? "" : type.structureId().toString(), machine.executionPolicy(),
                        lifecycle == null ? null : lifecycle.structureMismatchPosition()));
            } finally {
                Arrays.fill(visible, null);
            }
        }

        private List<Entry> page(int start, int rows, int count) {
            if (cache != null && count < entries.size()) Arrays.fill(cache, count, entries.size(), null);
            if (count == 0) return List.of();
            ObjectArrayList<Entry> changed = entries.size() == count ? null : new ObjectArrayList<>(count);
            for (int row = 0; row < count; row++) {
                int index = (start + row) % rows;
                Entry entry = captureRow(row, visible[index], parallelism[index]);
                if (changed == null) {
                    if (entries.get(row) == entry) continue;
                    changed = new ObjectArrayList<>(count);
                    for (int i = 0; i < row; i++) changed.add(entries.get(i));
                }
                changed.add(entry);
            }
            return changed == null ? entries : changed;
        }

        private Entry captureRow(int row, WorkSlot slot, int amount) {
            var process = slot.process();
            var recipe = process == null ? null : process.recipe().id();
            int duration = process == null ? 0 : process.durationTicks();
            int percent = process == null ? 0 : duration == 0 ? 100
                : Math.clamp((int) (process.state().progress() / duration * 100), 0, 100);
            var status = slot.status();
            var result = slot.result();
            var old = cache == null ? null : cache[row];
            boolean sameRecipe = old != null && Objects.equals(old.recipe, recipe);
            boolean sameResult = old != null && old.result.equals(result);
            if (sameRecipe && sameResult && old.entry.percent == percent && old.entry.parallelism == amount
                && old.entry.status == status && old.entry.name.equals(slot.name())) return old.entry;
            String id = sameRecipe ? old.entry.recipe : recipe == null ? "" : recipe.toString();
            String message = sameResult ? old.entry.messageJson : result == ProcessResult.SUCCESS ? ""
                : ITextComponent.Serializer.componentToJson(result.message());
            var entry = switch (result) {
                case ProcessResult.Success ignored -> new Entry(slot.name(), id, status, percent, "", List.of(), amount);
                case ProcessResult.Blocked blocked -> new Entry(slot.name(), id, status, percent, blocked.reason(), blocked.arguments(), amount, message);
                case ProcessResult.Failure failure -> new Entry(slot.name(), id, status, percent, failure.reason(), failure.arguments(), amount, message);
            };
            if (cache != null) cache[row] = new CachedRow(recipe, result, entry);
            return entry;
        }

        private record CachedRow(@Nullable ResourceLocation recipe, ProcessResult result, Entry entry) {
        }
    }

    private static WorkSlotStatus combine(WorkSlotStatus first, WorkSlotStatus second) {
        if (first == WorkSlotStatus.FAILED || second == WorkSlotStatus.FAILED) return WorkSlotStatus.FAILED;
        if (first == WorkSlotStatus.BLOCKED || second == WorkSlotStatus.BLOCKED) return WorkSlotStatus.BLOCKED;
        return first == WorkSlotStatus.RUNNING || second == WorkSlotStatus.RUNNING ? WorkSlotStatus.RUNNING : WorkSlotStatus.IDLE;
    }

    private static WorkSlotStatus readStatus(ByteBuf data) {
        int status = data.readUnsignedByte();
        if (status >= WorkSlotStatus.VALUES.length) throw new IllegalArgumentException("Invalid machine GUI status");
        return WorkSlotStatus.VALUES[status];
    }

    private static List<Entry> readEntries(PacketBuffer packet) {
        int count = packet.readUnsignedByte();
        if (count > MAX_ROWS) {
            throw new IllegalArgumentException("Too many machine GUI rows");
        }
        if (count == 0) return List.of();
        var entries = new ObjectArrayList<Entry>(count);
        for (int i = 0; i < count; i++) {
            String name = packet.readString(MAX_TEXT);
            String recipe = packet.readString(MAX_TEXT);
            int status = packet.readUnsignedByte();
            if (status >= WorkSlotStatus.VALUES.length) {
                throw new IllegalArgumentException("Invalid work-slot status");
            }
            int percent = packet.readUnsignedByte();
            String reason = packet.readString(MAX_TEXT);
            int size = packet.readUnsignedByte();
            if (size > MAX_ARGUMENTS) {
                throw new IllegalArgumentException("Too many reason arguments");
            }
            List<String> arguments = size == 0 ? List.of() : new ObjectArrayList<>(size);
            for (int j = 0; j < size; j++) {
                arguments.add(packet.readString(MAX_TEXT));
            }
            int parallelism = packet.readInt();
            String message = packet.readBoolean() ? ITextComponent.Serializer.componentToJson(readMessage(packet)) : "";
            entries.add(new Entry(name, recipe, WorkSlotStatus.VALUES[status], percent, reason, arguments, parallelism, message));
        }
        return entries;
    }

    private static ITextComponent readMessage(PacketBuffer packet) {
        return Objects.requireNonNull(TextComponents.readFromPacket(packet), "Process text component");
    }

    private static String bounded(String text) {
        return text.substring(0, Math.min(text.length(), MAX_TEXT));
    }

    private static Details readDetails(PacketBuffer packet) {
        boolean cross = packet.readBoolean(), processing = packet.readBoolean();
        int running = packet.readInt(), threads = packet.readInt();
        long used = packet.readLong(), limit = packet.readLong();
        int mode = packet.readUnsignedByte();
        if (mode >= ExecutionMode.VALUES.length) throw new IllegalArgumentException("Invalid execution mode");
        int policy = packet.readByte();
        if (policy < -1 || policy >= ControllerExecutionPolicy.VALUES.length)
            throw new IllegalArgumentException("Invalid controller execution policy");
        String structure = packet.readString(MAX_TEXT);
        var mismatch = packet.readBoolean() ? packet.readBlockPos() : null;
        return new Details(cross, processing, running, threads, used, limit, ExecutionMode.VALUES[mode], structure,
            policy == -1 ? null : ControllerExecutionPolicy.VALUES[policy], mismatch);
    }

    @Override
    public void writeToPacket(ByteBuf data) {
        data.writeBoolean(formed).writeBoolean(active).writeInt(totalSlots).writeInt(offset).writeByte(entries.size());
        var packet = new PacketBuffer(data);
        for (int index5 = 0; index5 < entries.size(); index5++) {
            var entry = entries.get(index5);
            packet.writeString(entry.name).writeString(entry.recipe);
            packet.writeByte(entry.status.ordinal()).writeByte(entry.percent);
            packet.writeString(entry.reason).writeByte(entry.arguments.size());
            for (int index4 = 0; index4 < entry.arguments.size(); index4++) {
                var argument = entry.arguments.get(index4);
                packet.writeString(argument);
            }
            packet.writeInt(entry.parallelism);
            packet.writeBoolean(!entry.messageJson.isEmpty());
            if (!entry.messageJson.isEmpty()) TextComponents.writeToPacket(packet, entry.message());
        }
        packet.writeByte(overallStatus.ordinal());
        packet.writeBoolean(details.crossRecipe).writeBoolean(details.processing).writeInt(details.running).writeInt(details.threadLimit)
              .writeLong(details.usedParallelism).writeLong(details.parallelismLimit).writeByte(details.mode.ordinal());
        packet.writeByte(details.policy == null ? -1 : details.policy.ordinal());
        packet.writeString(details.structure);
        packet.writeBoolean(details.mismatchPosition != null);
        if (details.mismatchPosition != null) packet.writeBlockPos(details.mismatchPosition);
    }

    public record Details(boolean crossRecipe, boolean processing, int running, int threadLimit,
                          long usedParallelism, long parallelismLimit, ExecutionMode mode, String structure,
                          @Nullable ControllerExecutionPolicy policy, @Nullable BlockPos mismatchPosition) {
        private static final Details EMPTY = new Details(false, false, 0, 0, 0, 0, ExecutionMode.MAIN_THREAD, "");

        public Details(boolean crossRecipe, boolean processing, int running, int threadLimit,
                       long usedParallelism, long parallelismLimit, ExecutionMode mode, String structure,
                       @Nullable ControllerExecutionPolicy policy) {
            this(crossRecipe, processing, running, threadLimit, usedParallelism, parallelismLimit, mode, structure, policy, null);
        }

        public Details(boolean crossRecipe, boolean processing, int running, int threadLimit,
                       long usedParallelism, long parallelismLimit, ExecutionMode mode, String structure) {
            this(crossRecipe, processing, running, threadLimit, usedParallelism, parallelismLimit, mode, structure, null);
        }

        public Details {
            if (mismatchPosition != null) mismatchPosition = mismatchPosition.toImmutable();
            if (running < 0 || threadLimit < 0 || usedParallelism < 0 || parallelismLimit < 0)
                throw new IllegalArgumentException("Negative machine GUI count");
            structure = bounded(structure);
        }
    }

    public record Entry(String name, String recipe, WorkSlotStatus status, int percent, String reason,
                        List<String> arguments, int parallelism, String messageJson) {
        public Entry(String name, String recipe, WorkSlotStatus status, int percent, String reason, List<String> arguments, int parallelism) {
            this(name, recipe, status, percent, reason, arguments, parallelism, "");
        }

        public Entry(String name, String recipe, WorkSlotStatus status, int percent, String reason, List<String> arguments) {
            this(name, recipe, status, percent, reason, arguments, recipe.isEmpty() ? 0 : 1);
        }

        public Entry {
            name = bounded(name);
            recipe = bounded(recipe);
            reason = bounded(reason);
            if (percent < 0 || percent > 100 || parallelism < 0) {
                throw new IllegalArgumentException("Invalid recipe progress");
            }
            int size = Math.min(MAX_ARGUMENTS, arguments.size());
            if (size == 0) {
                arguments = List.of();
            } else {
                var copy = new ObjectArrayList<String>(size);
                for (int i = 0; i < size; i++) copy.add(bounded(arguments.get(i)));
                arguments = copy;
            }
        }

        public @Nullable ITextComponent message() {
            return messageJson.isEmpty() ? null : Objects.requireNonNull(ITextComponent.Serializer.jsonToComponent(messageJson));
        }
    }
}
