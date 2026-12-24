package deadlocksim.allocator;

import static org.junit.jupiter.api.Assertions.*;

import deadlocksim.strategies.Strategy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class LockingResourceStoreTest {

    /** Stands in for Dampare's "None": yes whenever enough is free. */
    private static final Strategy YES = (state, worker, request) -> true;

    private static ResourceStore store(int[] total, int[]... max) {
        return new LockingResourceStore(total, max, YES);
    }

    private static int[] v(int... values) { return values; }

    @Test
    void borrowAndReturnMoveTheCounts() throws Exception {
        ResourceStore s = store(v(3, 2), v(3, 2));
        s.request(0, v(2, 1));
        assertArrayEquals(v(1, 1), s.snapshot().available());
        assertArrayEquals(v(2, 1), s.snapshot().allocation()[0]);
        s.release(0, v(1, 0));
        assertArrayEquals(v(2, 1), s.snapshot().available());
        s.releaseAll(0);
        s.releaseAll(0);
        assertArrayEquals(v(3, 2), s.snapshot().available());
    }

    @Test
    void refusesRequestAboveMaximumAndChangesNothing() throws Exception {
        ResourceStore s = store(v(5), v(3));
        s.request(0, v(2));
        assertThrows(IllegalArgumentException.class, () -> s.request(0, v(2)));
        assertThrows(IllegalArgumentException.class, () -> s.request(0, v(Integer.MAX_VALUE)));
        assertArrayEquals(v(3), s.snapshot().available());
        assertFalse(isWaiting(s, 0));
    }

    @Test
    void refusesBadInput() {
        ResourceStore s = store(v(5), v(3));
        assertThrows(IllegalArgumentException.class, () -> s.request(0, v(-1)));
        assertThrows(IllegalArgumentException.class, () -> s.request(0, v(1, 1)));
        assertThrows(IllegalArgumentException.class, () -> s.request(9, v(1)));
        assertThrows(IllegalArgumentException.class, () -> s.release(0, v(1)));
        assertThrows(IllegalArgumentException.class, () -> store(v(2), v(3)));
    }

    @Test
    void waitingWorkerWakesWhenResourcesComeBack() throws Exception {
        ResourceStore s = store(v(1), v(1), v(1));
        s.request(0, v(1));
        Future<?> second = inBackground(() -> s.request(1, v(1)));
        waitUntilWaiting(s, 1);
        assertArrayEquals(v(1), s.snapshot().waiting()[1]);
        s.release(0, v(1));
        second.get(5, TimeUnit.SECONDS);
        assertArrayEquals(v(1), s.snapshot().allocation()[1]);
        assertFalse(isWaiting(s, 1));
    }

    @Test
    void strategyCanMakeAWorkerWaitEvenWhenEnoughIsFree() throws Exception {
        AtomicBoolean allow = new AtomicBoolean(false);
        ResourceStore s = new LockingResourceStore(v(2), new int[][] {{1}, {1}},
                (state, worker, request) -> worker == 1 || allow.get());
        Future<?> first = inBackground(() -> s.request(0, v(1)));
        waitUntilWaiting(s, 0);
        s.request(1, v(1));
        allow.set(true);
        s.release(1, v(1));
        first.get(5, TimeUnit.SECONDS);
    }

    @Test
    void interruptingADeadlockedWorkerFreesTheOther() throws Exception {
        ResourceStore s = store(v(1, 1), v(1, 1), v(1, 1));
        s.request(0, v(1, 0));
        s.request(1, v(0, 1));
        Future<?> p0 = inBackground(() -> s.request(0, v(0, 1)));
        CompletableFuture<Throwable> p1Result = new CompletableFuture<>();
        Thread p1 = new Thread(() -> {
            try {
                s.request(1, v(1, 0));
                p1Result.complete(null);
            } catch (Throwable t) {
                p1Result.complete(t);
            }
        });
        p1.start();
        waitUntilWaiting(s, 0);
        waitUntilWaiting(s, 1);      // both stuck: a real deadlock

        p1.interrupt();

        assertInstanceOf(InterruptedException.class, p1Result.get(5, TimeUnit.SECONDS));
        p0.get(5, TimeUnit.SECONDS);
        assertArrayEquals(v(1, 1), s.snapshot().allocation()[0]);
        assertArrayEquals(v(0, 0), s.snapshot().allocation()[1]);
    }

    @Test
    void snapshotIsACopy() {
        ResourceStore s = store(v(2), v(2));
        Snapshot before = s.snapshot();
        before.available()[0] = 99;
        before.maximum()[0][0] = 99;
        assertArrayEquals(v(2), s.snapshot().available());
        assertArrayEquals(v(2), before.available());
        assertEquals(2, before.maximum()[0][0]);
    }

    @Test
    void manyThreadsNeverLoseACount() throws Exception {
        int workers = 16;
        int[] total = {7, 5};
        int[][] max = new int[workers][];
        for (int p = 0; p < workers; p++) max[p] = v(3, 2);
        ResourceStore s = new LockingResourceStore(total, max, YES);
        List<Future<?>> running = new ArrayList<>();
        for (int p = 0; p < workers; p++) {
            int pid = p;
            running.add(inBackground(() -> {
                Random random = new Random(pid);
                for (int i = 0; i < 2_000; i++) {
                    // One request at a time, so this test cannot deadlock.
                    int[] want = v(random.nextInt(4), random.nextInt(3));
                    s.request(pid, want);
                    if (i % 16 == 0) Thread.yield();
                    s.release(pid, want);
                }
            }));
        }
        while (running.stream().anyMatch(f -> !f.isDone())) {
            checkTotals(s.snapshot(), total);
        }
        for (Future<?> f : running) f.get();
        assertArrayEquals(total, s.snapshot().available());
    }

    private static void checkTotals(Snapshot snap, int[] total) {
        for (int r = 0; r < total.length; r++) {
            int sum = snap.available()[r];
            assertTrue(sum >= 0, "available went below zero");
            for (int[] held : snap.allocation()) sum += held[r];
            assertEquals(total[r], sum, "a count was lost");
        }
    }

    private interface Job { void run() throws Exception; }

    private static Future<?> inBackground(Job job) {
        FutureTask<Void> task = new FutureTask<>(() -> { job.run(); return null; });
        Thread thread = new Thread(task);
        thread.setDaemon(true);
        thread.start();
        return task;
    }

    private static void waitUntilWaiting(ResourceStore s, int pid) throws InterruptedException {
        while (!isWaiting(s, pid)) Thread.sleep(5);
    }

    private static boolean isWaiting(ResourceStore s, int worker) {
        return Arrays.stream(s.snapshot().waiting()[worker]).anyMatch(n -> n > 0);
    }
}