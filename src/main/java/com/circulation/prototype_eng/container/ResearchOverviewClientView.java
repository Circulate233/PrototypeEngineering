package com.circulation.prototype_eng.container;

import com.circulation.prototype_eng.research.content.ResearchOverviewLayout;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Server projections are borrowed read-only until the next received update.
 */
@SuppressWarnings("unused")
public final class ResearchOverviewClientView {
    private final Object2IntOpenHashMap<ResourceLocation> byId = new Object2IntOpenHashMap<>();
    private final ObjectArrayList<ResearchOverviewPacket.Entry> entries = new ObjectArrayList<>();
    private long entriesRevision;
    private long layoutInputsRevision;
    private int selectableCount;
    private List<ResearchOverviewPacket.Queue> queue = List.of();
    private List<ResearchOverviewPacket.Database> databases = List.of();
    private @Nullable ResearchOverviewPacket.Current current;
    private ResearchOverviewPacket.Environment environment = ResearchOverviewPacket.Environment.EMPTY;
    private ResearchOverviewLayout layout = ResearchOverviewLayout.EMPTY;
    private long layoutRevision = -1;
    private @Nullable ResourceLocation requested;
    private @Nullable ResearchOverviewDetail detail;
    private @Nullable ResearchOverviewPacket.Definition summary;
    private long contextSequence = -1;
    private long detailRequest;
    private long detailRevision = -1;
    private boolean detailUnavailable;
    private @Nullable EditResult editResult;

    public ResearchOverviewClientView() {
        byId.defaultReturnValue(-1);
    }

    public void receive(long sequence, ResearchOverviewPacket packet) {
        if (sequence < contextSequence) return;
        boolean contextChanged = sequence != contextSequence;
        contextSequence = sequence;
        if (packet.reset()) {
            byId.clear();
            entries.clear();
            selectableCount = 0;
            detail = null;
            summary = null;
        } else if (contextChanged) dropDetail();
        if (packet.reset() || contextChanged) {
            detailRevision = -1;
            detailUnavailable = false;
        }
        var definitions = packet.definitions();
        boolean layoutChanged = packet.reset() || definitions != null;
        if (definitions != null) {
            byId.ensureCapacity(definitions.size());
            entries.ensureCapacity(definitions.size());
            for (int index = 0; index < definitions.size(); index++) {
                var definition = definitions.get(index);
                int slot = byId.putIfAbsent(definition.id(), entries.size());
                var entry = new ResearchOverviewPacket.Entry(definition, ResearchOverviewPacket.State.EMPTY);
                if (slot < 0) entries.add(entry);
                else if (entries.set(slot, entry).selectable()) selectableCount--;
            }
        }
        boolean currentStateChanged = false;
        for (int index = 0; index < packet.states().size(); index++) {
            var state = packet.states().get(index);
            int slot = byId.getInt(state.id());
            if (slot < 0) throw new IllegalArgumentException("State for unknown research " + state.id());
            var previous = entries.get(slot);
            var entry = new ResearchOverviewPacket.Entry(previous.definition(), state);
            entries.set(slot, entry);
            if (previous.selectable() != entry.selectable()) selectableCount += entry.selectable() ? 1 : -1;
            if (previous.targetLevel() != entry.targetLevel()) layoutChanged = true;
            if (current != null && current.id().equals(state.id())) currentStateChanged = true;
        }
        if (packet.queue() != null) queue = packet.queue();
        if (packet.databases() != null) databases = packet.databases();
        if (packet.currentChanged()) current = packet.applyCurrent(current);
        if (current != null && (packet.currentChanged() || currentStateChanged)) mergeCurrent(current);
        if (layoutChanged) layoutInputsRevision++;
        if (layoutChanged || !packet.states().isEmpty()) entriesRevision++;
        if (packet.environment() != null) environment = packet.environment();
    }

    private void mergeCurrent(ResearchOverviewPacket.Current value) {
        int slot = byId.getInt(value.id());
        if (slot < 0) return;
        var entry = entries.get(slot);
        var state = entry.state();
        if (state.progress() == null || state.progress().targetLevel() != value.targetLevel()) return;
        var progress = new ResearchOverviewPacket.Progress(value.targetLevel(), value.elapsed(), value.materials(), value.resources());
        entries.set(slot, new ResearchOverviewPacket.Entry(entry.definition(), new ResearchOverviewPacket.State(state.id(), state.personalLevel(), state.teamLevel(), state.startableTarget(),
            state.downloadedLevel(), state.downloadedTo(), state.canStart(), state.canDownload(), state.canForget(), state.selectable(), state.processableLevel(), progress,
            state.claims(), state.otherMemberLevel(), state.availability())));
    }

    public List<ResearchOverviewPacket.Entry> entries() {
        return entries;
    }

    public @Nullable ResearchOverviewPacket.Entry entry(ResourceLocation id) {
        int slot = byId.getInt(id);
        return slot < 0 ? null : entries.get(slot);
    }

