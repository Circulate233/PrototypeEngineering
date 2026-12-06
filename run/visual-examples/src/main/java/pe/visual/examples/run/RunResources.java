package pe.visual.examples.run;

import java.util.Objects;
import net.minecraft.item.ItemStack;
import ae2.api.stacks.AEItemKey;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fluids.FluidStack;
import ae2.api.stacks.AEFluidKey;
import net.minecraftforge.fluids.FluidRegistry;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenResource;
import com.circulation.prototype_eng.integration.crafttweaker.resource.ZenComputingResource;
import crafttweaker.annotations.ZenRegister;
import pe.visual.examples.ExampleResources;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

/**
 * Vanilla registry lookups and shared example resource keys for startup scripts.
 */
@ZenRegister
@ZenClass("mods.pe_run_tests.Resources")
public final class RunResources {
    private RunResources() {
    }

    @ZenMethod
    public static ZenResource fluid(String id, long amount) {
        var fluid = Objects.requireNonNull(FluidRegistry.getFluid(id), "Unknown fluid: " + id);
        var key = Objects.requireNonNull(AEFluidKey.of(new FluidStack(fluid, 1)));
        return new ZenResource(key, amount);
    }

    @ZenMethod
    public static ZenResource item(String id, long amount) {
        var item = Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(
            new ResourceLocation(id)), "Unknown item: " + id);
        var key = Objects.requireNonNull(AEItemKey.of(new ItemStack(item)));
        return new ZenResource(key, amount);
    }

    @ZenMethod
    public static ZenComputingResource compute() {
        return new ZenComputingResource(ExampleResources.COMPUTE);
    }

    @ZenMethod
    public static ZenComputingResource qubit() {
        return new ZenComputingResource(ExampleResources.QUBIT);
    }

    @ZenMethod
    public static ZenComputingResource netCompute() {
        return new ZenComputingResource(ExampleResources.NET_COMPUTE);
    }

    @ZenMethod
    public static ZenComputingResource cooling() {
        return new ZenComputingResource(ExampleResources.COOLING);
    }

    @ZenMethod
    public static ZenComputingResource memory() {
        return new ZenComputingResource(ExampleResources.MEMORY);
    }

    @ZenMethod
    public static ZenComputingResource bandwidth() {
        return new ZenComputingResource(ExampleResources.BANDWIDTH);
    }

    @ZenMethod
    public static ZenComputingResource storage() {
        return new ZenComputingResource(ExampleResources.STORAGE);
    }

    @ZenMethod
    public static ZenComputingResource signal() {
        return new ZenComputingResource(ExampleResources.SIGNAL);
    }
}
