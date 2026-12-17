package com.circulation.prototype_eng.network;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import ae2.api.orientation.BlockOrientation;
import net.minecraft.entity.player.EntityPlayerMP;
import com.circulation.prototype_eng.container.ContainerStructureTool;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;

import com.circulation.prototype_eng.api.machine.MachineTypeRegistry;
import com.circulation.prototype_eng.item.BuilderInstrumentItem;
import com.circulation.prototype_eng.localization.StructureToolText;
import com.circulation.prototype_eng.structure.reload.ServerStructureReloads;
import com.circulation.prototype_eng.structure.tool.*;
import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.*;
import java.util.*;

public final class BuilderTaskRequest implements IMessage {
    private int slot, dimension;
    private String identity, orientation, binding, structure;
    private BlockPos position;
    private BuilderDefaults defaults;

    public BuilderTaskRequest() {}
    public BuilderTaskRequest(int slot, String identity, ConstructionTarget target, String orientation, BuilderDefaults defaults) {
        this.slot = slot; this.identity = identity; this.position = target.position(); this.orientation = orientation; this.defaults = defaults;
        dimension = target.world().provider.getDimension(); binding = target.binding().toString(); structure = target.structure().toString();
    }

    public BuilderTaskRequest(int slot, NBTTagCompound tag, String orientation, BuilderDefaults defaults) {
        this.slot = slot; this.identity = BuilderState.identity(tag); this.position = BuilderState.position(tag);
        this.orientation = orientation; this.defaults = defaults;
        dimension = tag.getInteger("BoundDim"); binding = tag.getString("BoundMachineId"); structure = tag.getString("BoundStructureId");
    }

    public BuilderTaskRequest materials(BuilderDefaults defaults) {
        this.defaults = defaults;
        return this;
    }

    @Override public void toBytes(ByteBuf buffer) {
        var data = new PacketBuffer(buffer);
        buffer.writeInt(dimension);
        buffer.writeInt(slot);
        ResearchPayload.writeText(data, identity);
        buffer.writeLong(position.toLong());
        ResearchPayload.writeText(data, binding);
        ResearchPayload.writeText(data, structure);
        ResearchPayload.writeText(data, orientation);
        ResearchPayload.writeText(data, defaults.orientation());
        buffer.writeInt(defaults.slices().size());
        for (var entry : defaults.slices().object2IntEntrySet()) {
            ResearchPayload.writeText(data, entry.getKey());
            buffer.writeInt(entry.getIntValue());
        }
        buffer.writeInt(defaults.materials().size());
        defaults.materials().forEach((key, option) -> { ResearchPayload.writeText(data, key); ResearchPayload.writeText(data, option); });
        buffer.writeInt(defaults.cells().size());
        for (var cell : defaults.cells()) {
            buffer.writeLong(cell.position()); ResearchPayload.writeText(data, cell.material()); ResearchPayload.writeText(data, cell.option());
        }
    }

