package com.circulation.prototype_eng.integration.astralsorcery;

import ae2.api.config.Actionable;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.component.ComponentType;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.component.AffinityKeyProvider;
import com.circulation.prototype_eng.api.storage.StorageContext;
import com.circulation.prototype_eng.api.structure.StructureComponentProvider;
import com.circulation.prototype_eng.energy.EnergyBuffer;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Collection;
import java.util.List;
import java.util.Set;

public final class StarlightPort implements StructureComponentProvider {
    public static final int POINTS_PER_BEAM_UNIT = 200;
    static final ComponentType<MachineInstance, RecipePort> TYPE = new ComponentType<>(
        new ResourceLocation(Tags.MOD_ID, "starlight_hatch"), _ -> {
        throw new UnsupportedOperationException("Starlight ports are discovered in the structure");
    }, List.of());
    private static final long CAPACITY = 200_000;
    private static final VarHandle DIRTY;

    static {
        try {
            DIRTY = MethodHandles.lookup().findVarHandle(StarlightPort.class, "dirty", boolean.class);
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private final TileEntity tile;
    private final boolean output;
    @SuppressWarnings("unused") // Worker notifications and server ticks use DIRTY.
    private boolean dirty;
    private @Nullable Object2LongOpenHashMap<String> beams;
    private volatile RecipePort storage;
    private String constellation = "";

    StarlightPort(TileEntity tile, boolean output) {
        this.tile = tile;
        this.output = output;
        this.storage = new RecipePort(this);
    }

    private void requestSave() {
        DIRTY.setRelease(this, true);
    }

    void flushChanges() {
        if (!(boolean) DIRTY.getAcquire(this)) return;
        var world = tile.getWorld();
        if (world != null && !world.isRemote && (boolean) DIRTY.getAndSet(this, false)) tile.markDirty();
    }

    public TileEntity tile() {
        return tile;
    }

    public boolean output() {
        return output;
    }

    public long amount() {
        return buffer().storedEnergy();
    }

    public long capacity() {
        return CAPACITY;
    }

    public String constellation() {
        return output || hasFocus(constellation) ? constellation : "";
    }

    EnergyBuffer buffer() {
        return storage.buffer();
    }

    boolean transferBlocked() {
        return storage.transferBlocked();
    }

    long transfer(long amount, boolean insert) {
        var current = storage;
        if (amount == 0 || amount > 0 && insert != output && current.transferBlocked()) return 0;
        var buffer = current.buffer();
        var context = buffer.context();
        if (!context.tryOrdinaryLock()) return 0;
        try {
            long moved = insert ? buffer.receiveEnergy(amount, Actionable.MODULATE) : buffer.extractEnergy(amount, Actionable.MODULATE);
            if (insert != output && moved < amount) current.blockedRevision = context.revision();
            return moved;
        } finally {
            context.unlock();
        }
    }

    void recordConstellation(String name) {
        constellation = name;
    }

    void observeBeam(String name) {
        if (beams == null) beams = new Object2LongOpenHashMap<>(1);
        beams.put(name, tile.getWorld().getTotalWorldTime());
        recordConstellation(name);
    }

    boolean hasFocus(String name) {
        if (output || beams == null || tile.isInvalid()) return false;
        long received = beams.getOrDefault(name, Long.MIN_VALUE);
        return received != Long.MIN_VALUE && tile.getWorld().getTotalWorldTime() - received <= 20;
    }

    void read(NBTTagCompound tag) {
        buffer().restore(tag.getLong("Starlight"));
    }

    void write(NBTTagCompound tag) {
        tag.setLong("Starlight", buffer().savedEnergy());
    }

    void unload() {
        beams = null;
        buffer().invalidate();
        flushChanges();
    }

    void load() {
        var buffer = buffer();
        if (buffer.isValid()) return;
        var replacement = new RecipePort(this);
        replacement.buffer().restore(buffer.savedEnergy());
        storage = replacement;
    }

    @Override
    public Collection<Entry<?>> createStructureComponents(Context context) {
        var current = storage;
        return tile.isInvalid() || !current.buffer().isValid() ? List.of() : current.entries;
    }

    // A published structure binding keeps the same storage context until the next discovery.
    static final class RecipePort implements AffinityKeyProvider {
        private final StarlightPort port;
        private final EnergyBuffer buffer;
        private final Set<StorageContext> affinity;
        private final List<Entry<?>> entries = List.of(new Entry<>(TYPE, "starlight", this));
        private volatile long blockedRevision = -1;

        private RecipePort(StarlightPort port) {
            this.port = port;
            buffer = new EnergyBuffer(CAPACITY, port::requestSave);
            affinity = Set.of(buffer.context());
        }

        @Override
        public Set<?> affinityKeys() {
            return affinity;
        }

        EnergyBuffer buffer() {
            return buffer;
        }

        boolean output() {
            return port.output();
        }

        boolean hasFocus(String name) {
            return buffer.isValid() && port.hasFocus(name);
        }

        private boolean transferBlocked() {
            long revision = blockedRevision;
            return revision >= 0 && buffer.context().current(revision);
        }
    }

    public interface Host extends StructureComponentProvider {
        StarlightPort starlightPort();

        @Override
        default Collection<Entry<?>> createStructureComponents(Context context) {
            return starlightPort().createStructureComponents(context);
        }
    }
}
