package com.circulation.prototype_eng.api.structure;

import ae2.api.orientation.BlockOrientation;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeWorkBudget;
import com.circulation.prototype_eng.util.BlockPos2ObjectMap;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

record OptionalStructure(MachineStructure child) implements MachineStructure {
    @Override public boolean optional() { return true; }
    @Override public ResourceLocation id() { return child.id(); }
    @Override public BlockOrientation orientation() { return child.orientation(); }
    @Override public boolean hideWorldBlocks() { return child.hideWorldBlocks(); }
    @Override public BlockPos2ObjectMap<StructureDisplay> displays() { return child.displays(); }
    @Override public boolean planReusable() { return child.planReusable(); }

    @Override
    public MachineStructure transform(StructureTransform rotation) {
        return StructureDefinitions.optional(child.transform(rotation));
    }

    @Override
    public StructureOperation<MachineStructure> beginTransform(StructureTransform rotation) {
        var transform = child.beginTransform(rotation);
        return new StructureOperation<>() {
            @Override
            public boolean advance(RecipeWorkBudget work) {
                if (complete()) return true;
                if (!transform.advance(work)) return false;
                finish(StructureDefinitions.optional(transform.result()));
                return true;
            }
        };
    }

    @Override
    public void collectReads(StructureReadPlan.Builder plan, BlockPos anchor, BlockPos controller) {
        child.collectReads(plan, anchor, controller);
    }

    @Override
    public StructureOperation<@Nullable Void> beginCollectReads(StructureReadPlan.Builder plan, BlockPos anchor, BlockPos controller) {
        return child.beginCollectReads(plan, anchor, controller);
    }

    @Override
    public @Nullable StructureMatch match(StructureSnapshot snapshot, BlockPos anchor, BlockPos controller) {
        return child.match(snapshot, anchor, controller);
    }

    @Override
    public StructureOperation<StructureMatchResult> beginMatch(StructureSnapshot snapshot, BlockPos anchor, BlockPos controller) {
        return child.beginMatch(snapshot, anchor, controller);
    }
}
