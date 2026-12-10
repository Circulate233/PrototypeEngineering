package com.circulation.prototype_eng.energy;

import com.circulation.prototype_eng.PrototypeEngineering;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.common.Loader;
import org.jetbrains.annotations.Nullable;

import java.util.function.LongUnaryOperator;

/**
 * Optional adapters whose entry points keep third-party types out of the native hatch.
 */
public final class EnergyCompatibility {
    private static boolean fluxNetworks;
    private static boolean industrialCraft;
    private static boolean redstoneFlux;

    private EnergyCompatibility() {
    }

    public static void registerCirculationFlowNetworks() {
        if (Loader.isModLoaded("circulation_networks")) {
            CirculationFlowNetworksEnergy.register();
            PrototypeEngineering.LOGGER.info("Enabled native Circulation Flow Networks energy transfer");
        }
    }

    public static void register() {
        if (Loader.isModLoaded("fluxnetworks")) {
            FluxNetworksEnergy.register();
            fluxNetworks = true;
            PrototypeEngineering.LOGGER.info("Enabled native Flux Networks energy transfer");
        }
        industrialCraft = Loader.isModLoaded("ic2");
        redstoneFlux = Loader.isModLoaded("redstoneflux");
        if (industrialCraft) {
            Ic2Energy.register();
            PrototypeEngineering.LOGGER.info("Enabled IndustrialCraft 2 EnergyNet endpoints");
        }
        if (redstoneFlux) PrototypeEngineering.LOGGER.info("Enabled CoFH Redstone Flux neighbor transfer");
    }

    static @Nullable Ic2Binding attachIc2(EnergyHatchBlockEntity hatch) {
        return industrialCraft ? Ic2Energy.attach(hatch) : null;
    }

    public static @Nullable LongUnaryOperator fluxPlug(TileEntity tile, EnumFacing side) {
        return fluxNetworks ? FluxNetworksEnergy.plug(tile, side) : null;
    }

    public static @Nullable IEnergyStorage redstoneFlux(TileEntity tile, EnumFacing side) {
        return redstoneFlux ? RedstoneFluxEnergy.port(tile, side) : null;
    }

    public static boolean hasRedstoneFlux(TileEntity tile) {
        return redstoneFlux && RedstoneFluxEnergy.supports(tile);
    }

    interface Ic2Binding {
        void close();
    }
}
