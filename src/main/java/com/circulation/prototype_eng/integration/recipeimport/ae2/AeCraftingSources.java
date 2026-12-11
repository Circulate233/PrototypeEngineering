package com.circulation.prototype_eng.integration.recipeimport.ae2;

import ae2.api.config.Actionable;
import ae2.api.implementations.items.IAEItemPowerStorage;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.AEKey2LongMap;
import ae2.api.stacks.GenericStack;
import ae2.api.storage.StorageCells;
import ae2.api.upgrades.IUpgradeableItem;
import ae2.core.definitions.AEBlocks;
import ae2.items.tools.powered.AbstractPortableCell;
import ae2.recipes.game.StorageCellDisassemblyRecipe;
import ae2.recipes.game.StorageCellUpgradeRecipe;
import ae2.recipes.quartzcutting.QuartzCuttingRecipe;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ae2.QuartzCuttingRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.ae2.StorageCellDisassemblyRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.ae2.StorageCellUpgradeRecipePool;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.requirement.DynamicInputGroup;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import com.circulation.prototype_eng.integration.recipeimport.RegisteredRecipeImports;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;

public final class AeCraftingSources {
    private AeCraftingSources() {
    }

    public static List<MachineRecipe> quartzCutting(ResourceLocation pool, @Nullable QuartzCuttingRecipePool.OnCreate callback) {
        return crafting(pool, "quartz_cutting", QuartzCuttingRecipe.class, AeCraftingSources::cuttingRecipe,
            callback == null ? null : (recipe, sourceId, source) -> callback.create(recipe, sourceId, source.getIngredients().size(),
                source.getRecipeOutput().copy()));
    }

    static RecipeBuilder cuttingRecipe(ResourceLocation id, QuartzCuttingRecipe source) {
        var recipe = new RecipeBuilder(id, 1);
        var ingredients = source.getIngredients();
        var groups = new ObjectArrayList<DynamicInputGroup>(ingredients.size());
        for (var ingredient : ingredients)
            groups.add(AeImportSupport.ingredient(recipe, "ingredient/" + groups.size(), ingredient, 1));
        AeImportSupport.resources(recipe, List.of(), groups, List.of(RecipeImportSupport.item(source.getRecipeOutput())));
        recipe.onResults((process, consumed, outputs) -> {
            int parallel = RecipeParallelism.effective(process);
            var input = new ItemStack[consumed.size()];
            var amounts = new long[consumed.size()];
            for (int i = 0; i < input.length; i++) {
                var entry = consumed.get(i);
                input[i] = entry.what() instanceof AEItemKey key ? key.toStack(1) : ItemStack.EMPTY;
                amounts[i] = entry.amount();
            }
            var portions = new long[ingredients.size()][input.length];
            var candidates = new boolean[ingredients.size()][input.length];
            var searched = new boolean[input.length + ingredients.size()];
            for (int slot = 0; slot < portions.length; slot++) {
                for (int index = 0; index < input.length; index++)
                    candidates[slot][index] = !input[index].isEmpty() && ingredients.get(slot).apply(input[index]);
                long remaining = parallel;
                while (remaining > 0) {
                    Arrays.fill(searched, false);
                    long assigned = assign(slot, remaining, candidates, amounts, portions, searched);
                    if (assigned == 0) throw new IllegalStateException("Consumed stacks do not match AE quartz cutting recipe " + recipe.id());
                    remaining -= assigned;
                }
            }
            var grid = craftingInventory(ingredients.size());
            var cursors = new int[ingredients.size()];
            var returns = new AEKey2LongMap.OpenHashMap();
            for (int run = 0; run < parallel; run++) {
                for (int slot = 0; slot < portions.length; slot++) {
                    int index = cursors[slot];
                    while (portions[slot][index] == 0) index++;
                    portions[slot][index]--;
                    cursors[slot] = index;
                    grid.setInventorySlotContents(slot, input[index].copy());
                }
                for (var returned : source.getRemainingItems(grid)) {
                    if (!returned.isEmpty()) add(returns, returned);
                }
            }
            returns.forEachEntry((key, amount) -> outputs.add(new GenericStack(key, amount)));
        });
        return recipe;
    }

