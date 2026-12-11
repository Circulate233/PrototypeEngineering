package com.circulation.prototype_eng.api.client.jei;

import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.client.jei.JeiRecipeDisplay.BloodMagic;
import com.circulation.prototype_eng.api.client.jei.JeiRecipeDisplay.Role;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements.WillType;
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
public final class JeiBloodMagicIngredients {
    private static final String LANG = "jei.prototype_eng.blood_magic.";
    private static final IIngredientType<BloodMagic> TYPE = () -> BloodMagic.class;
    private static final ResourceLocation WEAK = sprite("weakbloodorb");
    private static final ResourceLocation ARCHMAGE = sprite("archmagebloodorb");
    private static final ResourceLocation GAUGE = sprite("demonwillgauge");
    private static final Helper HELPER = new Helper();
    private static final Renderer RENDERER = new Renderer();
    private static boolean registered;

    private JeiBloodMagicIngredients() {
    }

    private static ResourceLocation sprite(String name) {
        return new ResourceLocation("bloodmagic", "textures/items/" + name + ".png");
    }

    public static void register(IModIngredientRegistration registration) {
        var entries = new ObjectArrayList<BloodMagic>();
        for (var role : Role.values()) {
            entries.add(new BloodMagic(null, role, 1, false, 0, List.of()));
            for (var type : WillType.values()) entries.add(new BloodMagic(type, role, 1, false, 0, List.of()));
        }
        registration.register(TYPE, entries, HELPER, RENDERER);
        registered = true;
    }

    public static boolean registered() {
        return registered;
    }

    public static void index(IIngredients ingredients, JeiRecipeDisplay display) {
        if (!registered || display.bloodMagic().isEmpty()) return;
        var inputs = new ObjectArrayList<BloodMagic>();
        var outputs = new ObjectArrayList<BloodMagic>();
        for (var ingredient : display.bloodMagic())
            (ingredient.role() == Role.INPUT ? inputs : outputs).add(ingredient);
        ingredients.setInputs(TYPE, inputs);
        ingredients.setOutputs(TYPE, outputs);
    }

    public static void slot(IRecipeLayout layout, int index, BloodMagic ingredient, int x, int y) {
        var slots = layout.getIngredientsGroup(TYPE);
        slots.init(index, ingredient.role() == Role.INPUT, RENDERER, x, y, 18, 18, 1, 1);
        slots.set(index, ingredient);
    }

    private static String resourceName(BloodMagic ingredient) {
        return ingredient.willType() == null ? "life_essence" : ingredient.willType().serializedName();
    }

    private static final class Helper implements IIngredientHelper<BloodMagic> {
        @Override
        public @Nullable BloodMagic getMatch(Iterable<BloodMagic> ingredients, @NotNull BloodMagic match) {
            for (var ingredient : ingredients)
                if (ingredient.role() == match.role() && ingredient.willType() == match.willType()) return ingredient;
            return null;
        }

        @Override
        public @NotNull String getDisplayName(@NotNull BloodMagic ingredient) {
            var name = ingredient.willType() == null ? LANG + "lp" : "recipe.prototype_eng.blood_magic.will_type." + resourceName(ingredient);
            return I18n.format(LANG + (ingredient.role() == Role.INPUT ? "input" : "output"), I18n.format(name));
        }

        @Override
        public @NotNull String getUniqueId(@NotNull BloodMagic ingredient) {
            return Tags.MOD_ID + ":blood_magic/" + resourceName(ingredient) + "/" + (ingredient.role() == Role.INPUT ? "in" : "out");
        }

        @Override
        public @NotNull String getWildcardId(@NotNull BloodMagic ingredient) {
            return getUniqueId(ingredient);
        }

        @Override
        public @NotNull String getModId(@NotNull BloodMagic ingredient) {
            return Tags.MOD_ID;
        }

        @Override
        public @NotNull String getResourceId(@NotNull BloodMagic ingredient) {
            return resourceName(ingredient);
        }

        @Override
        public @NotNull BloodMagic copyIngredient(@NotNull BloodMagic ingredient) {
            return ingredient;
        }

        @Override
        public @NotNull String getErrorInfo(@Nullable BloodMagic ingredient) {
            return String.valueOf(ingredient);
        }
    }

    private static final class Renderer implements IIngredientRenderer<BloodMagic> {
        @Override
        public void render(@NotNull Minecraft minecraft, int x, int y, @Nullable BloodMagic ingredient) {
            if (ingredient == null) return;
            var sprite = ingredient.willType() != null ? GAUGE : ingredient.role() == Role.INPUT ? WEAK : ARCHMAGE;
            minecraft.getTextureManager().bindTexture(sprite);
            int size = ingredient.willType() == null ? 32 : 16;
            Gui.drawScaledCustomSizeModalRect(x, y, 0, 0, size, size, 16, 16, size, size);
        }

        @Override
        public @NotNull List<String> getTooltip(@NotNull Minecraft minecraft, @NotNull BloodMagic ingredient, @NotNull ITooltipFlag flag) {
            var lines = new ObjectArrayList<String>();
            lines.add(HELPER.getDisplayName(ingredient));
            if (!ingredient.context().isEmpty()) {
                if (ingredient.amount() > 0) {
                    String amount = ingredient.willType() == null ? (int) ingredient.amount() + " LP" : Double.toString(ingredient.amount());
                    lines.add((ingredient.role() == Role.INPUT ? JeiText.Consume : JeiText.Produce).getLocal(amount));
                }
                for (var detail : ingredient.context()) lines.add(detail.local());
                if (ingredient.willType() != null && ingredient.limit() != 0) {
                    var key = LANG + (ingredient.role() == Role.INPUT ? "minimum" : "maximum");
                    if (ingredient.limit() < Double.MAX_VALUE) lines.add(I18n.format(key, ingredient.limit()));
                }
            }
            return lines;
        }
    }
}
