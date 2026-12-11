package com.circulation.prototype_eng.integration.astralsorcery;

import com.circulation.prototype_eng.Tags;
import hellfirepvp.astralsorcery.common.base.TileAccelerationBlacklist;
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
    private static final String INPUT = "starlight_input_hatch";
    private static final String OUTPUT = "starlight_output_hatch";
    private static final List<StarlightHatchBlock<?>> HATCHES = List.of(
        new StarlightHatchBlock<>(INPUT, StarlightHatchTile.Input.class, StarlightHatchTile.Input::new),
        new StarlightHatchBlock<>(OUTPUT, StarlightHatchTile.Output.class, StarlightHatchTile.Output::new)
    );

    private AstralIntegration() {
    }

    public static List<StarlightHatchBlock<?>> hatches() {
        return HATCHES;
    }

    public static void registerBlocks(IForgeRegistry<Block> registry) {
        HATCHES.forEach(registry::register);
        GameRegistry.registerTileEntity(StarlightHatchTile.Input.class, new ResourceLocation(Tags.MOD_ID, INPUT));
        GameRegistry.registerTileEntity(StarlightHatchTile.Output.class, new ResourceLocation(Tags.MOD_ID, OUTPUT));
    }

    public static void registerItems(IForgeRegistry<Item> registry) {
        for (var hatch : HATCHES) {
            var id = Objects.requireNonNull(hatch.getRegistryName());
            registry.register(hatch.createItem().setRegistryName(id));
        }
    }

    public static void registerNetworkProviders() {
        TransmissionClassRegistry.register(StarlightHatchTile.RECEIVER_PROVIDER);
        SourceClassRegistry.register(StarlightHatchTile.SOURCE_PROVIDER);
        TileAccelerationBlacklist.blacklistTileClassAndSubclasses(StarlightHatchTile.Output.class);
    }
}
