package com.circulation.prototype_eng.api.client.jei;

import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import ae2.core.localization.LocalizationEnum;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements.WillType;
import com.circulation.prototype_eng.api.recipe.requirement.EnvironmentConditions;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement.Preview;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLists;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * Immutable declared display data. No machine, process, matcher or chance callback is evaluated.
 * All lists, including nested text arguments and contexts, are borrowed read-only for this display's lifetime.
 * Callers must finish building them before construction and must not mutate them afterwards.
 */
@SideOnly(Side.CLIENT)
public record JeiRecipeDisplay(List<Resource> resources, List<Text> information, List<BloodMagic> bloodMagic,
                               List<Starlight> starlight, List<Environment> environment) {
    public JeiRecipeDisplay(List<Resource> resources, List<Text> information) {
        this(resources, information, List.of());
    }

    public JeiRecipeDisplay(List<Resource> resources, List<Text> information, List<BloodMagic> bloodMagic) {
        this(resources, information, bloodMagic, List.of());
    }

    public JeiRecipeDisplay(List<Resource> resources, List<Text> information, List<BloodMagic> bloodMagic, List<Starlight> starlight) {
        this(resources, information, bloodMagic, starlight, List.of());
    }

    public enum Role {INPUT, OUTPUT}

    public sealed interface ResourceIcon permits BloodMagic, Starlight, Environment {
        Role role();
    }

    public record BloodMagic(@Nullable WillType willType, Role role, double amount, boolean perTick, double limit,
                             List<Text> context) implements ResourceIcon {
    }

    public record Starlight(Role role, int amount, List<Text> context) implements ResourceIcon {
    }

    public record Environment(EnvironmentConditions.Description condition, List<Text> context) implements ResourceIcon {
        @Override
        public Role role() {
            return Role.INPUT;
        }
    }

    /**
     * One candidate icon; alternatives retain their shared selection explanation in details.
     */
    public record Resource(GenericStack stack, Role role, List<Text> details, @Nullable Chance chance,
                           @Nullable CandidateGroup candidates, @Nullable AEKey preview) {
        public Resource(GenericStack stack, Role role, List<Text> details, @Nullable Chance chance, @Nullable CandidateGroup candidates) {
            this(stack, role, details, chance, candidates, null);
        }

        public AEKey displayKey() {
            return preview == null ? stack.what() : preview;
        }

        public Resource {
            if (stack.amount() <= 0) {
                throw new IllegalArgumentException("Display quantities must be positive");
            }
        }

        public Resource(GenericStack stack, Role role, List<Text> details) {
            this(stack, role, details, null, null);
        }

        public boolean hasDetail(LocalizationEnum kind) {
            for (int index = 0; index < details.size(); index++)
                if (details.get(index).hasDetail(kind)) return true;
            return false;
        }
    }

    /**
     * Pure declaration; attribute-driven chance is marked rather than evaluated.
     */
    public record Chance(double percent, boolean attributeDriven) {
        public Chance {
            if (!Double.isFinite(percent)) throw new IllegalArgumentException("Non-finite display chance");
        }
    }

    /**
     * Identity scopes candidate rows; equal names from unrelated declarations never merge.
     */
    public record CandidateGroup(String name, int alternativeSlots) {
        public CandidateGroup {
            if (alternativeSlots <= 0) throw new IllegalArgumentException("Non-positive candidate slot count");
        }

        public CandidateGroup(String name) {
            this(name, 1);
        }
    }

    public record Energy(long amount, Role role, boolean perTick) {
        public Energy(long amount, Role role) {
            this(amount, role, false);
        }

        public Energy {
            if (amount <= 0) throw new IllegalArgumentException("Non-positive display energy");
        }
    }

    public record Text(LocalizationEnum text, List<Object> arguments, List<Text> context, @Nullable Energy energy) {

        public Text(LocalizationEnum text, List<Object> arguments) {
            this(text, arguments, ObjectLists.emptyList(), null);
        }

        @SuppressWarnings("unused") // Retains the existing external scoped-text constructor.
        public Text(LocalizationEnum text, List<Object> arguments, List<Text> context) {
            this(text, arguments, context, null);
        }

        @FunctionalInterface
        public interface LocalizedArgument {
            String local();
        }

        public static Text of(LocalizationEnum text, Object... arguments) {
            return new Text(text, ObjectArrayList.of(arguments));
        }

        private record Tooltip(String value) implements LocalizationEnum {
            @Override
            public String getTranslationKey() {
                return value;
            }
        }

        public static Text tooltip(String value) {
            return new Text(new Tooltip(value), List.of());
        }

        private boolean hasDetail(LocalizationEnum kind) {
            if (text == kind) return true;
            for (int index = 0; index < context.size(); index++)
                if (context.get(index).hasDetail(kind)) return true;
            return false;
        }

        public String local() {
            var result = new StringBuilder();
            for (int index = 0; index < context.size(); index++) {
                var explanation = context.get(index);
                result.append(explanation.local()).append(" · ");
            }
            if (text instanceof Tooltip(String line)) {
                return result.append(I18n.hasKey(line) ? I18n.format(line) : line).toString();
            }
            var values = arguments.toArray();
            for (int i = 0; i < values.length; i++) {
                if (values[i] instanceof LocalizedArgument argument) values[i] = argument.local();
            }
            return result.append(text.getLocal(values)).toString();
        }

        public Text scoped(List<Text> scope) {
            if (scope.isEmpty()) return this;
            if (context.isEmpty()) return new Text(text, arguments, scope, energy);
            var combined = new ObjectArrayList<Text>(scope.size() + context.size());
            combined.addAll(scope);
            combined.addAll(context);
            return new Text(text, arguments, combined, energy);
        }
    }

    /**
     * Scoped builders share destinations while preserving nested checkpoint/alternative meaning.
     */
    public static class Builder {
        private final ObjectArrayList<Resource> resources;
        private final ObjectArrayList<Text> information;
        private final ObjectArrayList<BloodMagic> bloodMagic;
        private final ObjectArrayList<Starlight> starlight;
        private final ObjectArrayList<Environment> environment;
        private final List<Text> scope;
        @Nullable
        private final Chance chance;
        @Nullable
        private final CandidateGroup candidates;

        public Builder() {
            this(new ObjectArrayList<>(), new ObjectArrayList<>(), new ObjectArrayList<>(), new ObjectArrayList<>(), new ObjectArrayList<>(),
                ObjectLists.emptyList(), null, null);
        }

        private Builder(ObjectArrayList<Resource> resources, ObjectArrayList<Text> information, ObjectArrayList<BloodMagic> bloodMagic,
                        ObjectArrayList<Starlight> starlight, ObjectArrayList<Environment> environment, List<Text> scope,
                        @Nullable Chance chance, @Nullable CandidateGroup candidates) {
            this.resources = resources;
            this.information = information;
            this.bloodMagic = bloodMagic;
            this.starlight = starlight;
            this.environment = environment;
            this.scope = scope;
            this.chance = chance;
            this.candidates = candidates;
        }

        private List<Text> withDetails(Text[] details) {
            if (details.length == 0) return scope;
            var combined = new ObjectArrayList<Text>(scope.size() + details.length);
            combined.addAll(scope);
            combined.addElements(scope.size(), details);
            return combined;
        }

        public Builder scoped(Text... explanation) {
            return new Builder(resources, information, bloodMagic, starlight, environment, withDetails(explanation), chance, candidates);
        }

        public Builder chance(double percent, boolean attributeDriven) {
            return new Builder(resources, information, bloodMagic, starlight, environment, scope, new Chance(percent, attributeDriven), candidates);
        }

        public Builder candidates(CandidateGroup group) {
            return new Builder(resources, information, bloodMagic, starlight, environment, scope, chance, group);
        }

        public void resource(GenericStack stack, Role role, Text... details) {
            resourceWithIcon(stack, role, null, details);
        }

        public void resourceWithIcon(GenericStack stack, Role role, @Nullable AEKey icon, Text... details) {
            resources.add(new Resource(stack, role, withDetails(details), chance, candidates, icon));
        }

        public int resourceCount() {
            return resources.size();
        }

        public void applyPreviews(int start, Map<AEKey, Preview> previews) {
            for (int i = start; i < resources.size(); i++) {
                var row = resources.get(i);
                var preview = previews.get(row.stack().what());
                if (preview == null) continue;
                var details = row.details();
                if (!preview.tooltips().isEmpty()) {
                    var combined = new ObjectArrayList<Text>(details.size() + preview.tooltips().size());
                    combined.addAll(details);
                    for (var line : preview.tooltips()) combined.add(Text.tooltip(line));
                    details = combined;
                }
                resources.set(i, new Resource(row.stack(), row.role(), details, row.chance(), row.candidates(),
                    preview.icon() == null ? row.preview() : preview.icon()));
            }
        }

        public void information(Text line) {
            // A single line carries its complete scope, even when panel boundaries split information.
            information.add(line.scoped(scope));
        }

        public void energy(long amount, Role role, Text line) {
            energy(amount, role, false, line);
        }

        public void energy(long amount, Role role, boolean perTick, Text line) {
            information(new Text(line.text(), line.arguments(), line.context(), new Energy(amount, role, perTick)));
        }

        public void bloodMagic(BloodMagic resource) {
            if (scope.isEmpty()) {
                bloodMagic.add(resource);
                return;
            }
            var context = new ObjectArrayList<>(scope);
            context.addAll(resource.context());
            bloodMagic.add(new BloodMagic(resource.willType(), resource.role(), resource.amount(), resource.perTick(), resource.limit(), context));
        }

        public void starlight(Starlight ingredient) {
            if (scope.isEmpty()) {
                starlight.add(ingredient);
                return;
            }
            var context = new ObjectArrayList<>(scope);
            context.addAll(ingredient.context());
            starlight.add(new Starlight(ingredient.role(), ingredient.amount(), context));
        }

        public void environment(EnvironmentConditions.Description condition) {
            environment.add(new Environment(condition, scope));
        }

        public void environment(Environment ingredient) {
            if (scope.isEmpty()) {
                environment.add(ingredient);
                return;
            }
            var context = new ObjectArrayList<>(scope);
            context.addAll(ingredient.context());
            environment.add(new Environment(ingredient.condition(), context));
        }

        /**
         * Transfers the accumulated lists; this builder and its scoped builders must no longer be mutated.
         */
        public JeiRecipeDisplay build() {
            return new JeiRecipeDisplay(resources, information, bloodMagic, starlight, environment);
        }
    }
}
