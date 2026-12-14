package com.circulation.prototype_eng.integration.recipeimport.astralsorcery;

import ae2.api.stacks.AEItemKey;
import com.circulation.prototype_eng.api.recipe.importing.astralsorcery.AltarRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.astralsorcery.InfusionRecipePool;
import hellfirepvp.astralsorcery.common.crafting.altar.AbstractAltarRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.AltarRecipeRegistry;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.DiscoveryRecipe;
import hellfirepvp.astralsorcery.common.crafting.helper.ShapedRecipe;
import hellfirepvp.astralsorcery.common.crafting.helper.ShapedRecipeSlot;
import hellfirepvp.astralsorcery.common.crafting.infusion.InfusionRecipeRegistry;
import hellfirepvp.astralsorcery.common.crafting.infusion.recipes.BasicInfusionRecipe;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.tile.TileAltar;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fml.common.DummyModContainer;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.LoadController;
import net.minecraftforge.fml.common.ModMetadata;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class AstralDetailedImportsTest {
    @Test
    void detailedPoolsImportWithoutClientRenderMethodsAndGiveCallbacksIndependentPreviews() throws ReflectiveOperationException {
        Bootstrap.register();
        var shape = ShapedRecipe.Builder.newShapedRecipe("astral_test:server_altar", new ItemStack(Items.GOLD_INGOT, 2))
            .addPart(Items.COAL, ShapedRecipeSlot.CENTER).unregisteredAccessibleShapedRecipe();
        var altar = new DiscoveryRecipe(shape) {
            @Override
            public @NotNull ItemStack getOutputForRender() {
                throw new NoSuchMethodError("Client-only altar rendering must not be used by recipe imports");
            }
        };
        var infusion = new BasicInfusionRecipe(new ItemStack(Items.DIAMOND, 3), new ItemStack(Items.COAL)) {
            @Override
            public @NotNull ItemStack getOutputForMatching() {
                return output;
            }

            @Override
            public @NotNull ItemStack getOutputForRender() {
                throw new NoSuchMethodError("Client-only infusion rendering must not be used by recipe imports");
            }
        };
        var loadedMods = Loader.class.getDeclaredField("namedMods");
        loadedMods.setAccessible(true);
        var previousMods = loadedMods.get(Loader.instance());
        var controller = Loader.class.getDeclaredField("modController");
        controller.setAccessible(true);
        var previousController = controller.get(Loader.instance());
        var previousAltars = AltarRecipeRegistry.recipes;
        var previousScriptAltars = AltarRecipeRegistry.mtRecipes;
        var previousInfusions = InfusionRecipeRegistry.recipes;
        var previousScriptInfusions = InfusionRecipeRegistry.mtRecipes;
        var previousFluid = BlocksAS.fluidLiquidStarlight;
        var metadata = new ModMetadata();
        metadata.modId = "astralsorcery";
        try {
            controller.set(Loader.instance(), new LoadController(Loader.instance()));
            loadedMods.set(Loader.instance(), Map.of(metadata.modId, new DummyModContainer(metadata)));
            AltarRecipeRegistry.recipes = altarRecipes(altar);
            AltarRecipeRegistry.mtRecipes = altarRecipes(null);
            InfusionRecipeRegistry.recipes = List.of(infusion);
            InfusionRecipeRegistry.mtRecipes = List.of();
            BlocksAS.fluidLiquidStarlight = FluidRegistry.WATER;
            var calls = new AtomicInteger();
            var altarPool = AltarRecipePool.withDetails(new ResourceLocation("astral_test", "server_altar"), "test.altar",
                (recipe, source, tier, starlight, nighttime, focus, upgrade, preview, adapter) -> {
                    assertEquals(AEItemKey.of(altar.getOutputForMatching()), AEItemKey.of(preview));
                    assertEquals(altar.getOutputForMatching().getCount(), preview.getCount());
                    assertFalse(adapter);
                    preview.setCount(0);
                    calls.incrementAndGet();
                    return true;
                });
            var infusionPool = InfusionRecipePool.withDetails(new ResourceLocation("astral_test", "server_infusion"), "test.infusion",
                (recipe, source, pools, chance, multiple, chalice, preview, adapter) -> {
                    assertEquals(AEItemKey.of(infusion.getOutputForMatching()), AEItemKey.of(preview));
                    assertEquals(infusion.getOutputForMatching().getCount(), preview.getCount());
                    assertFalse(adapter);
                    preview.setCount(0);
                    calls.incrementAndGet();
                    return true;
                });
            assertEquals(1, altarPool.recipes().size());
            assertEquals(1, infusionPool.recipes().size());
            assertEquals(2, calls.get());
            assertFalse(altar.getOutputForMatching().isEmpty());
            assertFalse(infusion.getOutputForMatching().isEmpty());
        } finally {
            controller.set(Loader.instance(), previousController);
            loadedMods.set(Loader.instance(), previousMods);
            AltarRecipeRegistry.recipes = previousAltars;
            AltarRecipeRegistry.mtRecipes = previousScriptAltars;
            InfusionRecipeRegistry.recipes = previousInfusions;
            InfusionRecipeRegistry.mtRecipes = previousScriptInfusions;
            BlocksAS.fluidLiquidStarlight = previousFluid;
        }
    }

    private static Map<TileAltar.AltarLevel, List<AbstractAltarRecipe>> altarRecipes(AbstractAltarRecipe recipe) {
        var result = new EnumMap<TileAltar.AltarLevel, List<AbstractAltarRecipe>>(TileAltar.AltarLevel.class);
        for (var level : TileAltar.AltarLevel.values()) {
            result.put(level, recipe != null && recipe.getNeededLevel() == level ? List.of(recipe) : List.of());
        }
        return result;
    }
}
