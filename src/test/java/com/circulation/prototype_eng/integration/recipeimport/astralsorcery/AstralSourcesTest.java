package com.circulation.prototype_eng.integration.recipeimport.astralsorcery;

import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.machine.MultithreadController;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.AstralRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import hellfirepvp.astralsorcery.common.base.LightOreTransmutations;
import hellfirepvp.astralsorcery.common.base.WellLiquefaction;
import hellfirepvp.astralsorcery.common.crafting.ItemHandle;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.CrystalToolRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.DiscoveryRecipe;
import hellfirepvp.astralsorcery.common.crafting.grindstone.GrindstoneRecipe;
import hellfirepvp.astralsorcery.common.crafting.helper.ShapeMap;
import hellfirepvp.astralsorcery.common.crafting.helper.ShapedRecipe;
import hellfirepvp.astralsorcery.common.crafting.helper.ShapedRecipeSlot;
import hellfirepvp.astralsorcery.common.item.crystal.CrystalProperties;
import hellfirepvp.astralsorcery.common.tile.TileAltar;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidRegistry;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AstralSourcesTest {
    private static final ResourceLocation ID = new ResourceLocation("astral_test", "recipe");

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    private static AEItemKey item(ItemStack stack) {
        return Objects.requireNonNull(AEItemKey.of(stack));
    }

    @Test
    void transmutationUsesNativeBlockMetadataAndIndependentStarlight() {
        var source = new LightOreTransmutations.Transmutation(Blocks.STONE.getStateFromMeta(1), Blocks.IRON_ORE.getDefaultState(), 3.5);
        var recipe = AstralSources.transmutationRecipe(ID, source);
        var materials = recipe.resources(new ResourceLocation("astral_test", "recipe/resources/0"));
        var matcher = materials.dynamicInputs().getFirst().matcher();
        assertTrue(matcher.matches(item(new ItemStack(Blocks.STONE, 1, 1)), null));
        assertFalse(matcher.matches(item(new ItemStack(Blocks.STONE, 1, 0)), null));
        assertEquals(item(new ItemStack(Blocks.IRON_ORE)), materials.outputs().getFirst().what());
        var light = recipe.requirements().stream().filter(r -> r.type() == AstralRequirements.STARLIGHT).findFirst().orElseThrow();
        assertEquals(700, assertInstanceOf(AstralRequirements.Starlight.class, light.payload()).input());
    }

    @Test
    void grindstoneExecutesNativeOutcomeForActualInput() {
        var input = item(new ItemStack(Items.COAL));
        var result = item(new ItemStack(Items.GOLD_NUGGET, 3));
        var source = new GrindstoneRecipe(new ItemStack(Items.COAL), new ItemStack(Items.GOLD_NUGGET, 3), 1, 1);
        var draft = AstralSources.grindstoneRecipe(ID, source);
        var recipe = draft.build();
        var process = new RecipeProcess(new MultithreadController(), recipe, 1);
        var outputs = new ArrayList<>(List.of(new GenericStack(result, 3)));
        recipe.resultEvents().getFirst().prepare(process, List.of(new GenericStack(input, 1)), outputs);
        assertEquals(List.of(new GenericStack(result, 6)), outputs);
    }

    @Test
    void worldDependentAltarSourceCanBeAdaptedWithoutGivingOutItsDisplayProduct() {
        var shape = ShapedRecipe.Builder.newShapedRecipe("astral_test:world_output", Items.IRON_INGOT)
            .addPart(Items.COAL, ShapedRecipeSlot.CENTER).unregisteredAccessibleShapedRecipe();
        var source = new DiscoveryRecipe(shape) {
            @Override
            public @NotNull ItemStack getOutput(ShapeMap inputs, TileAltar altar) {
                throw new AssertionError("This output must be supplied by the detailed import callback");
            }
        };
        assertThrows(IllegalArgumentException.class, () -> AstralSources.altarRecipe(ID, source, false));
        var draft = AstralSources.altarRecipe(ID, source, true);
        var resourceId = new ResourceLocation("astral_test", "recipe/resources/0");
        assertTrue(draft.resources(resourceId).outputs().isEmpty());
        assertTrue(draft.resources(resourceId).dynamicInputs().getFirst().matcher().matches(item(new ItemStack(Items.COAL)), null));
        var replacement = new GenericStack(item(new ItemStack(Items.GOLD_INGOT)), 1);
        draft.addOutput(resourceId, replacement);
        assertEquals(List.of(replacement), draft.resources(resourceId).outputs());
    }

    @Test
    void crystalToolUsesPropertiesFromTheActuallyConsumedSlot() {
        var output = new ItemStack(Items.IRON_PICKAXE);
        var shape = ShapedRecipe.Builder.newShapedRecipe("astral_test:crystal_tool", output)
            .addPart(Items.DIAMOND, ShapedRecipeSlot.CENTER).addPart(Items.STICK, ShapedRecipeSlot.LOWER_CENTER)
            .unregisteredAccessibleShapedRecipe();
        var source = new CrystalToolRecipe(shape, ShapedRecipeSlot.CENTER);
        var draft = AstralSources.altarRecipe(ID, source, false);
        var recipe = draft.build();
        var input = new ItemStack(Items.DIAMOND);
        CrystalProperties.applyCrystalProperties(input, CrystalProperties.getMaxRockProperties());
        var realShape = new ShapeMap();
        realShape.put(ShapedRecipeSlot.CENTER, new ItemHandle(input));
        var expected = item(source.getOutput(realShape, null));
        assertNotEquals(item(output), expected);
        var result = new ArrayList<>(List.of(new GenericStack(item(output), 1)));
        recipe.resultEvents().getFirst().prepare(new RecipeProcess(new MultithreadController(), recipe, 1),
            List.of(new GenericStack(item(new ItemStack(Items.STICK)), 1), new GenericStack(item(input), 1)), result);
        assertEquals(List.of(new GenericStack(expected, 1)), result);
    }

    @Test
    void lightwellUsesTheNativeCatalystAndConsumesItWhenShatterIsCertain() {
        var catalyst = new ItemStack(Items.SNOWBALL);
        var fluid = FluidRegistry.WATER;
        WellLiquefaction.registerLiquefaction(catalyst, fluid, 2F, 0, Color.WHITE);
        try {
            var entry = Objects.requireNonNull(WellLiquefaction.getLiquefactionEntry(catalyst));
            var draft = AstralSources.lightwellRecipe(ID, entry);
            var materials = assertInstanceOf(ResourceRequirement.class, draft.requirements().stream()
                .filter(requirement -> requirement.type() == RecipeRequirements.RESOURCES).findFirst().orElseThrow().payload());
            var input = item(catalyst);
            assertTrue(materials.dynamicInputs().getFirst().matcher().matches(input, null));
            assertFalse(materials.dynamicInputs().getFirst().matcher().matches(item(new ItemStack(Blocks.ICE)), null));
            assertEquals(1, materials.outputs().size());
            var recipe = draft.build();
            var outputs = new ArrayList<>(materials.outputs());
            recipe.resultEvents().getFirst().prepare(new RecipeProcess(new MultithreadController(), recipe, 1),
                List.of(new GenericStack(input, 1)), outputs);
            assertEquals(List.of(new GenericStack(materials.outputs().getFirst().what(), (long) entry.productionMultiplier)), outputs);
        } finally {
            WellLiquefaction.tryRemoveLiquefaction(catalyst, fluid);
        }
    }
}
