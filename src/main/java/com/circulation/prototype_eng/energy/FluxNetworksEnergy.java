package com.circulation.prototype_eng.energy;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import sonar.fluxnetworks.api.energy.ITileEnergyHandler;
import sonar.fluxnetworks.api.tiles.IFluxPlug;
import sonar.fluxnetworks.common.handler.TileEntityHandler;

import java.util.function.LongUnaryOperator;

final class FluxNetworksEnergy implements ITileEnergyHandler {
    private static final FluxNetworksEnergy INSTANCE = new FluxNetworksEnergy();

    private FluxNetworksEnergy() {
    }

    static void register() {
        TileEntityHandler.tileEnergyHandlers.addFirst(INSTANCE);
    }

    static @Nullable LongUnaryOperator plug(TileEntity tile, EnumFacing side) {
        if (!(tile instanceof IFluxPlug plug)) return null;
        var handler = plug.getTransferHandler();
        return amount -> handler.receiveFromSupplier(amount, side, false);
    }

    @Override
    public boolean hasCapability(@NotNull TileEntity tile, EnumFacing side) {
        return tile instanceof EnergyHatchBlockEntity hatch && !hatch.isInvalid();
    }

    @Override
    public boolean canAddEnergy(@NotNull TileEntity tile, EnumFacing side) {
        return hasCapability(tile, side) && ((EnergyHatchBlockEntity) tile).mode().hasInput();
    }

    @Override
    public boolean canRemoveEnergy(@NotNull TileEntity tile, EnumFacing side) {
        return hasCapability(tile, side) && ((EnergyHatchBlockEntity) tile).mode().hasOutput();
    }

    @Override
    public long addEnergy(long amount, @NotNull TileEntity tile, EnumFacing side, boolean simulate) {
        return tile instanceof EnergyHatchBlockEntity hatch && !hatch.isInvalid()
            ? NativeEnergyPort.transfer(hatch.inputStorage(), amount, true, simulate) : 0;
    }

    @Override
    public long removeEnergy(long amount, @NotNull TileEntity tile, EnumFacing side) {
        return tile instanceof EnergyHatchBlockEntity hatch && !hatch.isInvalid()
            ? NativeEnergyPort.transfer(hatch.outputStorage(), amount, false, false) : 0;
    }
}
