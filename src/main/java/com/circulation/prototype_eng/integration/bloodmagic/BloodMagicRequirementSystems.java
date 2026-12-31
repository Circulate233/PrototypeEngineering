package com.circulation.prototype_eng.integration.bloodmagic;

import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements.DemonWill;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements.LifeEssence;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements.WillType;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementSystem;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.api.storage.StorageContext;
import com.circulation.prototype_eng.api.structure.StructureComponents;
import com.circulation.prototype_eng.integration.bloodmagic.BloodMagicHatchTile.Kind;
import com.circulation.prototype_eng.integration.bloodmagic.BloodMagicHatchTile.RecipePort;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.util.text.TextComponentTranslation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class BloodMagicRequirementSystems {
    private BloodMagicRequirementSystems() {
    }

    private static List<StructureComponents.Binding<RecipePort>> ports(RecipeProcess process) {
        var components = process.owner().components().get(StructureComponents.TYPE);
        return components == null ? List.of() : components.get(BloodMagicHatchTile.TYPE);
    }

    private static int firstAvailable(List<StructureComponents.Binding<RecipePort>> bindings, Kind kind) {
        for (int i = 0; i < bindings.size(); i++) {
            if (bindings.get(i).entry().component().available(kind)) return i;
        }
        return -1;
    }

    private static List<StorageContext> contexts(RecipeProcess process, Kind kind, @Nullable WillType type) {
        StorageContext first = null;
        ReferenceOpenHashSet<StorageContext> seen = null;
        var bindings = ports(process);
        for (int i = 0; i < bindings.size(); i++) {
            var port = bindings.get(i).entry().component();
            if (!port.available(kind)) continue;
            var pool = port.balance(type);
            if (pool == null) continue;
            var context = pool.context();
            if (context == first) continue;
            if (first == null) {
                first = context;
                continue;
            }
            if (seen == null) {
                seen = new ReferenceOpenHashSet<>(Math.min(bindings.size(), 6));
                seen.add(first);
            }
            seen.add(context);
        }
        if (seen != null) return List.copyOf(seen);
        return first == null ? List.of() : List.of(first);
    }

    private static RequirementTransaction blocked(String reason, Object... arguments) {
        return new Transfer(ProcessResult.blocked(new TextComponentTranslation("recipe.prototype_eng.blood_magic." + reason, arguments)), List.of());
    }

    private record Transfer(ProcessResult result,
                            List<ResourceReservation> reservations) implements RequirementTransaction {
        Transfer(ResourceReservation token) {
            this(ProcessResult.SUCCESS, List.of(token));
        }

        @Override
        public void commit() {
        }

        @Override
        public void rollback() {
        }
    }

    public static final class LifeEssenceSystem implements RecipeRequirementSystem<LifeEssence> {
        private static final RequirementTransaction NEED_ORB = blocked("need_orb");

        private static RequirementTransaction transfer(RecipeProcess process, int input, int output) {
            if (input == 0 && output == 0) return RequirementTransaction.SUCCESS;
            int parallel = RecipeParallelism.effective(process);
            long taken = (long) input * parallel;
            long supplied = (long) output * parallel;
            var bindings = ports(process);
            int first = firstAvailable(bindings, Kind.LIFE_ESSENCE);
            if (first < 0) return NEED_ORB;
            var transfer = RecipeOwnerCalls.call(() -> reserve(bindings, first, taken, supplied));
            return transfer != null ? transfer : blocked("lp_balance", taken, supplied);
        }

        private static @Nullable RequirementTransaction reserve(List<StructureComponents.Binding<RecipePort>> bindings,
                                                                int first, long taken, long supplied) {
            boolean connected = false;
            for (int i = first; i < bindings.size(); i++) {
                var port = bindings.get(i).entry().component();
                if (!port.available(Kind.LIFE_ESSENCE)) continue;
                var soul = port.soul();
                if (soul == null) continue;
                connected = true;
                var token = soul.balance().reserve(soul, taken, supplied, 0, soul.capacity());
                if (token != null) return new Transfer(token);
            }
            return connected ? null : NEED_ORB;
        }

        @Override
        public @Nullable Object crossRecipeTickIo(LifeEssence payload) {
            return payload.inputPerTick() == 0 && payload.outputPerTick() == 0 ? null : payload;
        }

        @Override
        public List<StorageContext> storageContexts(RecipeProcess process, RecipeRequirement<LifeEssence> requirement) {
            return contexts(process, Kind.LIFE_ESSENCE, null);
        }

        @Override
        public RequirementTransaction start(RecipeProcess process, RecipeRequirement<LifeEssence> requirement) {
            return transfer(process, requirement.payload().input(), 0);
        }

        @Override
        public RequirementTransaction tick(RecipeProcess process, RecipeRequirement<LifeEssence> requirement) {
            return transfer(process, requirement.payload().inputPerTick(), requirement.payload().outputPerTick());
        }

        @Override
        public RequirementTransaction end(RecipeProcess process, RecipeRequirement<LifeEssence> requirement) {
            return transfer(process, 0, requirement.payload().output());
        }
    }

    public static final class DemonWillSystem implements RecipeRequirementSystem<DemonWill> {
        private static final RequirementTransaction NEED_INPUT = blocked("need_will_input");
        private static final RequirementTransaction NEED_OUTPUT = blocked("need_will_output");
        private static final RequirementTransaction OVERFLOW = blocked("will_amount_overflow");

        private static Kind kind(DemonWill payload) {
            return payload.output() ? Kind.WILL_OUTPUT : Kind.WILL_INPUT;
        }

        private static RequirementTransaction transfer(RecipeProcess process, DemonWill payload) {
            var kind = kind(payload);
            double amount = payload.amount() * RecipeParallelism.effective(process);
            if (!Double.isFinite(amount)) return OVERFLOW;
            var bindings = ports(process);
            int first = firstAvailable(bindings, kind);
            if (first < 0) return payload.output() ? NEED_OUTPUT : NEED_INPUT;
            var transfer = RecipeOwnerCalls.call(() -> reserve(bindings, first, kind, payload, amount));
            return transfer != null ? transfer : blocked(payload.output() ? "will_full" : "will_missing",
                new TextComponentTranslation("recipe.prototype_eng.blood_magic.will_type." + payload.type().serializedName()), amount, payload.limit());
        }

        private static @Nullable RequirementTransaction reserve(List<StructureComponents.Binding<RecipePort>> bindings,
                                                                int first, Kind kind, DemonWill payload, double amount) {
            boolean connected = false;
            for (int i = first; i < bindings.size(); i++) {
                var port = bindings.get(i).entry().component();
                if (!port.available(kind)) continue;
                var will = port.will(payload.type());
                if (will == null) continue;
                var pool = will.balance();
                connected = true;
                var token = payload.output() ? pool.reserve(will, 0, amount, 0, payload.limit())
                    : pool.reserve(will, amount, 0, payload.limit(), Double.MAX_VALUE);
                if (token != null) return new Transfer(token);
            }
            return connected ? null : payload.output() ? NEED_OUTPUT : NEED_INPUT;
        }

        @Override
        public @Nullable Object crossRecipeTickIo(DemonWill payload) {
            return null;
        }

        @Override
        public List<StorageContext> storageContexts(RecipeProcess process, RecipeRequirement<DemonWill> requirement) {
            var payload = requirement.payload();
            return contexts(process, kind(payload), payload.type());
        }

        @Override
        public RequirementTransaction start(RecipeProcess process, RecipeRequirement<DemonWill> requirement) {
            return requirement.payload().output() ? RequirementTransaction.SUCCESS : transfer(process, requirement.payload());
        }

        @Override
        public RequirementTransaction end(RecipeProcess process, RecipeRequirement<DemonWill> requirement) {
            return requirement.payload().output() ? transfer(process, requirement.payload()) : RequirementTransaction.SUCCESS;
        }
    }
}
