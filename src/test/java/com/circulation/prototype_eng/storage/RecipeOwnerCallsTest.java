package com.circulation.prototype_eng.storage;

import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import org.junit.jupiter.api.Test;

import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeOwnerCallsTest {
    private static final long TIMEOUT_SECONDS = 10L;
    private static final long SERVICE_INTERVAL = TimeUnit.MILLISECONDS.toNanos(1L);

    @Test
    void interleavedCallsKeepResultsFailuresAndCallersSeparate() throws Exception {
        var calls = new RecipeOwnerCalls();
        var owner = Thread.currentThread();
        var lanes = new Thread[8];
        var tasks = new FutureTask<?>[lanes.length];
        var roundStart = new CyclicBarrier(lanes.length);
        for (int index = 0; index < lanes.length; index++) {
            int laneIndex = index;
            var task = new FutureTask<Void>(() -> {
                var lane = Thread.currentThread();
                calls.runLane(() -> {
                    assertTrue(RecipeOwnerCalls.onWorkerFor(owner));
                    for (int round = 0; round < 64; round++) {
                        awaitRound(roundStart);
                        if ((laneIndex + round) % 2 == 0) {
                            var failure = new AssertionError(lane.getName() + " call " + round);
                            assertSame(failure, assertThrows(AssertionError.class, () -> RecipeOwnerCalls.call(() -> {
                                assertOwnerCallback(owner, lane, lanes);
                                throw failure;
                            })));
                            var ran = new AtomicBoolean();
                            RecipeOwnerCalls.run(() -> {
                                assertOwnerCallback(owner, lane, lanes);
                                assertTrue(ran.compareAndSet(false, true));
                            });
                            assertTrue(ran.get(), "run returned before its callback completed");
                        } else {
                            var failure = new IllegalStateException(lane.getName() + " run " + round);
                            assertSame(failure, assertThrows(IllegalStateException.class, () -> RecipeOwnerCalls.run(() -> {
                                assertOwnerCallback(owner, lane, lanes);
                                throw failure;
                            })));
                            var result = new Object();
                            assertSame(result, RecipeOwnerCalls.call(() -> {
                                assertOwnerCallback(owner, lane, lanes);
                                return result;
                            }));
                        }
                    }
                });
                assertFalse(RecipeOwnerCalls.onWorker());
                return null;
            });
            tasks[index] = task;
            lanes[index] = Thread.ofPlatform().daemon().name("recipe-lane-" + index).unstarted(task);
        }

        for (var lane : lanes) lane.start();
        try {
            long deadline = deadline();
            for (var task : tasks) serviceUntilDone(calls, task, deadline);
            for (var lane : lanes) assertFalse(RecipeOwnerCalls.represents(lane));
        } finally {
            roundStart.reset();
            for (var lane : lanes) lane.interrupt();
        }
    }

    @Test
    void interruptedLaneWaitsForOwnerFailureAndKeepsItsInterruptFlag() throws Exception {
        var calls = new RecipeOwnerCalls();
        var owner = Thread.currentThread();
        var failure = new LinkageError("owner callback failed");
        var callExited = new AtomicBoolean();
        var callbackFinished = new AtomicBoolean();
        var task = new FutureTask<Void>(() -> {
            var lane = Thread.currentThread();
            calls.runLane(() -> {
                assertSame(failure, assertThrows(LinkageError.class, () -> {
                    try {
                        RecipeOwnerCalls.call(() -> {
                            try {
                                assertSame(owner, Thread.currentThread());
                                lane.interrupt();
                                awaitInterruptHandled(lane, callExited);
                                throw failure;
                            } finally {
                                callbackFinished.set(true);
                            }
                        });
                    } finally {
                        callExited.set(true);
                        assertTrue(callbackFinished.get(), "The lane exited while its callback was still running");
                    }
                }));
                assertTrue(lane.isInterrupted(), "The owner failure must preserve the lane interrupt flag");
            });
            return null;
        });
        var lane = Thread.ofPlatform().daemon().name("interrupted-recipe-lane").start(task);
        try {
            serviceUntilDone(calls, task, deadline());
        } finally {
            lane.interrupt();
        }
    }

    private static void assertOwnerCallback(Thread owner, Thread caller, Thread[] lanes) {
        assertSame(owner, Thread.currentThread());
        assertFalse(RecipeOwnerCalls.onWorker());
        for (var lane : lanes) {
            assertEquals(lane == caller, RecipeOwnerCalls.represents(lane), lane.getName());
        }
    }

    private static void awaitRound(CyclicBarrier roundStart) {
        try {
            roundStart.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting for the other lanes", failure);
        } catch (BrokenBarrierException | TimeoutException failure) {
            throw new AssertionError("The other lanes did not start the next round", failure);
        }
    }

    private static void awaitInterruptHandled(Thread lane, AtomicBoolean callExited) {
        long deadline = deadline();
        while (lane.isInterrupted()) {
            assertFalse(callExited.get(), "The interrupted lane exited before the owner callback finished");
            assertTrue(System.nanoTime() - deadline < 0, "The lane did not handle the interrupt while the callback was running");
            LockSupport.parkNanos(SERVICE_INTERVAL);
        }
        assertFalse(callExited.get(), "The interrupted lane exited before the owner callback finished");
    }

    private static void serviceUntilDone(RecipeOwnerCalls calls, FutureTask<?> task, long deadline) throws Exception {
        while (!task.isDone()) {
            assertTrue(System.nanoTime() - deadline < 0, "The lane did not finish its owner calls");
            calls.service(SERVICE_INTERVAL);
        }
        task.get();
    }

    private static long deadline() {
        return System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
    }
}
