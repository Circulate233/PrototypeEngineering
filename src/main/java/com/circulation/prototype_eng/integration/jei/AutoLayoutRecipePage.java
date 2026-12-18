package com.circulation.prototype_eng.integration.jei;

import ae2.api.client.AEKeyRendering;
import com.circulation.prototype_eng.api.client.jei.JeiBloodMagicIngredients;
import com.circulation.prototype_eng.api.client.jei.JeiEnvironmentIngredients;
import com.circulation.prototype_eng.api.client.jei.JeiEnergyIngredients;
import com.circulation.prototype_eng.api.client.jei.JeiPatternRecipe;
import com.circulation.prototype_eng.api.client.jei.JeiRecipeDecorator;
import com.circulation.prototype_eng.api.client.jei.JeiRecipeDisplay;
import com.circulation.prototype_eng.api.client.jei.JeiRecipeIngredients;
import com.circulation.prototype_eng.api.client.jei.JeiRenderOptions;
import com.circulation.prototype_eng.api.client.jei.JeiSlot;
import com.circulation.prototype_eng.api.client.jei.JeiStarlightIngredients;
import com.circulation.prototype_eng.api.client.jei.JeiVisuals;
import com.circulation.prototype_eng.api.client.jei.RecipeJeiDisplays;
import com.circulation.prototype_eng.api.client.jei.RecipePoolJeiPage;
import com.circulation.prototype_eng.api.client.jei.RecipePoolJeiRecipe;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipePool;
import com.circulation.prototype_eng.localization.JeiText;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import mcp.MethodsReturnNonnullByDefault;
import mezz.jei.api.IGuiHelper;
import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.function.Function;

