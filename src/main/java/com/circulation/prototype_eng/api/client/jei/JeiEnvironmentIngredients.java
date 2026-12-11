package com.circulation.prototype_eng.api.client.jei;

import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.client.jei.JeiRecipeDisplay.Environment;
import com.circulation.prototype_eng.api.recipe.requirement.EnvironmentConditions.Kind;
import com.circulation.prototype_eng.client.render.GuiItemLighting;
import com.circulation.prototype_eng.localization.JeiText;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntImmutableList;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import mezz.jei.api.IRecipeRegistry;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.IModIngredientRegistration;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IIngredientType;
import mezz.jei.api.recipe.IRecipeRegistryPlugin;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.plugins.vanilla.ingredients.item.ItemStackRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;
import java.util.function.Supplier;

@SideOnly(Side.CLIENT)
public final class JeiEnvironmentIngredients {
    static final IIngredientType<Entry> TYPE = () -> Entry.class;
    private static final ResourceLocation ATLAS = new ResourceLocation(Tags.MOD_ID, "textures/gui/jei_environment.png");
    private static final ResourceLocation PORTAL_TEXTURE = new ResourceLocation("minecraft", "textures/blocks/portal.png");
    private static final IntImmutableList ALL_MOON_PHASES = IntImmutableList.of(0, 1, 2, 3, 4, 5, 6, 7);
    private static final List<Entry> ENTRIES = Arrays.stream(Kind.values())
        .map(kind -> new Entry(kind, List.of(), kind == Kind.MOON_PHASE ? ALL_MOON_PHASES : IntImmutableList.of())).toList();
    private static final Helper HELPER = new Helper();
    private static final Renderer RENDERER = new Renderer();
    private static boolean registered;

    private JeiEnvironmentIngredients() {
    }

    public static void register(IModIngredientRegistration registration) {
        registration.register(TYPE, ENTRIES, HELPER, RENDERER);
        registered = true;
    }

    public static boolean registered() {
        return registered;
    }

    public static List<Entry> recipeEntries(JeiRecipeDisplay display) {
        if (!registered || display.environment().isEmpty()) return List.of();
        var groups = new EnumMap<Kind, ObjectArrayList<Environment>>(Kind.class);
        for (var condition : display.environment())
            groups.computeIfAbsent(condition.condition().kind(), _ -> new ObjectArrayList<>()).add(condition);
        var entries = new ObjectArrayList<Entry>(groups.size());
        groups.forEach((kind, conditions) -> {
            var phases = IntImmutableList.of();
            if (kind == Kind.MOON_PHASE) {
                var combined = new IntArrayList();
                for (var condition : conditions) {
                    var allowed = condition.condition().moonPhases();
                    for (int index = 0; index < allowed.size(); index++) {
                        int phase = allowed.getInt(index);
                        if (!combined.contains(phase)) combined.add(phase);
                    }
                }
                phases = new IntImmutableList(combined);
            }
            entries.add(new Entry(kind, conditions, phases));
        });
        return entries;
    }

    public static void index(IIngredients target, JeiRecipeDisplay display) {
        if (!registered || display.environment().isEmpty()) return;
        var kinds = EnumSet.noneOf(Kind.class);
        for (var condition : display.environment()) kinds.add(condition.condition().kind());
        var entries = new ObjectArrayList<Entry>(kinds.size());
        for (var kind : kinds) entries.add(ENTRIES.get(kind.ordinal()));
        target.setInputs(TYPE, entries);
    }

    public static void slot(IRecipeLayout layout, int index, Entry ingredient, int x, int y) {
        var slots = layout.getIngredientsGroup(TYPE);
        slots.init(index, true, RENDERER, x, y, 18, 18, 1, 1);
        slots.set(index, ingredient);
    }

    public static void slot(IRecipeLayout layout, int index, Environment ingredient, int x, int y) {
        var condition = ingredient.condition();
        slot(layout, index, new Entry(condition.kind(), List.of(ingredient), condition.moonPhases()), x, y);
    }

    private static JeiText title(Kind kind) {
        return switch (kind) {
            case BIOME -> JeiText.EnvironmentBiome;
            case HEIGHT -> JeiText.EnvironmentHeight;
            case TIME -> JeiText.EnvironmentTime;
            case DIMENSION -> JeiText.EnvironmentDimension;
            case MOON_PHASE -> JeiText.EnvironmentMoonPhase;
            case CLEAR -> JeiText.EnvironmentClear;
            case RAIN -> JeiText.EnvironmentRain;
            case THUNDER -> JeiText.EnvironmentThunder;
        };
    }

    public record Entry(Kind kind, List<Environment> conditions, IntImmutableList moonPhases) {
        public Entry {
            conditions = List.copyOf(conditions);
        }
    }

    /** Opens the same condition usages when JEI requests recipes for an environment icon. */
    public record Lookup(Supplier<@Nullable IRecipeRegistry> registry) implements IRecipeRegistryPlugin {
        @Override
        public <V> @NotNull List<String> getRecipeCategoryUids(@NotNull IFocus<V> focus) {
            if (focus.getMode() != IFocus.Mode.OUTPUT || !(focus.getValue() instanceof Entry entry)) return List.of();
            var recipes = registry.get();
            if (recipes == null) return List.of();
            return recipes.getRecipeCategories(recipes.createFocus(IFocus.Mode.INPUT, entry)).stream()
                .map(IRecipeCategory::getUid).toList();
        }

