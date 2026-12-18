package com.circulation.prototype_eng.integration.jei;

import com.circulation.prototype_eng.api.client.jei.JeiPatternRecipe;
import com.circulation.prototype_eng.api.client.jei.JeiRecipeDisplay;
import com.circulation.prototype_eng.api.client.jei.JeiRecipeIngredients;
import com.circulation.prototype_eng.api.client.jei.JeiRenderOptions;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLists;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Stable panel splitting; no resource or explanation is discarded when a pool exceeds JEI's viewport.
 * Panel groups and candidate cycles are shared read-only for this layout's lifetime.
 */
@SideOnly(Side.CLIENT)
public class RecipePanelLayout {
    public static final int COLUMNS = 4;
    public static final int RESOURCE_CAPACITY = 16;
    static final int SINGLE_OUTPUT_CAPACITY = 24;
    /**
     * Retained for source compatibility; explanations no longer paginate.
     */
    @SuppressWarnings("unused")
    public static final int INFORMATION_CAPACITY = 2;
    private static final JeiRenderOptions EXPANDED = new JeiRenderOptions(true, JeiRenderOptions.CandidateMode.EXPANDED, 0);
    private final List<JeiRecipeDisplay.Text> information;
    private final int pageCount;
    private final List<List<JeiRecipeDisplay.Resource>> inputGroups;
    private final List<List<JeiRecipeDisplay.Resource>> outputGroups;
    private final int inputCapacity;
    private final int outputCapacity;
    private final boolean repeatInput;

    public RecipePanelLayout(JeiRecipeDisplay display) {
        this(display, EXPANDED, null);
    }

    public RecipePanelLayout(JeiRecipeDisplay display, JeiRenderOptions options, @Nullable JeiRecipeIngredients ingredients) {
        this(display, options, ingredients, RESOURCE_CAPACITY, RESOURCE_CAPACITY, false);
    }

    public RecipePanelLayout(JeiRecipeDisplay display, JeiRenderOptions options, @Nullable JeiRecipeIngredients ingredients,
                             int inputCapacity, int outputCapacity, boolean repeatInput) {
        this(display, options, ingredients, inputCapacity, outputCapacity, repeatInput, false);
    }

    RecipePanelLayout(JeiRecipeDisplay display, JeiRenderOptions options, JeiRecipeIngredients ingredients, boolean singleInput) {
        this(display, options, ingredients, RESOURCE_CAPACITY, RESOURCE_CAPACITY, false, singleInput);
    }

