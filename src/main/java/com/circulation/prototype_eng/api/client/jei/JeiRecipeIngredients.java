package com.circulation.prototype_eng.api.client.jei;

import ae2.api.client.AEKeyRendering;
import ae2.api.integrations.hei.IngredientConverter;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.AmountFormat;
import ae2.api.stacks.GenericStack;
import ae2.client.gui.me.common.StackSizeRenderer;
import ae2.core.localization.GuiText;
import ae2.util.Platform;
import com.circulation.prototype_eng.client.render.GuiItemLighting;
import com.circulation.prototype_eng.localization.JeiText;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import mcp.MethodsReturnNonnullByDefault;
import mezz.jei.api.gui.IGuiIngredientGroup;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredientRegistry;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IIngredientType;
import mezz.jei.plugins.vanilla.ingredients.fluid.FluidStackRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * AE2S converter bridge. Indexes all declared rows, independently of the current visible panel.
 */
@SideOnly(Side.CLIENT)
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class JeiRecipeIngredients {
    private static final WrappedIngredientConverter WRAPPED = new WrappedIngredientConverter();
    private final ObjectArrayList<Bucket<?>> buckets = new ObjectArrayList<>(1);
    private final Reference2ObjectOpenHashMap<JeiRecipeDisplay.Resource, Bucket<?>> converted;
    private @Nullable ReferenceOpenHashSet<JeiRecipeDisplay.Resource> queryConflicts;
    @Nullable
    private final IIngredientRegistry nativeRegistry;

    public JeiRecipeIngredients(JeiRecipeDisplay display, List<IngredientConverter<?>> converters,
                                IIngredientRegistry registry, JeiQueryIdentityIndex identities) {
        this(display, converters, registry.getRegisteredIngredientTypes(), registry, identities, WRAPPED, AEItemKey.class::isInstance);
    }

    JeiRecipeIngredients(JeiRecipeDisplay display, List<IngredientConverter<?>> converters,
                         Collection<?> registeredTypes, JeiQueryIdentityIndex identities) {
        this(display, converters, registeredTypes, null, identities, null, _ -> true);
    }

    JeiRecipeIngredients(JeiRecipeDisplay display, List<IngredientConverter<?>> converters,
                         Collection<?> registeredTypes, JeiQueryIdentityIndex identities, IngredientConverter<?> fallback) {
        this(display, converters, registeredTypes, null, identities, fallback, _ -> true);
    }

    JeiRecipeIngredients(JeiRecipeDisplay display, List<IngredientConverter<?>> converters,
                         Collection<?> registeredTypes, JeiQueryIdentityIndex identities, IngredientConverter<?> fallback,
                         Predicate<AEKey> nativeKeys) {
        this(display, converters, registeredTypes, null, identities, fallback, nativeKeys);
    }

    private JeiRecipeIngredients(JeiRecipeDisplay display, List<IngredientConverter<?>> converters,
                                 Collection<?> registeredTypes, @Nullable IIngredientRegistry registry,
                                 JeiQueryIdentityIndex identities, @Nullable IngredientConverter<?> fallback, Predicate<AEKey> nativeKeys) {
        nativeRegistry = registry;
        var rows = display.resources();
        converted = new Reference2ObjectOpenHashMap<>(rows.size());
        if (rows.isEmpty()) return;
        var used = new Bucket<?>[converters.size()];
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            var stack = row.stack();
            if (!nativeKeys.test(stack.what())) continue;
            // Native query icons use one unit. The display retains the exact long quantity.
            var icon = stack.amount() == 1 ? stack : new GenericStack(stack.what(), 1);
            for (int j = 0; j < used.length; j++) {
                var converter = converters.get(j);
                if (used[j] == null && !registeredTypes.contains(converter.getIngredientType())) continue;
                var bucket = convert(converter, used[j], row, icon, identities);
                if (bucket == null) continue;
                used[j] = bucket;
                converted.put(row, bucket);
                break;
            }
        }
        for (var bucket : used) if (bucket != null) buckets.add(bucket);
        if (fallback != null && registeredTypes.contains(fallback.getIngredientType())) addFallback(display, fallback);
    }

    @SuppressWarnings("unchecked") // Each array index is bound to the converter at that same index.
    private <T> @Nullable Bucket<T> convert(IngredientConverter<T> converter, @Nullable Bucket<?> existing,
                                            JeiRecipeDisplay.Resource row, GenericStack icon, JeiQueryIdentityIndex identities) {
        var ingredient = converter.getIngredientFromStack(icon);
        if (ingredient == null) return null;
        var roundTrip = converter.getStackFromIngredient(ingredient);
        if (roundTrip == null || !icon.what().equals(roundTrip.what())) return null;
        if (!identities.supports(converter, ingredient, icon.what())) {
            if (identities.conflicts(converter, ingredient)) {
                if (queryConflicts == null) queryConflicts = new ReferenceOpenHashSet<>(1);
                queryConflicts.add(row);
            }
            return null;
        }
        var bucket = existing == null ? new Bucket<>(converter) : (Bucket<T>) existing;
        bucket.put(row, ingredient);
        return bucket;
    }

    private static List<String> genericTooltip(JeiRecipeDisplay.Resource resource) {
        var key = resource.displayKey();
        var lines = new ObjectArrayList<String>();
        if (AEKeyRendering.get(key.getType()) != null) {
            var elements11 = AEKeyRendering.getTooltip(key);
            for (int index11 = 0; index11 < elements11.size(); index11++) {
                var line = elements11.get(index11);
                lines.add(line.getFormattedText());
            }
        } else lines.add(key.getDisplayName().getFormattedText());
        appendRecipeDetails(lines, resource, resource.stack().what().formatAmount(resource.stack().amount(), AmountFormat.FULL));
        var mod = Platform.getModName(key.getModId());
        if (!mod.isEmpty() && !lines.contains(mod)) lines.add(GuiText.CellViewMod.getLocal(mod));
        return lines;
    }

    public static List<String> tooltip(JeiRecipeDisplay.Resource resource) {
        var lines = new ObjectArrayList<String>();
        lines.add(resource.displayKey().getDisplayName().getFormattedText());
        appendRecipeDetails(lines, resource, Long.toString(resource.stack().amount()));
        return lines;
    }

    private static void appendRecipeDetails(List<String> lines, JeiRecipeDisplay.Resource resource, String amount) {
        JeiRecipeDisplay.Text timing = null;
        var elements = resource.details();
        for (int index9 = 0; index9 < elements.size(); index9++) {
            var detail = elements.get(index9);
            if (isTiming(detail)) timing = detail;
        }
        boolean input = resource.role() == JeiRecipeDisplay.Role.INPUT;
        boolean catalyst = input && resource.hasDetail(JeiText.Catalyst);
        boolean presence = catalyst || input && resource.hasDetail(JeiText.NotConsumed);
        if (!catalyst) lines.add(presence ? JeiText.PresentAmount.getLocal(amount)
            : timing == null ? (input ? JeiText.Consume : JeiText.Produce).getLocal(amount)
            : (input ? JeiText.ConsumeAt : JeiText.ProduceAt).getLocal(timing.local(), amount));
        var elements16 = resource.details();
        for (int index16 = 0; index16 < elements16.size(); index16++) {
            var detail = elements16.get(index16);
            if (isTiming(detail)) continue;
            if (detail.text() == JeiText.Catalyst && resource.stack().amount() != 1) {
                lines.add(detail.local() + " \u00d7 " + amount);
            } else if (detail.text() == JeiText.Chance) {
                if (presence) continue;
                lines.add(new JeiRecipeDisplay.Text(input ? JeiText.ConsumeChance : JeiText.ProduceChance,
                    detail.arguments(), detail.context(), detail.energy()).local());
            } else lines.add(detail.local());
        }
    }

    private static boolean isTiming(JeiRecipeDisplay.Text text) {
        return text.text() == JeiText.Start || text.text() == JeiText.Tick || text.text() == JeiText.End;
    }

    /**
     * Reuses AE2S's native compact long label; the tooltip always retains exact raw units.
     */
    public static void renderAmount(Minecraft minecraft, int x, int y, JeiRecipeDisplay.Resource resource) {
        if (resource.stack().amount() != 1) {
            StackSizeRenderer.renderSizeLabel(minecraft.fontRenderer, x, y,
                resource.stack().what().formatAmount(resource.stack().amount(), AmountFormat.SLOT), false);
            GlStateManager.disableLighting();
            GlStateManager.disableDepth();
            GlStateManager.enableBlend();
        }
    }

    @SuppressWarnings("unused") // Custom pages may draw the chance overlay independently.
    public static void renderChance(Minecraft minecraft, int x, int y, JeiRecipeDisplay.Resource resource, JeiRenderOptions options) {
        drawChance(minecraft, x, y, chanceLabel(resource, options));
    }

    private static String chanceLabel(JeiRecipeDisplay.Resource resource, JeiRenderOptions options) {
        var chance = resource.chance();
        if (!options.chanceOverlay() || chance == null || chance.percent() == 100 && !chance.attributeDriven()) return "";
        String percent = String.format(Locale.ROOT, "%.2f", chance.percent());
        while (percent.endsWith("0")) percent = percent.substring(0, percent.length() - 1);
        if (percent.endsWith(".")) percent = percent.substring(0, percent.length() - 1);
        return percent + "%" + (chance.attributeDriven() ? "*" : "");
    }

    private static void drawChance(Minecraft minecraft, int x, int y, String label) {
        if (label.isEmpty()) return;
        GlStateManager.disableDepth();
        GlStateManager.disableLighting();
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(x + 1, y + 1, 0);
            GlStateManager.scale(.6, .6, 1);
            minecraft.fontRenderer.drawString(label, 0, 0, 0xffead76c, true);
        } finally {
            GlStateManager.popMatrix();
            GlStateManager.enableBlend();
        }
    }

    /**
     * Same layer order for a key without an exact native query converter.
     */
    public static void renderFallback(Minecraft minecraft, JeiSlot slot, JeiRecipeDisplay.Resource resource, JeiRenderOptions options) {
        int lighting = GuiItemLighting.capture();
        try {
            renderFallbackContents(minecraft, slot, resource, chanceLabel(resource, options));
        } finally {
            GuiItemLighting.restore(lighting);
        }
    }

    private static void renderFallbackContents(Minecraft minecraft, JeiSlot slot, JeiRecipeDisplay.Resource resource, String label) {
        slot.skin().background(minecraft, slot, resource);
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(slot.x() + slot.inset(), slot.y() + slot.inset(), 0);
            GlStateManager.scale((slot.width() - slot.inset() * 2) / 16.0, (slot.height() - slot.inset() * 2) / 16.0, 1);
            if (AEKeyRendering.get(resource.displayKey().getType()) != null) {
                AEKeyRendering.drawInGui(minecraft, 0, 0, resource.displayKey());
            } else {
                minecraft.fontRenderer.drawString("?", 4, 4, 0xaa2222);
            }
        } finally {
            GlStateManager.popMatrix();
            GlStateManager.enableBlend();
            GlStateManager.disableDepth();
            GlStateManager.disableLighting();
            GlStateManager.color(1, 1, 1, 1);
        }
        foreground(minecraft, slot, resource, label);
    }

    private static void foreground(Minecraft minecraft, JeiSlot slot, JeiRecipeDisplay.Resource row, String label) {
        slot.skin().foreground(minecraft, slot, row);
        drawChance(minecraft, slot.x(), slot.y(), label);
        renderAmount(minecraft, slot.x() + slot.width() - slot.inset() - 16, slot.y() + slot.height() - slot.inset() - 16, row);
    }

    @SuppressWarnings("unchecked") // The exact IIngredientType binding also owns the native group's generic type.
    private <T> void addFallback(JeiRecipeDisplay display, IngredientConverter<T> fallback) {
        Bucket<T> target = null;
        for (int index5 = 0; index5 < buckets.size(); index5++) {
            var bucket = buckets.get(index5);
            if (bucket.converter.getIngredientType() == fallback.getIngredientType()) {
                target = (Bucket<T>) bucket;
                break;
            }
        }
        var elements18 = display.resources();
        for (int index18 = 0; index18 < elements18.size(); index18++) {
            var row = elements18.get(index18);
            if (!converted.containsKey(row)) {
                var ingredient = fallback.getIngredientFromStack(row.stack());
                if (ingredient != null) {
                    if (target == null) {
                        target = new Bucket<>(fallback);
                        buckets.add(target);
                    }
                    target.fallback = fallback;
                    target.put(row, ingredient);
                    if (target.wrapped == null) target.wrapped = new ReferenceOpenHashSet<>(1);
                    target.wrapped.add(row);
                    converted.put(row, target);
                }
            }
        }
    }

    /**
     * A registered native ingredient, or AE2S's wrapped GenericStack fallback, is present in the JEI group.
     */
    public boolean supports(JeiRecipeDisplay.Resource resource) {
        return converted.containsKey(resource);
    }

    public boolean queryConflict(JeiRecipeDisplay.Resource resource) {
        return queryConflicts != null && queryConflicts.contains(resource);
    }

    /**
     * Native alternatives must use one ingredient type; equal keys retain their individual rows.
     */
    public boolean canCombine(List<JeiRecipeDisplay.Resource> rows) {
        if (rows.isEmpty()) return false;
        var bucket = converted.get(rows.getFirst());
        if (bucket == null) return false;
        for (int index13 = 0; index13 < rows.size(); index13++) {
            var row = rows.get(index13);
            if (converted.get(row) != bucket) return false;
        }
        return true;
    }

    public void index(IIngredients ingredients) {
        for (int index1 = 0; index1 < buckets.size(); index1++) {
            var bucket = buckets.get(index1);
            bucket.index(ingredients);
        }
    }

    /**
     * Custom pages can use native groups directly, or initialize their own coordinates through this bridge.
     */
    public void initialize(IRecipeLayout layout, int inputSlots, int outputSlots, int columns,
                           int inputX, int outputX, int y, int stride) {
        var inputs = new ObjectArrayList<JeiSlot>(inputSlots);
        var outputs = new ObjectArrayList<JeiSlot>(outputSlots);
        for (int i = 0; i < inputSlots + outputSlots; i++) {
            boolean input = i < inputSlots;
            int relative = input ? i : i - inputSlots;
            (input ? inputs : outputs).add(new JeiSlot((input ? inputX : outputX) + relative % columns * stride,
                y + relative / columns * stride, 16, 16, 0, JeiSlot.PLAIN));
        }
        initialize(layout, inputs, outputs, JeiRenderOptions.defaults());
    }

    public void initialize(IRecipeLayout layout, List<JeiSlot> inputs, List<JeiSlot> outputs, JeiRenderOptions options) {
        for (int index2 = 0; index2 < buckets.size(); index2++) {
            var bucket = buckets.get(index2);
            bucket.initialize(layout, inputs, outputs, nativeRegistry, options);
        }
    }

    /**
     * Replaces only this page's slots, retaining its single tooltip callback per native type.
     */
    public void reposition(IRecipeLayout layout, int previousSlots, List<JeiSlot> inputs, List<JeiSlot> outputs, JeiRenderOptions options) {
        for (int index4 = 0; index4 < buckets.size(); index4++) {
            var bucket = buckets.get(index4);
            bucket.reposition(layout, previousSlots, inputs, outputs, nativeRegistry, options);
        }
    }

    /**
     * Every slot is explicitly cleared before filling a panel, including slots absent in this recipe.
     */
    public void show(IRecipeLayout layout, List<JeiRecipeDisplay.Resource> inputs, List<JeiRecipeDisplay.Resource> outputs,
                     int inputSlots, int outputSlots) {
        var inputGroups = new ObjectArrayList<List<JeiRecipeDisplay.Resource>>(inputs.size());
        var outputGroups = new ObjectArrayList<List<JeiRecipeDisplay.Resource>>(outputs.size());
        for (int index7 = 0; index7 < inputs.size(); index7++) {
            var row = inputs.get(index7);
            inputGroups.add(List.of(row));
        }
        for (int index8 = 0; index8 < outputs.size(); index8++) {
            var row = outputs.get(index8);
            outputGroups.add(List.of(row));
        }
        showGroups(layout, inputGroups, outputGroups, inputSlots, outputSlots);
    }

    /**
     * Candidates cycle inside native groups; index() still contains every original candidate.
     */
    public void showGroups(IRecipeLayout layout, List<List<JeiRecipeDisplay.Resource>> inputs,
                           List<List<JeiRecipeDisplay.Resource>> outputs, int inputSlots, int outputSlots) {
        if (inputs.size() > inputSlots || outputs.size() > outputSlots) {
            throw new IllegalArgumentException("JEI panel exceeds initialized slot capacity");
        }
        for (int index3 = 0; index3 < buckets.size(); index3++) {
            var bucket = buckets.get(index3);
            bucket.show(layout, inputs, outputs, inputSlots, outputSlots);
        }
    }

    private static final class WrappedIngredientConverter implements IngredientConverter<ItemStack> {
        @Override
        public IIngredientType<ItemStack> getIngredientType() {
            return VanillaTypes.ITEM;
        }

        @Override
        public ItemStack getIngredientFromStack(GenericStack stack) {
            return GenericStack.wrapInItemStack(stack);
        }

        @Override
        public @Nullable GenericStack getStackFromIngredient(ItemStack ingredient) {
            return GenericStack.unwrapItemStack(ingredient);
        }
    }

    private static class Bucket<T> {
        private final IngredientConverter<T> converter;
        private @Nullable ReferenceOpenHashSet<JeiRecipeDisplay.Resource> wrapped;
        private final Reference2ObjectOpenHashMap<JeiRecipeDisplay.Resource, T> entries = new Reference2ObjectOpenHashMap<>(2);
        private final ObjectArrayList<List<T>> inputs = new ObjectArrayList<>(1);
        private final ObjectArrayList<List<T>> outputs = new ObjectArrayList<>(1);
        private final ObjectArrayList<List<JeiRecipeDisplay.Resource>> visible = new ObjectArrayList<>();
        @Nullable
        private IngredientConverter<T> fallback;

        Bucket(IngredientConverter<T> converter) {
            this.converter = converter;
        }

        private boolean usesKeyRenderer(JeiRecipeDisplay.Resource row) {
            return row.preview() != null || wrapped != null && wrapped.contains(row);
        }

        private void put(JeiRecipeDisplay.Resource resource, T ingredient) {
            entries.put(resource, ingredient);
            (resource.role() == JeiRecipeDisplay.Role.INPUT ? inputs : outputs).add(ObjectArrayList.of(ingredient));
        }

        void index(IIngredients ingredients) {
            ingredients.setInputLists(converter.getIngredientType(), inputs);
            ingredients.setOutputLists(converter.getIngredientType(), outputs);
        }

        void initialize(IRecipeLayout layout, List<JeiSlot> inputs, List<JeiSlot> outputs,
                        @Nullable IIngredientRegistry registry, JeiRenderOptions options) {
            initializeSlots(layout, inputs, outputs, registry, options);
            var group = converter.getIngredientGroup(layout);
            group.addTooltipCallback((slot, _, ingredient, lines) -> {
                var row = displayed(slot, ingredient);
                if (row != null) {
                    if (usesKeyRenderer(row)) {
                        lines.clear();
                        lines.addAll(genericTooltip(row));
                    } else {
                        appendRecipeDetails(lines, row, Long.toString(row.stack().amount()));
                    }
                }
            });
        }

        void initializeSlots(IRecipeLayout layout, List<JeiSlot> inputs, List<JeiSlot> outputs,
                             @Nullable IIngredientRegistry registry, JeiRenderOptions options) {
            var group = converter.getIngredientGroup(layout);
            for (int i = 0; i < inputs.size() + outputs.size(); i++) {
                boolean input = i < inputs.size();
                var slot = input ? inputs.get(i) : outputs.get(i - inputs.size());
                if (registry == null) {
                    group.init(i, input, slot.x() + slot.inset(), slot.y() + slot.inset());
                } else {
                    // HEI draws ingredients after wrapper.drawInfo; amounts must overlay in the native renderer.
                    group.init(i, input, renderer(registry.getIngredientRenderer(converter.getIngredientType()), i, slot, options),
                        slot.x(), slot.y(), slot.width(), slot.height(), 0, 0);
                }
            }
        }

        void reposition(IRecipeLayout layout, int previousSlots, List<JeiSlot> inputs, List<JeiSlot> outputs,
                        @Nullable IIngredientRegistry registry, JeiRenderOptions options) {
            var group = converter.getIngredientGroup(layout);
            for (int i = 0; i < previousSlots; i++) {
                group.set(i, (T) null);
                group.getGuiIngredients().remove(i);
            }
            initializeSlots(layout, inputs, outputs, registry, options);
        }

        @Nullable
        private JeiRecipeDisplay.Resource displayed(int slot, T ingredient) {
            if (slot < 0 || slot >= visible.size()) return null;
            var elements10 = visible.get(slot);
            for (int index10 = 0; index10 < elements10.size(); index10++) {
                var row = elements10.get(index10);
                if (entries.get(row) == ingredient) return row;
            }
            var stack = fallback == null ? null : fallback.getStackFromIngredient(ingredient);
            if (stack == null) stack = converter.getStackFromIngredient(ingredient);
            if (stack != null) {
                var elements12 = visible.get(slot);
                for (int index12 = 0; index12 < elements12.size(); index12++) {
                    var row = elements12.get(index12);
                    if (row.stack().what().equals(stack.what())) return row;
                }
            }
            return null;
        }

        private IIngredientRenderer<T> renderer(IIngredientRenderer<T> original, int index, JeiSlot slot, JeiRenderOptions options) {
            return new IIngredientRenderer<>() {
                private @Nullable FluidStackRenderer fluid;
                private JeiSlot located = slot;
                private @Nullable JeiRecipeDisplay.Chance lastChance;
                private String label = "";

                @Override
                public void render(Minecraft minecraft, int x, int y, @Nullable T ingredient) {
                    int lighting = GuiItemLighting.capture();
                    try {
                        renderContents(minecraft, x, y, ingredient);
                    } finally {
                        GuiItemLighting.restore(lighting);
                    }
                }

                private void renderContents(Minecraft minecraft, int x, int y, @Nullable T ingredient) {
                    if (ingredient != null) {
                        var row = displayed(index, ingredient);
                        // Native coordinates include the category origin, while skin slots are category-relative.
                        if (located.x() != x || located.y() != y)
                            located = new JeiSlot(x, y, slot.width(), slot.height(), slot.inset(), slot.skin());
                        if (row != null && usesKeyRenderer(row)) {
                            renderFallbackContents(minecraft, located, row, chanceLabelFor(row));
                            return;
                        }
                        if (row != null) located.skin().background(minecraft, located, row);
                        GlStateManager.pushMatrix();
                        try {
                            GlStateManager.translate(x + slot.inset(), y + slot.inset(), 0);
                            int width = slot.width() - slot.inset() * 2;
                            int height = slot.height() - slot.inset() * 2;
                            if (ingredient instanceof FluidStack stack) {
                                // A one-unit query identity fills the native fluid panel at capacity one.
                                if (fluid == null)
                                    fluid = new FluidStackRenderer(1, false, width, height, null);
                                fluid.render(minecraft, 0, 0, stack);
                            } else {
                                GlStateManager.scale(width / 16.0, height / 16.0, 1);
                                original.render(minecraft, 0, 0, ingredient);
                            }
                        } finally {
                            GlStateManager.popMatrix();
                        }
                        if (row != null) foreground(minecraft, located, row, chanceLabelFor(row));
                    }
                }

                private String chanceLabelFor(JeiRecipeDisplay.Resource row) {
                    if (lastChance != row.chance()) {
                        lastChance = row.chance();
                        label = chanceLabel(row, options);
                    }
                    return label;
                }

                @Override
                public List<String> getTooltip(Minecraft minecraft, T ingredient, ITooltipFlag tooltipFlag) {
                    var row = displayed(index, ingredient);
                    if (row != null && usesKeyRenderer(row)) return ObjectArrayList.of();
                    return original.getTooltip(minecraft, ingredient, tooltipFlag);
                }

                @Override
                public FontRenderer getFontRenderer(Minecraft minecraft, T ingredient) {
                    var row = displayed(index, ingredient);
                    if (row != null && usesKeyRenderer(row)) return minecraft.fontRenderer;
                    return original.getFontRenderer(minecraft, ingredient);
                }
            };
        }

        void show(IRecipeLayout layout, List<List<JeiRecipeDisplay.Resource>> inputRows, List<List<JeiRecipeDisplay.Resource>> outputRows,
                  int inputSlots, int outputSlots) {
            var group = converter.getIngredientGroup(layout);
            visible.clear();
            for (int i = 0; i < inputSlots + outputSlots; i++) {
                visible.add(List.of());
                group.set(i, (T) null);
            }
            fill(group, inputRows, 0);
            fill(group, outputRows, inputSlots);
        }

        private void fill(IGuiIngredientGroup<T> group, List<List<JeiRecipeDisplay.Resource>> rows, int offset) {
            for (int i = 0; i < rows.size(); i++) {
                var elements15 = rows.get(i);
                if (elements15.size() == 1) {
                    var row = elements15.getFirst();
                    var value = entries.get(row);
                    if (value != null) {
                        visible.set(offset + i, List.of(row));
                        group.set(offset + i, value);
                    }
                    continue;
                }
                var values = new ObjectArrayList<T>(elements15.size());
                var shown = new ObjectArrayList<JeiRecipeDisplay.Resource>(elements15.size());
                for (int index15 = 0; index15 < elements15.size(); index15++) {
                    var row = elements15.get(index15);
                    var ingredient = entries.get(row);
                    if (ingredient != null) {
                        values.add(ingredient);
                        shown.add(row);
                    }
                }
                visible.set(offset + i, shown);
                if (!values.isEmpty()) group.set(offset + i, values);
            }
        }
    }
}
