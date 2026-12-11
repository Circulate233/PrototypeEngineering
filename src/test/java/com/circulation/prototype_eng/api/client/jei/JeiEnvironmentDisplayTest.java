package com.circulation.prototype_eng.api.client.jei;

import com.circulation.prototype_eng.api.client.jei.JeiEnvironmentIngredients.Entry;
import com.circulation.prototype_eng.api.recipe.DefaultRecipePool;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.requirement.EnergyRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.EnvironmentConditions;
import com.circulation.prototype_eng.api.recipe.requirement.EnvironmentConditions.Kind;
import com.circulation.prototype_eng.api.recipe.requirement.EnvironmentConditions.Weather;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.SelectiveRequirement;
import com.circulation.prototype_eng.integration.jei.RecipeInformationLayout;
import com.circulation.prototype_eng.localization.JeiText;
import com.circulation.prototype_eng.localization.RecipeText;
import mezz.jei.Internal;
import mezz.jei.api.IRecipeRegistry;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IIngredientType;
import mezz.jei.ingredients.IngredientBlacklistInternal;
import mezz.jei.ingredients.Ingredients;
import mezz.jei.recipes.RecipeCategoryComparator;
import mezz.jei.recipes.RecipeMap;
import mezz.jei.startup.ModIngredientRegistration;
import net.minecraft.client.resources.JeiTestLocale;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JeiEnvironmentDisplayTest {
    private static ResourceLocation id(String name) {
        return new ResourceLocation("fixture", name);
    }

    @Test
    void allEnvironmentKindsFitInOneNativeRowWithCompleteTooltips() {
        var registration = new Registration();
        JeiEnvironmentIngredients.register(registration);
        var type = JeiEnvironmentIngredients.TYPE;
        var allowedPhases = new int[]{0, 4};
        var recipe = new MachineRecipe(id("machine_recipe"), 80, List.of(
            RecipeRequirements.ENERGY.requirement(id("energy"), new EnergyRequirement(20, 5, 0, 0, false)),
            EnvironmentConditions.biome(id("biome"), new ResourceLocation("minecraft", "desert")),
            EnvironmentConditions.height(id("height"), 64, 98),
            EnvironmentConditions.height(id("higher"), 70, 88),
            EnvironmentConditions.time(id("time"), 23000, 1000),
            EnvironmentConditions.dimension(id("dimension"), -1, 0),
            EnvironmentConditions.moonPhase(id("moon"), allowedPhases),
            EnvironmentConditions.weather(id("clear"), Weather.CLEAR),
            RecipeRequirements.SELECTIVE.requirement(id("weather"), new SelectiveRequirement(List.of(
                EnvironmentConditions.weather(id("rain"), Weather.RAIN),
                EnvironmentConditions.weather(id("thunder"), Weather.THUNDER))))));
        allowedPhases[0] = 7;

        var displays = new RecipeJeiDisplays();
        displays.freeze();
        var display = displays.describe(recipe);
        assertTrue(display.resources().isEmpty());
        assertTrue(display.information().stream().allMatch(line -> line.energy() != null || line.text() == JeiText.Duration));

        var pool = new DefaultRecipePool(id("pool"), "fixture.pool", List.of(recipe));
        var page = JeiTestViews.page(pool, new JeiTestViews.Helper(), displays);
        var wrapper = page.createRecipe(recipe, display, new JeiRecipeIngredients(display, List.of(), List.of(), new JeiQueryIdentityIndex()));
        var ingredients = new JeiTestViews.Ingredients();
        wrapper.getIngredients(ingredients);
        var indexedKinds = ingredients.getInputs(type).stream().flatMap(List::stream).map(Entry::kind).toList();
        assertEquals(List.of(Kind.values()), indexedKinds);
        assertTrue(ingredients.getOutputs(type).isEmpty());

        var layout = new JeiTestViews.Layout();
        page.setRecipe(layout, wrapper, ingredients);
        var group = layout.group(type);
        assertEquals(indexedKinds.size(), group.slots.size());
        var measured = RecipeInformationLayout.measure(display, page.getBackground().getWidth(), JeiTestViews.FONT);
        int energy = measured.paragraphs().getLast().y() + measured.paragraphs().getLast().height();
        assertTrue(measured.environmentY() >= energy);
        int y = group.slots.get(0).y();
        for (int index = 0; index < indexedKinds.size(); index++) {
            var slot = group.slots.get(index);
            assertTrue(slot.input());
            assertEquals(y, slot.y());
            assertEquals(indexedKinds.get(index), slot.ingredients().getFirst().kind());
            if (index > 0) {
                var previous = group.slots.get(index - 1);
                assertTrue(slot.x() >= previous.x() + previous.width());
            }
            assertTrue(slot.x() + slot.width() <= page.getBackground().getWidth());
            assertTrue(slot.y() + slot.height() <= page.getBackground().getHeight());
        }
        var height = group.slots.get(indexedKinds.indexOf(Kind.HEIGHT)).ingredients().getFirst();
        var moon = group.slots.get(indexedKinds.indexOf(Kind.MOON_PHASE)).ingredients().getFirst();
        var thunder = group.slots.get(indexedKinds.indexOf(Kind.THUNDER)).ingredients().getFirst();
        JeiTestLocale.withTranslations(Map.of(
            JeiText.EnvironmentMoonPhase.getTranslationKey(), "Moon phase",
            RecipeText.EnvironmentMoonPhase.getTranslationKey(), "Requires %s",
            JeiText.EnvironmentHeight.getTranslationKey(), "Height",
            RecipeText.EnvironmentHeight.getTranslationKey(), "Between %s and %s",
            "jei.prototype_eng.moon_phase.0", "Full moon",
            "jei.prototype_eng.moon_phase.4", "New moon"), () -> {
                assertEquals(List.of("Height", "Between 64 and 98", "Between 70 and 88"), registration.tooltip.apply(height));
                assertEquals(List.of("Moon phase", "Requires Full moon, New moon"), registration.tooltip.apply(moon));
            });
        assertEquals(JeiText.Alternative, thunder.conditions().getFirst().context().getFirst().text());
    }

    @Test
    @SuppressWarnings("DataFlowIssue") // The headless registry never looks up formatted mod names.
    void nativeRecipeAndUsageFocusFindOnlyRecipesThatDeclareTheCondition() {
        var registration = new ModIngredientRegistration();
        JeiEnergyIngredients.register(registration);
        JeiEnvironmentIngredients.register(registration);
        var nativeIngredients = registration.createIngredientRegistry(null, new IngredientBlacklistInternal());
        var height = nativeIngredients.getAllIngredients(JeiEnvironmentIngredients.TYPE).stream()
            .filter(entry -> entry.kind() == Kind.HEIGHT).findFirst().orElseThrow();
        var withHeight = new MachineRecipe(id("height_recipe"), 60, List.of(EnvironmentConditions.height(id("height"), 100, 120)));
        var withTime = new MachineRecipe(id("time_recipe"), 60, List.of(EnvironmentConditions.night(id("night"))));
        var displays = new RecipeJeiDisplays();
        displays.freeze();
        var pool = new DefaultRecipePool(id("condition_pool"), "fixture.pool", List.of(withHeight, withTime));
        var page = JeiTestViews.page(pool, new JeiTestViews.Helper(), displays);
        var inputs = new RecipeMap(new RecipeCategoryComparator(List.of(page)), nativeIngredients);
        RecipePoolJeiRecipe heightWrapper;
        Internal.setIngredientRegistry(nativeIngredients);
        try {
            heightWrapper = indexRecipe(inputs, page, displays, withHeight);
            indexRecipe(inputs, page, displays, withTime);
        } finally {
            Internal.setIngredientRegistry(null);
        }
        assertEquals(List.of(page.getUid()), inputs.getRecipeCategories(height));
        assertEquals(List.of(heightWrapper), inputs.getRecipeWrappers(page, height));

        // Use HEI's actual input map without initializing its client configuration and vanilla items.
        var registry = (IRecipeRegistry) Proxy.newProxyInstance(IRecipeRegistry.class.getClassLoader(), new Class<?>[]{IRecipeRegistry.class},
            (_, method, arguments) -> switch (method.getName()) {
                case "createFocus" -> new TestFocus((IFocus.Mode) arguments[0], arguments[1]);
                case "getRecipeCategories" -> inputs.getRecipeCategories(inputValue(arguments[0])).contains(page.getUid()) ? List.of(page) : List.of();
                case "getRecipeWrappers" -> inputs.getRecipeWrappers((IRecipeCategory<?>) arguments[0], inputValue(arguments[1]));
                default -> throw new AssertionError(method);
            });
        var lookup = new JeiEnvironmentIngredients.Lookup(() -> registry);
        var fromSlot = JeiEnvironmentIngredients.recipeEntries(displays.describe(withHeight)).getFirst();
        assertEquals(List.of(page.getUid()), lookup.getRecipeCategoryUids(new TestFocus(IFocus.Mode.OUTPUT, fromSlot)));
        assertEquals(List.of(heightWrapper), lookup.getRecipeWrappers(page, new TestFocus(IFocus.Mode.OUTPUT, height)));
        assertTrue(lookup.getRecipeWrappers(page, new TestFocus(IFocus.Mode.INPUT, height)).isEmpty());
    }

    private static Object inputValue(Object request) {
        var focus = (IFocus<?>) request;
        assertEquals(IFocus.Mode.INPUT, focus.getMode());
        return focus.getValue();
    }

    private static RecipePoolJeiRecipe indexRecipe(RecipeMap inputs, RecipePoolJeiPage page, RecipeJeiDisplays displays, MachineRecipe recipe) {
        var display = displays.describe(recipe);
        var wrapper = page.createRecipe(recipe, display, new JeiRecipeIngredients(display, List.of(), List.of(), new JeiQueryIdentityIndex()));
        var ingredients = new Ingredients();
        wrapper.getIngredients(ingredients);
        inputs.addRecipe(wrapper, page, ingredients.getInputIngredients());
        return wrapper;
    }

    private record TestFocus(IFocus.Mode getMode, Object getValue) implements IFocus<Object> {
    }

    private static final class Registration extends ModIngredientRegistration {
        private Function<Entry, List<String>> tooltip;

        @Override
        @SuppressWarnings("DataFlowIssue") // The tooltip only needs the declared condition in this headless test.
        public <V> void register(@NotNull IIngredientType<V> type, @NotNull Collection<V> ingredients,
                                 @NotNull IIngredientHelper<V> helper, @NotNull IIngredientRenderer<V> renderer) {
            super.register(type, ingredients, helper, renderer);
            tooltip = ingredient -> renderer.getTooltip(null, type.getIngredientClass().cast(ingredient), ITooltipFlag.TooltipFlags.NORMAL);
        }
    }
}
