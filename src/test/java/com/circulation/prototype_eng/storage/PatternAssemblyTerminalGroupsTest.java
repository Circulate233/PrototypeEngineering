package com.circulation.prototype_eng.storage;

import ae2.api.implementations.blockentities.PatternContainerGroup;
import ae2.api.stacks.AEItemKey;
import ae2.api.util.AEColor;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineIdentity;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycle;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleEvent;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleHost;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleRegistry;
import com.circulation.prototype_eng.localization.MEAssemblyText;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PatternAssemblyTerminalGroupsTest {
    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    private static MachineType type(String path) {
        var id = new ResourceLocation("test", path);
        return MachineType.builder(id, () -> "test.machine." + path, id)
            .controllerName("test.controller." + path).build();
    }

    private static MachineInstance machine(MachineType type, @Nullable ResourceLocation blockId, int x) {
        var machine = type.createInstance();
        new MachineLifecycle(machine, new Host(new MachineIdentity(type.id(), 0, new BlockPos(x, 0, 0)), blockId),
            new MachineLifecycleRegistry());
        return machine;
    }

    private static String translationKey(PatternContainerGroup group) {
        return assertInstanceOf(TextComponentTranslation.class, group.name()).getKey();
    }

    @Test
    void groupsFollowBoundControllerTypesAndRecoverAfterUnbindingOrClearingCustomName() {
        var assemblyIcon = Objects.requireNonNull(AEItemKey.of(Items.STICK));
        var first = type("first");
        var second = type("second");
        var firstController = new ResourceLocation("minecraft", "stone");
        var firstMachine = machine(first, firstController, 1);
        var duplicateMachine = machine(first, firstController, 2);
        var secondMachine = machine(second, new ResourceLocation("minecraft", "furnace"), 3);
        var unbound = PatternAssemblyTerminalGroups.resolve(assemblyIcon, null, List.of());
        assertEquals(assemblyIcon, unbound.icon());
        assertEquals(MEAssemblyText.PatternAssembly.getTranslationKey(), translationKey(unbound));

        var single = PatternAssemblyTerminalGroups.resolve(assemblyIcon, null, List.of(firstMachine));
        assertEquals(AEItemKey.of(new ItemStack(Blocks.STONE)), single.icon());
        assertEquals(first.controllerName().getTranslationKey(), translationKey(single));
        assertTrue(single.tooltip().isEmpty());
        assertEquals(single, PatternAssemblyTerminalGroups.resolve(assemblyIcon, null, List.of(duplicateMachine, firstMachine)));

        var shared = PatternAssemblyTerminalGroups.resolve(assemblyIcon, null, List.of(secondMachine, duplicateMachine, firstMachine));
        assertEquals(assemblyIcon, shared.icon());
        assertEquals(3, shared.tooltip().size());
        assertEquals(first.controllerName().getTranslationKey(), assertInstanceOf(TextComponentTranslation.class, shared.tooltip().get(1)).getKey());
        assertEquals(second.controllerName().getTranslationKey(), assertInstanceOf(TextComponentTranslation.class, shared.tooltip().get(2)).getKey());
        assertEquals(shared, PatternAssemblyTerminalGroups.resolve(assemblyIcon, null, List.of(firstMachine, secondMachine)));

        var custom = PatternAssemblyTerminalGroups.resolve(assemblyIcon, "Custom assembly", List.of(firstMachine, secondMachine));
        assertEquals(assemblyIcon, custom.icon());
        assertEquals("Custom assembly", assertInstanceOf(TextComponentString.class, custom.name()).getText());
        assertTrue(custom.tooltip().isEmpty());
        assertEquals(custom, PatternAssemblyTerminalGroups.resolve(assemblyIcon, "Custom assembly", List.of()));
        assertEquals(single, PatternAssemblyTerminalGroups.resolve(assemblyIcon, null, List.of(duplicateMachine)));
        assertEquals(unbound, PatternAssemblyTerminalGroups.resolve(assemblyIcon, null, List.of()));
    }

    @Test
    void mirrorAndDirectPortShareOneBindingUntilTheLastConnectionIsRemoved() {
        var type = type("shared");
        var controller = machine(type, Blocks.STONE.getRegistryName(), 1);
        var lifecycle = Objects.requireNonNull(controller.lifecycle());
        var assembly = new MEPatternAssemblyStorage(2, () -> AEColor.TRANSPARENT, () -> {});
        var mirror = new MEPatternMirrorHatch(assembly);
        var icon = Objects.requireNonNull(AEItemKey.of(Items.STICK));
        var group = new PatternContainerGroup[1];
        assembly.onControllersChanged(() -> group[0] = PatternAssemblyTerminalGroups.resolve(icon, null, assembly.controllers()));
        lifecycle.load(MachineLifecycleEvent.LoadBoundary.FRESH);
        lifecycle.form(new MachineHatches(List.of(assembly, mirror), List.of(), List.of()));
        assertEquals(type.controllerName().getTranslationKey(), translationKey(group[0]));
        lifecycle.form(new MachineHatches(List.of(mirror), List.of(), List.of()));
        assertEquals(type.controllerName().getTranslationKey(), translationKey(group[0]));
        var before = controller.recipeScanRevision();
        assertTrue(assembly.setMode(MEPatternAssemblyBlockEntity.Mode.PATTERN_ISOLATION));
        assertTrue(controller.recipeScanRevision() > before);
        lifecycle.invalidateStructure();
        assertEquals(MEAssemblyText.PatternAssembly.getTranslationKey(), translationKey(group[0]));
        long unbound = controller.recipeScanRevision();
        assembly.requestRecipeScan();
        assertEquals(unbound, controller.recipeScanRevision());
    }

    @Test
    void nonBlockHostUsesAssemblyIconAndKeepsItsControllerTranslation() {
        var assemblyIcon = Objects.requireNonNull(AEItemKey.of(Items.STICK));
        var type = type("external");
        var group = PatternAssemblyTerminalGroups.resolve(assemblyIcon, null, List.of(machine(type, null, 1)));
        assertEquals(assemblyIcon, group.icon());
        assertEquals(type.controllerName().getTranslationKey(), translationKey(group));
    }

    private record Host(MachineIdentity identity, @Nullable ResourceLocation controllerBlockId) implements MachineLifecycleHost {
        @Override
        public World world() {
            throw new AssertionError("Resolving a group must not read the world");
        }

        @Override
        public void requireServerThread() {
        }
    }
}
