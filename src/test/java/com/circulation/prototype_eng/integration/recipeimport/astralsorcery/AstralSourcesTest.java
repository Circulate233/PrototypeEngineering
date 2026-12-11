package com.circulation.prototype_eng.integration.recipeimport.astralsorcery;

import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.machine.MultithreadController;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.AstralRequirements;
import hellfirepvp.astralsorcery.common.base.LightOreTransmutations;
import hellfirepvp.astralsorcery.common.crafting.grindstone.GrindstoneRecipe;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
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
}
