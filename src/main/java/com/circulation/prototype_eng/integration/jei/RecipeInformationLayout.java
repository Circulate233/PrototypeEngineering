package com.circulation.prototype_eng.integration.jei;

import com.circulation.prototype_eng.api.client.jei.JeiBloodMagicIngredients;
import com.circulation.prototype_eng.api.client.jei.JeiEnvironmentIngredients;
import com.circulation.prototype_eng.api.client.jei.JeiRecipeDisplay;
import com.circulation.prototype_eng.api.client.jei.JeiStarlightIngredients;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

/**
 * Measures the complete explanation with the same font and wrapping used for drawing.
 * Layout and wrapped-line lists are read-only for the layout's lifetime.
 */
@SideOnly(Side.CLIENT)
public record RecipeInformationLayout(List<Paragraph> paragraphs, List<ResourceIconSlot> icons,
                                      List<JeiEnvironmentIngredients.Entry> environment, int environmentY, int height) {
    private static final RecipeInformationLayout EMPTY = new RecipeInformationLayout(List.of(), 0);

    private static long revision;

    static long revision() {
        return revision;
    }

    static void invalidate() {
        revision++;
    }

    public RecipeInformationLayout(List<Paragraph> paragraphs, int height) {
        this(paragraphs, List.of(), List.of(), 0, height);
    }

    public static RecipeInformationLayout measure(JeiRecipeDisplay display, int width, Font font) {
        var text = measure(display.information(), width, font);
        int bloodCount = JeiBloodMagicIngredients.registered() ? display.bloodMagic().size() : 0;
        int count = bloodCount + (JeiStarlightIngredients.registered() ? display.starlight().size() : 0);
        var environment = JeiEnvironmentIngredients.recipeEntries(display);
        if (count == 0 && environment.isEmpty()) return text;
        var slots = new ObjectArrayList<ResourceIconSlot>(count);
        int y = text.height() == 0 ? 0 : text.height() + 4;
        int columns = Math.max(1, (width / 2 - 4) / 18);
        int inputs = 0;
        int outputs = 0;
        for (int i = 0; i < count; i++) {
            JeiRecipeDisplay.ResourceIcon ingredient = i < bloodCount ? display.bloodMagic().get(i) : display.starlight().get(i - bloodCount);
            boolean input = ingredient.role() == JeiRecipeDisplay.Role.INPUT;
            int index = input ? inputs++ : outputs++;
            int column = index % columns;
            int x = input ? 4 + 18 * column : width - 4 - 18 * (column + 1);
            slots.add(new ResourceIconSlot(ingredient, x, y + 20 * (index / columns)));
        }
        int rows = Math.ceilDiv(Math.max(inputs, outputs), columns);
        int environmentY = y + 20 * rows;
        int height = environment.isEmpty() ? environmentY - 2 : environmentY + 18;
        return new RecipeInformationLayout(text.paragraphs(), slots, environment, environmentY, height);
    }

    public static RecipeInformationLayout measure(List<JeiRecipeDisplay.Text> information, int width, Font font) {
        if (information.isEmpty()) return EMPTY;
        var paragraphs = new ObjectArrayList<Paragraph>(information.size());
        int y = 0;
        for (int index = 0; index < information.size(); index++) {
            var source = information.get(index);
            int x = source.energy() == null ? 4 : 26;
            var lines = font.wrap().apply(source, width - x - 4);
            int height = Math.max(source.energy() == null ? 0 : 18, lines.size() * font.lineHeight());
            paragraphs.add(new Paragraph(source, lines, x, y, height));
            y += height + 3;
        }
        return new RecipeInformationLayout(paragraphs, Math.max(0, y - 3));
    }

    @FunctionalInterface
    public interface TextWrapper {
        /**
         * Returns completed lines that remain unchanged while the measured layout is in use.
         */
        List<String> apply(JeiRecipeDisplay.Text text, int width);
    }

    public record Font(int lineHeight, TextWrapper wrap) {
        private static final TextWrapper MINECRAFT = (text, width) ->
            Minecraft.getMinecraft().fontRenderer.listFormattedStringToWidth(text.local(), width);

        static Font minecraft() {
            return new Font(Minecraft.getMinecraft().fontRenderer.FONT_HEIGHT, MINECRAFT);
        }

        public int lineHeight() {
            return wrap == MINECRAFT ? Minecraft.getMinecraft().fontRenderer.FONT_HEIGHT : lineHeight;
        }

        public Font {
            if (lineHeight <= 0) throw new IllegalArgumentException("Non-positive font height");
        }
    }

    public record Paragraph(JeiRecipeDisplay.Text source, List<String> lines, int x, int y, int height) {
        public boolean contains(int mouseY) {
            return mouseY >= y && mouseY < y + height;
        }
    }

    public record ResourceIconSlot(JeiRecipeDisplay.ResourceIcon ingredient, int x, int y) {
    }
}
