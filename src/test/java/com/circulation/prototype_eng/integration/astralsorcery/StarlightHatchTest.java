package com.circulation.prototype_eng.integration.astralsorcery;

import com.circulation.prototype_eng.api.machine.MultithreadController;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.AstralRequirements;
import com.circulation.prototype_eng.api.structure.StructureComponentProvider;
import com.circulation.prototype_eng.api.structure.StructureComponents;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.registries.IForgeRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StarlightHatchTest {
    @BeforeAll static void bootstrap() { Bootstrap.register(); }

    @Test
    @SuppressWarnings("unchecked")
    void registersItemsForBothNativeStarlightBlocks() {
        var registered = new ObjectArrayList<Item>();
        var registry = (IForgeRegistry<Item>) Proxy.newProxyInstance(IForgeRegistry.class.getClassLoader(),
            new Class<?>[]{IForgeRegistry.class}, (_, method, arguments) -> {
                if (!method.getName().equals("register")) throw new UnsupportedOperationException(method.getName());
                registered.add((Item) arguments[0]);
                return null;
            });

        AstralIntegration.registerItems(registry);

        var hatches = AstralIntegration.hatches();
        assertEquals(hatches.size(), registered.size());
        for (int i = 0; i < hatches.size(); i++) {
            var block = hatches.get(i);
            var item = assertInstanceOf(ItemBlock.class, registered.get(i));
            assertSame(block, item.getBlock());
            assertEquals(block.getRegistryName(), item.getRegistryName());
            assertEquals(block.getTranslationKey(), item.getTranslationKey(new ItemStack(item)));
        }
    }

    @Test
    void tickUsesMultipleInputPortsAndRollsBackWhenOutputIsFull() {
        var first = new StarlightHatchBlock.Input();
        var second = new StarlightHatchBlock.Input();
        var output = new StarlightHatchBlock.Output();
        var left = first.starlightPort();
        var right = second.starlightPort();
        var sink = output.starlightPort();
        left.transfer(10, true);
        right.transfer(30, true);
        sink.transfer(sink.capacity(), true);

        var machine = new MultithreadController();
        machine.components().put(StructureComponents.TYPE, new StructureComponents(List.of(
            binding(machine, left, 1), binding(machine, sink, 2), binding(machine, right, 3))));
        var id = new ResourceLocation("astral_test", "transfer");
        var recipe = new MachineRecipe(id, 2, List.of(AstralRequirements.starlight(id, 0, 20, 7, 0)));
        var process = new RecipeProcess(machine, recipe, 1);
        assertInstanceOf(ProcessResult.Blocked.class, process.tick());
        assertEquals(10, left.amount());
        assertEquals(30, right.amount());
        assertEquals(7, sink.transfer(7, false));
        assertSame(ProcessResult.SUCCESS, process.tick());
        assertEquals(20, left.amount() + right.amount());
        assertEquals(sink.capacity(), sink.amount());
        assertInstanceOf(ProcessResult.Blocked.class, process.tick());
        assertEquals(20, left.amount() + right.amount());
    }

    @Test
    void nativeTileNbtRestoresTheReservoirAndReopensItsStorageOnLoad() {
        var tile = new StarlightHatchBlock.Output();
        var port = tile.starlightPort();
        port.transfer(115, true);
        var saved = new NBTTagCompound();
        tile.writeCustomNBT(saved);
        tile.onChunkUnload();
        assertEquals(0, port.transfer(5, false));
        tile.onLoad();
        assertEquals(115, port.amount());
        var restored = new StarlightHatchBlock.Output();
        restored.readCustomNBT(saved);
        assertEquals(115, restored.starlightPort().amount());
    }

    private static StructureComponents.Binding<StarlightPort> binding(MultithreadController machine, StarlightPort port, int x) {
        var scope = new StructureComponentProvider.Context(machine, new BlockPos(x, 0, 0), 1);
        return new StructureComponents.Binding<>(scope, new StructureComponentProvider.Entry<>(StarlightPort.TYPE, "starlight", port));
    }
}
