package com.circulation.prototype_eng.api.client.jei;

import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.client.jei.JeiRecipeDisplay.Role;
import com.circulation.prototype_eng.api.client.jei.JeiRecipeDisplay.Starlight;
import com.circulation.prototype_eng.localization.JeiText;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.IModIngredientRegistration;
import mezz.jei.api.recipe.IIngredientType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

@SideOnly(Side.CLIENT)
public final class JeiStarlightIngredients {
    private static final IIngredientType<Starlight> TYPE = () -> Starlight.class;
    private static final ResourceLocation ROCK = new ResourceLocation("astralsorcery", "textures/items/crystal_rock.png");
    private static final ResourceLocation CELESTIAL = new ResourceLocation("astralsorcery", "textures/items/crystal_celestial.png");
    private static final Helper HELPER = new Helper();
    private static final Renderer RENDERER = new Renderer();
    private static boolean registered;

    private JeiStarlightIngredients() {
    }

    public static void register(IModIngredientRegistration registration) {
        registration.register(TYPE, List.of(new Starlight(Role.INPUT, 0, List.of()), new Starlight(Role.OUTPUT, 0, List.of())), HELPER, RENDERER);
        registered = true;
    }

    public static boolean registered() {
        return registered;
    }

    public static void index(IIngredients target, JeiRecipeDisplay display) {
        if (!registered || display.starlight().isEmpty()) return;
        var inputs = new ObjectArrayList<Starlight>();
        var outputs = new ObjectArrayList<Starlight>();
        for (var ingredient : display.starlight()) (ingredient.role() == Role.INPUT ? inputs : outputs).add(ingredient);
        target.setInputs(TYPE, inputs);
        target.setOutputs(TYPE, outputs);
    }

    public static void slot(IRecipeLayout layout, int index, Starlight ingredient, int x, int y) {
        var slots = layout.getIngredientsGroup(TYPE);
        slots.init(index, ingredient.role() == Role.INPUT, RENDERER, x, y, 18, 18, 1, 1);
        slots.set(index, ingredient);
    }

    private static final class Helper implements IIngredientHelper<Starlight> {
        @Override
        public @Nullable Starlight getMatch(Iterable<Starlight> ingredients, @NotNull Starlight target) {
            for (var ingredient : ingredients) if (ingredient.role() == target.role()) return ingredient;
            return null;
        }

        @Override
        public @NotNull String getDisplayName(@NotNull Starlight value) {
            return I18n.format("tile.prototype_eng.starlight_" + (value.role() == Role.INPUT ? "input" : "output") + "_hatch.name");
        }

        @Override
        public @NotNull String getUniqueId(@NotNull Starlight value) {
            return Tags.MOD_ID + ":" + getResourceId(value);
        }

        @Override
        public @NotNull String getWildcardId(@NotNull Starlight value) {
            return getUniqueId(value);
        }

        @Override
        public @NotNull String getModId(@NotNull Starlight value) {
            return Tags.MOD_ID;
        }

        @Override
        public @NotNull String getResourceId(@NotNull Starlight value) {
            return value.role() == Role.INPUT ? "starlight/in" : "starlight/out";
        }

        @Override
        public @NotNull Starlight copyIngredient(@NotNull Starlight value) {
            return value;
        }

        @Override
        public @NotNull String getErrorInfo(@Nullable Starlight value) {
            return String.valueOf(value);
        }
    }

    private static final class Renderer implements IIngredientRenderer<Starlight> {
        @Override
        public void render(@NotNull Minecraft minecraft, int x, int y, @Nullable Starlight value) {
            if (value == null) return;
            minecraft.getTextureManager().bindTexture(value.role() == Role.INPUT ? ROCK : CELESTIAL);
            Gui.drawModalRectWithCustomSizedTexture(x, y, 0, 0, 16, 16, 16, 16);
        }

        @Override
        public @NotNull List<String> getTooltip(@NotNull Minecraft minecraft, @NotNull Starlight value, @NotNull ITooltipFlag flag) {
            var lines = new ObjectArrayList<String>();
            lines.add(HELPER.getDisplayName(value));
            if (value.amount() > 0) {
                lines.add((value.role() == Role.INPUT ? JeiText.Consume : JeiText.Produce)
                    .getLocal(I18n.format("jei.prototype_eng.starlight.amount", value.amount())));
                for (var detail : value.context()) lines.add(detail.local());
            }
            return lines;
        }
    }
}
