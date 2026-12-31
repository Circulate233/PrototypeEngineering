package com.circulation.prototype_eng.integration.recipeimport.astralsorcery;

import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.machine.MultithreadController;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.AstralRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import hellfirepvp.astralsorcery.common.base.LightOreTransmutations;
import hellfirepvp.astralsorcery.common.base.WellLiquefaction;
import hellfirepvp.astralsorcery.common.block.network.BlockCollectorCrystalBase.CollectorCrystalType;
import hellfirepvp.astralsorcery.common.constellation.ConstellationBase;
import hellfirepvp.astralsorcery.common.constellation.ConstellationRegistry;
import hellfirepvp.astralsorcery.common.crafting.ItemHandle;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.CapeAttunementRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.CrystalToolRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.DiscoveryRecipe;
import hellfirepvp.astralsorcery.common.crafting.grindstone.GrindstoneRecipe;
import hellfirepvp.astralsorcery.common.crafting.helper.ShapeMap;
import hellfirepvp.astralsorcery.common.crafting.helper.ShapedRecipe;
import hellfirepvp.astralsorcery.common.crafting.helper.ShapedRecipeSlot;
import hellfirepvp.astralsorcery.common.crafting.infusion.recipes.InfusionRecipeChargeTool;
import hellfirepvp.astralsorcery.common.item.block.ItemCollectorCrystal;
import hellfirepvp.astralsorcery.common.item.crystal.CrystalProperties;
import hellfirepvp.astralsorcery.common.item.crystal.ItemTunedRockCrystal;
import hellfirepvp.astralsorcery.common.item.crystal.ToolCrystalProperties;
import hellfirepvp.astralsorcery.common.item.crystal.base.ItemTunedCrystalBase;
import hellfirepvp.astralsorcery.common.item.tool.ChargedCrystalToolBase;
import hellfirepvp.astralsorcery.common.item.tool.ItemChargedCrystalPickaxe;
import hellfirepvp.astralsorcery.common.item.tool.ItemCrystalPickaxe;
import hellfirepvp.astralsorcery.common.item.tool.ItemCrystalSword;
import hellfirepvp.astralsorcery.common.item.tool.ItemCrystalToolBase;
import hellfirepvp.astralsorcery.common.item.wearable.ItemCape;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.registry.RegistryItems;
import hellfirepvp.astralsorcery.common.tile.TileAltar;
import hellfirepvp.astralsorcery.common.tile.TileStarlightInfuser;
import hellfirepvp.astralsorcery.common.util.nbt.NBTHelper;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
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
    void workerChargingMatchesTheInfuserForOrdinaryAndPreviouslyChargedTools() {
        var previous = RegistryItems.crystalToolMaterial;
        try {
            RegistryItems.crystalToolMaterial = Item.ToolMaterial.DIAMOND;
            assertNativeCharging();
        } finally {
            RegistryItems.crystalToolMaterial = previous;
        }
    }

    private static void assertNativeCharging() {
        var inert = new ItemCrystalPickaxe();
        var charged = new ItemChargedCrystalPickaxe() {
            @Override public @NotNull Item getInertVariant() { return inert; }
        };
        var source = new InfusionRecipeChargeTool(charged);
        var infuser = new TileStarlightInfuser();
        var preview = source.getOutputForMatching();
        var original = preview.copy();
        var properties = new ToolCrystalProperties(350, 60, 45, 5, 800);
        var pickaxe = new ItemStack(inert);
        var sword = new ItemStack(new ItemCrystalSword());
        var recharged = new ItemStack(charged);
        ItemCrystalToolBase.setToolProperties(pickaxe, properties);
        ItemCrystalSword.setToolProperties(sword, properties);
        ChargedCrystalToolBase.applyToolProperties(recharged, properties);
        NBTHelper.getPersistentData(recharged).setInteger("chCount", 77);
        for (var input : List.of(pickaxe, sword, recharged)) {
            input.setStackDisplayName("custom crystal tool");
            infuser.setStack(input.copy());
            var expected = source.getOutput(infuser);
            var result = CompletableFuture.supplyAsync(() -> AstralSources.chargeTool(preview, input.copy())).join();
            assertTrue(ItemStack.areItemStacksEqual(expected, result));
        }
        assertTrue(ItemStack.areItemStacksEqual(original, preview));
    }

    @Test
    void lensesTransferCrystalPropertiesAndOnlyBasicLensesScaleWithSize() {
        var small = new CrystalProperties(50, 25, 30, 0, 0);
        var large = new CrystalProperties(240, 60, 75, 0, 0);
        var smallCrystal = new ItemStack(Items.DIAMOND);
        var largeCrystal = new ItemStack(Items.DIAMOND);
        CrystalProperties.applyCrystalProperties(smallCrystal, small);
        CrystalProperties.applyCrystalProperties(largeCrystal, large);

        var smallLens = AstralSources.lensOutput(new ItemStack(Items.GLASS_BOTTLE), smallCrystal, true);
        var largeLens = AstralSources.lensOutput(new ItemStack(Items.GLASS_BOTTLE), largeCrystal, true);
        var prism = AstralSources.lensOutput(new ItemStack(Items.GLASS_BOTTLE), largeCrystal, false);

        assertEquals(small, CrystalProperties.getCrystalProperties(smallLens));
        assertEquals(large, CrystalProperties.getCrystalProperties(largeLens));
        assertEquals(large, CrystalProperties.getCrystalProperties(prism));
        assertEquals(smallLens.getCount(), prism.getCount());
        assertTrue(largeLens.getCount() > prism.getCount());
    }

    @Test
    void capeUsesTheNativeProductConstellationAndPreservesTheConsumedCape() throws ReflectiveOperationException {
        var constellation = new ConstellationBase.Weak("pe_test_cape");
        var weak = constellationList("weakConstellations");
        var all = constellationList("generalConstellationList");
        var previousMaterial = RegistryItems.imbuedLeatherMaterial;
        var previousCape = ItemsAS.armorImbuedCape;
        ConstellationRegistry.registerConstellation(constellation);
        try {
            RegistryItems.imbuedLeatherMaterial = ItemArmor.ArmorMaterial.LEATHER;
            var cape = new ItemCape();
            ItemsAS.armorImbuedCape = cape;
            var shape = ShapedRecipe.Builder.newShapedRecipe("astral_test:cape", cape)
                .addPart(cape, ShapedRecipeSlot.CENTER).unregisteredAccessibleShapedRecipe();
            var source = new CapeAttunementRecipe(constellation, shape);
            source.setRequiredConstellation(new ConstellationBase.Weak("pe_test_sky"));
            var recipe = AstralSources.altarRecipe(ID, source, false).build();
            var input = new ItemStack(cape).setStackDisplayName("Moonlight");
            var outputs = new ArrayList<>(List.of(new GenericStack(item(source.getOutputForMatching()), 1)));
            var process = new RecipeProcess(new MultithreadController(), recipe, 1);
            CompletableFuture.runAsync(() -> recipe.resultEvents().getFirst().prepare(process,
                List.of(new GenericStack(item(input), 1)), outputs)).join();
            var product = assertInstanceOf(AEItemKey.class, outputs.getFirst().what()).toStack(1);
            assertEquals(input.getDisplayName(), product.getDisplayName());
            assertSame(constellation, ItemCape.getAttunedConstellation(product));
        } finally {
            ItemsAS.armorImbuedCape = previousCape;
            RegistryItems.imbuedLeatherMaterial = previousMaterial;
            weak.remove(constellation);
            all.remove(constellation);
        }
    }

    @Test
    void collectorCrystalRequiresTuningAndCopiesTheConsumedCrystalsData() throws ReflectiveOperationException {
        var constellation = new ConstellationBase.Weak("pe_test_collector");
        var trait = new ConstellationBase.Minor("pe_test_collector_trait");
        var weak = constellationList("weakConstellations");
        var minor = constellationList("minorConstellations");
        var all = constellationList("generalConstellationList");
        ConstellationRegistry.registerConstellation(constellation);
        ConstellationRegistry.registerConstellation(trait);
        try {
            var crystal = new ItemStack(new ItemTunedRockCrystal());
            var properties = CrystalProperties.getMaxRockProperties();
            CrystalProperties.applyCrystalProperties(crystal, properties);
            var template = new ItemStack(Items.QUARTZ);
            var type = CollectorCrystalType.CELESTIAL_CRYSTAL;
            assertTrue(AstralSources.collectorOutput(template.copy(), crystal, type).isEmpty());

            ItemTunedCrystalBase.applyMainConstellation(crystal, constellation);
            ItemTunedCrystalBase.applyTrait(crystal, trait);
            var result = AstralSources.collectorOutput(template.copy(), crystal, type);
            assertSame(template.getItem(), result.getItem());
            assertSame(constellation, ItemCollectorCrystal.getConstellation(result));
            assertSame(trait, ItemCollectorCrystal.getTrait(result));
            assertSame(type, ItemCollectorCrystal.getType(result));
            assertEquals(properties, CrystalProperties.getCrystalProperties(result));
        } finally {
            weak.remove(constellation);
            minor.remove(trait);
            all.remove(constellation);
            all.remove(trait);
        }
    }

    private static List<?> constellationList(String name) throws ReflectiveOperationException {
        var field = ConstellationRegistry.class.getDeclaredField(name);
        field.setAccessible(true);
        return (List<?>) field.get(null);
    }

    @Test
    void lightwellUsesTheEffectiveNativeEntryAndRetainsItsMatcherAfterAnotherImport() {
        var catalyst = new ItemStack(Items.COAL, 1, 1);
        var scriptedCatalyst = catalyst.copy();
        var scripted = new WellLiquefaction.LiquefactionEntry(scriptedCatalyst, FluidRegistry.LAVA, 4F, 0, Color.WHITE);
        WellLiquefaction.registerLiquefaction(catalyst, FluidRegistry.WATER, 2F, 0, Color.WHITE);
        WellLiquefaction.mtLiquefactions.put(scriptedCatalyst, scripted);
        try {
            var entry = Objects.requireNonNull(WellLiquefaction.getLiquefactionEntry(catalyst));
            var firstSources = AstralSources.lightwellSources();
            assertTrue(firstSources.contains(entry));
            assertFalse(firstSources.contains(scripted));
            var oldRecipe = AstralSources.lightwellRecipe(ID, entry).build();

            assertSame(entry, WellLiquefaction.tryRemoveLiquefaction(catalyst, FluidRegistry.WATER));
            assertSame(scripted, WellLiquefaction.getLiquefactionEntry(catalyst));
            var nextSources = AstralSources.lightwellSources();
            assertFalse(nextSources.contains(entry));
            assertTrue(nextSources.contains(scripted));
            var newRecipe = AstralSources.lightwellRecipe(ID, scripted).build();

            var tagged = new ItemStack(Items.COAL, 8, 1);
            tagged.setStackDisplayName("lightwell catalyst");
            var input = item(tagged);
            CompletableFuture.runAsync(() -> {
                assertLightwellResult(oldRecipe, entry, input);
                assertLightwellResult(newRecipe, scripted, input);
            }).join();
        } finally {
            WellLiquefaction.mtLiquefactions.remove(scriptedCatalyst);
            WellLiquefaction.tryRemoveLiquefaction(catalyst, FluidRegistry.WATER);
        }
    }

    private static void assertLightwellResult(MachineRecipe recipe, WellLiquefaction.LiquefactionEntry source, AEItemKey input) {
        var materials = assertInstanceOf(ResourceRequirement.class,
            recipe.requirements().get(RecipeRequirements.RESOURCES).getFirst().payload());
        var matcher = materials.dynamicInputs().getFirst().matcher();
        assertTrue(matcher.matches(input, null));
        assertFalse(matcher.matches(item(new ItemStack(Items.COAL, 1, 0)), null));
        assertFalse(matcher.matches(item(new ItemStack(Items.COAL, 1, OreDictionary.WILDCARD_VALUE)), null));
        assertFalse(matcher.matches(item(new ItemStack(Blocks.ICE, 1, 1)), null));
        var outputs = new ArrayList<>(materials.outputs());
        recipe.resultEvents().getFirst().prepare(new RecipeProcess(new MultithreadController(), recipe, 1),
            List.of(new GenericStack(input, 1)), outputs);
        var fluid = Objects.requireNonNull(AEFluidKey.of(new FluidStack(source.producing, 1)));
        assertEquals(List.of(new GenericStack(fluid, (long) source.productionMultiplier)), outputs);
    }
}