    private RecipePanelLayout(JeiRecipeDisplay display, JeiRenderOptions options, @Nullable JeiRecipeIngredients ingredients,
                              int inputCapacity, int outputCapacity, boolean repeatInput, boolean singleInput) {
        if (inputCapacity <= 0 || outputCapacity <= 0)
            throw new IllegalArgumentException("Positive panel capacities required");
        information = display.information();
        var rows = display.resources();
        int inputs = 0;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).role() == JeiRecipeDisplay.Role.INPUT) inputs++;
        }
        inputGroups = groups(rows, JeiRecipeDisplay.Role.INPUT, inputs, options, ingredients);
        outputGroups = groups(rows, JeiRecipeDisplay.Role.OUTPUT, rows.size() - inputs, options, ingredients);
        boolean compact = singleInput && inputGroups.size() <= 1;
        this.inputCapacity = compact ? 1 : inputCapacity;
        this.outputCapacity = compact ? SINGLE_OUTPUT_CAPACITY : outputCapacity;
        this.repeatInput = compact || repeatInput;
        if (repeatInput && inputGroups.size() > inputCapacity)
            throw new IllegalArgumentException("Repeated inputs must fit one panel");
        pageCount = Math.max(1, Math.max(pages(inputGroups.size(), this.inputCapacity),
            pages(outputGroups.size(), this.outputCapacity)));
    }

    private static List<List<JeiRecipeDisplay.Resource>> groups(List<JeiRecipeDisplay.Resource> rows,
                                                                JeiRecipeDisplay.Role role, int count, JeiRenderOptions options,
                                                                @Nullable JeiRecipeIngredients ingredients) {
        if (count == 0) return List.of();
        Reference2ObjectOpenHashMap<JeiRecipeDisplay.CandidateGroup, ObjectArrayList<JeiRecipeDisplay.Resource>> grouped = null;
        if (options.candidates() == JeiRenderOptions.CandidateMode.ALTERNATIVES && ingredients != null) {
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i);
                var group = row.candidates();
                if (row.role() != role || group == null) continue;
                if (grouped == null) grouped = new Reference2ObjectOpenHashMap<>(1);
                grouped.computeIfAbsent(group, _ -> new ObjectArrayList<>(2)).add(row);
            }
            if (grouped != null) {
                for (var entries = grouped.reference2ObjectEntrySet().fastIterator(); entries.hasNext(); )
                    if (!ingredients.canCombine(entries.next().getValue())) entries.remove();
            }
        }
        var result = new ObjectArrayList<List<JeiRecipeDisplay.Resource>>(count);
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            if (row.role() != role) continue;
            var group = row.candidates();
            var candidates = grouped == null || group == null ? null : grouped.get(group);
            if (candidates != null) {
                if (candidates.getFirst() == row) {
                    for (int pick = 0; pick < group.alternativeSlots(); pick++) result.add(candidates);
                }
            } else {
                result.add(List.of(row));
            }
        }
        return result;
    }

    private static int pages(int count, int capacity) {
        return count / capacity + (count % capacity == 0 ? 0 : 1);
    }

    static int declaredSlots(JeiRecipeDisplay display, JeiRecipeDisplay.Role role, JeiRenderOptions options) {
        return countSlots(display, role, options, Integer.MAX_VALUE, false);
    }

    /**
     * Safe pool-wide upper bound before exact converters are available during category registration.
     */
    @SuppressWarnings("unused") // Public helper retained for custom page layouts.
    public static int maximumSlots(JeiRecipeDisplay display, JeiRecipeDisplay.Role role, JeiRenderOptions options) {
        return maximumSlots(display, role, options, RESOURCE_CAPACITY);
    }

    public static int maximumSlots(JeiRecipeDisplay display, JeiRecipeDisplay.Role role, JeiRenderOptions options, int capacity) {
        return countSlots(display, role, options, capacity, true);
    }

    private static int countSlots(JeiRecipeDisplay display, JeiRecipeDisplay.Role role, JeiRenderOptions options,
                                  int capacity, boolean upperBound) {
        long count = 0;
        ReferenceOpenHashSet<JeiRecipeDisplay.CandidateGroup> seen = null;
        var rows = display.resources();
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            if (row.role() != role) continue;
            var group = row.candidates();
            if (options.candidates() == JeiRenderOptions.CandidateMode.ALTERNATIVES && group != null
                && (!upperBound || group.alternativeSlots() > 1)) {
                if (seen == null) seen = new ReferenceOpenHashSet<>(1);
                if (seen.add(group)) count += group.alternativeSlots();
                else if (upperBound) count++;
            } else count++;
        }
        return (int) Math.min(count, capacity);
    }

    private static List<JeiRecipeDisplay.Resource> flattened(List<List<JeiRecipeDisplay.Resource>> groups) {
        var result = new ObjectArrayList<JeiRecipeDisplay.Resource>();
        for (int index = 0; index < groups.size(); index++) {
            var group = groups.get(index);
            result.addAll(group);
        }
        return result;
    }

    private static <T> List<T> panel(List<T> values, int page, int capacity) {
        long start = (long) page * capacity;
        if (start >= values.size()) {
            return ObjectLists.emptyList();
        }
        int from = (int) start;
        int to = (int) Math.min(values.size(), start + capacity);
        return from == 0 && to == values.size() ? values : values.subList(from, to);
    }

    public int pageCount() {
        return pageCount;
    }

    public JeiPatternRecipe patternRecipe(long durationTicks) {
        return JeiPatternRecipe.fromGroups(inputGroups, outputGroups, durationTicks);
    }

    boolean compact() {
        return repeatInput && inputCapacity == 1;
    }

    public int inputSlots() {
        return Math.min(inputCapacity, inputGroups.size());
    }

    public int outputSlots() {
        return Math.min(outputCapacity, outputGroups.size());
    }

    public List<List<JeiRecipeDisplay.Resource>> inputGroups(int page) {
        checkPage(page);
        return panel(inputGroups, repeatInput ? 0 : page, inputCapacity);
    }

    public List<List<JeiRecipeDisplay.Resource>> outputGroups(int page) {
        checkPage(page);
        return panel(outputGroups, page, outputCapacity);
    }

    public List<JeiRecipeDisplay.Resource> inputs(int page) {
        return flattened(inputGroups(page));
    }

    public List<JeiRecipeDisplay.Resource> outputs(int page) {
        return flattened(outputGroups(page));
    }

    public List<JeiRecipeDisplay.Text> information(int page) {
        if (page < 0 || page >= pageCount) throw new IllegalArgumentException("Recipe panel out of range");
        return information;
    }

    private void checkPage(int page) {
        if (page < 0 || page >= pageCount) {
            throw new IllegalArgumentException("Recipe panel out of range");
        }
    }
}
