package com.circulation.prototype_eng.integration.bloodmagic;

import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementThreading;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements.DemonWill;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements.LifeEssence;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements.WillType;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementSystem;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.api.storage.StorageContext;
import com.circulation.prototype_eng.api.structure.StructureComponents;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.util.text.TextComponentTranslation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class BloodMagicRequirementSystems {
    private static final RequirementThreading TRANSFER = RequirementThreading.onOwner(
        RequirementThreading.Step.ACQUIRE, RequirementThreading.Step.CONTEXT);

    private BloodMagicRequirementSystems() {
    }

    private static List<StructureComponents.Binding<BloodMagicHatchTile>> ports(RecipeProcess process) {
        var components = process.owner().components().get(StructureComponents.TYPE);
        return components == null ? List.of() : components.get(BloodMagicHatchTile.TYPE);
    }

    private static List<StorageContext> contexts(RecipeProcess process, BloodMagicHatchTile.Kind kind, @Nullable WillType type) {
        StorageContext first = null;
        ReferenceOpenHashSet<StorageContext> seen = null;
        var bindings = ports(process);
        for (int i = 0; i < bindings.size(); i++) {
            var tile = bindings.get(i).entry().component();
            if (tile.kind() != kind) continue;
            var pool = tile.balance(type);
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
        private static RequirementTransaction transfer(RecipeProcess process, int input, int output) {
            if (input == 0 && output == 0) return RequirementTransaction.SUCCESS;
            int parallel = RecipeParallelism.effective(process);
            long taken = (long) input * parallel;
            long supplied = (long) output * parallel;
            boolean connected = false;
            var bindings = ports(process);
            for (int i = 0; i < bindings.size(); i++) {
                var tile = bindings.get(i).entry().component();
                if (tile.kind() != BloodMagicHatchTile.Kind.LIFE_ESSENCE) continue;
                var soul = tile.soul();
                if (soul == null) continue;
                connected = true;
                var token = soul.balance().reserve(soul, taken, supplied, 0, soul.capacity());
                if (token != null) return new Transfer(token);
            }
            return connected ? blocked("lp_balance", taken, supplied) : blocked("need_orb");
        }

        @Override
        public RequirementThreading threading(LifeEssence payload, RecipeStage stage) {
            boolean transfer = switch (stage) {
                case START -> payload.input() != 0;
                case TICK -> payload.inputPerTick() != 0 || payload.outputPerTick() != 0;
                case END -> payload.output() != 0;
            };
            return transfer ? TRANSFER : RequirementThreading.ASYNC;
        }

        @Override
        public @Nullable Object crossRecipeTickIo(LifeEssence payload) {
            return payload.inputPerTick() == 0 && payload.outputPerTick() == 0 ? null : payload;
        }

        @Override
        public List<StorageContext> storageContexts(RecipeProcess process, RecipeRequirement<LifeEssence> requirement) {
            return contexts(process, BloodMagicHatchTile.Kind.LIFE_ESSENCE, null);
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
        private static BloodMagicHatchTile.Kind kind(DemonWill payload) {
            return payload.output() ? BloodMagicHatchTile.Kind.WILL_OUTPUT : BloodMagicHatchTile.Kind.WILL_INPUT;
        }

        private static RequirementTransaction transfer(RecipeProcess process, DemonWill payload) {
            var kind = kind(payload);
            double amount = payload.amount() * RecipeParallelism.effective(process);
            if (!Double.isFinite(amount)) return blocked("will_amount_overflow");
            boolean connected = false;
            var bindings = ports(process);
            for (int i = 0; i < bindings.size(); i++) {
                var tile = bindings.get(i).entry().component();
                if (tile.kind() != kind) continue;
                var pool = tile.balance(payload.type());
                if (pool == null) continue;
                var will = tile.will(payload.type());
                if (will == null) continue;
                connected = true;
                var token = payload.output() ? pool.reserve(will, 0, amount, 0, payload.limit())
                    : pool.reserve(will, amount, 0, payload.limit(), Double.MAX_VALUE);
                if (token != null) return new Transfer(token);
            }
            return blocked(connected ? payload.output() ? "will_full" : "will_missing" : payload.output() ? "need_will_output" : "need_will_input",
                new TextComponentTranslation("recipe.prototype_eng.blood_magic.will_type." + payload.type().serializedName()), amount, payload.limit());
        }

        @Override
        public RequirementThreading threading(DemonWill payload, RecipeStage stage) {
            boolean transfer = stage == (payload.output() ? RecipeStage.END : RecipeStage.START);
            return transfer ? TRANSFER : RequirementThreading.ASYNC;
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
