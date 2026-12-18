package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import com.circulation.prototype_eng.api.client.jei.JeiRecipeDisplay;
import com.circulation.prototype_eng.scheduler.planned.PlannedRecipeCoordinator;
import com.circulation.prototype_eng.api.scheduler.planned.PlannedCancellationToken;
import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlots;
import com.circulation.prototype_eng.scheduler.planned.PlannedTaskExecutor;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.scheduler.planned.PlannedDeadline;
import ae2.api.config.Actionable;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.AEKey2LongMap;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.GenericStack;
import ae2.text.CustomTextComponents;
import ae2.text.ICustomTextComponent;
import ae2.text.TextComponents;
import com.circulation.prototype_eng.api.client.jei.ClientRecipeDeclarationRegistrationEvent;
import com.circulation.prototype_eng.api.client.jei.ClientRecipeDeclarations;
import com.circulation.prototype_eng.api.client.jei.RecipeJeiDisplays;
import com.circulation.prototype_eng.api.component.ComponentType;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.attribute.StandardMachineAttributes;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.network.recipe.NetworkRecipeExtensions;
import com.circulation.prototype_eng.api.persistence.ResourceKeyNbt;
import com.circulation.prototype_eng.api.recipe.CompositeRecipePool;
import com.circulation.prototype_eng.api.recipe.DefaultRecipePool;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.RecipeDeclarationKey;
import com.circulation.prototype_eng.api.recipe.RecipeDeclarationRegistrationEvent;
import com.circulation.prototype_eng.api.recipe.RecipeDeclarations;
import com.circulation.prototype_eng.api.recipe.RecipeDefinitionUpdates;
import com.circulation.prototype_eng.api.recipe.RecipeRegistrationEvent;
import com.circulation.prototype_eng.api.recipe.RecipeRegistry;
import com.circulation.prototype_eng.api.recipe.SimpleRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.RecipePoolType;
import com.circulation.prototype_eng.api.recipe.overlay.RecipeOverlayPipeline;
import com.circulation.prototype_eng.api.recipe.overlay.RecipeOverlays;
import com.circulation.prototype_eng.api.recipe.persistence.ProcessComponentCodec;
import com.circulation.prototype_eng.api.recipe.persistence.RecipeProcessCodecs;
import com.circulation.prototype_eng.api.recipe.persistence.RecipeProcessNbt;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.EnergyRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.api.registration.DefinitionRegistrations;
import com.circulation.prototype_eng.api.research.ResearchRegistry;
import com.circulation.prototype_eng.api.storage.ResourceHatch;
import com.circulation.prototype_eng.api.storage.ResourceStorage;
import com.circulation.prototype_eng.energy.EnergyBuffer;
import com.circulation.prototype_eng.integration.crafttweaker.ZenComponentData;
import com.circulation.prototype_eng.integration.crafttweaker.ZenComponentDataType;
import com.circulation.prototype_eng.integration.crafttweaker.ZenControllerContext;
import com.circulation.prototype_eng.integration.crafttweaker.ZenResourceKey;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2.ZenInscriberImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2.ZenInscriberRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2.ZenCrystalAssemblerImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2.ZenCrystalAssemblerRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2.ZenEntropyImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2.ZenEntropyRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery.ZenAltarRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.bloodmagic.ZenAltarImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania.ZenPetalApothecaryImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania.ZenPetalApothecaryRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery.ZenLightwellImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery.ZenLightwellRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery.ZenGrindstoneImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery.ZenGrindstoneRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery.ZenTransmutationImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery.ZenTransmutationRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery.ZenAstralImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ic2.ZenCompressorRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ic2.ZenIc2ImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ic2.ZenMaceratorRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.minecraft.ZenFurnaceImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.minecraft.ZenFurnaceRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.nuclearcraft.ZenAlloyFurnaceRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.nuclearcraft.ZenChemicalReactorRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.nuclearcraft.ZenInfuserRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.nuclearcraft.ZenMelterRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.nuclearcraft.ZenNuclearImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.tconstruct.ZenAlloyRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.tconstruct.ZenMeltingImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.tconstruct.ZenMeltingRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.thaumcraft.ZenInfusionImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.thaumcraft.ZenInfusionRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.thermalexpansion.ZenInsolatorImportCallback;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.thermalexpansion.ZenInsolatorRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.thermalexpansion.ZenInsolatorTreeRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.sync.ZenPacketBuffer;
import com.circulation.prototype_eng.integration.crafttweaker.sync.ZenPacketContext;
import com.circulation.prototype_eng.integration.crafttweaker.sync.ZenPacketHandler;
import com.circulation.prototype_eng.integration.crafttweaker.sync.ZenPacketType;
import com.circulation.prototype_eng.integration.crafttweaker.sync.ZenPacketWriter;
import com.circulation.prototype_eng.integration.crafttweaker.sync.ZenPackets;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenCustomTexts;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenStyle;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenText;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenTextJsonReader;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenTextJsonWriter;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenTextPacketReader;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenTextPacketWriter;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenTextRenderer;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenTextType;
import com.circulation.prototype_eng.integration.jei.DefaultRecipeDisplays;
import com.circulation.prototype_eng.scheduler.TaskScheduler;
import com.circulation.prototype_eng.storage.SlottedResourceBuffer;
import crafttweaker.api.data.IData;
import crafttweaker.api.item.IItemStack;
import crafttweaker.zenscript.expand.ExpandAnyDict;
import crafttweaker.zenscript.expand.ExpandBool;
import crafttweaker.zenscript.expand.ExpandDataStringDict;
import crafttweaker.zenscript.expand.ExpandInt;
import crafttweaker.zenscript.expand.ExpandString;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2LongArrayMap;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import org.junit.jupiter.api.Test;
import stanhebben.zenscript.ZenModule;
import stanhebben.zenscript.ZenParsedFile;
import stanhebben.zenscript.ZenTokener;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenExpansion;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;
import stanhebben.zenscript.annotations.ZenSetter;
import stanhebben.zenscript.impl.GenericCompileEnvironment;
import stanhebben.zenscript.impl.GenericErrorLogger;
import stanhebben.zenscript.impl.GenericRegistry;
import stanhebben.zenscript.symbols.SymbolType;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZenRecipeBridgeTest {
    private static final TestKeyType KEY_TYPE = new TestKeyType();
    private static final AEKey KEY = new TestKey();
    private static final ComponentType<RecipeProcess, int[]> AUXILIARY_DATA = new ComponentType<>(
        new ResourceLocation("auxiliary_bridge", "saved_data"), _ -> new int[1], List.of());

    private static long effectiveEnergy(RecipeProcess process, ZenRequirement target) {
        return RecipeOverlays.getOrCreate(process).resolve(target.energy(), target.value().path(null)).payload().inputPerTick();
    }


    private static Compiled compile(String script, String name, Class<?>... expansions) throws Exception {
        var output = new ByteArrayOutputStream();
        var environment = new GenericCompileEnvironment();
        var registry = new GenericRegistry(environment, new GenericErrorLogger(new PrintStream(output, true, StandardCharsets.UTF_8)));
        var dataType = new ZenComponentDataType();
        registry.getTypes().getTypeMap().put(ZenComponentData.class, dataType);
        dataType.complete(registry.getTypes());
        registry.getRoot().put(dataType.getName(), new SymbolType(dataType), registry.getErrorLogger());
        for (var type : List.of(ZenResource.class, ZenResourceKey.class, ZenResourceMatcher.class, ZenMatcher.class, ZenSelectiveCallback.class,
            ZenSelectiveModifier.class, ZenSelectiveContext.class, ZenOverlayCallback.class, ZenOverlayModifier.class,
            ZenOverlayContext.class, ZenRequirement.class, ZenRecipe.class, ZenRecipePool.class, ZenRecipeBindings.class,
            ZenRecipeUpdates.class, ZenRecipeUpdateTask.class, ZenRecipeUpdateResult.class,
            ZenRecipeUpdateCallback.class, IData.class, Harness.class)) {
            registry.registerNativeClass(type);
        }
        for (var type : List.of(ZenRecipeBuilder.class, ZenRecipeCreateCallback.class, ZenRecipeCheck.class,
            ZenResultCallback.class, ZenInventoryCheck.class, ZenInventoryConsumption.class,
            ZenRecipeEventAction.class, ZenRecipeEventCallback.class, ZenRecipeEventContext.class, ZenRecipeEventTransaction.class,
            ZenInscriberImportCallback.class, ZenCrystalAssemblerImportCallback.class, ZenEntropyImportCallback.class,
            ZenFurnaceImportCallback.class, ZenIc2ImportCallback.class,
            ZenNuclearImportCallback.class, ZenMeltingImportCallback.class,
            ZenInfusionImportCallback.class, ZenInsolatorImportCallback.class, ZenAstralImportCallback.class, ZenAltarImportCallback.class,
            com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery.ZenAltarImportCallback.class,
            com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery.ZenInfusionImportCallback.class,
            ZenLightwellImportCallback.class, ZenGrindstoneImportCallback.class,
            ZenTransmutationImportCallback.class, ZenPetalApothecaryImportCallback.class,
            ZenParallelismSelection.class, ZenParallelismCallback.class))
            registry.registerNativeClass(type);
        registry.registerNativeClass(com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.bloodmagic.ZenAltarRecipePool.class);
        for (var type : List.of(ZenInscriberRecipePool.class, ZenCrystalAssemblerRecipePool.class, ZenEntropyRecipePool.class,
            ZenFurnaceRecipePool.class, ZenCompressorRecipePool.class, ZenMaceratorRecipePool.class,
            ZenAlloyFurnaceRecipePool.class, ZenInfuserRecipePool.class, ZenChemicalReactorRecipePool.class, ZenMelterRecipePool.class,
            ZenMeltingRecipePool.class, ZenAlloyRecipePool.class, ZenInfusionRecipePool.class,
            ZenInsolatorRecipePool.class, ZenInsolatorTreeRecipePool.class, ZenAltarRecipePool.class, ZenLightwellRecipePool.class,
            ZenGrindstoneRecipePool.class, com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery.ZenInfusionRecipePool.class,
            ZenTransmutationRecipePool.class, ZenPetalApothecaryRecipePool.class))
            registry.registerNativeClass(type);
        for (var type : List.of(ZenRecipeLifecycleEvent.class, ZenProcessResult.class,
            ZenRecipeCheckEvent.class,
            ZenRecipeStartEvent.class,
            ZenRecipeTickEvent.class,
            ZenRecipeFinishEvent.class,
            ZenRecipeFailureEvent.class,
            ZenRecipeCheckHandler.class,
            ZenRecipeStartHandler.class,
            ZenRecipeTickHandler.class,
            ZenRecipeFinishHandler.class,
            ZenRecipeFailureHandler.class,
            ZenRecipeOutputEvent.class,
            ZenRecipeOutputHandler.class,
            ZenInputList.class,
            ZenOutputList.class,
            ZenCustomTexts.class,
            ZenTextType.class,
            ZenTextRenderer.class,
            ZenTextJsonWriter.class,
            ZenTextJsonReader.class,
            ZenTextPacketWriter.class,
            ZenTextPacketReader.class,
            IItemStack.class,
            ZenText.class,
            ZenStyle.class,
            ZenPackets.class,
            ZenPacketType.class,
            ZenPacketBuffer.class,
            ZenPacketWriter.class,
            ZenPacketHandler.class,
            ZenPacketContext.class,
            ZenControllerContext.class))
            registry.registerNativeClass(type);
        for (var expansion : List.of(ExpandAnyDict.class, ExpandDataStringDict.class, ExpandInt.class, ExpandBool.class, ExpandString.class))
            registry.registerExpansion(expansion);
        for (var expansion : expansions) registry.registerExpansion(expansion);
        var classes = new Object2ObjectOpenHashMap<String, byte[]>();
        var global = registry.makeGlobalEnvironment(classes);
        var parsed = new ZenParsedFile(name, "NamedBridgeScript_" + name.replace('.', '_'),
            new ZenTokener(new StringReader(script), environment, name, false), global);
        ZenModule.compileScripts(name, List.of(parsed), global, false);
        // ZenScript 1 caches generated classes globally. Each isolated fixture gets its own module.
        ZenModule.classes.clear();
        ZenModule.loadedClasses.clear();
        return new Compiled(new ZenModule(classes, ZenRecipeBridgeTest.class.getClassLoader()), output.toString(StandardCharsets.UTF_8));
    }

    private static void assertEditedPaymentAndRestore(ZenRecipe recipe) {
        var material = assertInstanceOf(ResourceRequirement.class, recipe.recipe().orderedRequirements().stream()
                                                                         .filter(requirement -> requirement.id().equals(new ResourceLocation("editing", "materials")))
                                                                         .findFirst().orElseThrow().payload());
        var energyRequirement = assertInstanceOf(EnergyRequirement.class, recipe.recipe().orderedRequirements().stream()
                                                                                .filter(requirement -> requirement.id().equals(new ResourceLocation("editing", "energy")))
                                                                                .findFirst().orElseThrow().payload());
        var input = material.inputs().getFirst();
        var output = material.outputs().getFirst();
        var capacities = new Reference2LongArrayMap<AEKeyType>();
        capacities.put(input.what().getType(), Long.MAX_VALUE);
        var stock = new SlottedResourceBuffer(2, capacities, () -> {
        });
        assertEquals(input.amount(), stock.insert(input.what(), input.amount(), Actionable.MODULATE));
        long totalEnergy = energyRequirement.input() + energyRequirement.inputPerTick();
        var energy = new EnergyBuffer(totalEnergy, () -> {
        });
        long insufficientEnergy = energyRequirement.input() - 1;
        assertEquals(insufficientEnergy, energy.receiveEnergy(insufficientEnergy, Actionable.MODULATE));
        var machine = new MachineInstance();
        machine.components().put(MachineHatches.TYPE, new MachineHatches(List.of(new ResourceHatch() {
            @Override
            public ResourceStorage input() {
                return stock;
            }

            @Override
            public ResourceStorage output() {
                return stock;
            }

            @Override
            public boolean isValid() {
                return true;
            }
        }), List.of(energy), List.of()));
        var process = new RecipeProcess(machine, recipe.recipe(), 29);
        assertInstanceOf(ProcessResult.Blocked.class, process.tick());
        assertEquals(input.amount(), stock.availableAmount(input.what()));
        assertEquals(0, stock.availableAmount(output.what()));
        assertEquals(insufficientEnergy, energy.storedEnergy());
        var restored = recipe.codec().decode(machine, recipe.codec().encode(process));
        assertSame(recipe.recipe(), restored.recipe());
        long missingEnergy = totalEnergy - energy.storedEnergy();
        assertEquals(missingEnergy, energy.receiveEnergy(missingEnergy, Actionable.MODULATE));
        assertSame(ProcessResult.SUCCESS, restored.tick());
        assertEquals(RecipeProcess.Lifecycle.COMPLETED, restored.state().lifecycle());
        assertEquals(0, stock.availableAmount(input.what()));
        assertEquals(output.amount(), stock.availableAmount(output.what()));
        assertEquals(0, energy.storedEnergy());
        var completed = recipe.codec().decode(machine, recipe.codec().encode(restored));
        assertSame(ProcessResult.SUCCESS, completed.tick());
        assertEquals(output.amount(), stock.availableAmount(output.what()));
        assertEquals(0, energy.storedEnergy());
    }

    @Test
    void aeMachineFactoriesAcceptTypedCallbacksWithoutReadingTheRegistries() throws Exception {
        Harness.importedFactories.clear();
        var compiled = compile("""
            import mods.prototype_eng.recipe.importing.ae2.InscriberRecipePool;
            import mods.prototype_eng.recipe.importing.ae2.CrystalAssemblerRecipePool;
            import mods.prototype_eng.recipe.importing.ae2.EntropyRecipePool;
            import tests.prototype_eng.Harness;
            Harness.captureImportedFactory(InscriberRecipePool.create("pack:press", "pool.pack.press", "v1",
                function(recipe, sourceId, mode, energyFePerTick, top, middle, bottom) {
                    return mode == "press" && middle.length > 0 && energyFePerTick > 0;
                }));
            Harness.captureImportedFactory(CrystalAssemblerRecipePool.create("pack:assembler", "pool.pack.assembler", "v1",
                function(recipe, sourceId, fluid, amount, itemAmounts, energyFePerTick) {
                    return fluid == "water" && amount > 0 && itemAmounts.length > 0;
                }));
            Harness.captureImportedFactory(EntropyRecipePool.create("pack:entropy", "pool.pack.entropy", "v1",
                function(recipe, sourceId, mode, input, output, inputFluid, outputFluid, requiresAdapter) {
                    return !requiresAdapter && mode == "cool";
                }));
            """, "ae2_recipe_pools.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        assertEquals(3, Harness.importedFactories.size());
        assertTrue(Harness.importedFactories.stream().allMatch(ZenRecipePool::deferred));
    }

    @Test
    void astralScriptDeclaresAnIndependentResourceAndDefersTheAltarPool() throws Exception {
        Harness.editedRecipe = null;
        Harness.importedFactories.clear();
        var compiled = compile("""
            import mods.prototype_eng.recipe.Builder;
            import mods.prototype_eng.recipe.Requirement;
            import mods.prototype_eng.recipe.importing.astralsorcery.AltarRecipePool;
            import mods.prototype_eng.recipe.importing.astralsorcery.GrindstoneRecipePool;
            import mods.prototype_eng.recipe.importing.astralsorcery.InfusionRecipePool;
            import mods.prototype_eng.recipe.importing.astralsorcery.LightwellRecipePool;
            import mods.prototype_eng.recipe.importing.astralsorcery.TransmutationRecipePool;
            import tests.prototype_eng.Harness;
            val recipe = Builder.create("astral_test:recipe", 20);
            recipe.addRequirement(Requirement.starlight("astral_test:light", 25, 2, 0, 70));
            recipe.addRequirement(Requirement.constellation("astral_test:sky", "aevitas"));
            recipe.addRequirement(Requirement.starlightFocus("astral_test:focus", "vicio"));
            Harness.captureEditedRecipe(recipe.build("astral-test"), true);
            Harness.captureImportedFactory(AltarRecipePool.create("astral_test:altar", "title", "v1", function(recipe, source) {
                return recipe.duration > 0;
            }));
            Harness.captureImportedFactory(AltarRecipePool.createWithDetails("astral_test:upgrades", "title", "v1",
                function(recipe, sourceId, tier, starlight, nighttime, focus, upgradeTo, preview, requiresAdapter) {
                    return !requiresAdapter && upgradeTo == "ATTUNEMENT" && starlight > 0;
                }));
            Harness.captureImportedFactory(LightwellRecipePool.create("astral_test:well", "title", "v1",
                function(recipe, sourceId, catalyst, fluid, production, shatter, color) {
                    return production > 0.5 && shatter >= 0;
                }));
            Harness.captureImportedFactory(GrindstoneRecipePool.createWithDetails("astral_test:grind", "title", "v1",
                function(recipe, sourceId, doubleChance, preview) {
                    return doubleChance > 0.0;
                }));
            Harness.captureImportedFactory(InfusionRecipePool.createWithDetails("astral_test:infuse", "title", "v1",
                function(recipe, sourceId, poolCount, chance, consumeMultiple, acceptsChalice, preview, requiresAdapter) {
                    return poolCount > 0 && acceptsChalice && !requiresAdapter;
                }));
            Harness.captureImportedFactory(TransmutationRecipePool.createWithDetails("astral_test:transmute", "title", "v1",
                function(recipe, sourceId, beamCost, starlight, constellation, input, outputState) {
                    return beamCost > 0.0 && starlight > 0;
                }));
            """, "astral_sorcery.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        var recipe = Objects.requireNonNull(Harness.editedRecipe).recipe();
        var display = DefaultRecipeDisplays.describe(recipe, new RecipeJeiDisplays());
        assertTrue(display.resources().isEmpty());
        assertEquals(List.of(25, 2, 70), display.starlight().stream().map(JeiRecipeDisplay.Starlight::amount).toList());
        assertEquals(6, Harness.importedFactories.size());
        assertInstanceOf(ZenAltarRecipePool.class, Harness.importedFactories.get(1));
        assertInstanceOf(ZenLightwellRecipePool.class, Harness.importedFactories.get(2));
        assertTrue(Harness.importedFactories.stream().allMatch(ZenRecipePool::deferred));
    }

    @Test
    void bloodMagicScriptBuildsTypedRequirementsAndIndependentJeiIngredients() throws Exception {
        Harness.editedRecipe = null;
        Harness.importedFactories.clear();
        var compiled = compile("""
            import mods.prototype_eng.recipe.Builder;
            import mods.prototype_eng.recipe.Requirement;
            import mods.prototype_eng.recipe.importing.bloodmagic.AltarRecipePool;
            import tests.prototype_eng.Harness;
            val recipe = Builder.create("blood_magic_test:recipe", 40);
            recipe.addRequirement(Requirement.lifeEssence("blood_magic_test:lp", 25, 2, 0, 70));
            recipe.addRequirement(Requirement.demonWillInput("blood_magic_test:input", "corrosive", 1.25, 3.0));
            recipe.addRequirement(Requirement.demonWillOutput("blood_magic_test:output", "destructive", 3.5, 20.0));
            Harness.captureEditedRecipe(recipe.build("blood-magic-test"), true);
            Harness.captureImportedFactory(AltarRecipePool.create("blood_magic_test:altar", "title", "v1",
                function(recipe, sourceId, minimumTier, lifeEssence, consumptionPerTick, drainPerTick) {
                    return minimumTier <= 3 && lifeEssence > 0 && consumptionPerTick >= drainPerTick;
                }));
            """, "blood_magic_requirements.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        var recipe = Objects.requireNonNull(Harness.editedRecipe).recipe();
        assertTrue(Harness.importedFactories.getFirst().deferred());
        var display = DefaultRecipeDisplays.describe(recipe, new RecipeJeiDisplays());
        assertTrue(display.resources().isEmpty());
        assertEquals(5, display.bloodMagic().size());
        assertTrue(display.bloodMagic().stream().anyMatch(ingredient -> ingredient.willType() == null
            && ingredient.perTick() && ingredient.amount() == 2));
        assertTrue(display.bloodMagic().stream().anyMatch(ingredient -> ingredient.willType() != null
            && ingredient.willType().serializedName().equals("destructive") && ingredient.amount() == 3.5 && ingredient.limit() == 20));
    }

    @Test
    void petalApothecaryScriptAcceptsItsNativeWaterParameter() throws Exception {
        Harness.importedFactories.clear();
        var compiled = compile("""
            import mods.prototype_eng.recipe.importing.botania.PetalApothecaryRecipePool;
            import tests.prototype_eng.Harness;
            Harness.captureImportedFactory(PetalApothecaryRecipePool.create("test:petals", "pool.test.petals", "v1",
                function(recipe, sourceId, water) {
                    return water > 0 && recipe.duration <= 20;
                }));
            """, "petal_apothecary_pool.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        assertTrue(assertInstanceOf(ZenPetalApothecaryRecipePool.class, Harness.importedFactories.getFirst()).deferred());
    }

    @Test
    void optionalResourceFactoriesCompileAsOrdinaryRecipeResources() throws Exception {
        var compiled = compile("""
            import mods.prototype_eng.ResourceKey;
            import mods.prototype_eng.recipe.Resource;
            
            function manaFromKey() as Resource { return ResourceKey.mana().withAmount(500); }
            function gasFromKey() as Resource { return ResourceKey.mekanismGas("oxygen").withAmount(250); }
            function manaDirect() as Resource { return Resource.mana(500); }
            function gasDirect() as Resource { return Resource.mekanismGas("oxygen", 250); }
            """, "optional_resource_factories.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
    }

    @Test
    void environmentPresetsCanBeDeclaredAndExecutedByZenScript() throws Exception {
        var compiled = compile("""
            import mods.prototype_eng.recipe.Requirement;
            
            val conditions as Requirement[] = [
                Requirement.biome("fixture:biome", ["minecraft:desert", "minecraft:mesa"]),
                Requirement.height("fixture:height", 40, 100),
                Requirement.time("fixture:time", 23000, 1000),
                Requirement.day("fixture:day"),
                Requirement.night("fixture:night"),
                Requirement.dimension("fixture:dimension", [0, -1]),
                Requirement.moonPhase("fixture:moon", [0, 4]),
                Requirement.weather("fixture:weather", "thunder")
            ];
            """, "environment_presets.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
    }

    @Test
    void zenPreviewTagChangesOnlyTheDisplayedItemAndHiddenRecipesCanBeDerived() throws Exception {
        Bootstrap.register();
        Harness.editedRecipe = null;
        var compiled = compile("""
            import mods.prototype_eng.recipe.Builder;
            import mods.prototype_eng.recipe.Recipe;
            import mods.prototype_eng.recipe.Requirement;
            import tests.prototype_eng.Harness;

            val item = Harness.editInput();
            val catalyst = Requirement.catalyst("bridge:optional", item, 0.0, [], ["shared"])
                .withPreviewNBT(item, {display: {Name: "Preview"}})
                .withTooltip(item, ["specific"]);
            val result = Requirement.resources("bridge:io", [], [Harness.editOutput()])
                .withPreview(Harness.editOutput(), item);
            val hidden = Recipe.create("bridge:preview", "v1", 20, [catalyst, result], false);
            Harness.captureEditedRecipe(Builder.from(hidden).loadJEI(true).build("v2"), true);
            """, "preview_tag.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        var recipe = Objects.requireNonNull(Harness.editedRecipe).recipe();
        assertTrue(recipe.loadJEI());
        var displays = new RecipeJeiDisplays();
        displays.freeze();
        var rows = displays.describe(recipe).resources();
        assertEquals(Harness.editInput().stack(), rows.getFirst().stack());
        var icon = assertInstanceOf(AEItemKey.class, rows.getFirst().displayKey());
        assertEquals("Preview", icon.toStack(1).getDisplayName());
        assertEquals(Harness.editOutput().stack(), rows.getLast().stack());
        assertEquals(Harness.editInput().key(), rows.getLast().displayKey());
    }

    @Test
    void catalystFactoryAcceptsAnUnrestrictedResourceAndModifierCallbackInZenScript() throws Exception {
        var compiled = compile("""
            import mods.prototype_eng.recipe.Requirement;
            import mods.prototype_eng.recipe.SelectiveModifier;
            import mods.prototype_eng.recipe.SelectiveContext;
            import tests.prototype_eng.Harness;
            
            val power = Requirement.energy("bridge:power", 6, 0, 0, 0, false);
            val resources = Requirement.resources("bridge:material", [Harness.resource()], []);
            val discount = SelectiveModifier.create("bridge:discount", true, function(ctx as SelectiveContext) {
                ctx.putEnergyIO(power, "power", 3, -1, -1, -1, -1);
                ctx.putResourceChance(resources, "chance", 100.0);
            });
            val catalyst = Requirement.catalyst("bridge:catalyst", Harness.resource(), 0.0, [discount], ["Effect"]);
            val alternatives = Requirement.catalystAlternatives("bridge:alternatives",
                [Harness.resource(), Harness.resource().withAmount(3)], 25.0, [discount], []);
            """, "catalyst_preset.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
    }

    @Test
    void separateScopesAndDirectPoolsContributeExactCodecsToOneRecipeSource() throws Exception {
        try (var registration = new IsolatedRecipeRegistration()) {
            var compiled = compile("""
                import mods.prototype_eng.recipe.Bindings;
                import mods.prototype_eng.recipe.Recipe;
                import mods.prototype_eng.recipe.Pool;
                var first = Recipe.create("scope_bridge:first", "v1", 10, []);
                var second = Recipe.create("scope_bridge:second", "v2", 10, []);
                var direct = Recipe.create("scope_bridge:direct", "v3", 10, []);
                Bindings.create().registerPools([Pool.create("scope_bridge:a", "a", [first])], []);
                Bindings.create().registerPools([Pool.create("scope_bridge:b", "b", [second])], []);
                Pool.create("scope_bridge:c", "c", [direct]).register();
                """, "scope_registration.zs");
            assertEquals("", compiled.diagnostics());
            Objects.requireNonNull(compiled.module().getMain()).run();
            var source = new RecipeRegistry();
            registration.dispatch(source);
            source.freeze();
            var codecs = Objects.requireNonNull(source.processCodecs());
            for (var pool : source.snapshot().catalog().pools()) {
                for (var recipe : pool.recipes()) assertSame(recipe, codecs.snapshot().require(recipe).recipe());
            }
            assertEquals(3, codecs.snapshot().codecs().size());
        }
    }

    @Test
    void realZenScriptRegistersAeCustomTextRenderersAndBothCodecs() throws Exception {
        var compiled = compile("""
            import mods.prototype_eng.text.CustomTexts;
            import mods.prototype_eng.text.Text;
            import crafttweaker.data.IData;
            import tests.prototype_eng.Harness;
            
            var basic = CustomTexts.register("text_bridge:basic", function(data as IData) {
                return Text.literal("amount=" + data.amount.asInt());
            });
            Harness.captureBasicText(basic.create({amount: 7} as IData).color("RED").append(Text.literal("!")));
            var custom = CustomTexts.register("text_bridge:full",
                function(data as IData) { return Text.literal(data.asString()); },
                function(data as IData) { return data.asString(); },
                function(json as string) { return json as IData; },
                function(buffer, data as IData) { buffer.writeString(data.asString()); },
                function(buffer) { return buffer.readString(256) as IData; });
            Harness.captureCustomText(custom.create("{\\"label\\":\\"payload\\"}" as IData));
            """, "custom_ae_text.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        assertEquals("text_bridge:basic", Harness.basicText.customType());
        assertEquals("amount=7!", Harness.basicText.value().getUnformattedText());
        assertEquals(7, Harness.basicText.customData().memberGet("amount").asInt());
        var custom = assertInstanceOf(ICustomTextComponent.class, Harness.customText.value());
        assertEquals("payload", custom.writeJson().get("label").getAsString());
        var buffer = new PacketBuffer(Unpooled.buffer());
        try {
            TextComponents.writeToPacket(buffer, Harness.basicText.value());
            TextComponents.writeToPacket(buffer, custom);
            var first = Objects.requireNonNull(TextComponents.readFromPacket(buffer));
            var second = Objects.requireNonNull(TextComponents.readFromPacket(buffer));
            assertEquals("amount=7!", first.getUnformattedText());
            assertEquals(TextFormatting.RED, first.getStyle().getColor());
            assertEquals("{\"label\":\"payload\"}", second.getUnformattedText());
            assertEquals(0, buffer.readableBytes());
            var decodedJson = CustomTextComponents.decodeJson(custom.getTypeId(), custom.writeJson());
            assertEquals(second.getUnformattedText(), decodedJson.getUnformattedText());
        } finally {
            buffer.release();
        }
    }

    @Test
    void compiledBooleanSelectsEachCallbackAndTransactionIndependently() throws Exception {
        var compiled = compile("""
            import mods.prototype_eng.recipe.Builder;
            import mods.prototype_eng.recipe.Pool;
            import mods.prototype_eng.recipe.Result;
            import mods.prototype_eng.recipe.Resource;
            import mods.prototype_eng.recipe.Requirement;
            import mods.prototype_eng.recipe.EventTransaction;
            import tests.prototype_eng.Harness;
            var recipe = Builder.create("async_zs:recipe", 1)
                .addRequirement(Requirement.condition("async_zs:condition", "blocked", true, function(ctx, count) {
                    Harness.mark("check");
                    return true;
                }))
                .addRequirement(Requirement.inventoryInput("async_zs:stock", "blocked", true, function(stock, count) {
                    Harness.mark("stock");
                    return true;
                }, function(stock, count) {
                    Harness.mark("consume");
                    return [] as Resource[];
                }))
                .onRecipeStart(true, function(event) {
                    Harness.mark("start");
                    event.transaction(false, EventTransaction.create(function() {
                        Harness.mark("commit");
                    }, function() { Harness.mark("rollback"); }));
                    return Result.success();
                })
                .onResults(true, function(ctx, inputs, outputs) { Harness.mark("results"); })
                .onRecipeOutputs(false, function(event) { Harness.mark("outputs"); })
                .onRecipePreTick(false, function(event) {
                    Harness.mark("pre");
                    return Result.success();
                })
                .event("async_zs:event", "END", false, function(ctx) {
                    Harness.mark("end");
                    return EventTransaction.success();
                }).build("v1");
            Harness.captureConfiguredFactory(Pool.create("async_zs:pool", "title", [recipe])
                .onRecipeFinish(true, function(event) {
                    Harness.mark("finish");
                    return Result.success();
                }));
            """, "thread_flags.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        var recipe = Harness.configuredFactory.value().recipes().getFirst();
        var machine = new MachineInstance();
        machine.components().put(MachineHatches.TYPE, new MachineHatches(List.of(), List.of(), List.of()));
        var host = new MachineWorkSlots(machine, List.of());
        assertTrue(host.start(new RecipeProcess(machine, recipe, 53)));
        var threads = Harness.callbackThreads;
        threads.clear();
        var calls = new RecipeOwnerCalls();
        try (var worker = Executors.newSingleThreadExecutor()) {
            var executor = new PlannedTaskExecutor(worker, new ExecutorService[]{worker});
            var deadline = PlannedDeadline.after(Duration.ofSeconds(5));
            var job = new PlannedTaskExecutor.Job<>(null, () -> {
                calls.runLane(() -> {
                    var coordinator = new PlannedRecipeCoordinator(executor.synchronous(), List.of(host), deadline,
                        new PlannedCancellationToken(), () -> true);
                    assertTrue(coordinator.advance(deadline));
                    if (coordinator.failure() != null) throw new AssertionError(coordinator.failure());
                });
                return Thread.currentThread();
            });
            var batch = executor.runPrepare(List.of(job), deadline, _ -> {}, calls);
            batch.awaitQuiescence();
            var result = Objects.requireNonNull(batch.results()).getFirst();
            if (result instanceof PlannedTaskExecutor.Failure<Thread>(var cause)) throw new AssertionError(cause);
            var lane = assertInstanceOf(PlannedTaskExecutor.Success.class, result).value();
            assertNotSame(Thread.currentThread(), lane);
            for (var name : List.of("start", "check", "stock", "consume", "results", "finish"))
                assertSame(lane, threads.get(name), name);
            for (var name : List.of("commit", "pre", "outputs", "end"))
                assertSame(Thread.currentThread(), threads.get(name), name);
            assertFalse(threads.containsKey("rollback"));
        } finally {
            threads.clear();
        }
    }

    @Test
    void typedCallbacksAndNativePacketWritersExecuteFromRealZenScript() throws Exception {
        var compiled = compile("""
            import mods.prototype_eng.recipe.Builder;
            import mods.prototype_eng.recipe.TickEvent;
            import mods.prototype_eng.recipe.FailureEvent;
            import mods.prototype_eng.recipe.Result;
            import mods.prototype_eng.text.Text;
            import mods.prototype_eng.sync.Packets;
            import tests.prototype_eng.Harness;
            var recipe = Builder.create("typed_zs:recipe", 1)
                .onRecipeTick(true, function(event as TickEvent) {
                    if (event.phase == "PRE") return Result.failure(true, Text.translate("typed_zs.reason", ["7"]).color("RED"));
                    return Result.success();
                })
                .onRecipeFailure(true, function(event as FailureEvent) {
                    if (event.canChangeProgress) {
                        event.setRetryProgress(event.progress);
                        event.regressProgress(1.0);
                        if (event.retryProgress == 0.0) event.resetProgress();
                    }
                    return Result.failure(false, Text.literal("waiting ").append(event.cause));
                }).build("v1");
            Harness.captureEditedRecipe(recipe, true);
            var packet = Packets.registerClientbound("typed_zs:native_text", function(buffer, context) {
                var message = buffer.readText();
                var number = buffer.readLong();
            });
            Harness.capturePacket(packet, function(buffer) {
                buffer.writeText(Text.translate("typed_zs.packet", ["nested"]).bold(true));
                buffer.writeLong(1234567890123);
            });
            """, "typed_events_and_packets.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        var process = new RecipeProcess(new MachineInstance(), Harness.editedRecipe.recipe(), 71);
        assertInstanceOf(ProcessResult.Blocked.class, process.tick());
        assertEquals(RecipeProcess.Lifecycle.RUNNING, process.state().lifecycle());
        var message = process.state().result().message();
        var translation = assertInstanceOf(TextComponentTranslation.class, message.getSiblings().getFirst());
        assertEquals("typed_zs.reason", translation.getKey());
        assertArrayEquals(new Object[]{"7"}, translation.getFormatArgs());
        assertEquals(TextFormatting.RED, translation.getStyle().getColor());
        var packet = new PacketBuffer(Unpooled.wrappedBuffer(Harness.packetWritten));
        try {
            var payload = assertInstanceOf(TextComponentTranslation.class, Objects.requireNonNull(TextComponents.readFromPacket(packet)));
            assertEquals("typed_zs.packet", payload.getKey());
            assertTrue(payload.getStyle().getBold());
            assertEquals(1234567890123L, packet.readLong());
            assertEquals(0, packet.readableBytes());
        } finally {
            packet.release();
        }
    }

    @Test
    void realZenScriptCapturesNamedCallbacksRegistersHistoryAndRestoresOriginalEffects() throws Exception {
        Harness.captured = null;
        var preinit = compile("""
            import mods.prototype_eng.recipe.Bindings;
            import tests.prototype_eng.Harness;
            Harness.captureEarly(Bindings.scope("bridge:shared"));
            """, "preinit_bindings.zs");
        assertEquals("", preinit.diagnostics());
        Objects.requireNonNull(preinit.module().getMain()).run();
        String script = """
            import mods.prototype_eng.recipe.Bindings;
            import mods.prototype_eng.recipe.Matcher;
            import mods.prototype_eng.recipe.SelectiveModifier;
            import mods.prototype_eng.recipe.OverlayModifier;
            import mods.prototype_eng.recipe.Requirement;
            import mods.prototype_eng.recipe.Recipe;
            import mods.prototype_eng.recipe.Pool;
            import tests.prototype_eng.Harness;
            
            var names = Bindings.scope("bridge:shared");
            names.defineMatcher(Matcher.create("bridge:matcher", function(candidate, pattern) {
                return candidate.sameKey(pattern);
            }));
            var matcherOld = names.matcher("bridge:matcher");
            names.defineMatcher(Matcher.create("bridge:matcher", function(candidate, pattern) {
                return false;
            }));
            var matcherNew = names.matcher("bridge:matcher");
            var dynamic = Requirement.dynamicInput("bridge:dynamic", matcherOld, Harness.resource(), 1, [], 32);
            
            var target = Requirement.energy("bridge:energy", 0, 0, 0, 0, false);
            var candidate = Requirement.energy("bridge:optional_energy", 0, 0, 0, 0, false);
            names.defineSelective(SelectiveModifier.create("bridge:speed", true, function(context) {
                context.addProcessSpeed("speed", 1.0);
            }));
            var oldSelection = Requirement.selective("bridge:selection", [candidate], [names.selective("bridge:speed")]);
            names.defineSelective(SelectiveModifier.create("bridge:speed", true, function(context) {
                context.mulProcessSpeed("speed", 3.0);
            }));
            var newSelection = Requirement.selective("bridge:selection", [candidate], [names.selective("bridge:speed")]);
            var oldRecipe = Recipe.create("bridge:recipe", "v1", 10, [target, oldSelection]);
            var newRecipe = Recipe.create("bridge:recipe", "v2", 10, [target, newSelection]);
            
            names.defineOverlay(OverlayModifier.create("bridge:rates", function(context) {
                context.putEnergyRates(target, "rates", 2, 0, false);
            }));
            var overlayOld = names.overlay("bridge:rates");
            names.defineOverlay(OverlayModifier.create("bridge:rates", function(context) {
                context.putEnergyRates(target, "rates", 5, 0, false);
            }));
            var overlayNew = names.overlay("bridge:rates");
            var pool = Pool.create("bridge:pool", "bridge.pool", [newRecipe]).existingJeiPage("external:category");
            Harness.capture(names, oldRecipe, newRecipe, target, dynamic, matcherOld, matcherNew, overlayOld, overlayNew);
            names.registerPools([pool], [oldRecipe]);
            names.declareManifest("bridge:complete", "behavior-set-v2");
            var clientNext = Recipe.create("bridge:recipe", "v3", 12, [target, newSelection]);
            names.declareClientVariant("bridge:complete", "behavior-set-v3", [clientNext]);
            """;
        var compiled = compile(script, "named_bindings.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        var captured = Objects.requireNonNull(Harness.captured);
        assertSame(Harness.earlyNames, captured.names());
        assertTrue(captured.oldMatcher().value().matches(KEY, KEY));
        assertFalse(captured.newMatcher().value().matches(KEY, KEY));
        assertTrue(captured.dynamic().resource().payload().dynamicInputs().getFirst().matcher().matches(KEY, KEY));

        var registry = new RecipeRegistry();
        DefinitionRegistrations.dispatch(new RecipeRegistrationEvent(registry, new NetworkRecipeExtensions()));
        registry.freeze();
        var declarations = new RecipeDeclarations();
        DefinitionRegistrations.dispatch(new RecipeDeclarationRegistrationEvent(declarations, registry.snapshot()));
        assertEquals(new RecipeDeclarationKey(new ResourceLocation("bridge", "complete"), "behavior-set-v2"),
            declarations.key(registry.snapshot()));
        assertSame(captured.names().resolver(), registry.processCodecs());
        assertSame(captured.newRecipe().recipe(), registry.catalog().recipes().getFirst());
        assertSame(captured.oldRecipe().codec(), captured.names().resolver().snapshot().require(captured.oldRecipe().recipe()));
        assertSame(captured.oldRecipe().codec(), captured.names().resolver().snapshot().require(new ResourceLocation("bridge", "recipe"), "v1"));

        var initial = registry.snapshot();
        var local = new ClientRecipeDeclarations();
        var providers = new RecipeJeiDisplays();
        providers.freeze();
        var event = new ClientRecipeDeclarationRegistrationEvent(local, initial, providers);
        var currentKey = new RecipeDeclarationKey(new ResourceLocation("bridge", "complete"), "behavior-set-v2");
        var nextKey = new RecipeDeclarationKey(new ResourceLocation("bridge", "complete"), "behavior-set-v3");
        var reentered = new boolean[1];
        var listenerFailure = new IllegalStateException("client declaration listener failed");
        local.onRegistered(() -> {
            if (local.get(nextKey) == null || reentered[0]) return;
            reentered[0] = true;
            ScriptClientRecipeDeclarationEvents.declarations(event);
            throw listenerFailure;
        });
        assertSame(listenerFailure, assertThrows(IllegalStateException.class, () -> ScriptClientRecipeDeclarationEvents.declarations(event)));
        assertTrue(reentered[0]);
        assertSame(initial, Objects.requireNonNull(local.get(currentKey)).snapshot());
        var nextLocal = Objects.requireNonNull(local.get(nextKey));
        assertNotSame(initial, nextLocal.snapshot());
        assertTrue(providers.sameProviders(nextLocal.displays()));
        assertSame(initial, registry.snapshot(), "Display variant preparation must not install a directory");
        assertThrows(IllegalArgumentException.class,
            () -> captured.names().resolver().snapshot().require(new ResourceLocation("bridge", "recipe"), "v3"));
        ScriptClientRecipeDeclarationEvents.declarations(event);
        assertSame(nextLocal, local.get(nextKey), "Repeated binding must retain the same private snapshot");

        var owner = new MachineInstance();
        var oldProcess = new RecipeProcess(owner, captured.oldRecipe().recipe(), 41);
        var newProcess = new RecipeProcess(owner, captured.newRecipe().recipe(), 42);
        assertSame(ProcessResult.SUCCESS, oldProcess.tick());
        assertSame(ProcessResult.SUCCESS, newProcess.tick());
        assertEquals(2, oldProcess.attributes().value(StandardMachineAttributes.PROCESS_SPEED));
        assertEquals(3, newProcess.attributes().value(StandardMachineAttributes.PROCESS_SPEED));
        RecipeOverlayPipeline.apply(oldProcess, List.of(captured.oldOverlay().value()));
        RecipeOverlayPipeline.apply(newProcess, List.of(captured.newOverlay().value()));
        assertEquals(2, effectiveEnergy(oldProcess, captured.target()));
        assertEquals(5, effectiveEnergy(newProcess, captured.target()));

        var saved = captured.oldRecipe().codec().encode(oldProcess);
        var restored = captured.names().resolver().snapshot().require(new ResourceLocation("bridge", "recipe"), "v1").decode(owner, saved);
        assertSame(captured.oldRecipe().recipe(), restored.recipe());
        assertEquals(2, restored.attributes().value(StandardMachineAttributes.PROCESS_SPEED));
        assertEquals(2, effectiveEnergy(restored, captured.target()));
        assertEquals("external:category", Objects.requireNonNull(registry.get(new ResourceLocation("bridge", "pool"))).existingJeiPageId());
    }

    @Test
    void realZenCompilerRejectsAnIncompatibleMatcherFunction() throws Exception {
        var compiled = compile("""
            import mods.prototype_eng.recipe.Matcher;
            Matcher.create("bridge:bad", function(candidate as int, pattern as int) as bool {
                return candidate == pattern;
            });
            """, "bad_matcher.zs");
        assertFalse(compiled.diagnostics().isEmpty());
    }

    @Test
    void realZenAuxiliaryInputsReplaceSharedMaterialsAndRetainCanonicalCodecsThroughPaymentAndRestore() throws Exception {
        Harness.auxiliary = null;
        var compiled = compile("""
            import mods.prototype_eng.recipe.Pool;
            import tests.prototype_eng.Harness;
            var original = Pool.simple("auxiliary_bridge:pool", "pool.title", [Harness.auxiliaryRecipe()]);
            var added = original.auxiliaryInputs([Harness.resource().withAmount(2)]);
            var replaced = added.auxiliaryInputs([Harness.resource().withAmount(5)]);
            var cleared = replaced.auxiliaryInputs([]);
            Harness.captureAuxiliary(original, added, replaced, cleared);
            """, "auxiliary_inputs.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        var captured = Objects.requireNonNull(Harness.auxiliary);
        var original = captured.original().recipes().getFirst();
        var added = captured.added().recipes().getFirst();
        var replaced = captured.replaced().recipes().getFirst();
        var cleared = captured.cleared().recipes().getFirst();
        var originalInputs = assertInstanceOf(ResourceRequirement.class, original.recipe().orderedRequirements().getFirst().payload()).inputs();
        var addedInputs = assertInstanceOf(ResourceRequirement.class, added.recipe().orderedRequirements().getFirst().payload()).inputs();
        var replacedInputs = assertInstanceOf(ResourceRequirement.class, replaced.recipe().orderedRequirements().getFirst().payload()).inputs();
        assertEquals(List.of(new GenericStack(KEY, 1), new GenericStack(KEY, 2)), addedInputs);
        assertEquals(List.of(new GenericStack(KEY, 1), new GenericStack(KEY, 5)), replacedInputs);
        assertEquals(originalInputs, assertInstanceOf(ResourceRequirement.class, cleared.recipe().orderedRequirements().getFirst().payload()).inputs());
        assertEquals(List.of(new GenericStack(KEY, 1)), originalInputs);
        assertNotSame(original.recipe(), replaced.recipe());
        assertNotSame(original.codec(), replaced.codec());
        assertSame(original.recipe(), original.codec().recipe());

        var registry = new RecipeRegistry();
        registry.register(captured.replaced().value());
        registry.bindProcessCodecs(new RecipeProcessCodecs(List.of(replaced.codec())));
        registry.declareRevision(replaced.recipe(), replaced.revision());
        registry.freeze();
        assertSame(replaced.recipe(), registry.catalog().recipes().getFirst());
        assertSame(replaced.codec(), Objects.requireNonNull(registry.processCodecs()).snapshot().require(replaced.recipe()));
        var inventory = new AEKey2LongMap.OpenHashMap();
        inventory.put(KEY, originalInputs.getFirst().amount());
        assertSame(replaced.recipe(), Objects.requireNonNull(registry.get(captured.replaced().value().id())).match(inventory));

        var capacities = new Reference2LongArrayMap<AEKeyType>();
        capacities.put(KEY_TYPE, Long.MAX_VALUE);
        var stock = new SlottedResourceBuffer(1, capacities, () -> {
        });
        stock.insert(KEY, originalInputs.getFirst().amount(), Actionable.MODULATE);
        var machine = new MachineInstance();
        machine.components().put(MachineHatches.TYPE, new MachineHatches(List.of(new ResourceHatch() {
            @Override
            public ResourceStorage input() {
                return stock;
            }

            @Override
            public ResourceStorage output() {
                return null;
            }

            @Override
            public boolean isValid() {
                return true;
            }
        }), List.of(), List.of()));
        var process = new RecipeProcess(machine, replaced.recipe(), 23);
        var data = process.components().create(AUXILIARY_DATA, process);
        data[0] = 47;
        assertInstanceOf(ProcessResult.Blocked.class, process.tick());
        assertEquals(originalInputs.getFirst().amount(), stock.availableAmount(KEY));
        var restored = replaced.codec().decode(machine, replaced.codec().encode(process));
        assertSame(replaced.recipe(), restored.recipe());
        var restoredData = Objects.requireNonNull(restored.components().get(AUXILIARY_DATA));
        assertEquals(data[0], restoredData[0]);
        assertNotSame(data, restoredData);
        data[0] = -1;
        var invalid = replaced.codec().encode(process);
        assertThrows(IllegalArgumentException.class, () -> replaced.codec().decode(machine, invalid));
        stock.insert(KEY, replacedInputs.getLast().amount(), Actionable.MODULATE);
        assertSame(ProcessResult.SUCCESS, restored.tick());
        assertEquals(RecipeProcess.Lifecycle.COMPLETED, restored.state().lifecycle());
        assertEquals(0, stock.availableAmount(KEY));
    }

    @Test
    void sharedInputsSupportGeneralPoolsAndPreserveAnUnchangedSimplePool() {
        var recipe = Harness.auxiliaryRecipe();
        var general = ZenRecipePool.create("auxiliary_bridge:general", "pool.title", new ZenRecipe[]{recipe});
        var updated = general.auxiliaryInputs(new ZenResource[]{Harness.resource()});
        assertEquals(2, updated.value().recipes().getFirst().orderedRequirements().size());
        assertSame(updated.value().recipes().getFirst(), updated.recipes().getFirst().codec().recipe());
        assertSame(recipe.recipe(), general.value().recipes().getFirst());
        var simple = ZenRecipePool.simple("auxiliary_bridge:empty", "pool.title", new ZenRecipe[]{recipe});
        assertSame(simple, simple.auxiliaryInputs(new ZenResource[0]));
        assertSame(recipe.recipe(), simple.value().recipes().getFirst());
    }

    @Test
    void realZenScriptBuildsAllTypedImportFactoriesWithoutReadingOptionalSources() throws Exception {
        Harness.importedFactories.clear();
        Harness.configuredFactory = null;
        Harness.secondImportedFactory = null;
        var compiled = compile("""
            import mods.prototype_eng.recipe.importing.minecraft.FurnaceRecipePool;
            import mods.prototype_eng.recipe.importing.ic2.CompressorRecipePool;
            import mods.prototype_eng.recipe.importing.ic2.MaceratorRecipePool;
            import mods.prototype_eng.recipe.importing.nuclearcraft.AlloyFurnaceRecipePool;
            import mods.prototype_eng.recipe.importing.nuclearcraft.InfuserRecipePool;
            import mods.prototype_eng.recipe.importing.nuclearcraft.ChemicalReactorRecipePool;
            import mods.prototype_eng.recipe.importing.nuclearcraft.MelterRecipePool;
            import mods.prototype_eng.recipe.importing.tconstruct.MeltingRecipePool;
            import mods.prototype_eng.recipe.importing.tconstruct.AlloyRecipePool;
            import mods.prototype_eng.recipe.importing.thaumcraft.InfusionRecipePool;
            import mods.prototype_eng.recipe.importing.thermalexpansion.InsolatorRecipePool;
            import mods.prototype_eng.recipe.importing.thermalexpansion.InsolatorTreeRecipePool;
            import tests.prototype_eng.Harness;
            var furnace = FurnaceRecipePool.create("import_factory:furnace", "title", "v1", function(recipe, experience) {
                recipe.durationTicks(50);
                return experience >= 0;
            });
            Harness.captureImportedFactory(furnace);
            Harness.captureSecondImportedFactory(FurnaceRecipePool.create("import_factory:second_furnace", "title", "v1"));
            Harness.captureConfiguredFactory(furnace.durationTicks(60).groups(["import_factory:group"])
                .maxThreads(3).existingJeiPage("minecraft:smelting").poolType("general"));
            Harness.captureImportedFactory(CompressorRecipePool.create("import_factory:compressor", "title", "v1", function(recipe, metadata) {
                return metadata.length >= 0;
            }));
            Harness.captureImportedFactory(MaceratorRecipePool.create("import_factory:macerator", "title", "v1"));
            Harness.captureImportedFactory(AlloyFurnaceRecipePool.create("import_factory:alloy", "title", "v1", function(recipe, duration, energy, radiation, extras) {
                return radiation == 0 && extras.length >= 0;
            }));
            Harness.captureImportedFactory(InfuserRecipePool.create("import_factory:infuser", "title", "v1"));
            Harness.captureImportedFactory(ChemicalReactorRecipePool.create("import_factory:chemical", "title", "v1"));
            Harness.captureImportedFactory(MelterRecipePool.create("import_factory:melter", "title", "v1"));
            Harness.captureImportedFactory(MeltingRecipePool.create("import_factory:melting", "title", "v1", function(recipe, temperature, usableTemperature) {
                return temperature < 1000 && usableTemperature >= 0;
            }));
            Harness.captureImportedFactory(AlloyRecipePool.create("import_factory:smeltery_alloy", "title", "v1", function(recipe) {
                return recipe.duration > 0;
            }));
            Harness.captureImportedFactory(InfusionRecipePool.create("import_factory:infusion", "title", "v1", function(recipe, sourceId, aspects, instability, research, mainInput) {
                return aspects.length >= 0 && instability >= 0;
            }));
            Harness.captureImportedFactory(InsolatorRecipePool.create("import_factory:insolator", "title", "v1", function(recipe, energy, water, secondaryChance, hasFertilizer) {
                return water > 0 && energy >= 0;
            }));
            Harness.captureImportedFactory(InsolatorTreeRecipePool.create("import_factory:tree", "title", "v1"));
            """, "import_factories.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        var expected = List.of(ZenFurnaceRecipePool.class, ZenCompressorRecipePool.class, ZenMaceratorRecipePool.class,
            ZenAlloyFurnaceRecipePool.class, ZenInfuserRecipePool.class, ZenChemicalReactorRecipePool.class, ZenMelterRecipePool.class,
            ZenMeltingRecipePool.class, ZenAlloyRecipePool.class, ZenInfusionRecipePool.class,
            ZenInsolatorRecipePool.class, ZenInsolatorTreeRecipePool.class);
        assertEquals(expected, Harness.importedFactories.stream().map(Object::getClass).toList());
        for (var pool : Harness.importedFactories) {
            assertTrue(pool.deferred());
            assertEquals("title", pool.value().translationKey());
        }
        assertNotNull(Harness.configuredFactory);
        assertEquals("import_factory:furnace", Harness.configuredFactory.id());
        assertEquals("minecraft:smelting", Harness.configuredFactory.value().existingJeiPageId());
        assertTrue(Harness.configuredFactory.deferred());
        assertEquals(RecipePoolType.GENERAL, assertInstanceOf(ImportedRecipePool.class,
            Harness.importedFactories.getFirst().value()).poolType());
        assertInstanceOf(ZenFurnaceRecipePool.class, Harness.secondImportedFactory);
        assertNotSame(Harness.importedFactories.getFirst(), Harness.secondImportedFactory);
        assertNotSame(Harness.importedFactories.getFirst().value(), Harness.secondImportedFactory.value());
    }

    @Test
    void realZenScriptSelectsRegisteredExternalFactoriesThroughConfiguredImportWrappers() throws Exception {
        Harness.importReads = 0;
        Harness.configuredFactory = null;
        Harness.secondImportedFactory = null;
        var creations = new AtomicInteger();
        var type = RecipePoolType.register(new ResourceLocation("external_bridge", "custom"), (id, title, recipes) -> {
            creations.incrementAndGet();
            return new DefaultRecipePool(id, title, recipes);
        });
        var compiled = compile("""
            import tests.prototype_eng.Harness;
            var pool = Harness.imported(function(recipe) { return true; });
            Harness.captureSecondImportedFactory(pool);
            var configured = pool.durationTicks(1).maxThreads(3).auxiliaryInputs([Harness.resource()]);
            Harness.captureConfiguredFactory(configured.poolType("external_bridge:custom"));
            """, "external_pool_type.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        assertEquals(0, Harness.importReads);
        assertEquals(0, creations.get());
        var wrapper = Objects.requireNonNull(Harness.configuredFactory);
        var recipes = wrapper.recipes();
        assertEquals(2, recipes.size());
        assertSame(type, assertInstanceOf(ImportedRecipePool.class,
            Objects.requireNonNull(Harness.secondImportedFactory).value()).poolType());
        assertEquals(1, Harness.importReads);
        assertEquals(1, creations.get());
        for (var recipe : recipes) {
            assertSame(recipe.recipe(), recipe.codec().recipe());
            assertEquals(1, recipe.recipe().durationTicks());
        }
        assertThrows(IllegalStateException.class, () -> wrapper.poolType(type.id().toString()));
        var fresh = Harness.imported(_ -> true);
        assertThrows(IllegalArgumentException.class, () -> fresh.poolType("external_bridge:missing"));
        assertSame(RecipePoolType.GENERAL, assertInstanceOf(ImportedRecipePool.class, fresh.value()).poolType());
        assertThrows(IllegalStateException.class,
            () -> ZenRecipePool.create("external_bridge:ordinary", "title", new ZenRecipe[0]).poolType(type.id().toString()));
    }

    @Test
    void realZenFurnaceCallbackReceivesNativeExperienceAndCanAddAnotherInputWithGeneralBackend() throws Exception {
        Bootstrap.register();
        Harness.importedFactories.clear();
        Harness.experiences.clear();
        Harness.secondImportedFactory = null;
        var compiled = compile("""
            import mods.prototype_eng.recipe.importing.minecraft.FurnaceRecipePool;
            import mods.prototype_eng.recipe.Requirement;
            import tests.prototype_eng.Harness;
            var source = FurnaceRecipePool.create("direct_parameters:furnace", "title", "v1", function(recipe, experience) {
                Harness.captureExperience(experience);
                recipe.addRequirement(Requirement.resources("direct_parameters:extra_input", [Harness.resource()], []));
                return experience > 0;
            });
            Harness.captureSecondImportedFactory(source);
            Harness.captureImportedFactory(source.durationTicks(1).auxiliaryInputs([Harness.resource()])
                .existingJeiPage("minecraft:smelting").poolType("general"));
            """, "direct_furnace_parameters.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        assertTrue(Harness.experiences.isEmpty());
        assertEquals("minecraft:smelting", Harness.importedFactories.getFirst().value().existingJeiPageId());
        var expected = new FloatArrayList();
        int accepted = 0;
        var furnace = FurnaceRecipes.instance();
        for (var output : furnace.getSmeltingList().values()) {
            float experience = furnace.getSmeltingExperience(output);
            expected.add(experience);
            if (experience > 0) accepted++;
        }
        var recipes = Harness.importedFactories.getFirst().recipes();
        assertEquals(accepted, recipes.size());
        assertFalse(recipes.isEmpty());
        expected.sort(Float::compare);
        Harness.experiences.sort(Float::compare);
        assertArrayEquals(expected.toFloatArray(), Harness.experiences.toFloatArray());
        var source = assertInstanceOf(ImportedRecipePool.class, Objects.requireNonNull(Harness.secondImportedFactory).value());
        assertInstanceOf(DefaultRecipePool.class, source.implementation());
        for (var recipe : recipes) {
            assertEquals(1, recipe.recipe().durationTicks());
            assertTrue(recipe.recipe().orderedRequirements().stream()
                             .anyMatch(requirement -> requirement.id().equals(new ResourceLocation("direct_parameters", "extra_input"))));
            assertSame(recipe.recipe(), recipe.codec().recipe());
        }
        int calls = Harness.experiences.size();
        Harness.importedFactories.getFirst().recipes();
        assertEquals(calls, Harness.experiences.size());
    }

    @Test
    void realZenImportAndOrdinaryBuildersShareMaterialAndEnergyEditingThroughPaymentAndRestore() throws Exception {
        Bootstrap.register();
        Harness.importedFactories.clear();
        Harness.importCalls = 0;
        Harness.editedRecipe = null;
        Harness.editQueriesPassed = false;
        var compiled = compile("""
            import mods.prototype_eng.recipe.Builder;
            import mods.prototype_eng.recipe.importing.minecraft.FurnaceRecipePool;
            import tests.prototype_eng.Harness;
            
            function configure(recipe as Builder) as bool {
                recipe.clearInputs().clearOutputs();
                recipe.addInput("editing:materials", Harness.editInput().withAmount(2));
                recipe.addInput("editing:materials", Harness.resource());
                recipe.addOutput("editing:materials", Harness.editOutput().withAmount(3));
                recipe.addOutput("editing:materials", Harness.resource());
                var beforeRemoval = recipe.requirement("editing:materials");
                recipe.removeInput("editing:materials", 1).removeOutput("editing:materials", 1);
                recipe.addInputPerTick("editing:materials", Harness.resource());
                recipe.addOutputPerTick("editing:materials", Harness.resource());
                recipe.removeInputPerTick("editing:materials", 0).removeOutputPerTick("editing:materials", 0);
                recipe.energy("editing:energy", 11, 13, 0, 0);
                var beforeEnergyEdit = recipe.requirement("editing:energy");
                recipe.energy("editing:energy", 3, 5, 0, 0).durationTicks(1);
                var material = recipe.requirement("editing:materials");
                var energy = recipe.requirement("editing:energy");
                return beforeRemoval.inputCount == 2 && beforeRemoval.outputCount == 2
                    && beforeEnergyEdit.energyInput == 11 && beforeEnergyEdit.energyInputPerTick == 13
                    && material.isResource && material.inputCount == 1 && material.outputCount == 1
                    && material.inputCandidates(0)[0].sameKey(Harness.editInput())
                    && material.inputCandidates(0)[0].amount == 2
                    && material.output(0).sameKey(Harness.editOutput()) && material.output(0).amount == 3
                    && material.inputsPerTick.length == 0 && material.outputsPerTick.length == 0
                    && energy.isEnergy && energy.energyInput == 3 && energy.energyInputPerTick == 5
                    && energy.energyOutputPerTick == 0 && energy.energyOutput == 0;
            }
            
            var imported = FurnaceRecipePool.create("editing:furnace", "title", "edited-v1", function(recipe, experience) {
                Harness.importCalled();
                return configure(recipe);
            });
            Harness.captureImportedFactory(imported);
            var ordinary = Builder.create("editing:ordinary", 1);
            var configured = configure(ordinary);
            Harness.captureEditedRecipe(ordinary.build("edited-v1"), configured);
            """, "recipe_material_energy_edits.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        assertTrue(Harness.editQueriesPassed);
        assertEquals(0, Harness.importCalls);
        var imported = Harness.importedFactories.getFirst();
        var importedRecipes = imported.recipes();
        assertFalse(importedRecipes.isEmpty());
        assertEquals(FurnaceRecipes.instance().getSmeltingList().size(), importedRecipes.size());
        assertEquals(importedRecipes.size(), Harness.importCalls);
        var source = assertInstanceOf(ImportedRecipePool.class, imported.value());
        assertInstanceOf(SimpleRecipePool.class, source.implementation());
        var ordinary = Objects.requireNonNull(Harness.editedRecipe);
        var bindings = new ObjectArrayList<>(importedRecipes);
        bindings.add(ordinary);
        var registry = new RecipeRegistry();
        registry.register(imported.value());
        registry.register(new DefaultRecipePool(new ResourceLocation("editing", "ordinary_pool"), "title", List.of(ordinary.recipe())));
        registry.bindProcessCodecs(new RecipeProcessCodecs(bindings.stream().map(ZenRecipe::codec).toList()));
        for (var recipe : bindings) registry.declareRevision(recipe.recipe(), recipe.revision());
        registry.freeze();
        for (var recipe : List.of(importedRecipes.getFirst(), ordinary)) {
            assertSame(recipe.recipe(), recipe.codec().recipe());
            assertSame(recipe.codec(), Objects.requireNonNull(registry.processCodecs()).snapshot().require(recipe.recipe()));
            assertEditedPaymentAndRestore(recipe);
        }
        imported.recipes();
        assertEquals(importedRecipes.size(), Harness.importCalls);
    }

    @Test
    void realZenDeferredFiltersCommonConfigurationEventsAndBindingRegistrationShareCanonicalRecipes() throws Exception {
        try (var registration = new IsolatedRecipeRegistration()) {
            Harness.importReads = 0;
            Harness.importCalls = 0;
            Harness.eventCommits = 0;
            Harness.eventRollbacks = 0;
            var compiled = compile("""
                import mods.prototype_eng.recipe.Bindings;
                import mods.prototype_eng.recipe.Pool;
                import mods.prototype_eng.recipe.EventTransaction;
                import tests.prototype_eng.Harness;
                var pool = Harness.imported(function(recipe) {
                    Harness.importCalled();
                    recipe.durationTicks(7);
                    return recipe.id == "deferred_bridge:accepted";
                }).durationTicks(1).maxThreads(3).groups(["deferred_bridge:group"])
                  .event("deferred_bridge:event", "END", true, function(context) {
                      return EventTransaction.create(function() { Harness.commitEvent(); }, function() { Harness.rollbackEvent(); });
                  });
                var combined = Pool.combine("deferred_bridge:combined", "title", [pool]);
                var names = Bindings.create();
                Harness.captureDeferred(names, combined);
                names.registerPools([combined], []);
                """, "deferred_import.zs");
            assertEquals("", compiled.diagnostics());
            Objects.requireNonNull(compiled.module().getMain()).run();
            assertEquals(0, Harness.importReads);
            assertEquals(0, Harness.importCalls);
            var registry = new RecipeRegistry();
            registration.dispatch(registry);
            registry.freeze();
            assertEquals(1, Harness.importReads);
            assertEquals(2, Harness.importCalls);
            var recipe = registry.catalog().recipes().getFirst();
            assertEquals(1, registry.catalog().recipes().size());
            assertEquals(1, recipe.durationTicks());
            assertEquals(3, recipe.maxConcurrentThreads());
            assertEquals(Set.of(new ResourceLocation("deferred_bridge", "group")), recipe.recipeGroups());
            var codec = Objects.requireNonNull(registry.processCodecs()).snapshot().require(recipe);
            assertSame(recipe, codec.recipe());
            var owner = new MachineInstance();
            var process = new RecipeProcess(owner, recipe, 13);
            assertSame(ProcessResult.SUCCESS, process.tick());
            assertEquals(1, Harness.eventCommits);
            assertEquals(0, Harness.eventRollbacks);
            var restored = codec.decode(owner, codec.encode(process));
            assertEquals(RecipeProcess.Lifecycle.COMPLETED, restored.state().lifecycle());
            restored.tick();
            assertEquals(1, Harness.eventCommits);
            assertSame(recipe, Objects.requireNonNull(Harness.deferredPool).recipes().getFirst().recipe());
        }
    }

    @Test
    void realZenCompilerCombinesMixedProvidersWithoutReplacingSharedRecipeAndCodecHandles() throws Exception {
        Harness.combined = null;
        var compiled = compile("""
            import mods.prototype_eng.recipe.Requirement;
            import mods.prototype_eng.recipe.Recipe;
            import mods.prototype_eng.recipe.Pool;
            import tests.prototype_eng.Harness;
            var first = Recipe.create("combined_bridge:first", "v1", 2,
                [Requirement.resources("combined_bridge:io", [Harness.resource()], [Harness.resource(), Harness.resource()])]);
            var second = Recipe.create("combined_bridge:second", "v2", 3,
                [Requirement.energy("combined_bridge:energy", 0, 0, 0, 0, false)]);
            var simple = Pool.simple("combined_bridge:simple", "combined.simple", [first]);
            var general = Pool.create("combined_bridge:general", "combined.general", [first, second]);
            var combined = Pool.combine("combined_bridge:combined", "combined.title", [simple, general, simple]);
            Harness.captureCombined(combined, first, second);
            """, "combined_pools.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        var combined = Objects.requireNonNull(Harness.combined);
        var first = Objects.requireNonNull(Harness.combinedFirst);
        var second = Objects.requireNonNull(Harness.combinedSecond);
        var providers = Objects.requireNonNull(assertInstanceOf(CompositeRecipePool.class, combined.value())).pools();
        assertEquals(2, providers.size());
        assertInstanceOf(SimpleRecipePool.class, providers.getFirst());
        assertEquals(2, SimpleRecipePool.Entry.of(providers.getFirst().recipes().getFirst()).outputs().size());
        assertInstanceOf(DefaultRecipePool.class, providers.getLast());
        assertEquals(List.of(first, second), combined.recipes());
        var registry = new RecipeRegistry();
        registry.register(combined.value());
        var codecs = new RecipeProcessCodecs(combined.recipes().stream().map(ZenRecipe::codec).toList());
        registry.bindProcessCodecs(codecs);
        for (var recipe : combined.recipes()) registry.declareRevision(recipe.recipe(), recipe.revision());
        registry.freeze();
        assertEquals(List.of(first.recipe(), second.recipe()), registry.catalog().recipes());
        assertSame(first.codec(), codecs.snapshot().require(first.recipe()));
        assertSame(second.codec(), codecs.snapshot().require(second.recipe()));
        assertEquals("v2", registry.snapshot().revision(second.recipe()));
    }

    @Test
    void combiningSharedRecipesRejectsConflictingCodecOrRevisionBeforeRegistration() {
        var first = ZenRecipe.create("combined_conflict:recipe", "v1", 2, new ZenRequirement[0]);
        var original = ZenRecipePool.create("combined_conflict:first", "pool.first", new ZenRecipe[]{first});
        var anotherVersion = ZenRecipePool.create("combined_conflict:second", "pool.second", new ZenRecipe[]{new ZenRecipe(first.recipe(), "v2")});
        assertThrows(IllegalArgumentException.class, () -> ZenRecipePool.combine("combined_conflict:combined", "pool.combined",
            new ZenRecipePool[]{original, anotherVersion}));
        var anotherCodec = ZenRecipePool.create("combined_conflict:second", "pool.second", new ZenRecipe[]{new ZenRecipe(first.recipe(), "v1")});
        assertThrows(IllegalArgumentException.class, () -> ZenRecipePool.combine("combined_conflict:combined", "pool.combined",
            new ZenRecipePool[]{original, anotherCodec}));
        var sameCodec = ZenRecipePool.create("combined_conflict:second", "pool.second", new ZenRecipe[]{new ZenRecipe(first.codec())});
        var combined = ZenRecipePool.combine("combined_conflict:combined", "pool.combined", new ZenRecipePool[]{original, sameCodec});
        assertEquals(1, combined.recipes().size());
        assertSame(first, combined.recipes().getFirst());
        var anotherDefinition = ZenRecipePool.create("combined_conflict:second", "pool.second", new ZenRecipe[]{
            ZenRecipe.create("combined_conflict:recipe", "v1", 3, new ZenRequirement[0])});
        assertThrows(IllegalArgumentException.class, () -> ZenRecipePool.combine("combined_conflict:combined", "pool.combined",
            new ZenRecipePool[]{original, anotherDefinition}));
    }

    @Test
    void realZenScriptDataOperatorsAndIDataConversionsPreserveIndependentSnapshots() throws Exception {
        Harness.data = null;
        Harness.dataSnapshot = null;
        var compiled = compile("""
            import mods.prototype_eng.data.ComponentData;
            import tests.prototype_eng.Harness;
            var data = ComponentData.from({initial: 1});
            data["count"] = 2;
            data.flag = true;
            var snapshot = data.asIData();
            data["count"] = 7;
            data.flag = false;
            Harness.captureData(data, snapshot, data["count"] as int, data.flag.asBool(), data.getInt("absent", 11));
            """, "component_data.zs");
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        assertEquals(7, Objects.requireNonNull(Harness.data).getInt("count", 0));
        assertFalse(Harness.data.getBool("flag", true));
        assertEquals(7, Harness.scriptCount);
        assertFalse(Harness.scriptFlag);
        assertEquals(11, Harness.scriptDefault);
        var snapshot = Objects.requireNonNull(Harness.dataSnapshot).asMap();
        assertEquals(2, snapshot.get("count").asInt());
        assertTrue(snapshot.get("flag").asBool());
        assertEquals(1, snapshot.get("initial").asInt());

        var invalid = compile("""
            import mods.prototype_eng.data.ComponentData;
            ComponentData.from(5);
            """, "invalid_data.zs");
        assertEquals("", invalid.diagnostics());
        assertThrows(IllegalArgumentException.class, Objects.requireNonNull(invalid.module().getMain())::run);
    }

    @Test
    void realZenScriptDataExpansionsKeepNativeAndDynamicMemberPrecedence() throws Exception {
        Harness.data = null;
        var compiled = compile("""
            import mods.prototype_eng.data.ComponentData;
            import tests.prototype_eng.Harness;
            var data = ComponentData.from({expanded: 3});
            data.expanded = 9;
            data.dynamic = 5;
            Harness.captureData(data, data.asIData(), data.expanded, data.dynamic.asInt() == 5, data.length);
            """, "component_data_expansion.zs", DataExpansion.class);
        assertEquals("", compiled.diagnostics());
        Objects.requireNonNull(compiled.module().getMain()).run();
        var data = Objects.requireNonNull(Harness.data);
        assertEquals(3, data.getInt("expanded", 0));
        assertEquals(9, data.getInt("extensionValue", 0));
        assertEquals(5, data.getInt("dynamic", 0));
        assertEquals(9, Harness.scriptCount);
        assertTrue(Harness.scriptFlag);
        assertEquals(3, Harness.scriptDefault);
    }

    @Test
    void realZenScriptUpdatesPublishWithExactSnapshotAndReportManifestFailureWithoutRollback() throws Exception {
        var original = ZenRecipe.create("runtime_bridge:recipe", "v1", 2, new ZenRequirement[0]);
        var registry = new RecipeRegistry();
        registry.register(new DefaultRecipePool(new ResourceLocation("runtime_bridge", "pool"), "runtime_bridge.pool", List.of(original.recipe())));
        registry.declareRevision(original.recipe(), original.revision());
        var codecs = new RecipeProcessCodecs(List.of(original.codec()));
        registry.bindProcessCodecs(codecs);
        registry.freeze();
        var research = new ResearchRegistry();
        research.freeze();
        var extensions = new NetworkRecipeExtensions();
        extensions.publish(registry.snapshot(), research);
        try (var scheduler = new TaskScheduler(Thread.currentThread(), 1, 1);
             var updates = new RecipeDefinitionUpdates(registry, extensions, scheduler, UUID.randomUUID(), _ -> {
             })) {
            Harness.publisher = new ZenRecipeUpdates(updates);
            Harness.results.clear();
            var compiled = compile("""
                import mods.prototype_eng.recipe.Recipe;
                import tests.prototype_eng.Harness;
                var update = Harness.publisher();
                var next = Recipe.create("runtime_bridge:recipe", "v2", 4, []);
                Harness.captureTask(update.replace([next], "runtime_bridge:complete", "v2").onComplete(function(result) {
                    Harness.captureResult(result);
                }));
                var stale = Recipe.create("runtime_bridge:recipe", "stale", 6, []);
                update.replace([stale], "runtime_bridge:complete", "stale").onComplete(function(result) {
                    Harness.captureResult(result);
                });
                """, "live_updates.zs");
            assertEquals("", compiled.diagnostics());
            Objects.requireNonNull(compiled.module().getMain()).run();
            assertTrue(Objects.requireNonNull(Harness.task).done());
            assertFalse(Harness.task.failed());
            assertEquals(List.of("PUBLISHED", "REJECTED_STALE"), Harness.results.stream().map(ZenRecipeUpdateResult::status).toList());
            assertTrue(Harness.results.getFirst().published());
            assertEquals(updates.sessionId().toString(), Harness.results.getFirst().session());
            assertSame(original.codec(), codecs.snapshot().require(original.recipe()));
            var first = registry.snapshot();
            var key = new RecipeDeclarationKey(new ResourceLocation("runtime_bridge", "complete"), "v2");
            assertSame(first, RecipeDeclarations.INSTANCE.get(key));

            Harness.publisher = new ZenRecipeUpdates(updates);
            var duplicateKey = compile("""
                import mods.prototype_eng.recipe.Recipe;
                import tests.prototype_eng.Harness;
                var next = Recipe.create("runtime_bridge:recipe", "v3", 8, []);
                Harness.publisher().replace([next], "runtime_bridge:complete", "v2").onComplete(function(result) {
                    Harness.captureResult(result);
                });
                """, "duplicate_manifest.zs");
            assertEquals("", duplicateKey.diagnostics());
            Objects.requireNonNull(duplicateKey.module().getMain()).run();
            var failure = Harness.results.getLast();
            assertEquals("NOTIFICATION_FAILED", failure.status());
            assertTrue(failure.published());
            assertTrue(failure.failure().contains("already binds another snapshot"));
            assertEquals("v3", registry.snapshot().revision(registry.catalog().recipes().getFirst()));
            assertSame(first, RecipeDeclarations.INSTANCE.get(key));
            assertFalse(scheduler.status().faulted());
            updates.stopAccepting();
            var refused = Harness.publisher.replace(new ZenRecipe[]{
                ZenRecipe.create("runtime_bridge:recipe", "v4", 9, new ZenRequirement[0])
            }, "runtime_bridge:complete", "v4").result();
            assertEquals("REJECTED_SESSION", Objects.requireNonNull(refused).status());
            assertFalse(refused.published());
        }
    }

    private static final class IsolatedRecipeRegistration implements AutoCloseable {
        private final Object phase;
        private final Field declarations;
        private final Field sealed;
        private final Object previousDeclarations;
        private final boolean previousSealed;

        private IsolatedRecipeRegistration() throws ReflectiveOperationException {
            var field = DefinitionRegistrations.class.getDeclaredField("RECIPES");
            field.setAccessible(true);
            phase = field.get(null);
            declarations = phase.getClass().getDeclaredField("declarations");
            sealed = phase.getClass().getDeclaredField("sealed");
            declarations.setAccessible(true);
            sealed.setAccessible(true);
            previousDeclarations = declarations.get(phase);
            previousSealed = sealed.getBoolean(phase);
            declarations.set(phase, new ObjectArrayList<>());
            sealed.setBoolean(phase, false);
        }

        private void dispatch(RecipeRegistry registry) {
            DefinitionRegistrations.dispatch(new RecipeRegistrationEvent(registry, new NetworkRecipeExtensions()));
        }

        @Override
        public void close() throws IllegalAccessException {
            declarations.set(phase, previousDeclarations);
            sealed.setBoolean(phase, previousSealed);
        }
    }

    private record Compiled(ZenModule module, String diagnostics) {
    }

    @ZenExpansion("mods.prototype_eng.data.ComponentData")
    @SuppressWarnings("unused") // Methods are resolved by the real ZenScript compiler.
    public static final class DataExpansion {
        @ZenGetter("expanded")
        public static int expanded(ZenComponentData data) {
            return data.getInt("extensionValue", 0);
        }

        @ZenSetter("expanded")
        public static void expanded(ZenComponentData data, int value) {
            data.setInt("extensionValue", value);
        }

        @ZenGetter("length")
        public static int length(ZenComponentData data) {
            throw new AssertionError("Native data members must take precedence over expansions");
        }
    }

    private record Captured(ZenRecipeBindings names, ZenRecipe oldRecipe, ZenRecipe newRecipe, ZenRequirement target,
                            ZenRequirement dynamic, ZenMatcher oldMatcher, ZenMatcher newMatcher,
                            ZenOverlayModifier oldOverlay, ZenOverlayModifier newOverlay) {
    }

    private record AuxiliaryPools(ZenRecipePool original, ZenRecipePool added, ZenRecipePool replaced,
                                  ZenRecipePool cleared) {
    }

    @SuppressWarnings("unused")
    @ZenClass("tests.prototype_eng.Harness")
    public static final class Harness {
        private static final ObjectArrayList<ZenRecipeUpdateResult> results = new ObjectArrayList<>();
        private static final ObjectArrayList<ZenRecipePool> importedFactories = new ObjectArrayList<>();
        private static final FloatArrayList experiences = new FloatArrayList();
        private static Captured captured;
        private static ZenRecipeBindings earlyNames;
        private static ZenComponentData data;
        private static IData dataSnapshot;
        private static int scriptCount;
        private static boolean scriptFlag;
        private static int scriptDefault;
        private static ZenRecipeUpdates publisher;
        private static ZenRecipeUpdateTask task;
        private static ZenRecipePool combined;
        private static ZenRecipe combinedFirst;
        private static ZenRecipe combinedSecond;
        private static AuxiliaryPools auxiliary;
        private static int importReads;
        private static int importCalls;
        private static final Object2ObjectOpenHashMap<String, Thread> callbackThreads = new Object2ObjectOpenHashMap<>();

        @ZenMethod
        public static void mark(String name) {
            callbackThreads.put(name, Thread.currentThread());
        }

        private static int eventCommits;
        private static int eventRollbacks;
        private static ZenRecipePool deferredPool;
        private static ZenRecipePool configuredFactory;
        private static ZenRecipePool secondImportedFactory;
        private static ZenRecipe editedRecipe;
        private static boolean editQueriesPassed;
        private static ZenText basicText;
        private static ZenText customText;
        private static byte[] packetWritten;

        @ZenMethod
        public static ZenResource editInput() {
            return new ZenResource(Objects.requireNonNull(AEItemKey.of(new ItemStack(Items.IRON_INGOT))), 1);
        }

        @ZenMethod
        public static ZenResource editOutput() {
            return new ZenResource(Objects.requireNonNull(AEItemKey.of(new ItemStack(Items.GOLD_INGOT))), 1);
        }

        @ZenMethod
        public static void captureBasicText(ZenText text) {
            basicText = text;
        }

        @ZenMethod
        public static void captureCustomText(ZenText text) {
            customText = text;
        }

        @ZenMethod
        public static void capturePacket(ZenPacketType packet,
                                         ZenPacketWriter writer) {
            packetWritten = packet.value().decode(packet.encode(writer));
        }

        @ZenMethod
        public static void captureEditedRecipe(ZenRecipe recipe, boolean queriesPassed) {
            editedRecipe = recipe;
            editQueriesPassed = queriesPassed;
        }

        @ZenMethod
        public static void captureExperience(float experience) {
            experiences.add(experience);
        }

        @ZenMethod
        public static void captureImportedFactory(ZenRecipePool pool) {
            importedFactories.add(pool);
        }

        @ZenMethod
        public static void captureConfiguredFactory(ZenRecipePool pool) {
            configuredFactory = pool;
        }

        @ZenMethod
        public static void captureSecondImportedFactory(ZenRecipePool pool) {
            secondImportedFactory = pool;
        }

        @ZenMethod
        public static ZenRecipePool imported(ZenRecipeCreateCallback onCreate) {
            var pool = ImportedRecipePool.withoutContext(new ResourceLocation("deferred_bridge", "source"), "title", () -> {
                importReads++;
                return List.of(new RecipeBuilder(new ResourceLocation("deferred_bridge", "accepted"), 2),
                    new RecipeBuilder(new ResourceLocation("deferred_bridge", "rejected"), 2));
            }, recipe -> onCreate.create(new ZenRecipeBuilder(recipe)));
            return ZenRecipePool.imported(pool, "v1");
        }

        @ZenMethod
        public static void importCalled() {
            importCalls++;
        }

        @ZenMethod
        public static void commitEvent() {
            eventCommits++;
        }

        @ZenMethod
        public static void rollbackEvent() {
            eventRollbacks++;
        }

        @ZenMethod
        public static void captureDeferred(ZenRecipeBindings names, ZenRecipePool pool) {
            earlyNames = names;
            deferredPool = pool;
        }

        @ZenMethod
        public static void captureEarly(ZenRecipeBindings names) {
            earlyNames = names;
        }

        @ZenMethod
        public static void captureData(ZenComponentData value, IData snapshot, int count, boolean flag, int defaultValue) {
            data = value;
            dataSnapshot = snapshot;
            scriptCount = count;
            scriptFlag = flag;
            scriptDefault = defaultValue;
        }

        @ZenMethod
        public static ZenRecipeUpdates publisher() {
            return publisher;
        }

        @ZenMethod
        public static void captureTask(ZenRecipeUpdateTask value) {
            task = value;
        }

        @ZenMethod
        public static void captureResult(ZenRecipeUpdateResult result) {
            results.add(result);
        }

        @ZenMethod
        public static ZenResource resource() {
            return new ZenResource(KEY, 1);
        }

        @ZenMethod
        public static ZenRecipe auxiliaryRecipe() {
            var recipe = SimpleRecipePool.Entry.create(new ResourceLocation("auxiliary_bridge", "recipe"), 1,
                new GenericStack(KEY, 1), List.of(), Set.of()).recipe();
            var codec = RecipeProcessNbt.builder(recipe, "shared-input-v1")
                                        .resources(new ResourceKeyNbt(id -> id.equals(KEY_TYPE.getId()) ? KEY_TYPE : null))
                                        .component(AUXILIARY_DATA, new ProcessComponentCodec<>() {
                                            @Override
                                            public NBTTagCompound encode(RecipeProcess process, int[] component) {
                                                var tag = new NBTTagCompound();
                                                tag.setInteger("Value", component[0]);
                                                return tag;
                                            }

                                            @Override
                                            public void restore(RecipeProcess process, int[] component, NBTTagCompound data) {
                                                component[0] = data.getInteger("Value");
                                            }
                                        })
                                        .validator(process -> {
                                            if (Objects.requireNonNull(process.components().get(AUXILIARY_DATA))[0] < 0)
                                                throw new IllegalArgumentException("Invalid saved auxiliary component");
                                        }).build();
            return new ZenRecipe(codec);
        }

        @ZenMethod
        public static void captureAuxiliary(ZenRecipePool original, ZenRecipePool added, ZenRecipePool replaced, ZenRecipePool cleared) {
            auxiliary = new AuxiliaryPools(original, added, replaced, cleared);
        }

        @ZenMethod
        public static void captureCombined(ZenRecipePool pool, ZenRecipe first, ZenRecipe second) {
            combined = pool;
            combinedFirst = first;
            combinedSecond = second;
        }

        @ZenMethod
        public static void capture(ZenRecipeBindings names, ZenRecipe oldRecipe, ZenRecipe newRecipe, ZenRequirement target,
                                   ZenRequirement dynamic, ZenMatcher oldMatcher, ZenMatcher newMatcher,
                                   ZenOverlayModifier oldOverlay, ZenOverlayModifier newOverlay) {
            captured = new Captured(names, oldRecipe, newRecipe, target, dynamic, oldMatcher, newMatcher, oldOverlay, newOverlay);
        }
    }

    private static final class TestKeyType extends AEKeyType {
        private TestKeyType() {
            super(new ResourceLocation("bridge", "resource"), TestKey.class, new TextComponentString("resource"));
        }

        @Override
        public AEKey readFromPacket(PacketBuffer input) {
            throw new UnsupportedOperationException("No game network in this script fixture");
        }

        @Override
        public AEKey loadKeyFromTag(NBTTagCompound tag) {
            return KEY;
        }
    }

    private static final class TestKey extends AEKey {
        @Override
        public AEKeyType getType() {
            return KEY_TYPE;
        }

        @Override
        public AEKey dropSecondary() {
            return this;
        }

        @Override
        public Object getPrimaryKey() {
            return KEY_TYPE;
        }

        @Override
        public ResourceLocation getId() {
            return new ResourceLocation("bridge", "key");
        }

        @Override
        public Object getReadOnlyStack() {
            return this;
        }

        @Override
        public NBTTagCompound toTag() {
            return new NBTTagCompound();
        }

        @Override
        public NBTBase get(String componentId) {
            return null;
        }

        @Override
        protected ITextComponent computeDisplayName() {
            return new TextComponentString("key");
        }

        @Override
        public void writeToPacket(PacketBuffer output) {
            throw new UnsupportedOperationException("No game network in this script fixture");
        }
    }
}
