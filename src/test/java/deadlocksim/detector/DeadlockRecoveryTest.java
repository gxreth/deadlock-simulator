package deadlocksim.detector;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import deadlocksim.allocator.ResourceStore;
import deadlocksim.allocator.Snapshot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class DeadlockRecoveryTest {

    private final List<Integer> stopped = new ArrayList<>();
    private Snapshot state;

    private DeadlockRecovery recovery(int... priorities) {
        return new DeadlockRecovery(() -> state, new ReductionDetector(), priorities,
                stopped::add, 1000);
    }

    @Test
    void stopsTheStuckWorkerWithTheLowestPriority() {
        state = States.philosophers(5);
        assertEquals(OptionalInt.of(3), recovery(5, 4, 9, 1, 7).checkOnce());
        assertEquals(List.of(3), stopped);
    }

    @Test
    void aTieGoesToTheLowestWorkerNumber() {
        state = States.philosophers(3);
        assertEquals(OptionalInt.of(1), recovery(5, 2, 2).checkOnce());
    }

    @Test
    void neverStopsAWorkerThatHoldsNothing() {
        // P2 has the lowest priority, but it is only queued behind P0 and P1.
        state = States.of(new int[] {0, 0},
                new int[][] {{1, 0}, {0, 1}, {0, 0}},
                new int[][] {{0, 1}, {1, 0}, {1, 0}});
        assertEquals(OptionalInt.of(1), recovery(5, 2, 1).checkOnce());
    }

    @Test
    void neverStopsAWorkerThatIsOnlyStuckBehindTheDeadlock() {
        // P2 has the lowest priority and holds R2, but nobody is waiting for R2.
        state = States.of(new int[] {0, 0, 0},
                new int[][] {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}},
                new int[][] {{0, 1, 0}, {1, 0, 0}, {1, 0, 0}});
        assertEquals(OptionalInt.of(1), recovery(5, 2, 1).checkOnce());
    }

    @Test
    void everyStopHelpsAndTheDeadlockAlwaysEnds() {
        Random random = new Random(53);
        for (int i = 0; i < 20_000; i++) {
            state = States.random(random);
            int workers = state.allocation().length;
            DeadlockRecovery recovery = recovery(random.ints(workers, 0, 4).toArray());
            int stops = 0;
            List<Integer> stuck = new ReductionDetector().findDeadlocked(state);
            while (!stuck.isEmpty()) {
                int victim = recovery.checkOnce().getAsInt();
                List<List<Integer>> arrows = CycleFinder.arrows(state);
                assertTrue(stuck.stream().anyMatch(w -> arrows.get(w).contains(victim)),
                        "nobody was waiting for P" + victim + " in state " + i);
                state = States.without(state, victim);
                stuck = new ReductionDetector().findDeadlocked(state);
                assertTrue(++stops <= workers, "too many stops in state " + i);
            }
            assertEquals(OptionalInt.empty(), recovery.checkOnce());
        }
    }

    @Test
    @Timeout(20)
    void keepsCheckingAfterAnError() throws Exception {
        CountDownLatch stoppedOne = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        DeadlockRecovery recovery = new DeadlockRecovery(() -> {
            if (calls.incrementAndGet() == 1) {
                throw new IllegalStateException("test error, this line is expected");
            }
            return States.philosophers(3);
        }, new ReductionDetector(), new int[] {1, 2, 3}, w -> stoppedOne.countDown(), 10);
        recovery.start();
        assertTrue(stoppedOne.await(5, TimeUnit.SECONDS), "the checker died after an error");
        recovery.stop();
    }

    @Test
    void leavesAHealthyRunAlone() {
        state = States.circleWithoutDeadlock();
        DeadlockRecovery recovery = recovery(1, 1, 1);
        assertEquals(OptionalInt.empty(), recovery.checkOnce());
        assertEquals(0, recovery.deadlocksFound());
        assertEquals(0, recovery.workersStopped());
        assertEquals(List.of(), stopped);
    }

    @Test
    void aSlowWorkerIsCountedOnce() {
        state = States.philosophers(3);
        DeadlockRecovery recovery = recovery(1, 2, 3);
        recovery.checkOnce();
        recovery.checkOnce();
        assertEquals(1, recovery.deadlocksFound());
        assertEquals(1, recovery.workersStopped());
    }

    @Test
    void stopsASecondWorkerWhenOneIsNotEnough() {
        // P0 and P1 each hold one R1 and want R0. P2 holds R0 and wants both R1.
        state = States.of(new int[] {0, 0},
                new int[][] {{0, 1}, {0, 1}, {1, 0}},
                new int[][] {{1, 0}, {1, 0}, {0, 2}});
        DeadlockRecovery recovery = recovery(1, 2, 3);
        assertEquals(OptionalInt.of(0), recovery.checkOnce());
        state = States.of(new int[] {0, 1},
                new int[][] {{0, 0}, {0, 1}, {1, 0}},
                new int[][] {{0, 0}, {1, 0}, {0, 2}});
        assertEquals(OptionalInt.of(1), recovery.checkOnce());
        assertEquals(1, recovery.deadlocksFound());
        assertEquals(2, recovery.workersStopped());
    }

    @Test
    void aLaterDeadlockIsCountedAgain() {
        DeadlockRecovery recovery = recovery(1, 2, 3);
        state = States.philosophers(3);
        recovery.checkOnce();
        state = States.of(new int[3], new int[3][3], new int[3][3]);
        recovery.checkOnce();
        state = States.philosophers(3);
        recovery.checkOnce();
        assertEquals(2, recovery.deadlocksFound());
        assertEquals(2, recovery.workersStopped());
    }

    @Test
    void badIntervalIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new DeadlockRecovery(
                () -> state, new ReductionDetector(), new int[0], stopped::add, 0));
    }

    @Test
    @Timeout(20)
    void realThreadsRecoverAndTheOthersFinish() throws Exception {
        int n = 5;
        TestStore store = new TestStore(n);
        CyclicBarrier allHoldOneFork = new CyclicBarrier(n);
        Set<Integer> finished = ConcurrentHashMap.newKeySet();
        Thread[] threads = new Thread[n];
        for (int w = 0; w < n; w++) {
            int worker = w;
            threads[w] = new Thread(() -> {
                try {
                    store.request(worker, fork(worker, n));
                    allHoldOneFork.await();
                    store.request(worker, fork((worker + 1) % n, n));
                    store.releaseAll(worker);
                    finished.add(worker);
                } catch (Exception e) {
                    // This worker was stopped.
                }
            });
            threads[w].setDaemon(true);
        }
        DeadlockRecovery recovery = new DeadlockRecovery(store::snapshot,
                new ReductionDetector(), new int[] {5, 4, 1, 3, 2},
                w -> threads[w].interrupt(), 50);
        for (Thread thread : threads) {
            thread.start();
        }
        recovery.start();
        for (Thread thread : threads) {
            thread.join();
        }
        recovery.stop();

        assertEquals(Set.of(0, 1, 3, 4), finished);
        assertEquals(1, recovery.deadlocksFound());
        assertEquals(1, recovery.workersStopped());
        assertArrayEquals(new int[] {1, 1, 1, 1, 1}, store.snapshot().available());
        assertFalse(threads[2].isAlive());
    }

    private static int[] fork(int number, int n) {
        int[] amounts = new int[n];
        amounts[number] = 1;
        return amounts;
    }

    /** A tiny store with one of each resource, only for this test. */
    private static class TestStore implements ResourceStore {

        private final int[] free;
        private final int[][] held;
        private final int[][] waiting;

        TestStore(int n) {
            free = new int[n];
            Arrays.fill(free, 1);
            held = new int[n][n];
            waiting = new int[n][n];
        }

        @Override
        public synchronized void request(int worker, int[] amounts)
                throws InterruptedException {
            try {
                while (!fits(amounts)) {
                    waiting[worker] = amounts.clone();
                    wait();
                }
                move(worker, amounts, 1);
            } catch (InterruptedException e) {
                releaseAll(worker);
                throw e;
            } finally {
                waiting[worker] = new int[free.length];
            }
        }

        @Override
        public synchronized void release(int worker, int[] amounts) {
            move(worker, amounts, -1);
            notifyAll();
        }

        @Override
        public synchronized void releaseAll(int worker) {
            release(worker, held[worker].clone());
        }

        @Override
        public synchronized Snapshot snapshot() {
            return States.of(free, held, waiting);
        }

        private boolean fits(int[] amounts) {
            for (int r = 0; r < free.length; r++) {
                if (amounts[r] > free[r]) {
                    return false;
                }
            }
            return true;
        }

        private void move(int worker, int[] amounts, int sign) {
            for (int r = 0; r < free.length; r++) {
                free[r] -= sign * amounts[r];
                held[worker][r] += sign * amounts[r];
            }
        }
    }
}
