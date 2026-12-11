package com.circulation.prototype_eng.energy;

import ae2.api.config.Actionable;
import com.circulation.prototype_eng.api.storage.HatchMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class EnergyBufferTest {
    @Test
    void nativeLongTransferSharesBalanceWithOrdinaryFeAndReservation() {
        long limit = 3L * Integer.MAX_VALUE;
        var buffer = new EnergyBuffer(2 * limit, limit, limit, () -> {
        });
        var forge = new ForgeEnergyPort(buffer, HatchMode.MIXED);
        assertEquals(limit, NativeEnergyPort.transfer(buffer, Long.MAX_VALUE, true, true));
        assertEquals(0, buffer.savedEnergy());
        assertEquals(limit, NativeEnergyPort.transfer(buffer, Long.MAX_VALUE, true, false));
        assertEquals(Integer.MAX_VALUE, forge.extractEnergy(Integer.MAX_VALUE, false));

        var reservation = buffer.reserveExtractEnergy(buffer.energySnapshot(), Integer.MAX_VALUE).reservation();
        assertNotNull(reservation);
        assertEquals(Integer.MAX_VALUE, NativeEnergyPort.transfer(buffer, Long.MAX_VALUE, false, false));
        assertEquals(Integer.MAX_VALUE, buffer.savedEnergy());
        buffer.context().lock();
        try {
            reservation.rollback();
        } finally {
            buffer.context().unlock();
        }
        assertEquals(Integer.MAX_VALUE, NativeEnergyPort.transfer(buffer, Long.MAX_VALUE, false, false));
        assertEquals(0, buffer.savedEnergy());
    }

    @Test
    void externalOfferKeepsUnspentEnergyInSavedBalanceUntilDraw() {
        var buffer = new EnergyBuffer(1_000, 1_000, 750, () -> {
        });
        buffer.restore(1_000);
        var context = buffer.context();
        context.lock();
        try {
            var offer = buffer.reserveExportOffer(1_000);
            assertNotNull(offer);
            assertEquals(1_000, buffer.savedEnergy());
            assertEquals(250, NativeEnergyPort.transfer(buffer, 750, false, false));
            offer.debit(100);
            offer.debit(150);
            assertEquals(500, buffer.savedEnergy());
            assertEquals(0, buffer.extractEnergy(1, Actionable.SIMULATE));
            offer.release();
            assertFalse(buffer.hasTransferReservation());
            assertEquals(500, buffer.extractEnergy(750, Actionable.MODULATE));
        } finally {
            context.unlock();
        }
    }

    @Test
    void forgeTransfersAndMachineConsumptionShareOneLongBalance() {
        int[] notifications = {0};
        var buffer = new EnergyBuffer(Long.MAX_VALUE, () -> notifications[0]++);
        var forge = new ForgeEnergyPort(buffer, HatchMode.INPUT);

        forge.receiveEnergy(Integer.MAX_VALUE, false);
        forge.receiveEnergy(Integer.MAX_VALUE, false);
        long received = 2L * Integer.MAX_VALUE;
        assertEquals(Integer.MAX_VALUE, forge.getEnergyStored());
        assertEquals(received, buffer.storedEnergy());
        assertEquals(Integer.MAX_VALUE, forge.receiveEnergy(Integer.MAX_VALUE, true));
        assertEquals(received, buffer.extractEnergy(Long.MAX_VALUE, Actionable.SIMULATE));
        assertEquals(received, buffer.storedEnergy());
        assertEquals(2, notifications[0]);

        assertEquals(0, forge.extractEnergy(Integer.MAX_VALUE, false));
        assertEquals(received, buffer.extractEnergy(Long.MAX_VALUE, Actionable.MODULATE));
        assertEquals(0, buffer.storedEnergy());
        assertEquals(3, notifications[0]);
    }

    @Test
    void restoreNearCapacityThenFillAndConsumeDoesNotOverflow() {
        var buffer = new EnergyBuffer(Long.MAX_VALUE, () -> {
        });
        buffer.restore(Long.MAX_VALUE - 3);
        assertEquals(3, buffer.receiveEnergy(Long.MAX_VALUE, Actionable.SIMULATE));
        assertEquals(3, buffer.receiveEnergy(Long.MAX_VALUE, Actionable.MODULATE));
        assertEquals(Long.MAX_VALUE, buffer.extractEnergy(Long.MAX_VALUE, Actionable.MODULATE));
        assertEquals(0, buffer.storedEnergy());
    }

    @Test
    void externalTransferLimitsAndInvalidationRetainOnlySavedBalance() {
        int[] notifications = {0};
        var buffer = new EnergyBuffer(100, 11, 7, () -> notifications[0]++);
        var port = new ForgeEnergyPort(buffer, HatchMode.MIXED);
        assertEquals(11, port.receiveEnergy(100, true));
        assertEquals(11, port.receiveEnergy(100, false));
        assertEquals(11, port.receiveEnergy(100, false));
        assertEquals(7, port.extractEnergy(100, true));
        assertEquals(7, port.extractEnergy(100, false));
        assertEquals(15, buffer.storedEnergy());
        assertEquals(3, notifications[0]);

        buffer.setTransferLimits(3, 2);
        assertEquals(3, port.receiveEnergy(100, false));
        assertEquals(2, port.extractEnergy(100, false));
        buffer.invalidate();
        assertEquals(0, port.receiveEnergy(100, false));
        assertEquals(0, port.extractEnergy(100, false));
        assertEquals(0, buffer.storedEnergy());
        assertEquals(16, buffer.savedEnergy());
        assertEquals(7, notifications[0]);
    }
}
