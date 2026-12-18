package com.circulation.prototype_eng.integration.top;

import ae2.api.integrations.igtooltip.TooltipBuilder;
import ae2.api.integrations.igtooltip.styles.NumberFormat;
import ae2.api.integrations.igtooltip.styles.ProgressStyle;
import ae2.api.networking.IGridNode;
import ae2.core.localization.LocalizationEnum;
import com.circulation.prototype_eng.ControllerConfig;
import com.circulation.prototype_eng.api.energy.EnergyHatch;
import com.circulation.prototype_eng.api.gui.EnergyHatchGuiHost;
import com.circulation.prototype_eng.api.gui.ParallelControllerGuiHost;
import com.circulation.prototype_eng.api.gui.ResourceHatchGuiHost;
import com.circulation.prototype_eng.api.machine.MachineControllerHost;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.ParallelControllers;
import com.circulation.prototype_eng.api.machine.identity.MachineOwnership;
import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlots;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlotStatus;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.storage.SlottedResourceStorage;
import com.circulation.prototype_eng.container.MachineGuiSnapshot;
import com.circulation.prototype_eng.integration.ftb.FtbOwnerTeamResolver;
import com.circulation.prototype_eng.localization.NetworkCenterGuiText;
import com.circulation.prototype_eng.localization.GuiText;
import com.circulation.prototype_eng.localization.MachineGuiText;
import com.circulation.prototype_eng.localization.ProbeText;
import com.circulation.prototype_eng.storage.MEPatternAssemblyBlockEntity;
import com.circulation.prototype_eng.storage.MEResourceHatchBlockEntity;
import com.feed_the_beast.ftblib.lib.data.Universe;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.util.Constants;
import org.jetbrains.annotations.Nullable;

