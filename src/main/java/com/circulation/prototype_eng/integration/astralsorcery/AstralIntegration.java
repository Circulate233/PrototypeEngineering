package com.circulation.prototype_eng.integration.astralsorcery;

import com.circulation.prototype_eng.Tags;
import hellfirepvp.astralsorcery.common.starlight.transmission.registry.SourceClassRegistry;
import hellfirepvp.astralsorcery.common.starlight.transmission.registry.TransmissionClassRegistry;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.registries.IForgeRegistry;

import java.util.List;
import java.util.Objects;

public final class AstralIntegration {
    private static final List<StarlightHatchBlock> HATCHES = List.of(new StarlightHatchBlock(false), new StarlightHatchBlock(true));

    private AstralIntegration() {}

    public static List<StarlightHatchBlock> hatches() { return HATCHES; }

    public static void registerBlocks(IForgeRegistry<Block> registry) {
        HATCHES.forEach(registry::register);
        GameRegistry.registerTileEntity(StarlightHatchBlock.Input.class, new ResourceLocation(Tags.MOD_ID, "starlight_input_hatch"));
        GameRegistry.registerTileEntity(StarlightHatchBlock.Output.class, new ResourceLocation(Tags.MOD_ID, "starlight_output_hatch"));
    }

    public static void registerItems(IForgeRegistry<Item> registry) {
        for (var hatch : HATCHES) {
            var id = Objects.requireNonNull(hatch.getRegistryName());
            registry.register(new StarlightHatchItem(hatch).setRegistryName(id));
        }
    }

    public static void registerNetworkProviders() {
        TransmissionClassRegistry.register(StarlightHatchBlock.RECEIVER_PROVIDER);
        SourceClassRegistry.register(StarlightHatchBlock.SOURCE_PROVIDER);
    }
}
