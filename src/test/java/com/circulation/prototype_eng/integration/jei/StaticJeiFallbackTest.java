package com.circulation.prototype_eng.integration.jei;

import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.client.jei.JeiRecipeDisplay;
import com.circulation.prototype_eng.api.client.jei.RecipeJeiDisplays;
import com.circulation.prototype_eng.api.client.jei.RecipePoolJeiPage;
import com.circulation.prototype_eng.api.client.jei.RecipePoolJeiRecipe;
import com.circulation.prototype_eng.api.client.jei.RecipePoolJeiRegistry;
import com.circulation.prototype_eng.api.client.jei.StaticJeiTestViews;
import com.circulation.prototype_eng.api.recipe.DefaultRecipePool;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipePool;
import com.circulation.prototype_eng.api.recipe.RecipeRegistry;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.localization.JeiText;
import com.circulation.prototype_eng.testsupport.TestResources.Key;
import com.circulation.prototype_eng.testsupport.TestResources.KeyType;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
class StaticJeiFallbackTest {
    private static final KeyType TYPE = new KeyType("static_jei_fallback");
    private static final RecipeJeiDisplays.Provider<ResourceRequirement> PROVIDER = (recipe, requirement, builder) -> {
        for (var input : requirement.payload().inputs()) builder.resource(input, JeiRecipeDisplay.Role.INPUT);
        builder.information(JeiRecipeDisplay.Text.of(JeiText.CustomRequirement, recipe.durationTicks()));
    };

    private static ResourceLocation id(String name) {
        return new ResourceLocation("static_jei_fallback", name);
    }

    private static MachineRecipe recipe(String name, long amount) {
        return new MachineRecipe(id(name), 20, List.of(RecipeRequirements.RESOURCES.requirement(id(name + "_io"),
            new ResourceRequirement(List.of(new GenericStack(new Key(TYPE, name), amount)), List.of()))));
    }

    private static RecipePool pool(String name, MachineRecipe recipe) {
        return new DefaultRecipePool(id(name), "static.jei.pool", List.of(recipe));
    }

    private static RecipeRegistry.Snapshot snapshot(RecipePool... pools) {
        var registry = new RecipeRegistry();
        for (var pool : pools) {
            registry.register(pool);
            for (var recipe : pool.recipes()) registry.declareRevision(recipe, "v1");
        }
        registry.freeze(List.of());
        return registry.snapshot();
    }

    private static RecipeJeiDisplays displays(RecipeJeiDisplays.Provider<ResourceRequirement> provider) {
        var displays = new RecipeJeiDisplays();
        displays.register(RecipeRequirements.RESOURCES, provider);
        displays.freeze();
        return displays;
    }


    @Test
    void frozenBaselineUsesMeasuredReferencesForDefaultAndLegacyStaticWrappers() {
        var renderer = new PageRenderer(true);
        var initial = renderer.wrappers;
        var display = initial.getFirst().display();
        assertNotSame(display, renderer.baseline.displays().snapshot(List.of(renderer.defaultRecipe)).describe(renderer.defaultRecipe));
        assertTrue(renderer.showLocalStatic().ready());
        assertSame(display, renderer.wrappers.getFirst().display());
        assertSame(initial.getLast().display(), renderer.wrappers.getLast().display());
        assertSame(renderer.baseline.snapshot().orderedPools().getFirst(), renderer.pages.pages().getFirst().pool());
        assertFalse(initial.getFirst().isCurrent());
        assertFalse(initial.getLast().isCurrent());
        assertTrue(renderer.wrappers.stream().allMatch(RecipePoolJeiRecipe::isCurrent));
    }


    @Test
    void categoryReconstructionMeasuresOneNewSourceAndRetainsTheOriginalLocalCatalog() {
        var renderer = new PageRenderer(true);
        var oldWrappers = renderer.wrappers;
        var originalCatalog = renderer.baseline.snapshot();
        renderer.rebuild();
        assertSame(originalCatalog, renderer.baseline.snapshot());
        assertNotSame(oldWrappers.getFirst().page(), renderer.wrappers.getFirst().page());
        assertNotSame(oldWrappers.getLast().page(), renderer.wrappers.getLast().page());
        assertNotSame(oldWrappers.getFirst().display(), renderer.wrappers.getFirst().display());
        assertTrue(renderer.wrappers.stream().allMatch(RecipePoolJeiRecipe::isCurrent));
    }



