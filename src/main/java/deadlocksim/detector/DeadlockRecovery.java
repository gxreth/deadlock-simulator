package deadlocksim.detector;

import deadlocksim.allocator.Snapshot;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * Looks for a deadlock every so often and breaks it by stopping one worker at a time.
 *
 * <p>The worker stopped is the stuck one with the lowest priority (smallest number; the
 * lowest worker number wins a tie). Only workers that hold something are considered,
 * because stopping one that holds nothing frees nothing. If one stop is not enough, the
 * next check stops another.
 *
 * <p>To join it to a run:
 * <pre>
 * var recovery = new DeadlockRecovery(store::snapshot, new ReductionDetector(),
 *         scenario.priorities(), w -&gt; threads[w].interrupt(), 1000);
 * recovery.start();
 * </pre>
 * The store must take back everything an interrupted worker holds, as ResourceStore says.
 */
public class DeadlockRecovery {

    private static final int NOBODY = -1;

    private final Supplier<Snapshot> snapshots;
    private final DeadlockDetector detector;
    private final int[] priorities;
    private final IntConsumer stopWorker;
    private final long intervalMillis;

    private Thread thread;
    private List<Integer> lastStuck = List.of();
    private int lastStopped = NOBODY;
    private int deadlocksFound;
    private int workersStopped;

    /**
     * @param snapshots gives a frozen copy of the store
     * @param priorities one number per worker; the smallest is stopped first
     * @param stopWorker interrupts the worker with the given number
     * @param intervalMillis time between checks
     */
    public DeadlockRecovery(Supplier<Snapshot> snapshots, DeadlockDetector detector,
                            int[] priorities, IntConsumer stopWorker, long intervalMillis) {
        if (intervalMillis <= 0) {
            throw new IllegalArgumentException("the time between checks must be above zero");
        }
        this.snapshots = snapshots;
        this.detector = detector;
        this.priorities = priorities.clone();
        this.stopWorker = stopWorker;
        this.intervalMillis = intervalMillis;
    }

    /** Starts checking in the background. */
    public synchronized void start() {
        if (thread != null) {
            throw new IllegalStateException("already started");
        }
        thread = new Thread(this::checkRepeatedly, "deadlock-detector");
        thread.setDaemon(true);
        thread.start();
    }

    /** Stops checking. The counts can still be read afterwards. */
    public synchronized void stop() {
        if (thread != null) {
            thread.interrupt();
        }
    }

    private void checkRepeatedly() {
        try {
            while (true) {
                Thread.sleep(intervalMillis);
                checkOnce();
            }
        } catch (InterruptedException e) {
            // stop() was called, so the thread ends here.
        }
    }

    /** Runs one check. Returns the worker it stopped, or empty if there was no deadlock. */
    public synchronized OptionalInt checkOnce() {
        Snapshot state = snapshots.get();
        List<Integer> stuck = detector.findDeadlocked(state);
        if (stuck.isEmpty()) {
            lastStuck = List.of();
            lastStopped = NOBODY;
            return OptionalInt.empty();
        }
        int victim = chooseVictim(stuck, state.allocation());
        // If only workers from the last check are left, it is still the same deadlock.
        if (!lastStuck.containsAll(stuck)) {
            deadlocksFound++;
        }
        // A worker may need a moment to react to an interrupt. Do not count it twice.
        if (victim != lastStopped) {
            workersStopped++;
        }
        lastStuck = stuck;
        lastStopped = victim;
        stopWorker.accept(victim);
        return OptionalInt.of(victim);
    }

    private int chooseVictim(List<Integer> stuck, int[][] allocation) {
        int victim = NOBODY;
        for (int w : stuck) {
            boolean holdsSomething = Arrays.stream(allocation[w]).anyMatch(n -> n > 0);
            if (holdsSomething
                    && (victim == NOBODY || priorities[w] < priorities[victim])) {
                victim = w;
            }
        }
        if (victim == NOBODY) {
            throw new IllegalStateException(
                    "workers " + stuck + " are stuck but hold nothing, so a request is too big");
        }
        return victim;
    }

    public synchronized int deadlocksFound() {
        return deadlocksFound;
    }

    public synchronized int workersStopped() {
        return workersStopped;
    }
}
