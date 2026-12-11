package com.circulation.prototype_eng.api.client.jei;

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
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.recipe.IIngredientType;
import mezz.jei.startup.ModIngredientRegistration;
import net.minecraft.client.resources.JeiTestLocale;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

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
    void environmentConditionsUseNativeSlotsBelowEnergyAndStayOutOfMaterials() {
        var registration = new Registration();
        JeiEnvironmentIngredients.register(registration);
        var type = registration.environmentType;
        var allowedPhases = new int[]{0, 4};
        var recipe = new MachineRecipe(id("machine_recipe"), 80, List.of(
            RecipeRequirements.ENERGY.requirement(id("energy"), new EnergyRequirement(20, 5, 0, 0, false)),
            EnvironmentConditions.biome(id("biome"), new ResourceLocation("minecraft", "desert")),
            EnvironmentConditions.height(id("height"), 64, 98),
            EnvironmentConditions.time(id("time"), 23000, 1000),
            EnvironmentConditions.dimension(id("dimension"), -1, 0),
            EnvironmentConditions.moonPhase(id("moon"), allowedPhases),
            RecipeRequirements.SELECTIVE.requirement(id("weather"), new SelectiveRequirement(List.of(
                EnvironmentConditions.weather(id("rain"), Weather.RAIN),
                EnvironmentConditions.weather(id("thunder"), Weather.THUNDER))))));
        allowedPhases[0] = 7;

        var displays = new RecipeJeiDisplays();
        displays.freeze();
        var display = displays.describe(recipe);
        assertEquals(List.of(Kind.BIOME, Kind.HEIGHT, Kind.TIME, Kind.DIMENSION, Kind.MOON_PHASE, Kind.RAIN, Kind.THUNDER),
            display.environment().stream().map(icon -> icon.condition().kind()).toList());
        assertEquals(List.of("64", "98"), display.environment().get(1).condition().reason().arguments());
        assertEquals(RecipeText.EnvironmentTime.getTranslationKey(), display.environment().get(2).condition().reason().reason());
        assertEquals(List.of(0, 4), display.environment().get(4).condition().moonPhases());
        JeiTestLocale.withTranslations(Map.of(
            JeiText.EnvironmentMoonPhase.getTranslationKey(), "Moon phase",
            RecipeText.EnvironmentMoonPhase.getTranslationKey(), "Requires %s",
            "jei.prototype_eng.moon_phase.0", "Full moon",
            "jei.prototype_eng.moon_phase.4", "New moon"), () ->
            assertEquals(List.of("Moon phase", "Requires Full moon, New moon"), registration.tooltip.apply(display.environment().get(4))));
        assertEquals(JeiText.Alternative, display.environment().getLast().context().getFirst().text());
        assertTrue(display.resources().isEmpty());
        assertTrue(display.information().stream().allMatch(line -> line.energy() != null || line.text() == JeiText.Duration));

        var pool = new DefaultRecipePool(id("pool"), "fixture.pool", List.of(recipe));
        var page = JeiTestViews.page(pool, new JeiTestViews.Helper(), displays);
        var wrapper = page.createRecipe(recipe, display, new JeiRecipeIngredients(display, List.of(), List.of(), new JeiQueryIdentityIndex()));
        var ingredients = new JeiTestViews.Ingredients();
        wrapper.getIngredients(ingredients);
        assertEquals(display.environment(), ingredients.getInputs(type).stream().flatMap(List::stream).toList());
        assertTrue(ingredients.getOutputs(type).isEmpty());

        var layout = new JeiTestViews.Layout();
        page.setRecipe(layout, wrapper, ingredients);
        var group = layout.group(type);
        assertEquals(display.environment().size(), group.slots.size());
        var measured = RecipeInformationLayout.measure(display, page.getBackground().getWidth(), JeiTestViews.FONT);
        int energy = measured.paragraphs().getLast().y() + measured.paragraphs().getLast().height();
        for (int index = 0; index < measured.icons().size(); index++) {
            var icon = measured.icons().get(index);
            var slot = group.slots.get(index);
            assertTrue(icon.y() >= energy);
            assertTrue(slot.input());
            assertEquals(icon.x(), slot.x());
            assertEquals(List.of(icon.ingredient()), slot.ingredients());
            assertTrue(slot.y() + slot.height() <= page.getBackground().getHeight());
        }
    }

    private static final class Registration extends ModIngredientRegistration {
        private IIngredientType<?> environmentType;
        private Function<JeiRecipeDisplay.Environment, List<String>> tooltip;

        @Override
        @SuppressWarnings("DataFlowIssue") // The tooltip only needs the declared condition in this headless test.
        public <V> void register(@NotNull IIngredientType<V> type, @NotNull Collection<V> ingredients,
                                 @NotNull IIngredientHelper<V> helper, @NotNull IIngredientRenderer<V> renderer) {
            super.register(type, ingredients, helper, renderer);
            environmentType = type;
            tooltip = ingredient -> renderer.getTooltip(null, type.getIngredientClass().cast(ingredient), ITooltipFlag.TooltipFlags.NORMAL);
        }
    }
}
