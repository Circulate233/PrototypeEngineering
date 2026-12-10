package com.circulation.prototype_eng.energy;

import cofh.redstoneflux.api.IEnergyConnection;
import cofh.redstoneflux.api.IEnergyHandler;
import cofh.redstoneflux.api.IEnergyProvider;
import cofh.redstoneflux.api.IEnergyReceiver;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

record RedstoneFluxEnergy(TileEntity tile, EnumFacing side) implements IEnergyStorage {
    static @Nullable IEnergyStorage port(TileEntity tile, EnumFacing side) {
        return supports(tile) ? new RedstoneFluxEnergy(tile, side) : null;
    }

    static boolean supports(TileEntity tile) {
        return tile instanceof IEnergyProvider || tile instanceof IEnergyReceiver
            || tile instanceof cofh.redstoneflux.api.IEnergyStorage;
    }

    @Override
    public int receiveEnergy(int amount, boolean simulate) {
        if (tile instanceof IEnergyReceiver receiver) return receiver.receiveEnergy(side, amount, simulate);
        return tile instanceof cofh.redstoneflux.api.IEnergyStorage storage ? storage.receiveEnergy(amount, simulate) : 0;
    }

    @Override
    public int extractEnergy(int amount, boolean simulate) {
        if (tile instanceof IEnergyProvider provider) return provider.extractEnergy(side, amount, simulate);
        return tile instanceof cofh.redstoneflux.api.IEnergyStorage storage ? storage.extractEnergy(amount, simulate) : 0;
    }

    @Override
    public int getEnergyStored() {
        if (tile instanceof IEnergyHandler handler) return handler.getEnergyStored(side);
        return tile instanceof cofh.redstoneflux.api.IEnergyStorage storage ? storage.getEnergyStored() : 0;
    }

    @Override
    public int getMaxEnergyStored() {
        if (tile instanceof IEnergyHandler handler) return handler.getMaxEnergyStored(side);
        return tile instanceof cofh.redstoneflux.api.IEnergyStorage storage ? storage.getMaxEnergyStored() : 0;
    }

    @Override
    public boolean canExtract() {
        return connected() && (tile instanceof IEnergyProvider || tile instanceof cofh.redstoneflux.api.IEnergyStorage);
    }

    @Override
    public boolean canReceive() {
        return connected() && (tile instanceof IEnergyReceiver || tile instanceof cofh.redstoneflux.api.IEnergyStorage);
    }

    private boolean connected() {
        return !(tile instanceof IEnergyConnection connection) || connection.canConnectEnergy(side);
    }
}
