package com.circulation.prototype_eng.integration.top;

import ae2.api.config.Actionable;
import ae2.api.integrations.igtooltip.TooltipBuilder;
import ae2.tile.AEBaseTile;
import com.circulation.prototype_eng.api.energy.EnergyHatch;
import com.circulation.prototype_eng.api.gui.EnergyHatchGuiHost;
import com.circulation.prototype_eng.api.gui.HatchGuiHost;
import com.circulation.prototype_eng.api.gui.ResourceHatchGuiHost;
import com.circulation.prototype_eng.api.storage.HatchMode;
import com.circulation.prototype_eng.api.storage.HatchTier;
import com.circulation.prototype_eng.api.storage.SlottedResourceHatch;
import com.circulation.prototype_eng.api.storage.SlottedResourceStorage;
import com.circulation.prototype_eng.api.storage.StorageContext;
import com.circulation.prototype_eng.energy.EnergyBuffer;
import com.circulation.prototype_eng.localization.GuiText;
import com.circulation.prototype_eng.localization.ProbeText;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.lang.reflect.InvocationHandler;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultProbeInfoTest {
    @Test
    void mixedEnergyRetainsIndependentLongValuesAfterTheBalanceAndHostChange() {
        long inputCapacity = 1L << 42;
        long outputCapacity = 1L << 44;
        var input = new EnergyBuffer(inputCapacity, () -> {
        });
        var output = new EnergyBuffer(outputCapacity, () -> {
        });
        long inputAmount = inputCapacity - 13;
        long outputAmount = outputCapacity - 17;
        assertEquals(inputAmount, input.receiveEnergy(inputAmount, Actionable.MODULATE));
        assertEquals(outputAmount, output.receiveEnergy(outputAmount, Actionable.MODULATE));
        var host = new EnergyHost(input, output);
        var captured = DefaultProbeInfo.capture(host, null).copy();
        host.readable = false;
        input.extractEnergy(inputAmount, Actionable.MODULATE);
        output.extractEnergy(outputAmount, Actionable.MODULATE);
        var bars = new ObjectArrayList<long[]>();
        TooltipBuilder graphics = (TooltipBuilder) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{TooltipBuilder.class},
            (_, method, args) -> {
                if (method.getName().equals("localize")) return "[" + args[0] + "]";
                if (method.getName().equals("progress")) {
                    bars.add(new long[]{(Long) args[0], (Long) args[1]});
                    return null;
                }
                throw new AssertionError(method.getName());
            });
        DefaultProbeInfo.buildTooltip(captured, graphics);
        assertArrayEquals(new long[]{inputAmount, inputCapacity}, bars.get(0));
        assertArrayEquals(new long[]{outputAmount, outputCapacity}, bars.get(1));
        var view = new View("client-a");
        DefaultProbeInfo.buildTooltip(captured, view.tooltip);
        assertEquals(List.of(view.localize(GuiText.Input.getTranslationKey()) + " " + view.localize(GuiText.Energy.getTranslationKey())
                + ": " + inputAmount + " / " + inputCapacity + " FE",
            view.localize(GuiText.Output.getTranslationKey()) + " " + view.localize(GuiText.Energy.getTranslationKey())
                + ": " + outputAmount + " / " + outputCapacity + " FE"), view.texts);
        var otherLanguage = new View("client-b");
        DefaultProbeInfo.buildTooltip(captured, otherLanguage.tooltip);
        assertEquals(List.of(otherLanguage.localize(GuiText.Input.getTranslationKey()) + " " + otherLanguage.localize(GuiText.Energy.getTranslationKey())
                + ": " + inputAmount + " / " + inputCapacity + " FE",
            otherLanguage.localize(GuiText.Output.getTranslationKey()) + " " + otherLanguage.localize(GuiText.Energy.getTranslationKey())
                + ": " + outputAmount + " / " + outputCapacity + " FE"), otherLanguage.texts);
        assertEquals(0, input.storedEnergy());
        assertEquals(0, output.storedEnergy());
    }

    @Test
    void resourceSummaryReadsOnlyTheLockedSlotCapacityAndRetainsNoStorage() {
        var reads = new AtomicInteger();
        var input = capacityOnly(13, reads);
        var output = capacityOnly(17, reads);
        var host = new ResourceHost(input, output);
        var captured = DefaultProbeInfo.capture(host, null).copy();
        assertEquals(2, reads.get());
        host.readable = false;
        var view = new View("client");
        DefaultProbeInfo.buildTooltip(captured, view.tooltip);
        assertEquals(2, reads.get());
        assertEquals(2, view.texts.size());
        assertTrue(view.texts.getFirst().endsWith(": 13"));
        assertTrue(view.texts.getLast().endsWith(": 17"));
    }

    @Test
    void aBusyStorageProducesAnExplicitStateWithoutWaitingForTheLock() throws Exception {
        var input = new EnergyBuffer(100, () -> {
        });
        var host = new EnergyHost(input, null);
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var owner = executor.submit(() -> {
                input.context().lock();
                try {
                    locked.countDown();
                    assertTrue(release.await(5, TimeUnit.SECONDS));
                } finally {
                    input.context().unlock();
                }
                return null;
            });
            try {
                assertTrue(locked.await(5, TimeUnit.SECONDS));
                var captured = DefaultProbeInfo.capture(host, null);
                var view = new View("client");
                DefaultProbeInfo.buildTooltip(captured, view.tooltip);
                assertEquals(1, view.texts.size());
                assertTrue(view.texts.getFirst().endsWith(view.localize(ProbeText.Busy.getTranslationKey())));
            } finally {
                release.countDown();
            }
            owner.get(5, TimeUnit.SECONDS);
        }
    }

    private static SlottedResourceStorage capacityOnly(int capacity, AtomicInteger reads) {
        var context = new StorageContext(() -> {
        });
        return (SlottedResourceStorage) Proxy.newProxyInstance(DefaultProbeInfoTest.class.getClassLoader(),
            new Class<?>[]{SlottedResourceStorage.class}, (_, method, _) -> switch (method.getName()) {
                case "context" -> context;
                case "size" -> {
                    context.requireLock();
                    reads.incrementAndGet();
                    yield capacity;
                }
                default ->
                    throw new AssertionError("Probe must not scan or modify resource storage: " + method.getName());
            });
    }

    private abstract static class Host extends AEBaseTile implements HatchGuiHost {
        boolean readable = true;

        void requireReadable() {
            if (!readable) throw new AssertionError("Renderer retained the live block entity");
        }

        @Override
        public AEBaseTile blockEntity() {
            return this;
        }

        @Override
        public HatchMode mode() {
            return HatchMode.MIXED;
        }

        @Override
        public HatchTier tier() {
            return HatchTier.LV1;
        }
    }

    private static final class EnergyHost extends Host implements EnergyHatchGuiHost {
        private final EnergyHatch input;
        private final EnergyHatch output;

        private EnergyHost(EnergyHatch input, EnergyHatch output) {
            this.input = input;
            this.output = output;
        }

        @Override
        public EnergyHatch storage() {
            requireReadable();
            return input;
        }

        @Override
        public EnergyHatch inputStorage() {
            requireReadable();
            return input;
        }

        @Override
        public EnergyHatch outputStorage() {
            requireReadable();
            return output;
        }

        @Override
        public long maxInputRate() {
            throw new AssertionError("Unexpected settings read");
        }

        @Override
        public long maxOutputRate() {
            throw new AssertionError("Unexpected settings read");
        }

        @Override
        public boolean autoInput() {
            throw new AssertionError("Unexpected settings read");
        }

        @Override
        public boolean autoOutput() {
            throw new AssertionError("Unexpected settings read");
        }

        @Override
        public void setMaxInputRate(long value) {
            throw new AssertionError("Unexpected settings write");
        }

        @Override
        public void setMaxOutputRate(long value) {
            throw new AssertionError("Unexpected settings write");
        }

        @Override
        public void setAutoInput(boolean value) {
            throw new AssertionError("Unexpected settings write");
        }

        @Override
        public void setAutoOutput(boolean value) {
            throw new AssertionError("Unexpected settings write");
        }
    }

    private static final class ResourceHost extends Host implements ResourceHatchGuiHost {
        private final SlottedResourceHatch hatch;

        private ResourceHost(SlottedResourceStorage input, SlottedResourceStorage output) {
            hatch = new SlottedResourceHatch() {
                @Override
                public SlottedResourceStorage input() {
                    requireReadable();
                    return input;
                }

                @Override
                public SlottedResourceStorage output() {
                    requireReadable();
                    return output;
                }

                @Override
                public boolean isValid() {
                    return input.context().isValid() && output.context().isValid();
                }
            };
        }

        @Override
        public SlottedResourceHatch storage() {
            requireReadable();
            return hatch;
        }
    }

    private static final class View {
        private final String language;
        private final List<String> texts = new ObjectArrayList<>();
        private final TooltipBuilder tooltip = (TooltipBuilder) Proxy.newProxyInstance(DefaultProbeInfoTest.class.getClassLoader(),
            new Class<?>[]{TooltipBuilder.class}, (proxy, method, args) -> switch (method.getName()) {
                case "localize" -> localize((String) args[0]);
                case "addLine" -> {
                    texts.add((String) args[0]);
                    yield null;
                }
                default -> {
                    if (method.isDefault())
                        yield InvocationHandler.invokeDefault(proxy, method, args);
                    throw new AssertionError("Unexpected tooltip output: " + method.getName());
                }
            });

        private View(String language) {
            this.language = language;
        }

        private String localize(String key) {
            return language + "[" + key + "]";
        }
    }
}