    private static long assign(int slot, long remaining, boolean[][] candidates, long[] available, long[][] portions,
                               boolean[] searched) {
        searched[available.length + slot] = true;
        for (int index = 0; index < available.length; index++) {
            if (searched[index] || !candidates[slot][index]) continue;
            searched[index] = true;
            if (available[index] > 0) {
                long used = Math.min(remaining, available[index]);
                available[index] -= used;
                portions[slot][index] += used;
                return used;
            }
            for (int earlier = 0; earlier < portions.length; earlier++) {
                if (searched[available.length + earlier] || portions[earlier][index] == 0) continue;
                long moved = assign(earlier, Math.min(remaining, portions[earlier][index]), candidates, available, portions, searched);
                if (moved == 0) continue;
                portions[earlier][index] -= moved;
                portions[slot][index] += moved;
                return moved;
            }
        }
        return 0;
    }

    public static List<MachineRecipe> storageCellUpgrade(ResourceLocation pool, @Nullable StorageCellUpgradeRecipePool.OnCreate callback) {
        return crafting(pool, "storage_cell_upgrade", StorageCellUpgradeRecipe.class, AeCraftingSources::cellUpgradeRecipe,
            callback == null ? null : (recipe, sourceId, source) -> callback.create(recipe, sourceId, new ItemStack(source.getInputCell()),
                new ItemStack(source.getInputComponent()), new ItemStack(source.getResultCell()), new ItemStack(source.getResultComponent())));
    }

    static RecipeBuilder cellUpgradeRecipe(ResourceLocation id, StorageCellUpgradeRecipe source) {
        var recipe = new RecipeBuilder(id, 1);
        var incoming = source.getInputCell();
        var incomingComponent = source.getInputComponent();
        var cell = AeImportSupport.itemGroup(recipe, "cell", List.of(new ItemStack(incoming)), stack -> stack.getItem() == incoming, 1);
        var paid = AeImportSupport.itemGroup(recipe, "component", List.of(new ItemStack(incomingComponent)),
            stack -> stack.getItem() == incomingComponent, 1);
        var preview = AeImportSupport.item(source.getResultCell());
        AeImportSupport.resources(recipe, List.of(), List.of(cell, paid), List.of(preview, AeImportSupport.item(source.getResultComponent())));
        recipe.onResults((process, inputs, outputs) -> {
            int parallel = RecipeParallelism.effective(process);
            if (!AeImportSupport.removeOutput(outputs, preview.what(), parallel)) return;
            var grid = craftingInventory(2);
            grid.setInventorySlotContents(1, new ItemStack(incomingComponent));
            long cells = parallel;
            long components = parallel;
            for (var input : inputs) {
                if (!(input.what() instanceof AEItemKey key)) continue;
                var item = key.toStack(1);
                if (item.getItem() == incoming && cells > 0) {
                    long used = Math.min(cells, input.amount());
                    grid.setInventorySlotContents(0, item);
                    var upgraded = RecipeImportSupport.item(source.getCraftingResult(grid));
                    outputs.add(new GenericStack(upgraded.what(), used));
                    cells -= used;
                } else if (item.getItem() == incomingComponent && components > 0) {
                    long used = Math.min(components, input.amount());
                    if (item.getItem().hasContainerItem(item)) {
                        var container = item.getItem().getContainerItem(item);
                        if (!container.isEmpty()) {
                            var returned = RecipeImportSupport.item(container);
                            outputs.add(new GenericStack(returned.what(), Math.multiplyExact(used, returned.amount())));
                        }
                    }
                    components -= used;
                }
            }
            if (cells != 0 || components != 0) throw new IllegalStateException("Missing AE storage cell upgrade inputs for " + recipe.id());
        });
        return recipe;
    }

    public static List<MachineRecipe> storageCellDisassembly(ResourceLocation pool, @Nullable StorageCellDisassemblyRecipePool.OnCreate callback) {
        var entries = new ObjectArrayList<Disassembly>();
        for (var item : ForgeRegistries.ITEMS) {
            if (!(item instanceof IUpgradeableItem)) continue;
            var components = StorageCellDisassemblyRecipe.getDisassemblyResult(null, item);
            if (!components.isEmpty()) entries.add(new Disassembly(item, components, item instanceof AbstractPortableCell));
        }
        return RegisteredRecipeImports.read("ae2", pool, "storage_cell_disassembly", entries,
            entry -> Objects.requireNonNull(entry.cell.getRegistryName()).toString(),
            AeCraftingSources::disassemblyRecipe, callback == null ? null : (recipe, sourceId, entry) -> {
                var components = new ItemStack[entry.components.size()];
                for (int i = 0; i < components.length; i++) components[i] = entry.components.get(i).copy();
                return callback.create(recipe, sourceId, new ItemStack(entry.cell), components, entry.portable);
            });
    }

