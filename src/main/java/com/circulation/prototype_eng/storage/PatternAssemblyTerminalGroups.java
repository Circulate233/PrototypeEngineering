package com.circulation.prototype_eng.storage;

import ae2.api.implementations.blockentities.PatternContainerGroup;
import ae2.api.stacks.AEItemKey;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.localization.MEAssemblyText;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentString;
import org.jetbrains.annotations.Nullable;

import java.util.List;

final class PatternAssemblyTerminalGroups {
    private PatternAssemblyTerminalGroups() {
    }

    static PatternContainerGroup resolve(AEItemKey assemblyIcon, @Nullable String customName, Iterable<MachineInstance> controllers) {
        if (customName != null) return new PatternContainerGroup(assemblyIcon, new TextComponentString(customName), List.of());

        var groupsByType = new Object2ObjectOpenHashMap<ResourceLocation, PatternContainerGroup>();
        for (var machine : controllers) {
            var type = machine.type();
            if (type == null || groupsByType.containsKey(type.id())) continue;
            var lifecycle = machine.lifecycle();
            var blockId = lifecycle == null ? null : lifecycle.host().controllerBlockId();
            var icon = controllerIcon(blockId, assemblyIcon);
            groupsByType.put(type.id(), new PatternContainerGroup(icon, type.controllerName().text(), List.of()));
        }
        if (groupsByType.isEmpty()) return new PatternContainerGroup(assemblyIcon, MEAssemblyText.PatternAssembly.text(), List.of());

        var types = new ObjectArrayList<>(groupsByType.keySet());
        types.sort(ResourceLocation::compareTo);
        // AE uses set iteration order for the merged tooltip.
        var groups = new ObjectLinkedOpenHashSet<PatternContainerGroup>(types.size());
        Object[] entries = types.elements();
        for (int index = 0, size = types.size(); index < size; index++) groups.add(groupsByType.get(entries[index]));
        return PatternContainerGroup.merge(groups, assemblyIcon);
    }

    private static AEItemKey controllerIcon(@Nullable ResourceLocation blockId, AEItemKey assemblyIcon) {
        if (blockId == null) return assemblyIcon;
        if (Block.REGISTRY.containsKey(blockId)) {
            var icon = AEItemKey.of(new ItemStack(Block.REGISTRY.getObject(blockId)));
            if (icon != null) return icon;
        }
        PrototypeEngineering.LOGGER.warn("No item icon for pattern assembly controller {}", blockId);
        return assemblyIcon;
    }
}