        @Override
        public <T extends IRecipeWrapper, V> @NotNull List<T> getRecipeWrappers(@NotNull IRecipeCategory<T> category, @NotNull IFocus<V> focus) {
            if (focus.getMode() != IFocus.Mode.OUTPUT || !(focus.getValue() instanceof Entry entry)) return List.of();
            var recipes = registry.get();
            return recipes == null ? List.of() : recipes.getRecipeWrappers(category, recipes.createFocus(IFocus.Mode.INPUT, entry));
        }

        @Override
        public <T extends IRecipeWrapper> @NotNull List<T> getRecipeWrappers(@NotNull IRecipeCategory<T> category) {
            return List.of();
        }
    }

    private static final class Helper implements IIngredientHelper<Entry> {
        @Override
        public @Nullable Entry getMatch(Iterable<Entry> ingredients, @NotNull Entry target) {
            for (var ingredient : ingredients)
                if (ingredient.kind() == target.kind()) return ingredient;
            return null;
        }

        @Override
        public @NotNull String getDisplayName(@NotNull Entry ingredient) {
            return title(ingredient.kind()).getLocal();
        }

        @Override
        public @NotNull String getUniqueId(@NotNull Entry ingredient) {
            return Tags.MOD_ID + ":environment/" + getResourceId(ingredient);
        }

        @Override
        public @NotNull String getWildcardId(@NotNull Entry ingredient) {
            return getUniqueId(ingredient);
        }

        @Override
        public @NotNull String getModId(@NotNull Entry ingredient) {
            return Tags.MOD_ID;
        }

        @Override
        public @NotNull String getResourceId(@NotNull Entry ingredient) {
            return ingredient.kind().name().toLowerCase(Locale.ROOT);
        }

        @Override
        public @NotNull Entry copyIngredient(@NotNull Entry ingredient) {
            return ingredient;
        }

        @Override
        public @NotNull String getErrorInfo(@Nullable Entry ingredient) {
            return String.valueOf(ingredient);
        }
    }

    private static final class Renderer implements IIngredientRenderer<Entry> {
        @Override
        public void render(@NotNull Minecraft minecraft, int x, int y, @Nullable Entry ingredient) {
            if (ingredient == null) return;
            switch (ingredient.kind()) {
                case BIOME -> sprite(minecraft, x, y, 0, 1);
                case HEIGHT -> sprite(minecraft, x, y, 1, 1);
                case DIMENSION -> portal(minecraft, x, y);
                case CLEAR -> sprite(minecraft, x, y, 3, 1);
                case RAIN -> sprite(minecraft, x, y, 4, 1);
                case THUNDER -> sprite(minecraft, x, y, 5, 1);
                case MOON_PHASE -> {
                    long tick = minecraft.world == null ? 0 : minecraft.world.getTotalWorldTime();
                    var phases = ingredient.moonPhases();
                    int phase = phases.getInt(Math.floorMod(tick / 30, phases.size()));
                    sprite(minecraft, x, y, phase, 0);
                }
                case TIME -> Clock.render(minecraft, x, y);
            }
        }

        private static void sprite(Minecraft minecraft, int x, int y, int column, int row) {
            minecraft.getTextureManager().bindTexture(ATLAS);
            Gui.drawModalRectWithCustomSizedTexture(x, y, column * 16, row * 16, 16, 16, 128, 32);
        }

        private static void portal(Minecraft minecraft, int x, int y) {
            long tick = minecraft.world == null ? 0 : minecraft.world.getTotalWorldTime();
            int frame = Math.floorMod(tick, 32);
            minecraft.getTextureManager().bindTexture(PORTAL_TEXTURE);

            boolean blending = GL11.glIsEnabled(GL11.GL_BLEND);
            int sourceRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
            int destinationRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
            int sourceAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
            int destinationAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
            try {
                GlStateManager.enableBlend();
                GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
                GlStateManager.color(1, 1, 1, .8f);
                Gui.drawModalRectWithCustomSizedTexture(x, y, 0, frame * 16, 16, 16, 16, 512);
            } finally {
                GlStateManager.color(1, 1, 1, 1);
                GlStateManager.tryBlendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
                if (!blending) GlStateManager.disableBlend();
            }
        }

        @Override
        public @NotNull List<String> getTooltip(@NotNull Minecraft minecraft, @NotNull Entry ingredient, @NotNull ITooltipFlag flag) {
            var tooltip = new ObjectArrayList<String>();
            tooltip.add(HELPER.getDisplayName(ingredient));
            for (var entry : ingredient.conditions()) {
                var condition = entry.condition();
                var reason = condition.reason();
                if (condition.kind() == Kind.MOON_PHASE) {
                    var names = new StringJoiner(", ");
                    var phases = condition.moonPhases();
                    for (int i = 0; i < phases.size(); i++)
                        names.add(I18n.format("jei.prototype_eng.moon_phase." + phases.getInt(i)));
                    tooltip.add(I18n.format(reason.reason(), names.toString()));
                } else {
                    tooltip.add(I18n.format(reason.reason(), reason.arguments().toArray()));
                }
                for (var explanation : entry.context()) tooltip.add(explanation.local());
            }
            return tooltip;
        }
    }

    private static final class Clock {
        private static final ItemStack STACK = new ItemStack(Items.CLOCK);
        private static final ItemStackRenderer RENDERER = new ItemStackRenderer();

        private static void render(Minecraft minecraft, int x, int y) {
            int lighting = GuiItemLighting.capture();
            boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
            try {
                RENDERER.render(minecraft, x, y, STACK);
            } finally {
                GuiItemLighting.restore(lighting);
                if (!depth) GlStateManager.disableDepth();
                if (blend) GlStateManager.enableBlend();
            }
        }
    }
}
