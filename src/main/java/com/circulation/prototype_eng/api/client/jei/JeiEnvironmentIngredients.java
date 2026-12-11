package com.circulation.prototype_eng.api.client.jei;

import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.client.jei.JeiRecipeDisplay.Environment;
import com.circulation.prototype_eng.api.recipe.requirement.EnvironmentConditions.Kind;
import com.circulation.prototype_eng.client.render.GuiItemLighting;
import com.circulation.prototype_eng.localization.JeiText;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.IModIngredientRegistration;
import mezz.jei.api.recipe.IIngredientType;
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

import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;

@SideOnly(Side.CLIENT)
public final class JeiEnvironmentIngredients {
    private static final IIngredientType<Environment> TYPE = () -> Environment.class;
    private static final ResourceLocation ATLAS = new ResourceLocation(Tags.MOD_ID, "textures/gui/jei_environment.png");
    private static final ResourceLocation PORTAL_TEXTURE = new ResourceLocation("minecraft", "textures/blocks/portal.png");
    private static final Helper HELPER = new Helper();
    private static final Renderer RENDERER = new Renderer();
    private static boolean registered;

    private JeiEnvironmentIngredients() {
    }

    public static void register(IModIngredientRegistration registration) {
        registration.register(TYPE, List.of(), HELPER, RENDERER);
        registered = true;
    }

    public static boolean registered() {
        return registered;
    }

    public static void index(IIngredients target, JeiRecipeDisplay display) {
        if (registered && !display.environment().isEmpty()) target.setInputs(TYPE, display.environment());
    }

    public static void slot(IRecipeLayout layout, int index, Environment ingredient, int x, int y) {
        var slots = layout.getIngredientsGroup(TYPE);
        slots.init(index, true, RENDERER, x, y, 18, 18, 1, 1);
        slots.set(index, ingredient);
    }

    private static JeiText title(Kind kind) {
        return switch (kind) {
            case BIOME -> JeiText.EnvironmentBiome;
            case HEIGHT -> JeiText.EnvironmentHeight;
            case TIME -> JeiText.EnvironmentTime;
            case DIMENSION -> JeiText.EnvironmentDimension;
            case MOON_PHASE -> JeiText.EnvironmentMoonPhase;
            case CLEAR, RAIN, THUNDER -> JeiText.EnvironmentWeather;
        };
    }

    private static final class Helper implements IIngredientHelper<Environment> {
        @Override
        public @Nullable Environment getMatch(Iterable<Environment> ingredients, @NotNull Environment target) {
            for (var ingredient : ingredients)
                if (ingredient.condition().kind() == target.condition().kind()) return ingredient;
            return null;
        }

        @Override
        public @NotNull String getDisplayName(@NotNull Environment ingredient) {
            return title(ingredient.condition().kind()).getLocal();
        }

        @Override
        public @NotNull String getUniqueId(@NotNull Environment ingredient) {
            return Tags.MOD_ID + ":environment/" + getResourceId(ingredient);
        }

        @Override
        public @NotNull String getWildcardId(@NotNull Environment ingredient) {
            return getUniqueId(ingredient);
        }

        @Override
        public @NotNull String getModId(@NotNull Environment ingredient) {
            return Tags.MOD_ID;
        }

        @Override
        public @NotNull String getResourceId(@NotNull Environment ingredient) {
            return ingredient.condition().kind().name().toLowerCase(Locale.ROOT);
        }

        @Override
        public @NotNull Environment copyIngredient(@NotNull Environment ingredient) {
            return ingredient;
        }

        @Override
        public @NotNull String getErrorInfo(@Nullable Environment ingredient) {
            return String.valueOf(ingredient);
        }
    }

    private static final class Renderer implements IIngredientRenderer<Environment> {
        @Override
        public void render(@NotNull Minecraft minecraft, int x, int y, @Nullable Environment ingredient) {
            if (ingredient == null) return;
            switch (ingredient.condition().kind()) {
                case BIOME -> sprite(minecraft, x, y, 0, 1);
                case HEIGHT -> sprite(minecraft, x, y, 1, 1);
                case DIMENSION -> portal(minecraft, x, y);
                case CLEAR -> sprite(minecraft, x, y, 3, 1);
                case RAIN -> sprite(minecraft, x, y, 4, 1);
                case THUNDER -> sprite(minecraft, x, y, 5, 1);
                case MOON_PHASE -> {
                    long tick = minecraft.world == null ? 0 : minecraft.world.getTotalWorldTime();
                    var phases = ingredient.condition().moonPhases();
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
        public @NotNull List<String> getTooltip(@NotNull Minecraft minecraft, @NotNull Environment ingredient, @NotNull ITooltipFlag flag) {
            var tooltip = new ObjectArrayList<String>(2 + ingredient.context().size());
            tooltip.add(HELPER.getDisplayName(ingredient));
            var condition = ingredient.condition();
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
            for (var explanation : ingredient.context()) tooltip.add(explanation.local());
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