    @Test
    void opaquePageRefusesChangedPoolsProvidersAndUnconfirmedData() {
        var renderer = new PageRenderer(true);
        var recipes = renderer.pages.ownedRecipes(renderer.baseline.snapshot().orderedPools());
        var reused = renderer.baseline.displays().snapshot(recipes, renderer.previousProviders, renderer.measured);
        assertNotNull(PrototypeJeiPlugin.prepareStaticPages(renderer.pages.pages(), renderer.baseline.snapshot(), reused, renderer.measured, true));
        assertNull(PrototypeJeiPlugin.prepareStaticPages(renderer.pages.pages(), renderer.baseline.snapshot(), reused, renderer.measured, false));
        RecipeJeiDisplays.Provider<ResourceRequirement> changedProvider = (_, _, builder) ->
            builder.information(JeiRecipeDisplay.Text.of(JeiText.End));
        var changedSource = displays(changedProvider);
        var changed = changedSource.snapshot(recipes, renderer.previousProviders, renderer.measured);
        assertNotSame(renderer.measured.describe(renderer.customRecipe), changed.describe(renderer.customRecipe));
        assertNull(PrototypeJeiPlugin.prepareStaticPages(renderer.pages.pages(), renderer.baseline.snapshot(), changed, renderer.measured,
            changedSource.sameProviders(renderer.previousProviders)));
        var replacementRecipe = recipe("custom_recipe", 7);
        var replacementPool = pool("legacy", replacementRecipe);
        var replacement = snapshot(renderer.baseline.snapshot().orderedPools().getFirst(), replacementPool);
        var replacedRecipes = renderer.pages.ownedRecipes(replacement.orderedPools());
        var replaced = renderer.baseline.displays().snapshot(replacedRecipes, renderer.previousProviders, renderer.measured);
        assertNotSame(renderer.measured.describe(renderer.customRecipe), replaced.describe(replacementRecipe));
        assertNull(PrototypeJeiPlugin.prepareStaticPages(renderer.pages.pages(), replacement, replaced, renderer.measured, true));
    }

    /**
     * Native calls are omitted; all display, default Data, legacy cache, wrapper and token work is real.
     */
    private static final class PageRenderer {
        private final boolean legacy;
        private final MachineRecipe defaultRecipe = recipe("default_recipe", 1);
        private final MachineRecipe customRecipe = recipe("custom_recipe", 2);
        private PrototypeJeiPlugin.Definitions baseline;
        private RecipePoolJeiRegistry pages;
        private RecipeJeiDisplays previousProviders;
        private RecipeJeiDisplays.Snapshot measured;
        private List<RecipePoolJeiRecipe> wrappers;
        private RecipePoolJeiRecipe.DisplayToken token;
        private boolean pageDataCurrent;

        private PageRenderer(boolean legacy) {
            this.legacy = legacy;
            var local = legacy ? snapshot(pool("default", defaultRecipe), pool("legacy", customRecipe))
                : snapshot(pool("default", defaultRecipe));
            baseline = new PrototypeJeiPlugin.Definitions(local, displays(PROVIDER).frozenCopy());
            rebuild();
        }

        private void rebuild() {
            var source = displays(PROVIDER);
            var selected = new PrototypeJeiPlugin.Definitions(baseline.snapshot(), source);
            measured = source.capture(RecipePoolJeiRegistry.recipesForOwnPages(selected.snapshot().orderedPools(), Set.of()));
            pages = new RecipePoolJeiRegistry();
            if (legacy) {
                var customPool = selected.snapshot().pools().get(id("legacy"));
                pages.register(customPool.id(), StaticJeiTestViews.legacyPage(customPool, measured));
            }
            pages.freeze(selected.snapshot().orderedPools(), pool -> StaticJeiTestViews.page(pool, measured), measured);
            var initial = new ObjectArrayList<RecipePoolJeiRecipe>();
            for (var page : pages.pages())
                for (var recipe : page.pool().recipes()) {
                    var display = measured.describe(recipe);
                    assertSame(source.describe(recipe), display);
                    initial.add(page.createRecipe(recipe, display, StaticJeiTestViews.ingredients(display)));
                }
            baseline = new PrototypeJeiPlugin.Definitions(baseline.snapshot(), source.frozenCopy());
            previousProviders = source.frozenCopy();
            publish(initial);
        }

        public PrototypeJeiPlugin.ApplyResult showLocalStatic() {
            var recipes = pages.ownedRecipes(baseline.snapshot().orderedPools());
            var descriptions = baseline.displays().snapshot(recipes, previousProviders, measured);
            var updates = PrototypeJeiPlugin.prepareStaticPages(pages.pages(), baseline.snapshot(), descriptions, measured,
                pageDataCurrent && baseline.displays().sameProviders(previousProviders));
            return install(baseline, descriptions, updates);
        }

        private PrototypeJeiPlugin.ApplyResult install(PrototypeJeiPlugin.Definitions definitions,
                                                            RecipeJeiDisplays.Snapshot descriptions, @Nullable List<RecipePoolJeiPage.PreparedUpdate> updates) {
            if (updates == null) return new PrototypeJeiPlugin.ApplyResult(false, false, "Page refused update");
            var next = new ObjectArrayList<RecipePoolJeiRecipe>();
            for (var update : updates)
                for (var recipe : update.pool().recipes()) {
                    var display = descriptions.describe(recipe);
                    next.add(update.createRecipe(recipe, display, StaticJeiTestViews.ingredients(display)));
                }
            pageDataCurrent = false;
            for (var update : updates) update.apply();
            measured = descriptions;
            previousProviders = definitions.displays().frozenCopy();
            publish(next);
            return new PrototypeJeiPlugin.ApplyResult(true, false, "Ready");
        }

        private void publish(List<RecipePoolJeiRecipe> next) {
            if (token != null) token.revoke();
            token = new RecipePoolJeiRecipe.DisplayToken();
            for (var wrapper : next) wrapper.bindDisplayToken(token);
            token.activate();
            wrappers = next;
            pageDataCurrent = true;
        }

    }
}
