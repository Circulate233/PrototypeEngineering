package com.circulation.prototype_eng.integration.astralsorcery;

import ae2.api.config.Actionable;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.component.ComponentType;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.structure.StructureComponentProvider;
import com.circulation.prototype_eng.energy.EnergyBuffer;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;

public final class StarlightPort implements StructureComponentProvider {
    public static final int POINTS_PER_BEAM_UNIT = 200;
    static final ComponentType<MachineInstance, StarlightPort> TYPE = new ComponentType<>(
        new ResourceLocation(Tags.MOD_ID, "starlight_hatch"), _ -> {
        throw new UnsupportedOperationException("Starlight ports are discovered in the structure");
    }, List.of());
    private static final long CAPACITY = 200_000;
    private final TileEntity tile;
    private final boolean output;
    private final List<Entry<?>> entries = List.of(new Entry<>(TYPE, "starlight", this));
    private @Nullable Object2LongOpenHashMap<String> beams;
    private EnergyBuffer buffer = newBuffer();
    private String constellation = "";

    StarlightPort(TileEntity tile, boolean output) {
        this.tile = tile;
        this.output = output;
    }

    private EnergyBuffer newBuffer() {
        return new EnergyBuffer(CAPACITY, this::markDirty);
    }

    private void markDirty() {
        if (tile.getWorld() != null && !tile.getWorld().isRemote) tile.markDirty();
    }

    public TileEntity tile() {
        return tile;
    }

    public boolean output() {
        return output;
    }

    public long amount() {
        return buffer.storedEnergy();
    }

    public long capacity() {
        return CAPACITY;
    }

    public String constellation() {
        return output || hasFocus(constellation) ? constellation : "";
    }

    EnergyBuffer buffer() {
        return buffer;
    }

    long transfer(long amount, boolean insert) {
        var context = buffer.context();
        if (!context.tryOrdinaryLock()) return 0;
        try {
            return insert ? buffer.receiveEnergy(amount, Actionable.MODULATE) : buffer.extractEnergy(amount, Actionable.MODULATE);
        } finally {
            context.unlock();
        }
    }

    void recordConstellation(String name) {
        constellation = name;
    }

    void observeBeam(String name) {
        if (beams == null) beams = new Object2LongOpenHashMap<>();
        beams.put(name, tile.getWorld().getTotalWorldTime());
        recordConstellation(name);
    }

    boolean hasFocus(String name) {
        if (output || beams == null || tile.isInvalid()) return false;
        long received = beams.getOrDefault(name, Long.MIN_VALUE);
        return received != Long.MIN_VALUE && tile.getWorld().getTotalWorldTime() - received <= 20;
    }

    void read(NBTTagCompound tag) {
        buffer.restore(tag.getLong("Starlight"));
    }

    void write(NBTTagCompound tag) {
        tag.setLong("Starlight", buffer.savedEnergy());
    }

    void unload() {
        beams = null;
        buffer.invalidate();
    }

    void load() {
        if (buffer.isValid()) return;
        long amount = buffer.savedEnergy();
        buffer = newBuffer();
        buffer.restore(amount);
    }

    @Override
    public Collection<Entry<?>> createStructureComponents(Context context) {
        return entries;
    }

    public interface Host extends StructureComponentProvider {
        StarlightPort starlightPort();

        @Override
        default Collection<Entry<?>> createStructureComponents(Context context) {
            return starlightPort().createStructureComponents(context);
        }
    }
}