    public Object2IntMap<ResourceLocation> levelsAfterForgetting(ResourceLocation forgotten, int keep) {
        int count = entries.size();
        var levels = new Object2IntOpenHashMap<ResourceLocation>(count);
        for (int i = 0; i < count; i++) {
            var entry = entries.get(i);
            int personal = entry.id().equals(forgotten) ? keep : entry.personalLevel();
            int level = entry.specialOnly() ? 0 : Math.max(entry.otherMemberLevel(), personal);
            // Legacy team levels can exceed all recorded personal levels.
            if (entry.teamLevel() > Math.max(entry.otherMemberLevel(), entry.personalLevel())) level = entry.teamLevel();
            levels.put(entry.id(), level);
        }

        // The server validates the prerequisite DAG. A negative cursor marks a finalized level.
        int[] cursor = new int[count];
        int[] stack = new int[count];
        for (int root = 0; root < count; root++) {
            if (cursor[root] < 0) continue;
            int depth = 0;
            stack[0] = root;
            while (depth >= 0) {
                int slot = stack[depth];
                var entry = entries.get(slot);
                int level = levels.getInt(entry.id());
                if (level > 0) {
                    var stage = entry.stage(level);
                    if (cursor[slot] < stage.prerequisites().size()) {
                        var requirement = stage.prerequisites().get(cursor[slot]);
                        int other = byId.getInt(requirement.id());
                        if (other >= 0 && cursor[other] >= 0) stack[++depth] = other;
                        else if (other >= 0 && levels.getInt(requirement.id()) >= requirement.level()) cursor[slot]++;
                        else {
                            levels.put(entry.id(), stage.firstLevel() - 1);
                            cursor[slot] = 0;
                        }
                        continue;
                    }
                }
                cursor[slot] = -1;
                depth--;
            }
        }
        return levels;
    }

    public int selectableCount() {
        return selectableCount;
    }

    public long entriesRevision() {
        return entriesRevision;
    }

    public long layoutInputsRevision() {
        return layoutInputsRevision;
    }

    public ResearchOverviewLayout layout() {
        return layout;
    }

    public long layoutRevision() {
        return layoutRevision;
    }

    void receiveLayout(long revision, ResearchOverviewLayout next) {
        if (revision < layoutRevision) return;
        layoutRevision = revision;
        layout = next;
    }

    void expectDetail(@Nullable ResourceLocation id, long token) {
        requested = id;
        detailRequest = token;
        dropDetail();
        detailRevision = -1;
        detailUnavailable = false;
    }

    void receiveDetail(long sequence, ResourceLocation id, long token, long revision, @Nullable ResearchOverviewDetail next) {
        if (sequence != contextSequence || token != detailRequest || !id.equals(requested) || revision < detailRevision)
            return;
        dropDetail();
        detailRevision = revision;
        int slot = byId.getInt(id);
        detailUnavailable = next == null || slot < 0;
        if (next != null && slot >= 0) {
            var cached = entries.get(slot);
            summary = cached.definition();
            detail = next;
            entries.set(slot, new ResearchOverviewPacket.Entry(next.definition(), cached.state()));
            entriesRevision++;
        }
    }

    private void dropDetail() {
        if (detail != null) {
            int slot = byId.getInt(detail.definition().id());
            if (slot >= 0 && summary != null) {
                entries.set(slot, new ResearchOverviewPacket.Entry(summary, entries.get(slot).state()));
                entriesRevision++;
            }
            detail = null;
            summary = null;
        }
    }

    public @Nullable ResearchOverviewDetail detail(ResourceLocation id) {
        return detail != null && Objects.equals(requested, id) ? detail : null;
    }

    public long detailRevision(ResourceLocation id) {
        return id.equals(requested) ? detailRevision : -1;
    }

    public boolean detailUnavailable(ResourceLocation id) {
        return detailUnavailable && id.equals(requested);
    }

    void receiveEditResult(EditResult result) {
        editResult = result;
    }

    public @Nullable EditResult editResult() {
        return editResult;
    }

    public List<ResearchOverviewPacket.Queue> queue() {
        return queue;
    }

    public @Nullable ResearchOverviewPacket.Queue queueSlot(int position) {
        for (int i = 0; i < queue.size(); i++) if (queue.get(i).position() == position) return queue.get(i);
        return null;
    }

    public @Nullable ResearchOverviewPacket.Queue queued(ResourceLocation id) {
        for (int i = 0; i < queue.size(); i++) if (queue.get(i).id().equals(id)) return queue.get(i);
        return null;
    }

    public int queuedCount() {
        return environment.queuedCount();
    }

    public List<ResearchOverviewPacket.Database> databases() {
        return databases;
    }

    public @Nullable ResearchOverviewPacket.Current current() {
        return current;
    }

    public String teamName() {
        return environment.teamName();
    }

    public String teamId() {
        return environment.teamId();
    }

    public int centerLevel() {
        return environment.centerLevel();
    }

    public int stationLevel() {
        return environment.stationLevel();
    }

    public int effectiveStationLevel() {
        return Math.min(environment.centerLevel(), environment.stationLevel());
    }

    public @Nullable UUID activeDatabase() {
        return environment.activeDatabase();
    }

    public boolean canManage() {
        return environment.canManage();
    }

    public boolean savePending() {
        return environment.savePending();
    }

    public boolean editable() {
        return environment.editable();
    }

    public boolean visible() {
        return environment.visible();
    }

    public int databaseLevel() {
        return environment.databaseLevel();
    }

    public String databaseName() {
        return environment.databaseName();
    }

    public int databaseStored() {
        return environment.databaseStored();
    }

    public int databaseCapacity() {
        return environment.databaseCapacity();
    }

    public @Nullable UUID playerId() {
        return environment.playerId();
    }

    public enum EditStatus {SAVED, STALE, ERROR}

    public record EditResult(long token, long revision, EditStatus status) {
    }
}
