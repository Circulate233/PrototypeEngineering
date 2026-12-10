package com.circulation.prototype_eng.api.recipe.overlay;

import com.circulation.prototype_eng.api.recipe.requirement.EnergyRequirement;


/**
 * Energy quantity overrides use -1 to inherit and zero to disable a transfer.
 * The output option uses -1 to inherit, 0 for false, and 1 for true.
 */
public record EnergyRequirementPatch(long startInput, long inputsPerTick, long outputsPerTick, long endOutput,
                                     int voidExcessOutputs) {
    public EnergyRequirementPatch {
        if (startInput < -1 || inputsPerTick < -1 || outputsPerTick < -1 || endOutput < -1) {
            throw new IllegalArgumentException("Energy overlay quantities must be nonnegative or -1 to inherit");
        }
    }

    public EnergyRequirementPatch(long inputsPerTick, long outputsPerTick, int voidExcessOutputs) {
        this(-1, inputsPerTick, outputsPerTick, -1, voidExcessOutputs);
    }

    public EnergyRequirement apply(EnergyRequirement base) {
        if (startInput == -1 && inputsPerTick == -1 && outputsPerTick == -1 && endOutput == -1 && voidExcessOutputs == -1) {
            return base;
        }
        return new EnergyRequirement(startInput == -1 ? base.input() : startInput,
            inputsPerTick == -1 ? base.inputPerTick() : inputsPerTick,
            outputsPerTick == -1 ? base.outputPerTick() : outputsPerTick, endOutput == -1 ? base.output() : endOutput,
            voidExcessOutputs == -1 ? base.voidExcessOutputs() : voidExcessOutputs == 1, base.inputAllocation());
    }
}
