package com.circulation.prototype_eng.integration.recipeimport.ae2;

import ae2.api.config.PowerMultiplier;
import ae2.api.config.PowerUnit;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.matching.NamedResourceMatcher;
import com.circulation.prototype_eng.api.recipe.probability.ResourceChance;
import com.circulation.prototype_eng.api.recipe.requirement.DynamicInputGroup;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourcePresenceRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import com.circulation.prototype_eng.integration.recipeimport.RegisteredRecipeImports;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraftforge.fluids.Fluid;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

final class AeImportSupport {
    private AeImportSupport() {
    }

    static long fe(double ae) {
        return RecipeImportSupport.energy(PowerUnit.AE.convertTo(PowerUnit.FE, PowerMultiplier.CONFIG.multiply(ae)));
    }

    static ItemStack[] examples(Ingredient ingredient) {
        var examples = ingredient.getMatchingStacks();
        var copy = new ItemStack[examples.length];
        for (int i = 0; i < examples.length; i++) copy[i] = examples[i].copy();
        return copy;
    }

    static String ingredientKey(Ingredient source) {
        var values = new ObjectArrayList<String>();
        for (var stack : source.getMatchingStacks()) values.add(RegisteredRecipeImports.stackKey(stack));
        values.sort(null);
        return source.getClass().getName() + values;
    }

    static String ingredientsKey(Iterable<Ingredient> ingredients) {
        var key = new StringBuilder();
        for (var ingredient : ingredients) key.append('|').append(ingredientKey(ingredient));
        return key.toString();
    }

    static String stateKey(IBlockState state) {
        return NBTUtil.writeBlockState(new NBTTagCompound(), state).toString();
    }

    static ItemStack blockStack(IBlockState state) {
        var block = state.getBlock();
        var item = Item.getItemFromBlock(block);
        return new ItemStack(item, 1, item.getHasSubtypes() ? block.getMetaFromState(state) : 0);
    }

    static DynamicInputGroup ingredient(RecipeBuilder recipe, String name, Ingredient ingredient, long amount) {
        return itemGroup(recipe, name, Arrays.asList(ingredient.getMatchingStacks()), ingredient::apply, amount);
    }

    static DynamicInputGroup itemGroup(RecipeBuilder recipe, String name, Iterable<ItemStack> examples,
                                       Predicate<ItemStack> matches, long amount) {
        var keys = new ObjectLinkedOpenHashSet<AEKey>();
        for (var stack : examples) {
            var key = AEItemKey.of(stack);
            if (key != null) keys.add(key);
        }
        if (keys.isEmpty()) throw new IllegalArgumentException("No display items for AE ingredient " + name);
        return group(recipe, name, new ObjectArrayList<>(keys), key -> key instanceof AEItemKey item && matches.test(item.toStack(1)), amount);
    }

    static DynamicInputGroup group(RecipeBuilder recipe, String name, List<AEKey> examples, Predicate<AEKey> matches, long amount) {
        return new DynamicInputGroup(new NamedResourceMatcher(RecipeImportSupport.id(recipe.id(), name), (key, _) -> matches.test(key)),
            examples.getFirst(), amount, examples, Integer.MAX_VALUE);
    }

    static void resources(RecipeBuilder recipe, List<GenericStack> fixed, List<DynamicInputGroup> groups, List<GenericStack> outputs) {
        resources(recipe, fixed, groups, outputs, ResourceChance.ALWAYS);
    }

    static void resources(RecipeBuilder recipe, List<GenericStack> fixed, List<DynamicInputGroup> groups, List<GenericStack> outputs,
                          ResourceChance chance) {
        recipe.addRequirement(RecipeRequirements.RESOURCES.requirement(RecipeImportSupport.requirementId(recipe, "resources"),
            new ResourceRequirement(fixed, List.of(), List.of(), outputs, false, chance, null, List.of(), groups)));
    }

    static void presence(RecipeBuilder recipe, List<GenericStack> fixed, List<DynamicInputGroup> groups) {
        recipe.addRequirement(RecipeRequirements.RESOURCE_PRESENCE.requirement(RecipeImportSupport.requirementId(recipe, "catalyst"),
            new ResourcePresenceRequirement(new ResourceRequirement(fixed, List.of(), List.of(),
                List.of(), false, ResourceChance.ALWAYS, null, List.of(), groups))));
    }

    static GenericStack item(Item item) {
        return new GenericStack(Objects.requireNonNull(AEItemKey.of(item)), 1);
    }

    static boolean removeOutput(List<GenericStack> outputs, AEKey key, long amount) {
        long available = 0;
        for (var output : outputs) {
            if (key.equals(output.what())) available = Math.addExact(available, output.amount());
        }
        if (available < amount) return false;
        var cursor = outputs.listIterator();
        while (amount > 0 && cursor.hasNext()) {
            var output = cursor.next();
            if (!key.equals(output.what())) continue;
            long removed = Math.min(output.amount(), amount);
            if (removed == output.amount()) cursor.remove();
            else cursor.set(new GenericStack(key, output.amount() - removed));
            amount -= removed;
        }
        return true;
    }

    static String fluidName(@Nullable Fluid fluid) {
        return fluid == null ? "" : fluid.getName();
    }
}