import java.math.BigInteger;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class DefaultProbeInfo {
    private static final int MAX_ROWS = 6;

    private DefaultProbeInfo() {
    }

    public static NBTTagCompound capture(TileEntity target, EntityPlayer player) {
        var rows = new NBTTagList();
        if (target instanceof MachineControllerHost host) {
            machine(rows, host, player);
        }
        if (target instanceof ParallelControllerGuiHost host && ControllerConfig.probeParallelController()) {
            var value = host.controller().snapshot();
            if (value.valid()) {
                label(rows, ProbeText.SelectedParallelism, Integer.toString(value.selected()));
                label(rows, ProbeText.MaximumParallelism, Integer.toString(value.maximum()));
            } else line(rows, key(ProbeText.Unavailable));
        }
        if (target instanceof EnergyHatchGuiHost host) {
            energy(rows, GuiText.Input, host.inputStorage());
            energy(rows, GuiText.Output, host.outputStorage());
        }
        if (target instanceof ResourceHatchGuiHost host) {
            var storage = host.storage();
            resources(rows, GuiText.Input, storage.input());
            resources(rows, GuiText.Output, storage.output());
        }
        if (target instanceof MEResourceHatchBlockEntity hatch) network(rows, hatch.getActionableNode());
        if (target instanceof MEPatternAssemblyBlockEntity assembly) network(rows, assembly.getActionableNode());
        var data = new NBTTagCompound();
        data.setTag("Rows", rows);
        return data;
    }

    public static void buildTooltip(NBTTagCompound data, TooltipBuilder tooltip) {
        var rows = data.getTagList("Rows", Constants.NBT.TAG_COMPOUND);
        for (int index = 0; index < rows.tagCount(); index++) {
            var row = rows.getCompoundTagAt(index);
            if (row.hasKey("Component", Constants.NBT.TAG_STRING)) {
                var label = new TextComponentTranslation(row.getString("Source"));
                label.getStyle().setColor(TextFormatting.RED);
                label.appendText(": ");
                label.appendSibling(Objects.requireNonNull(ITextComponent.Serializer.jsonToComponent(row.getString("Component"))));
                TopIntegration.text(tooltip, label);
                continue;
            }
            var parts = row.getTagList("Parts", Constants.NBT.TAG_COMPOUND);
            var text = new StringBuilder();
            for (int partIndex = 0; partIndex < parts.tagCount(); partIndex++) {
                var part = parts.getCompoundTagAt(partIndex);
                text.append(part.hasKey("Key", Constants.NBT.TAG_STRING)
                    ? tooltip.localize(part.getString("Key")) : part.getString("Text"));
            }
            if (row.hasKey("Maximum", Constants.NBT.TAG_LONG)) {
                var style = new ProgressStyle().numberFormat(NumberFormat.NONE).prefix(text.toString());
                if (row.getBoolean("Energy")) style.filledColor(0xffcc3333).alternateFilledColor(0xffaa2222);
                tooltip.progress(row.getLong("Current"), row.getLong("Maximum"), style);
            } else tooltip.addLine(text.toString());
        }
    }

    private static void machine(NBTTagList rows, MachineControllerHost host, EntityPlayer player) {
        var machine = host.machine();
        if (machine != null) {
            var lifecycle = machine.lifecycle();
            var mismatch = lifecycle == null ? null : lifecycle.structureMismatchPosition();
            if (!host.formed() && mismatch != null)
                label(rows, ProbeText.StructureMismatch, mismatch.getX() + ", " + mismatch.getY() + ", " + mismatch.getZ());
            owner(rows, machine, player);
        }
        if (machine == null || !machine.active()) {
            line(rows, key(host.formed() ? MachineGuiText.Formed : MachineGuiText.NotFormed));
            if (host.formed()) line(rows, key(MachineGuiText.Inactive));
            return;
        }
        var snapshot = MachineGuiSnapshot.capture(machine, 0, MAX_ROWS);
        line(rows, key(snapshot.formed() ? MachineGuiText.Formed : MachineGuiText.NotFormed));
        if (!snapshot.formed()) return;
        var device = machine.networkDevice();
        var view = device == null ? null : device.view();
        boolean required = machine.requiresNetwork();
        var blocked = NetworkCenterGuiText.blocked(view == null ? null : view.displayState(required), required, snapshot.overallStatus());
        line(rows, key(!snapshot.details().processing() ? MachineGuiText.Inactive
            : blocked != null ? blocked : status(snapshot.overallStatus())));
        label(rows, ProbeText.CallbackTime, String.format(Locale.ROOT, "%.2f µs", machine.timing().callbacks.meanMicros()));
        label(rows, ProbeText.SearchTime, String.format(Locale.ROOT, "%.2f µs", machine.timing().searches.meanMicros()));
        var consumed = BigInteger.ZERO;
        var produced = BigInteger.ZERO;
        for (var binding : machine.components().orderedBindings()) {
            if (!(binding.component() instanceof MachineWorkSlots work)) continue;
            for (var slot : work.slots()) {
                var process = slot.process();
                if (process == null || process.state().result() != ProcessResult.SUCCESS) continue;
                consumed = consumed.add(process.lastTickEnergy(true));
                produced = produced.add(process.lastTickEnergy(false));
            }
        }
        if (consumed.signum() != 0) label(rows, ProbeText.EnergyConsumed, consumed + " FE/t");
        if (produced.signum() != 0) label(rows, ProbeText.EnergyGenerated, produced + " FE/t");
        if (snapshot.details().crossRecipe()) {
            label(rows, ProbeText.Threads, Integer.toString(snapshot.details().running()));
        } else {
            label(rows, ProbeText.Threads, snapshot.details().running() + " / " + snapshot.details().threadLimit());
        }
        label(rows, ProbeText.Parallelism, snapshot.details().usedParallelism() + " / " + ParallelControllers.limit(machine));
        line(rows, key(ProbeText.WorkMode), literal(": "), key(switch (snapshot.details().mode()) {
            case MAIN_THREAD -> ProbeText.MainThread;
            case CONCURRENT -> ProbeText.Concurrent;
            case PLANNED_PARALLEL -> ProbeText.PlannedParallel;
        }));
        boolean sneaking = player.isSneaking();
        var timing = timing(machine, snapshot);
        for (int index = 0; index < snapshot.entries().size(); index++) {
            var entry = snapshot.entries().get(index);
            boolean failed = entry.status() == WorkSlotStatus.BLOCKED || entry.status() == WorkSlotStatus.FAILED;
            var color = failed ? TextFormatting.RED : TextFormatting.GREEN;
            var reason = blocked != null && entry.status() == WorkSlotStatus.IDLE ? blocked : status(entry.status());
            line(rows, key(entry.name()), literal(": " + (reason == blocked ? TextFormatting.RED : color)), key(reason));
            if (!entry.recipe().isEmpty()) {
                var time = timing.get(index);
                String value = ControllerConfig.probeDecimalProgress() && time.duration() >= 1200
                    ? String.format(Locale.ROOT, "%.2f%%", Math.clamp(time.progress() / time.duration() * 100, 0, 100))
                    : entry.percent() + "%";
                if (sneaking) value += " (" + timing.get(index).seconds() + ")";
                double fraction = time.duration() <= 0 ? 0 : Math.clamp(time.progress() / time.duration(), 0, 1);
                progress(rows, Math.round(fraction * 1_000_000), 1_000_000, false, literal(value));
                if (entry.parallelism() > 1)
                    label(rows, ProbeText.RecipeParallelism, Integer.toString(entry.parallelism()));
            }
            if (!entry.messageJson().isEmpty()) reason(rows, entry);
        }
        if (snapshot.totalSlots() > snapshot.entries().size()) {
            label(rows, ProbeText.AdditionalRows, Integer.toString(snapshot.totalSlots() - snapshot.entries().size()));
        }
    }

    private static List<Timing> timing(MachineInstance machine, MachineGuiSnapshot snapshot) {
        var timings = new ObjectArrayList<Timing>(snapshot.entries().size());
        var bindings = machine.components().orderedBindings();
        for (int index = 0; index < bindings.size(); index++) {
            if (!(bindings.get(index).component() instanceof MachineWorkSlots workSlots)) continue;
            var slots = workSlots.slots();
            for (int slotIndex = 0; slotIndex < slots.size(); slotIndex++) {
                var process = slots.get(slotIndex).process();
                if (snapshot.details().crossRecipe() && process == null) continue;
                if (timings.size() == snapshot.entries().size()) return timings;
                timings.add(process == null ? new Timing(0, 0, 0) : new Timing(process.state().successfulTicks(), process.durationTicks(), process.state().progress()));
            }
        }
        if (timings.size() != snapshot.entries().size())
            throw new IllegalStateException("Machine probe rows changed during capture");
        return timings;
    }

    @SuppressWarnings("resource") // Ownership retains the registration; probe reads must not close it.
    private static void owner(NBTTagList rows, MachineInstance machine, EntityPlayer player) {
        var bindings = machine.components().orderedBindings();
        for (int index = 0; index < bindings.size(); index++) {
            if (!(bindings.get(index).component() instanceof MachineOwnership ownership) || ownership.registration() == null)
                continue;
            var owner = ownership.identity().ownerId();
            var server = player.world.getMinecraftServer();
            if (Universe.loaded() && Universe.get().server == server) {
                var member = Universe.get().getPlayer(owner);
                if (member != null) {
                    var team = FtbOwnerTeamResolver.namedTeam(member);
                    if (team != null) {
                        line(rows, key(ProbeText.OwnerTeam), literal(team.getTitle().getUnformattedText()));
                        return;
                    }
                    line(rows, key(ProbeText.OwnerPlayer), literal(member.getName()));
                    return;
                }
            }
            var online = server == null ? null : server.getPlayerList().getPlayerByUUID(owner);
            var profile = server == null || online != null ? null : server.getPlayerProfileCache().getProfileByUUID(owner);
            line(rows, key(ProbeText.OwnerPlayer), literal(online != null ? online.getName() : profile != null ? profile.getName() : owner.toString()));
            return;
        }
    }

    private static LocalizationEnum status(WorkSlotStatus status) {
        return switch (status) {
            case IDLE -> MachineGuiText.Idle;
            case RUNNING -> MachineGuiText.Running;
            case BLOCKED -> ProbeText.Blocked;
            case FAILED -> ProbeText.Failed;
        };
    }

    private static void reason(NBTTagList rows, MachineGuiSnapshot.Entry entry) {
        var row = new NBTTagCompound();
        row.setString("Component", entry.messageJson());
        row.setString("Source", entry.name());
        rows.appendTag(row);
    }

    private static void energy(NBTTagList rows, LocalizationEnum side, @Nullable EnergyHatch storage) {
        if (storage == null) return;
        var context = storage.context();
        if (!context.tryOrdinaryLock()) {
            line(rows, key(side), literal(" "), key(GuiText.Energy), literal(": "), key(ProbeText.Busy));
            return;
        }
        try {
            if (!context.isValid() || !storage.isValid()) {
                line(rows, key(side), literal(" "), key(GuiText.Energy), literal(": "), key(ProbeText.Unavailable));
                return;
            }
            long stored = storage.storedEnergy();
            long capacity = storage.capacity();
            if (stored < 0 || capacity < 0 || stored > capacity)
                throw new IllegalStateException("Invalid energy probe storage values");
            String value = stored + " / " + capacity + " FE";
            progress(rows, stored, capacity, true, key(side), literal(" "), key(GuiText.Energy), literal(": " + value));
        } finally {
            context.unlock();
        }
    }

    private static void resources(NBTTagList rows, LocalizationEnum side, @Nullable SlottedResourceStorage storage) {
        if (storage == null) return;
        var context = storage.context();
        if (!context.tryOrdinaryLock()) {
            line(rows, key(side), literal(" "), key(ProbeText.Slots), literal(": "), key(ProbeText.Busy));
            return;
        }
        try {
            if (!context.isValid()) {
                line(rows, key(side), literal(" "), key(ProbeText.Slots), literal(": "), key(ProbeText.Unavailable));
                return;
            }
            int size = storage.size();
            if (size < 0) throw new IllegalStateException("Negative resource probe slot count");
            line(rows, key(side), literal(" "), key(ProbeText.Slots), literal(": " + size));
        } finally {
            context.unlock();
        }
    }

    private static void network(NBTTagList rows, @Nullable IGridNode node) {
        var state = node == null || !node.isPowered() ? ProbeText.Offline
            : node.isActive() ? ProbeText.Online : !node.meetsChannelRequirements() ? ProbeText.MissingChannel : ProbeText.NetworkBooting;
        line(rows, key(state));
    }

    private static void label(NBTTagList rows, LocalizationEnum label, String value) {
        line(rows, key(label), literal(": " + value));
    }

    private static NBTTagCompound key(LocalizationEnum text) {
        return key(text.getTranslationKey());
    }

    private static NBTTagCompound key(String translationKey) {
        var part = new NBTTagCompound();
        part.setString("Key", translationKey);
        return part;
    }

    private static NBTTagCompound literal(String text) {
        var part = new NBTTagCompound();
        part.setString("Text", text);
        return part;
    }

    private static void progress(NBTTagList rows, long current, long maximum, boolean energy, NBTTagCompound... parts) {
        var row = line(rows, parts);
        row.setLong("Current", current);
        row.setLong("Maximum", maximum);
        row.setBoolean("Energy", energy);
    }

    private static NBTTagCompound line(NBTTagList rows, NBTTagCompound... parts) {
        var content = new NBTTagList();
        for (var part : parts) content.appendTag(part);
        var row = new NBTTagCompound();
        row.setTag("Parts", content);
        rows.appendTag(row);
        return row;
    }

    private record Timing(long elapsed, int duration, double progress) {
        private String seconds() {
            return String.format(Locale.ROOT, "%.1f s / %.1f s", elapsed / 20.0, duration / 20.0);
        }
    }
}