    @Override public void fromBytes(ByteBuf buffer) {
        var data = new PacketBuffer(buffer);
        dimension = buffer.readInt();
        slot = buffer.readInt(); identity = ResearchPayload.readText(data);
        position = BlockPos.fromLong(buffer.readLong());
        binding = ResearchPayload.readText(data); structure = ResearchPayload.readText(data);
        orientation = ResearchPayload.readText(data);
        var frame = BlockOrientation.valueOf(ResearchPayload.readText(data));
        int count = buffer.readInt();
        if (count < 0 || count > buffer.readableBytes() / 5) throw new IllegalArgumentException("Invalid builder slice count");
        var slices = new it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<String>();
        for (int i = 0; i < count; i++) {
            var path = ResearchPayload.readText(data);
            if (slices.containsKey(path)) throw new IllegalArgumentException("Duplicate builder slice");
            slices.put(path, buffer.readInt());
        }
        count = buffer.readInt();
        if (count < 0 || count > buffer.readableBytes() / 2) throw new IllegalArgumentException("Invalid builder material count");
        var materials = new HashMap<String, String>();
        for (int i = 0; i < count; i++) {
            var key = ResearchPayload.readText(data);
            if (materials.putIfAbsent(key, ResearchPayload.readText(data)) != null) throw new IllegalArgumentException("Duplicate builder material");
        }
        count = buffer.readInt();
        if (count < 0 || count > buffer.readableBytes() / 10) throw new IllegalArgumentException("Invalid builder cell count");
        var cells = new ArrayList<BuilderDefaults.Cell>();
        var positions = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (int i = 0; i < count; i++) {
            long pos = buffer.readLong();
            if (!positions.add(pos)) throw new IllegalArgumentException("Duplicate builder cell");
            cells.add(new BuilderDefaults.Cell(BlockPos.fromLong(pos), ResearchPayload.readText(data), ResearchPayload.readText(data)));
        }
        defaults = new BuilderDefaults(materials, cells, frame, slices);
        if (buffer.isReadable()) throw new IllegalArgumentException("Trailing builder request data");
    }

    void execute(EntityPlayerMP player, int window) {
        boolean quick = window < 0;
        var open = player.openContainer;
        var world = player.getServerWorld();
        if (!player.connection.netManager.isChannelOpen() || quick && orientation.isEmpty() || world.provider.getDimension() != dimension || !player.isEntityAlive() || quick && (open != player.inventoryContainer || slot != 40 && slot != player.inventory.currentItem)
            || !quick && (!(open instanceof ContainerStructureTool container)
                || container.windowId != window || !container.builder() || !container.canInteractWith(player))) return;
        if (slot < 0 || slot >= player.inventory.getSizeInventory()) return;
        var tool = player.inventory.getStackInSlot(slot);
        var tag = tool.getTagCompound();
        if (!(tool.getItem() instanceof BuilderInstrumentItem) || quick && !BuilderState.quickMode(tag) || tag == null
            || !identity.equals(BuilderState.identity(tag))) return;
        if (!quick && ((ContainerStructureTool) open).tool() == tool && StructureBuildTasks.toggleOwnedTask(player, tag)) return;
        if (quick) {
            double reach = player.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue() + 1;
            if (player.getDistanceSq(position) > reach * reach) return;
        }
        if (!quick && (!BuilderState.boundTo(tag, dimension, position, binding, structure)
            || ((ContainerStructureTool) open).tool() != tool)) return;
        var target = ConstructionTarget.resolve(world, position);
        if (target == null || !binding.equals(target.binding().toString()) || !structure.equals(target.structure().toString())) return;
        if (!world.isBlockModifiable(player, position) || !player.canPlayerEdit(position, EnumFacing.UP, tool)) return;
        target.atBoundary(() -> {
            var current = ConstructionTarget.resolve(world, position);
            if (!player.connection.netManager.isChannelOpen() || current == null || !target.current() || player.world != world || !player.isEntityAlive()
                || player.openContainer != open || player.inventory.getStackInSlot(slot) != tool
                || quick && !BuilderState.quickMode(tool.getTagCompound()) || !identity.equals(BuilderState.identity(BuilderState.data(tool)))) return;
            if (!quick && !((ContainerStructureTool) open).canInteractWith(player)) return;
            var catalog = ServerStructureReloads.view(player.getServer(), MachineTypeRegistry.INSTANCE.structureCatalog());
            if (catalog == null || !catalog.entries().containsKey(current.structure())
                || !orientation.isEmpty() && !orientation.equals(current.orientation(catalog).name())) return;
            if (quick && !StructureBuildTasks.taskAt(player, current)) {
                player.sendStatusMessage(StructureToolText.BuilderTaskOwned.text(), true);
                return;
            }
            if (quick) BuilderState.bind(tool, world.provider.getDimension(), position, current.binding().toString(), current.structure().toString());
            player.inventory.markDirty();
            StructureBuildTasks.toggle(player, slot, tool, defaults);
        });
    }

}