    static RecipeBuilder disassemblyRecipe(ResourceLocation id, Disassembly entry) {
        var recipe = new RecipeBuilder(id, 1);
        var cell = AeImportSupport.itemGroup(recipe, "cell", List.of(new ItemStack(entry.cell)), stack -> {
            if (stack.getItem() != entry.cell) return false;
            var stored = StorageCells.getCellInventory(stack, null);
            return stored == null || stored.getAvailableStacks().isEmpty();
        }, 1);
        var products = new ObjectArrayList<GenericStack>(entry.components.size());
        for (var stack : entry.components) products.add(RecipeImportSupport.item(stack));
        AeImportSupport.resources(recipe, List.of(), List.of(cell), products);
        recipe.onResults((process, inputs, outputs) -> {
            var upgrades = (IUpgradeableItem) entry.cell;
            long remaining = RecipeParallelism.effective(process);
            var returned = new AEKey2LongMap.OpenHashMap();
            Item energyCell = entry.portable ? AEBlocks.ENERGY_CELL.item() : null;
            for (var input : inputs) {
                if (!(input.what() instanceof AEItemKey key) || key.getItem() != entry.cell) continue;
                long used = Math.min(remaining, input.amount());
                ItemStack stack = key.toStack(1);
                for (var upgrade : upgrades.getUpgrades(stack)) {
                    if (!upgrade.isEmpty()) {
                        var part = RecipeImportSupport.item(upgrade);
                        add(returned, part.what(), Math.multiplyExact(part.amount(), used));
                    }
                }
                if (entry.portable) {
                    double power = ((IAEItemPowerStorage) entry.cell).getAECurrentPower(stack);
                    if (power > 0) {
                        for (var component : entry.components) {
                            if (component.getItem() != energyCell || !(energyCell instanceof IAEItemPowerStorage target)) continue;
                            var charged = component.copy();
                            var original = RecipeImportSupport.item(component);
                            double remainder = target.injectAEPower(charged, power, Actionable.MODULATE);
                            if (power != remainder) {
                                long amount = Math.multiplyExact(original.amount(), used);
                                if (!AeImportSupport.removeOutput(outputs, original.what(), amount))
                                    throw new IllegalStateException("Missing energy cell for portable cell charge in " + recipe.id());
                                add(returned, RecipeImportSupport.item(charged).what(), amount);
                            }
                            power = remainder;
                            if (power <= 0) break;
                        }
                    }
                }
                remaining -= used;
                if (remaining == 0) break;
            }
            returned.forEachEntry((key, amount) -> outputs.add(new GenericStack(key, amount)));
        });
        return recipe;
    }

    private static void add(AEKey2LongMap.OpenHashMap returns, ItemStack stack) {
        var product = RecipeImportSupport.item(stack);
        add(returns, product.what(), product.amount());
    }

    private static void add(AEKey2LongMap.OpenHashMap returns, AEKey key, long amount) {
        if (amount > Long.MAX_VALUE - returns.getLong(key)) throw new ArithmeticException("AE crafting return quantity overflow");
        returns.addTo(key, amount);
    }

    private static InventoryCrafting craftingInventory(int slots) {
        return new InventoryCrafting(new Container() {
            @Override
            public boolean canInteractWith(@NotNull EntityPlayer player) {
                return false;
            }
        }, slots, 1);
    }

    private static <T extends IRecipe> List<MachineRecipe> crafting(ResourceLocation pool, String kind, Class<T> type,
                                                                    BiFunction<ResourceLocation, T, RecipeBuilder> converter,
                                                                    @Nullable RegisteredRecipeImports.Creation<T> callback) {
        var sources = new ObjectArrayList<T>();
        for (var recipe : ForgeRegistries.RECIPES) {
            if (type.isInstance(recipe)) sources.add(type.cast(recipe));
        }
        return RegisteredRecipeImports.read("ae2", pool, kind, sources, source -> Objects.requireNonNull(source.getRegistryName()).toString(),
            converter, callback == null ? null : (recipe, _, source) ->
                callback.create(recipe, Objects.requireNonNull(source.getRegistryName()).toString(), source));
    }

    record Disassembly(Item cell, List<ItemStack> components, boolean portable) {
    }
}
