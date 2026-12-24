package deadlocksim.strategies;

import deadlocksim.allocator.Snapshot;
import deadlocksim.detector.CycleFinder;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import java.util.function.Supplier;

/** Reports a deadlock when every unfinished worker has waited, unchanged, for the limit. */
public class Watchdog implements Runnable {

    private final Supplier<Snapshot> store;
    private final IntPredicate finished;
    private final long limitMillis;
    private final Consumer<String> report;

    public Watchdog(Supplier<Snapshot> store, IntPredicate finished, long limitMillis,
                    Consumer<String> report) {
        this.store = store;
        this.finished = finished;
        this.limitMillis = limitMillis;
        this.report = report;
    }

    /** Runs until it reports a deadlock or is interrupted. */
    @Override
    public void run() {
        Snapshot last = store.get();
        long since = System.nanoTime();
        try {
            while (true) {
                Thread.sleep(100);
                Snapshot now = store.get();
                if (!same(last, now) || !allWaiting(now)) {
                    last = now;
                    since = System.nanoTime();
                    continue;
                }
                long stuckMillis = (System.nanoTime() - since) / 1_000_000;
                if (stuckMillis >= limitMillis) {
                    List<Integer> circle = CycleFinder.findDeadlockCycle(now);
                    if (!circle.isEmpty()) {
                        report.accept(message(stuckMillis, circle));
                        return;
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static String message(long millis, List<Integer> circle) {
        StringBuilder text = new StringBuilder(
                String.format(Locale.ROOT, "DEADLOCK after %.1f s: ", millis / 1000.0));
        for (int worker : circle) {
            text.append('P').append(worker).append(" -> ");
        }
        return text.append('P').append(circle.get(0)).toString();
    }

    private boolean allWaiting(Snapshot state) {
        int[][] waiting = state.waiting();
        boolean anyUnfinished = false;
        for (int w = 0; w < waiting.length; w++) {
            if (!finished.test(w)) {
                if (Arrays.stream(waiting[w]).allMatch(amount -> amount == 0)) {
                    return false;
                }
                anyUnfinished = true;
            }
        }
        return anyUnfinished;
    }

    private static boolean same(Snapshot a, Snapshot b) {
        return Arrays.equals(a.available(), b.available())
                && Arrays.deepEquals(a.allocation(), b.allocation())
                && Arrays.deepEquals(a.waiting(), b.waiting());
    }
}