@SideOnly(Side.CLIENT)
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class AutoLayoutRecipePage implements RecipePoolJeiPage {
    private static final int WIDTH = 174;
    private static final int STRIDE = 18;
    private static final JeiVisuals.Texture EMPTY_SLOT = new JeiVisuals.Texture(JeiVisuals.texture("item_module/plaid_base"), 18, 18);
    private static final JeiVisuals.Progress LEFT = JeiVisuals.Progress.module(JeiVisuals.Module.LEFT, JeiVisuals.Direction.LEFT);
    private static final JeiVisuals.Progress RIGHT = JeiVisuals.Progress.module(JeiVisuals.Module.RIGHT, JeiVisuals.Direction.RIGHT);
    private final Int2ObjectOpenHashMap<Geometry> geometries = new Int2ObjectOpenHashMap<>(2);
    private final RecipeInformationLayout.Font font;
    private final JeiRenderOptions options;
    private final boolean showArrow;
    private Data data;

    public AutoLayoutRecipePage(RecipePool pool, IGuiHelper guiHelper, RecipeJeiDisplays displays) {
        this(pool, guiHelper, displays, JeiRenderOptions.defaults());
    }

    public AutoLayoutRecipePage(RecipePool pool, IGuiHelper guiHelper, RecipeJeiDisplays displays, JeiRenderOptions options) {
        this(pool, guiHelper, displays, options, minecraftFont());
    }

    /**
     * Supplies the font metrics used to measure and wrap every recipe in this category.
     */
    public AutoLayoutRecipePage(RecipePool pool, IGuiHelper guiHelper, RecipeJeiDisplays displays, JeiRenderOptions options,
                                RecipeInformationLayout.Font font) {
        this(pool, guiHelper, displays::describe, options, font);
    }

    public AutoLayoutRecipePage(RecipePool pool, IGuiHelper guiHelper, RecipeJeiDisplays.Snapshot displays) {
        this(pool, guiHelper, displays::describe, JeiRenderOptions.defaults(), minecraftFont());
    }

    public AutoLayoutRecipePage(RecipePool pool, IGuiHelper guiHelper, RecipeJeiDisplays.Snapshot displays, JeiRenderOptions options) {
        this(pool, guiHelper, displays::describe, options, minecraftFont());
    }

    public AutoLayoutRecipePage(RecipePool pool, IGuiHelper guiHelper, RecipeJeiDisplays.Snapshot displays, JeiRenderOptions options,
                                RecipeInformationLayout.Font font) {
        this(pool, guiHelper, displays::describe, options, font);
    }

    private AutoLayoutRecipePage(RecipePool pool, IGuiHelper guiHelper, Function<MachineRecipe, JeiRecipeDisplay> describe,
                                 JeiRenderOptions options, RecipeInformationLayout.Font font) {
        this(pool, guiHelper, describe, options, font, false);
    }

    AutoLayoutRecipePage(RecipePool pool, IGuiHelper guiHelper, Function<MachineRecipe, JeiRecipeDisplay> describe,
                         JeiRenderOptions options, RecipeInformationLayout.Font font, boolean singleInput) {
        this(pool, guiHelper, describe, options, font, singleInput, true);
    }

    AutoLayoutRecipePage(RecipePool pool, @SuppressWarnings("unused") IGuiHelper guiHelper, Function<MachineRecipe, JeiRecipeDisplay> describe,
                         JeiRenderOptions options, RecipeInformationLayout.Font font, boolean singleInput, boolean showArrow) {
        this.font = font;
        this.options = options;
        this.showArrow = showArrow;
        data = measure(pool, describe, singleInput);
    }

    static RecipeInformationLayout.Font minecraftFont() {
        var renderer = Minecraft.getMinecraft().fontRenderer;
        return new RecipeInformationLayout.Font(renderer.FONT_HEIGHT,
            (text, width) -> renderer.listFormattedStringToWidth(text.local(), width));
    }

    private static List<JeiSlot> slots(int count, int columns, int x, int y) {
        var result = new JeiSlot[count];
        for (int i = 0; i < count; i++)
            result[i] = new JeiSlot(x + i % columns * STRIDE, y + i / columns * STRIDE, 18, 18, 1, JeiVisuals.AUTOMATIC);
        return List.of(result);
    }

    private static int columns(int count, int limit) {
        return count == 0 ? 0 : Math.clamp((int) Math.ceil(Math.sqrt(count)), (count + 3) / 4, limit);
    }

    private static int rows(int count, int columns) {
        return count == 0 ? 0 : (count + columns - 1) / columns;
    }

    private static int inputCapacity(boolean singleInput) {
        return singleInput ? 1 : RecipePanelLayout.RESOURCE_CAPACITY;
    }

    private static int outputCapacity(boolean singleInput) {
        return singleInput ? 24 : RecipePanelLayout.RESOURCE_CAPACITY;
    }

    private Data measure(RecipePool pool, Function<MachineRecipe, JeiRecipeDisplay> describe, boolean singleInput) {
        var information = new Reference2ObjectOpenHashMap<JeiRecipeDisplay, RecipeInformationLayout>(pool.recipes().size());
        int contentBottom = 21;
        int maximumInputs = 0;
        int maximumOutputs = 0;
        boolean paginated = false;
        var elements7 = pool.recipes();
        for (int index7 = 0; index7 < elements7.size(); index7++) {
            var recipe = elements7.get(index7);
            if (!recipe.loadJEI()) continue;
            var display = describe.apply(recipe);
            var measured = RecipeInformationLayout.measure(display, WIDTH, font);
            information.put(display, measured);
            int inputs = RecipePanelLayout.maximumSlots(display, JeiRecipeDisplay.Role.INPUT, options, Integer.MAX_VALUE);
            int outputs = RecipePanelLayout.maximumSlots(display, JeiRecipeDisplay.Role.OUTPUT, options, Integer.MAX_VALUE);
            maximumInputs = Math.clamp(inputs, maximumInputs, inputCapacity(singleInput));
            maximumOutputs = Math.clamp(outputs, maximumOutputs, outputCapacity(singleInput));
            var geometry = geometry(Math.min(inputs, inputCapacity(singleInput)), Math.min(outputs, outputCapacity(singleInput)), singleInput);
            contentBottom = Math.max(contentBottom, geometry.informationY + measured.height());
            paginated |= inputs > inputCapacity(singleInput) || outputs > outputCapacity(singleInput);
        }
        int height = contentBottom + (paginated ? 26 : 6);
        var background = new JeiVisuals.NineSlice(new JeiVisuals.Texture(JeiVisuals.texture("jei_base"), 184, 220), WIDTH, height, 2, false, 0xffffffff);
        return new Data(pool, height, height - 20, background, information, geometry(maximumInputs, maximumOutputs, singleInput), singleInput);
    }

    @Override
    public @Nullable PreparedUpdate prepareUpdate(RecipePool target, RecipeJeiDisplays.Snapshot displays) {
        // An existing subclass may customize geometry/wrappers and must explicitly supply this contract.
        if (getClass() != AutoLayoutRecipePage.class) return null;
        return prepareLayoutUpdate(target, displays);
    }

    protected final PreparedUpdate prepareLayoutUpdate(RecipePool target, RecipeJeiDisplays.Snapshot displays) {
        return prepareLayoutUpdate(target, displays, data.singleInput);
    }

    protected final PreparedUpdate prepareLayoutUpdate(RecipePool target, RecipeJeiDisplays.Snapshot displays, boolean singleInput) {
        var expected = data;
        var prepared = measure(target, displays::describe, singleInput);
        return new Update(this, expected, prepared);
    }

    private Geometry geometry(int inputCount, int outputCount, boolean singleInput) {
        // The same category may change between single-input and general layout on reload.
        int key = (inputCount << 8) | (outputCount << 1) | (singleInput ? 1 : 0);
        var cached = geometries.get(key);
        if (cached != null) return cached;
        int inputColumns = columns(inputCount, singleInput ? 1 : 4);
        int outputColumns = columns(outputCount, singleInput ? 6 : 4);
        int inputHeight = rows(inputCount, inputColumns) * STRIDE;
        int outputHeight = rows(outputCount, outputColumns) * STRIDE;
        int height = Math.max(showArrow ? STRIDE : 0, Math.max(inputHeight, outputHeight));
        int gap = showArrow ? 24 : 0;
        int width = (inputColumns + outputColumns) * STRIDE + gap;
        int x = (WIDTH - width) / 2;
        int arrowX = x + inputColumns * STRIDE + 3;
        var geometry = new Geometry(slots(inputCount, inputColumns, x, 3 + (height - inputHeight) / 2),
            slots(outputCount, outputColumns, x + inputColumns * STRIDE + gap, 3 + (height - outputHeight) / 2),
            showArrow ? List.of(new JeiRecipeDecorator.Placement(arrowX, 3 + (height - STRIDE) / 2,
                RIGHT)) : List.of(), 3 + height + 6);
        geometries.put(key, geometry);
        return geometry;
    }

    /**
     * Pool-wide maximum geometry; each wrapper uses only the slots on its current material page.
     */
    public List<JeiSlot> inputLayout() {
        return data.maximum.inputs;
    }

    public List<JeiSlot> outputLayout() {
        return data.maximum.outputs;
    }

    public JeiRenderOptions renderOptions() {
        return options;
    }

    @Override
    public RecipePool pool() {
        return data.pool;
    }

    @Override
    public IDrawable getBackground() {
        return data.background;
    }

    @Override
    public RecipePoolJeiRecipe createRecipe(MachineRecipe recipe, JeiRecipeDisplay display, JeiRecipeIngredients ingredients) {
        return new AutoLayoutRecipe(this, recipe, display, ingredients);
    }

    @Override
    public void setRecipe(IRecipeLayout layout, RecipePoolJeiRecipe wrapper, IIngredients ingredients) {
        if (!(wrapper instanceof AutoLayoutRecipe recipe) || recipe.page() != this) {
            throw new IllegalArgumentException("Default JEI page received a foreign wrapper");
        }
        if (!recipe.isCurrent()) return;
        recipe.refresh(layout, true);
        if (recipe.panels.pageCount() > 1) recipe.activeLayout = new WeakReference<>(layout);
        layout.setRecipeId(recipe.pool().id().getNamespace(), recipe.recipe().id());
    }

    @Override
    public void drawExtras(Minecraft minecraft) {
        // Slot backgrounds belong to the wrapper's actual page, not the category's maximum grid.
    }

    private record Update(AutoLayoutRecipePage owner, Data expected, Data prepared) implements PreparedUpdate {
        @Override
        public RecipePoolJeiPage page() {
            return owner;
        }

        @Override
        public RecipePool pool() {
            return prepared.pool;
        }

        @Override
        public RecipePoolJeiRecipe createRecipe(MachineRecipe recipe, JeiRecipeDisplay display, JeiRecipeIngredients ingredients) {
            return new AutoLayoutRecipe(owner, prepared, recipe, display, ingredients);
        }

        @Override
        public void apply() {
            if (owner.data != expected)
                throw new IllegalStateException("JEI page preparation is obsolete or already applied");
            owner.data = prepared;
        }
    }

    private record Data(RecipePool pool, int height, int footerTop, IDrawable background,
                        Reference2ObjectOpenHashMap<JeiRecipeDisplay, RecipeInformationLayout> information,
                        Geometry maximum, boolean singleInput) {
    }

    private record Geometry(List<JeiSlot> inputs, List<JeiSlot> outputs,
                            List<JeiRecipeDecorator.Placement> decorations, int informationY) {
    }

    /**
     * Per-wrapper state keeps panel changes from mutating another recipe or pool's category.
     */
    public static class AutoLayoutRecipe extends RecipePoolJeiRecipe {
        private final AutoLayoutRecipePage owner;
        private final Data captured;
        private final RecipePanelLayout panels;
        private final RecipeInformationLayout explanation;
        private List<List<JeiRecipeDisplay.Resource>> inputs;
        private List<List<JeiRecipeDisplay.Resource>> outputs;
        private Geometry geometry;
        private int panel;
        // The recipe registry outlives every screen and its slot renderers.
        private @Nullable WeakReference<IRecipeLayout> activeLayout;

        public AutoLayoutRecipe(AutoLayoutRecipePage owner, MachineRecipe recipe, JeiRecipeDisplay display,
                                JeiRecipeIngredients ingredients) {
            this(owner, owner.data, recipe, display, ingredients);
        }

        private AutoLayoutRecipe(AutoLayoutRecipePage owner, Data captured, MachineRecipe recipe, JeiRecipeDisplay display,
                                 JeiRecipeIngredients ingredients) {
            super(owner, captured.pool, recipe, display, ingredients);
            this.owner = owner;
            this.captured = captured;
            panels = new RecipePanelLayout(display, owner.renderOptions(), ingredients, inputCapacity(captured.singleInput),
                outputCapacity(captured.singleInput), captured.singleInput);
            explanation = captured.information.get(display);
            selectPanel();
        }

        private void selectPanel() {
            inputs = panels.inputGroups(panel);
            outputs = panels.outputGroups(panel);
            geometry = owner.geometry(inputs.size(), outputs.size(), captured.singleInput);
        }

        private void refresh(@Nullable IRecipeLayout layout, boolean initialize) {
            var previous = geometry;
            if (!initialize) selectPanel();
            if (layout != null) {
                if (initialize)
                    ingredients().initialize(layout, geometry.inputs, geometry.outputs, owner.renderOptions());
                else
                    ingredients().reposition(layout, previous.inputs.size() + previous.outputs.size(), geometry.inputs, geometry.outputs, owner.renderOptions());
                ingredients().showGroups(layout, inputs, outputs,
                    geometry.inputs.size(), geometry.outputs.size());
                int energySlot = 0;
                var elements5 = explanation.paragraphs();
                for (int index5 = 0; index5 < elements5.size(); index5++) {
                    var paragraph = elements5.get(index5);
                    if (paragraph.source().energy() != null)
                        JeiEnergyIngredients.slot(layout, energySlot++, paragraph.source().energy(), 4, geometry.informationY + paragraph.y(), 18, 18);
                }
                int bloodSlot = 0;
                int starlightSlot = 0;
                for (var slot : explanation.icons()) {
                    int y = geometry.informationY + slot.y();
                    switch (slot.ingredient()) {
                        case JeiRecipeDisplay.BloodMagic blood ->
                            JeiBloodMagicIngredients.slot(layout, bloodSlot++, blood, slot.x(), y);
                        case JeiRecipeDisplay.Starlight starlight ->
                            JeiStarlightIngredients.slot(layout, starlightSlot++, starlight, slot.x(), y);
                        default -> throw new IllegalStateException("Unexpected special resource icon: " + slot.ingredient());
                    }
                }
                var environment = explanation.environment();
                int environmentY = geometry.informationY + explanation.environmentY();
                for (int i = 0; i < environment.size(); i++)
                    JeiEnvironmentIngredients.slot(layout, i, environment.get(i), 4 + STRIDE * i, environmentY);
            }
        }

        @Override
        public JeiPatternRecipe patternRecipe() {
            return panels.patternRecipe(recipe().durationTicks());
        }

        @Override
        public void drawInfo(Minecraft minecraft, int recipeWidth, int recipeHeight, int mouseX, int mouseY) {
            if (!isCurrent()) return;
            super.drawInfo(minecraft, recipeWidth, recipeHeight, mouseX, mouseY);
            for (int index2 = 0; index2 < geometry.inputs.size(); index2++) {
                var slot = geometry.inputs.get(index2);
                EMPTY_SLOT.draw(minecraft, slot.x(), slot.y(), slot.width(), slot.height());
            }
            for (int index3 = 0; index3 < geometry.outputs.size(); index3++) {
                var slot = geometry.outputs.get(index3);
                EMPTY_SLOT.draw(minecraft, slot.x(), slot.y(), slot.width(), slot.height());
            }
            for (int index = 0; index < geometry.decorations.size(); index++) {
                var decoration = geometry.decorations.get(index);
                decoration.draw(minecraft, this);
            }
            resources(minecraft, inputs, geometry.inputs);
            resources(minecraft, outputs, geometry.outputs);
            for (var slot : explanation.icons())
                EMPTY_SLOT.draw(minecraft, slot.x(), geometry.informationY + slot.y(), 18, 18);
            for (int i = 0; i < explanation.environment().size(); i++)
                EMPTY_SLOT.draw(minecraft, 4 + STRIDE * i, geometry.informationY + explanation.environmentY(), 18, 18);
            var elements6 = explanation.paragraphs();
            for (int index6 = 0; index6 < elements6.size(); index6++) {
                var paragraph = elements6.get(index6);
                int y = geometry.informationY + paragraph.y();
                var energy = paragraph.source().energy();
                if (energy != null) JeiVisuals.Energy.ONE_1.draw(minecraft, 4, y, 18, 18,
                    energy.role(), owner.renderOptions().energyLedYOffset());
                int textY = y + (paragraph.height() - paragraph.lines().size() * owner.font.lineHeight()) / 2;
                var elements = paragraph.lines();
                for (int index4 = 0; index4 < elements.size(); index4++) {
                    var line = elements.get(index4);
                    minecraft.fontRenderer.drawString(line, paragraph.x(), textY, 0x404040);
                    textY += owner.font.lineHeight();
                }
            }
            if (panels.pageCount() > 1) {
                LEFT.drawProgress(minecraft, 2, captured.footerTop,
                    mouseX >= 0 && mouseX < 22 && mouseY >= captured.footerTop && mouseY < captured.height ? 1 : 0);
                RIGHT.drawProgress(minecraft, WIDTH - 20, captured.footerTop,
                    mouseX >= WIDTH - 22 && mouseX < WIDTH && mouseY >= captured.footerTop && mouseY < captured.height ? 1 : 0);
                var pageText = JeiText.Page.getLocal(panel + 1, panels.pageCount());
                minecraft.fontRenderer.drawString(pageText, (WIDTH - minecraft.fontRenderer.getStringWidth(pageText)) / 2,
                    captured.footerTop + 5, 0x404040);
            }
        }

        private void resources(Minecraft minecraft, List<List<JeiRecipeDisplay.Resource>> resources, List<JeiSlot> slots) {
            for (int i = 0; i < resources.size(); i++) {
                var row = resources.get(i).getFirst();
                if (!ingredients().supports(row)) {
                    JeiRecipeIngredients.renderFallback(minecraft, slots.get(i), row, owner.renderOptions());
                }
            }
        }

        @Override
        public List<String> getTooltipStrings(int mouseX, int mouseY) {
            if (!isCurrent()) return ObjectArrayList.of();
            var fallback = resourceTooltip(inputs, geometry.inputs, mouseX, mouseY);
            if (!fallback.isEmpty()) {
                return fallback;
            }
            fallback = resourceTooltip(outputs, geometry.outputs, mouseX, mouseY);
            if (!fallback.isEmpty()) {
                return fallback;
            }
            if (panels.pageCount() > 1 && mouseX >= 0 && mouseX < WIDTH && mouseY >= captured.footerTop && mouseY < captured.height) {
                return ObjectArrayList.of((mouseX < WIDTH / 2 ? JeiText.Previous : JeiText.Next).getLocal());
            }
            return ObjectArrayList.of();
        }

        private List<String> resourceTooltip(List<List<JeiRecipeDisplay.Resource>> resources, List<JeiSlot> slots, int mouseX, int mouseY) {
            for (int i = 0; i < resources.size(); i++) {
                var row = resources.get(i).getFirst();
                var slot = slots.get(i);
                if (mouseX >= slot.x() && mouseX < slot.x() + slot.width()
                    && mouseY >= slot.y() && mouseY < slot.y() + slot.height() && !ingredients().supports(row)) {
                    var tooltip = new ObjectArrayList<>(JeiRecipeIngredients.tooltip(row));
                    tooltip.add(JeiText.UnsupportedIngredient.getLocal());
                    if (ingredients().queryConflict(row)) {
                        tooltip.add(JeiText.QueryIdentityConflict.getLocal());
                    }
                    if (AEKeyRendering.get(row.displayKey().getType()) == null) {
                        tooltip.add(JeiText.MissingRenderer.getLocal());
                    }
                    return tooltip;
                }
            }
            return List.of();
        }

        @Override
        public boolean handleClick(Minecraft minecraft, int mouseX, int mouseY, int mouseButton) {
            if (!isCurrent() || mouseButton != 0 || panels.pageCount() <= 1 || mouseY < captured.footerTop || mouseY >= captured.height) {
                return false;
            }
            if (mouseX >= 0 && mouseX < 22) {
                panel = Math.floorMod(panel - 1, panels.pageCount());
            } else if (mouseX >= WIDTH - 22 && mouseX < WIDTH) {
                panel = (panel + 1) % panels.pageCount();
            } else {
                return false;
            }
            refresh(activeLayout == null ? null : activeLayout.get(), false);
            return true;
        }

        @Override
        public boolean handleMouseScroll(int mouseX, int mouseY, int scrollDelta) {
            if (!isCurrent() || panels.pageCount() <= 1 || scrollDelta == 0 || mouseX < 0 || mouseX >= WIDTH || mouseY < 0 || mouseY >= captured.height) {
                return false;
            }
            panel = Math.floorMod(panel + (scrollDelta > 0 ? -1 : 1), panels.pageCount());
            refresh(activeLayout == null ? null : activeLayout.get(), false);
            return true;
        }
    }
}
