package com.circulation.prototype_eng.energy;

import ic2.api.energy.EnergyNet;
import ic2.api.energy.event.EnergyTileLoadEvent;
import ic2.api.energy.event.EnergyTileUnloadEvent;
import ic2.api.energy.tile.IEnergyAcceptor;
import ic2.api.energy.tile.IEnergyEmitter;
import ic2.api.energy.tile.IEnergySink;
import ic2.api.energy.tile.IEnergySource;
import ic2.api.energy.tile.IEnergyTile;
import ic2.api.info.ILocatable;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent.WorldTickEvent;
import org.jetbrains.annotations.Nullable;

final class Ic2Energy {
    private static final int FE_PER_EU = 4;
    private static final Reference2ObjectOpenHashMap<World, ReferenceOpenHashSet<Endpoint>> OFFERS = new Reference2ObjectOpenHashMap<>();

    private Ic2Energy() {
    }

    static void register() {
        MinecraftForge.EVENT_BUS.register(TickCleanup.class);
    }

    static EnergyCompatibility.Ic2Binding attach(EnergyHatchBlockEntity hatch) {
        Endpoint endpoint = switch (hatch.mode()) {
            case INPUT -> new Sink(hatch);
            case OUTPUT -> new Source(hatch);
            case MIXED -> new Mixed(hatch);
        };
        MinecraftForge.EVENT_BUS.post(new EnergyTileLoadEvent(endpoint));
        return endpoint;
    }

    private abstract static class Endpoint implements IEnergyTile, ILocatable, EnergyCompatibility.Ic2Binding {
        private final EnergyHatchBlockEntity hatch;
        private final World world;
        private final BlockPos position;
        private @Nullable EnergyBuffer.ExportOffer offer;
        private long quoted;
        private long debited;
        private double drawnEu;
        private boolean closed;

        private Endpoint(EnergyHatchBlockEntity hatch) {
            this.hatch = hatch;
            world = hatch.getWorld();
            position = hatch.getPos().toImmutable();
        }

        @Override
        public final World getWorldObj() {
            return world;
        }

        @Override
        public final BlockPos getPosition() {
            return position;
        }

        public final boolean acceptsEnergyFrom(IEnergyEmitter emitter, EnumFacing ignoredSide) {
            return !closed && emitter != this && hatch.mode().hasInput();
        }

        public final boolean emitsEnergyTo(IEnergyAcceptor acceptor, EnumFacing ignoredSide) {
            return !closed && acceptor != this && hatch.mode().hasOutput();
        }

        public final int getSinkTier() {
            return hatch.tier().level();
        }

        public final int getSourceTier() {
            return hatch.tier().level();
        }

        public final double getDemandedEnergy() {
            if (closed) return 0;
            long demand = NativeEnergyPort.transfer(hatch.inputStorage(), tierLimitFe(), true, true);
            return demand / (double) FE_PER_EU;
        }

        public final double injectEnergy(EnumFacing ignoredSide, double amount, double ignoredVoltage) {
            if (closed || !Double.isFinite(amount) || amount <= 0) return amount;
            long request = (long) Math.min(amount * FE_PER_EU, tierLimitFe());
            long accepted = NativeEnergyPort.transfer(hatch.inputStorage(), request, true, false);
            return amount - accepted / (double) FE_PER_EU;
        }

        public final double getOfferedEnergy() {
            var output = hatch.outputStorage();
            if (closed || output == null) return 0;
            if (offer != null) return Math.max(0, quoted / (double) FE_PER_EU - drawnEu);
            var context = output.context();
            if (!context.tryOrdinaryLock()) return 0;
            try {
                var next = output.reserveExportOffer(tierLimitFe());
                if (next == null) return 0;
                offer = next;
                quoted = next.remaining();
                debited = 0;
                drawnEu = 0;
                OFFERS.computeIfAbsent(world, ignored -> new ReferenceOpenHashSet<>()).add(this);
                return quoted / (double) FE_PER_EU;
            } finally {
                context.unlock();
            }
        }

        public final void drawEnergy(double amount) {
            if (amount == 0) return;
            var current = offer;
            double total = drawnEu + amount;
            if (current == null || !Double.isFinite(amount) || amount < 0 || total > Math.nextUp(quoted / (double) FE_PER_EU))
                throw new IllegalStateException("IndustrialCraft drew energy outside the hatch offer");
            // Quantize the whole draw so several fractional packets do not each round upward.
            long target = Math.min(quoted, (long) Math.ceil(total * FE_PER_EU));
            if (target > debited) {
                var context = current.context();
                context.lock();
                try {
                    current.debit(target - debited);
                } finally {
                    context.unlock();
                }
                debited = target;
            }
            drawnEu = total;
        }

        private double tierLimitEu() {
            return EnergyNet.instance.getPowerFromTier(hatch.tier().level());
        }

        private long tierLimitFe() {
            return (long) (tierLimitEu() * FE_PER_EU);
        }

        private void releaseOffer() {
            var current = offer;
            if (current != null) {
                var context = current.context();
                context.lock();
                try {
                    current.release();
                    offer = null;
                } finally {
                    context.unlock();
                }
            }
        }

        @Override
        public final void close() {
            closed = true;
            try {
                MinecraftForge.EVENT_BUS.post(new EnergyTileUnloadEvent(this));
            } finally {
                releaseOffer();
                var endpoints = OFFERS.get(world);
                if (endpoints != null) endpoints.remove(this);
            }
        }
    }

    public static final class TickCleanup {
        private TickCleanup() {
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void releaseOffers(WorldTickEvent event) {
            if (event.world.isRemote) return;
            // The IC2 Experimental legacy calculator draws during its NORMAL WorldTickEvent callback.
            var endpoints = OFFERS.get(event.world);
            if (endpoints != null) {
                endpoints.forEach(Endpoint::releaseOffer);
                endpoints.clear();
            }
        }

        @SubscribeEvent
        public static void removeWorld(WorldEvent.Unload event) {
            var endpoints = OFFERS.remove(event.getWorld());
            if (endpoints != null) endpoints.forEach(Endpoint::releaseOffer);
        }
    }

    private static final class Sink extends Endpoint implements IEnergySink {
        private Sink(EnergyHatchBlockEntity hatch) {
            super(hatch);
        }
    }

    private static final class Source extends Endpoint implements IEnergySource {
        private Source(EnergyHatchBlockEntity hatch) {
            super(hatch);
        }
    }

    private static final class Mixed extends Endpoint implements IEnergySink, IEnergySource {
        private Mixed(EnergyHatchBlockEntity hatch) {
            super(hatch);
        }
    }
}
