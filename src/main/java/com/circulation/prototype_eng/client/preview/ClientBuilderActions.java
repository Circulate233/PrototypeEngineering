package com.circulation.prototype_eng.client.preview;

import com.circulation.prototype_eng.container.ContainerStructureTool;

import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.client.structure.*;
import com.circulation.prototype_eng.api.structure.StructureDisplay;
import com.circulation.prototype_eng.localization.StructureToolText;
import com.circulation.prototype_eng.network.BuilderTaskRequest;
import com.circulation.prototype_eng.network.InitNetwork;
import com.circulation.prototype_eng.structure.tool.*;
import com.circulation.prototype_eng.util.BlockPos2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public final class ClientBuilderActions {
    private static Pending pending;
    private static MaterialTask materials;
    private ClientBuilderActions() {}

    public static void use(EntityPlayer player, EnumHand hand, BlockPos clicked, boolean task) {
        var mc = Minecraft.getMinecraft();
        var tool = player.getHeldItem(hand);
        var tag = tool.getTagCompound();
        if (player != mc.player || player.world != mc.world || !BuilderState.quickMode(tag)
            || BuilderState.identity(tag).isEmpty()) return;
        var position = clicked == null ? BuilderState.position(tag) : clicked;
        if (clicked == null && (!tag.getBoolean("Bound") || tag.getInteger("BoundDim") != player.world.provider.getDimension())) {
            player.sendStatusMessage(StructureToolText.Unavailable.text(), true); return;
        }
        var target = ConstructionTarget.resolve(player.world, position);
        var service = StructurePreviews.client();
        var catalog = service.catalogView();
        if (target == null || catalog == null || !catalog.entries().containsKey(target.structure())) {
            player.sendStatusMessage(StructureToolText.Unavailable.text(), true); return;
        }
        var orientation = target.orientation(catalog);
        if (task) {
            pending = null;
            int slot = hand == EnumHand.MAIN_HAND ? player.inventory.currentItem : 40;
            var header = new BuilderTaskRequest(slot, BuilderState.identity(tag), target, orientation.name(), BuilderDefaults.EMPTY);
            materials = new MaterialTask(mc.world, mc.getConnection(), null, -1, slot, BuilderState.identity(tag), target,
                service.builderMaterials(target.structure(), orientation), header);
            player.sendStatusMessage(StructureToolText.BuilderQuickPreparing.text(), true);
            return;
        }
        materials = null;
        var binding = tag.copy();
        BuilderState.bind(binding, player.world.provider.getDimension(), position, target.binding().toString(), target.structure().toString());
        var base = service.builderSettings(target.structure(), new StructurePreviewSettings(orientation, BuilderState.previewSlices(binding), 65536, 1048576));
        var request = service.request(target.structure(), base);
        if (request == null) return;
        pending = new Pending(mc.world, mc.getConnection(), hand, BuilderState.identity(tag), target, service, request, base, binding);
        if (request.state() == StructurePreviews.State.BUILDING)
            player.sendStatusMessage(StructureToolText.BuilderQuickPreparing.text(), true);
    }

    public static void guiTask(ContainerStructureTool container) {
        var mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.player.openContainer != container) return;
        var tag = container.snapshot();
        var service = StructurePreviews.client();
        var catalog = service.catalogView();
        String structure = tag.getString("BoundStructureId");
        if (structure.isEmpty() || catalog == null || !catalog.entries().containsKey(new net.minecraft.util.ResourceLocation(structure))) return;
        var target = ConstructionTarget.resolve(mc.world, BuilderState.position(tag));
        var orientation = target == null ? ae2.api.orientation.BlockOrientation.NORTH_UP : target.orientation(catalog);
        var header = new BuilderTaskRequest(container.toolSlot(), tag, target == null ? "" : orientation.name(), BuilderDefaults.EMPTY);
        materials = new MaterialTask(mc.world, mc.getConnection(), mc.currentScreen, container.windowId, container.toolSlot(),
            BuilderState.identity(tag), null, service.builderMaterials(new net.minecraft.util.ResourceLocation(structure), orientation), header);
    }

    private static void advanceMaterials(Minecraft mc) {
        var task = materials;
        if (task == null) return;
        if (mc.player == null || mc.world != task.world || mc.getConnection() != task.connection
            || task.window >= 0 && (mc.currentScreen != task.screen || mc.player.openContainer.windowId != task.window)
            || task.window < 0 && (mc.currentScreen != null || !task.target.current())) { materials = null; return; }
        var tool = mc.player.inventory.getStackInSlot(task.slot);
        var tag = tool.getTagCompound();
        if (tag == null || !task.identity.equals(BuilderState.identity(tag))
            || task.window < 0 && (!BuilderState.quickMode(tag) || task.slot != 40 && task.slot != mc.player.inventory.currentItem)) {
            materials = null; return;
        }
        try {
            task.defaults.advance(2048);
            if (task.defaults.complete()) {
                InitNetwork.requestBuilderTask(task.window, task.request.materials(task.defaults.result()));
                materials = null;
            }
        } catch (RuntimeException failure) {
            materials = null;
            PrototypeEngineering.LOGGER.error("Cannot prepare builder material defaults", failure);
            if (mc.player != null) mc.player.sendStatusMessage(StructureToolText.Unavailable.text(), true);
        }
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getMinecraft();
        advanceMaterials(mc);
        if (pending == null) return;
        var current = pending;
        try {
            if (mc.player == null || mc.world != current.world || mc.getConnection() != current.connection
                || mc.currentScreen != null || current.service.closed() || !current.target.current()) { pending = null; return; }
            var tool = mc.player.getHeldItem(current.hand);
            if (!BuilderState.quickMode(tool.getTagCompound()) || !current.identity.equals(BuilderState.identity(BuilderState.data(tool)))) {
                pending = null; return;
            }
            current.request.advance(2048);
            if (current.request.state() == StructurePreviews.State.FAILED) throw current.request.failure();
            var model = current.request.model();
            if (model == null) return;
            var settings = merge(current.base, current.binding, model);
            var options = new StructureProjectionOptions(StructureProjectionOptions.Style.BLOCK_MODEL, true, null, 2048, 2048, 4096, 64);
            ProjectionInteractions.INSTANCE.projectBuilder(current.service, current.target.structure(), settings, current.target.position(),
                options, tool, current.binding, current.target.external());
            pending = null;
        } catch (RuntimeException failure) {
            pending = null;
            PrototypeEngineering.LOGGER.error("Cannot prepare quick builder projection", failure);
            if (mc.player != null) mc.player.sendStatusMessage(StructureToolText.Unavailable.text(), true);
        }
    }

    public static StructurePreviewSettings merge(StructurePreviewSettings base, NBTTagCompound tag, StructurePreviewModel model) {
        var global = new Object2IntOpenHashMap<>(base.displayOptions());
        var local = new BlockPos2ObjectMap<StructurePreviewSettings.CellChoice>();
        var displays = new BlockPos2ObjectMap<StructureDisplay>();
        if (!base.cellOptions().isEmpty() || tag.hasKey("CellMaterialSelections", 10)) {
            for (var cell : model.cells()) {
                if (cell.display() == null) continue;
                displays.put(cell.position(), cell.display());
                var choice = base.cellOptions().get(cell.position());
                if (choice != null && choice.display().equals(cell.display())) local.put(cell.position(), choice);
            }
        }
        for (var line : model.bom()) {
            var display = line.display();
            if (display == null) continue;
            int selected = BuilderState.selectedOption(tag, display);
            if (selected >= 0) {
                global.put(display, selected);
                local.values().removeIf(choice -> choice.display().key().equals(display.key()));
            }
        }
        local.putAll(BuilderState.cellChoices(tag, displays, base.orientation()));
        return new StructurePreviewSettings(base.orientation(), base.sliceCounts(), base.maxOccurrences(), base.maxCellVisits(), global, local);
    }

    private record Pending(Object world, Object connection, EnumHand hand, String identity, ConstructionTarget target,
                           StructurePreviews service, StructurePreviews.Request request, StructurePreviewSettings base, NBTTagCompound binding) {}
    private record MaterialTask(Object world, Object connection, Object screen, int window, int slot, String identity,
                                ConstructionTarget target, BuilderMaterialDefaults defaults, BuilderTaskRequest request) {}
}
