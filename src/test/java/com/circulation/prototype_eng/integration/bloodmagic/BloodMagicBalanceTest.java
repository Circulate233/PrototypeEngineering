package com.circulation.prototype_eng.integration.bloodmagic;

import WayofTime.bloodmagic.core.data.BMWorldSavedData;
import WayofTime.bloodmagic.soul.DemonWillHolder;
import WayofTime.bloodmagic.soul.EnumDemonWillType;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements.WillType;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.storage.ResourceTransactions;
import com.circulation.prototype_eng.api.storage.StorageFence;
import com.circulation.prototype_eng.recipe.RecipeStageExecutor;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BloodMagicBalanceTest {
    @Test
    void simultaneousDiscoveryUsesTheSameDomainForEachAccountAndChunkAspect() throws Exception {
        var owner = UUID.randomUUID();
        var chunk = new BloodMagicNetworks.Aura();
        var start = new CountDownLatch(1);
        var tasks = new FutureTask<?>[16];
        for (int i = 0; i < tasks.length; i++) {
            var task = new FutureTask<>(() -> {
                start.await();
                return List.of(BloodMagicNetworks.soul(owner), chunk.balance(WillType.CORROSIVE), chunk.balance(WillType.DEFAULT));
            });
            tasks[i] = task;
            Thread.startVirtualThread(task);
        }
        start.countDown();
        for (var task : tasks) {
            var domains = (List<?>) task.get(10, TimeUnit.SECONDS);
            assertSame(BloodMagicNetworks.soul(owner), domains.get(0));
            assertSame(chunk.balance(WillType.CORROSIVE), domains.get(1));
            assertSame(chunk.balance(WillType.DEFAULT), domains.get(2));
            assertNotSame(domains.get(1), domains.get(2));
        }
        assertNotSame(chunk.balance(WillType.DEFAULT), new BloodMagicNetworks.Aura().balance(WillType.DEFAULT));
    }

    @Test
    void missingHatchesBlockWithoutAnOwnerRoundTrip() throws Exception {
        var calls = new RecipeOwnerCalls();
        var id = new ResourceLocation("blood_test", "missing");
        var task = new FutureTask<>(() -> calls.runLane(() -> {
            for (var requirement : List.of(BloodMagicRequirements.lifeEssence(id, 1, 0, 0, 0),
                BloodMagicRequirements.demonWillInput(id, WillType.DEFAULT, 1, 0))) {
                var process = new RecipeProcess(new MachineInstance(), new MachineRecipe(id, 1, List.of(requirement)), 1);
                assertTrue(process.declaredStorageContexts().isEmpty());
                assertInstanceOf(ProcessResult.Blocked.class, RecipeStageExecutor.probeStart(process));
            }
        }), null);
        Thread.startVirtualThread(task);
        task.get(10, TimeUnit.SECONDS);
    }

    @Test
    void competingOwnerCallbackCannotWaitForAnotherRecipesBalance() throws Exception {
        var balance = new BloodMagicBalance();
        var account = new BloodMagicBalance.Access() {
            @Override public boolean valid() { return true; }
            @Override public double read() { return 12; }
            @Override public void write(double amount) { throw new AssertionError("Reservation changed the account"); }
        };
        var fence = Objects.requireNonNull(StorageFence.tryAcquire(List.of(balance.context())));
        try {
            var other = new FutureTask<>(() -> balance.reserve(account, 4, 0, 0, 12));
            Thread.startVirtualThread(other);
            assertNull(other.get(5, TimeUnit.SECONDS));
            assertTrue(fence.tryAccessWithinBudget(() -> {
                var token = Objects.requireNonNull(balance.reserve(account, 4, 0, 0, 12));
                token.rollback();
            }));
        } finally {
            fence.release();
        }
        var retry = Objects.requireNonNull(balance.reserve(account, 12, 0, 0, 12));
        ResourceTransactions.rollback(List.of(retry));
    }

    @Test
    void offlineSoulNetworkSharesOneBalanceAndReversesAPartlyCommittedStage() {
        var owner = UUID.randomUUID();
        var saved = new BMWorldSavedData();
        var network = saved.getNetwork(owner);
        network.setCurrentEssence(90);
        assertNull(network.getCachedPlayer());
        var balance = BloodMagicNetworks.soul(owner);
        assertSame(balance, BloodMagicNetworks.soul(owner));
        var access = new BloodMagicBalance.Access() {
            @Override
            public boolean valid() {
                return true;
            }

            @Override
            public double read() {
                return network.getCurrentEssence();
            }

            @Override
            public void write(double amount) {
                network.setCurrentEssence((int) amount);
            }
        };

        var pending = Objects.requireNonNull(balance.reserve(access, 65, 0, 0, 100));
        assertNull(balance.reserve(access, 26, 0, 0, 100));
        assertEquals(90, network.getCurrentEssence());
        assertThrows(IllegalStateException.class, () -> ResourceTransactions.commit(List.of(pending), () -> {
            assertEquals(25, network.getCurrentEssence());
            throw new IllegalStateException("later recipe effect failed");
        }, () -> {
        }, () -> {
        }));
        assertEquals(90, network.getCurrentEssence());

        var netOutput = Objects.requireNonNull(balance.reserve(access, 20, 30, 0, 100));
        assertTrue(ResourceTransactions.commit(List.of(netOutput)));
        assertEquals(100, saved.getNetwork(owner).getCurrentEssence());
        assertNull(balance.reserve(access, 0, 1, 0, 100));

        var stops = Objects.requireNonNull(balance.reserve(access, 40, 0, 0, 100));
        network.setCurrentEssence(30);
        assertFalse(ResourceTransactions.commit(List.of(stops)));
        assertEquals(30, network.getCurrentEssence());
    }

    @Test
    void willHoldsCheckTheRequestedTypeAndTheFinalFloorAndCeiling() {
        var corrosive = EnumDemonWillType.CORROSIVE;
        var holder = new DemonWillHolder();
        holder.addWill(corrosive, 12.75);
        holder.addWill(EnumDemonWillType.DEFAULT, 55);
        var access = new BloodMagicBalance.Access() {
            @Override
            public boolean valid() {
                return true;
            }

            @Override
            public double read() {
                return holder.getWill(corrosive);
            }

            @Override
            public void write(double amount) {
                double from = read();
                if (amount < from) holder.drainWill(corrosive, from - amount);
                else holder.addWill(corrosive, amount - from);
            }
        };
        var balance = new BloodMagicBalance();
        assertNull(balance.reserve(access, 10.5, 0, 3, 20));
        assertNull(balance.reserve(access, 0, 8, 0, 20));
        var presence = Objects.requireNonNull(balance.reserve(access, 0, 0, 12.75, Double.MAX_VALUE));
        assertTrue(ResourceTransactions.commit(List.of(presence)));
        assertEquals(12.75, holder.getWill(corrosive));
        assertNull(balance.reserve(access, 0, 0, 13, Double.MAX_VALUE));
        var input = Objects.requireNonNull(balance.reserve(access, 9.75, 0, 3, 20));
        assertTrue(ResourceTransactions.commit(List.of(input)));
        assertEquals(3, holder.getWill(corrosive));
        var output = Objects.requireNonNull(balance.reserve(access, 0, 5.25, 0, 9));
        assertNull(balance.reserve(access, 0, 1, 0, 9));
        assertTrue(ResourceTransactions.commit(List.of(output)));
        assertEquals(8.25, holder.getWill(corrosive));
        assertEquals(55, holder.getWill(EnumDemonWillType.DEFAULT));
    }
}
