package deadlocksim.process;

import deadlocksim.allocator.ResourceStore;
import deadlocksim.allocator.Snapshot;
import deadlocksim.detector.DeadlockRecovery;
import deadlocksim.detector.ReductionDetector;
import deadlocksim.metrics.RunStats;
import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.StrategyType;
import deadlocksim.strategies.Watchdog;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** One run of a scenario: a thread for each worker, all sharing one store. */
public class WorkerSimulation implements Simulation {

    private static final long CHECK_MILLIS = 500;
    private static final long JOIN_MILLIS = 1000;
    private static final long STUCK_MILLIS = 3000;

    private final ResourceStore store;
    private final List<Worker> workers = new ArrayList<>();
    private final List<Thread> threads = new ArrayList<>();
    private final DeadlockRecovery recovery; // null unless the strategy is DETECT
    private final AtomicInteger unfinished;
    private Thread watchdog; // null when the strategy is DETECT

    private boolean started;
    private volatile long startNanos;
    private volatile long endNanos;

    public WorkerSimulation(Scenario scenario, StrategyType strategy,
                            ResourceStore store, long workMillis) {
        this.store = store;
        int count = scenario.steps().size();
        unfinished = new AtomicInteger(count);

        for (int i = 0; i < count; i++) {
            List<Step> steps = scenario.steps().get(i);
            if (strategy == StrategyType.ORDERING) {
                steps = OrderedSteps.of(steps, scenario.totals().length);
            }
            Worker worker = new Worker(i, steps, store, workMillis);
            Thread thread = new Thread(() -> runWorker(worker), "worker-P" + i);
            thread.setDaemon(true);
            workers.add(worker);
            threads.add(thread);
        }

        recovery = strategy == StrategyType.DETECT
                ? new DeadlockRecovery(store::snapshot, new ReductionDetector(),
                scenario.priorities(), w -> threads.get(w).interrupt(), CHECK_MILLIS)
                : null;

        if (strategy != StrategyType.DETECT) {
            watchdog = new Thread(new Watchdog(store::snapshot, this::isDone,
                    STUCK_MILLIS, System.out::println), "watchdog");
            watchdog.setDaemon(true);
        }
    }

    private void runWorker(Worker worker) {
        try {
            worker.run();
        } finally {
            // The last worker to end records the finishing time
            if (unfinished.decrementAndGet() == 0) {
                endNanos = System.nanoTime();
                if (recovery != null) {
                    recovery.stop();
                }
                if (watchdog != null) {
                    watchdog.interrupt();
                }
            }
        }
    }

    @Override
    public synchronized void start() {
        if (started) {
            throw new IllegalStateException("already started");
        }
        started = true;
        startNanos = System.nanoTime();
        // Start the detector first so that a very short run can still stop it
        if (recovery != null) {
            recovery.start();
        }
        threads.forEach(Thread::start);
        if (watchdog != null) {
            watchdog.start();
        }
    }

    private boolean isDone(int w) {
        Worker.State state = workers.get(w).state();
        return state != Worker.State.READY && state != Worker.State.RUNNING
                && state != Worker.State.WAITING;
    }

    @Override
    public synchronized void stop() {
        if (recovery != null) {
            recovery.stop();
        }
        if (watchdog != null) {
            watchdog.interrupt();
        }
        threads.forEach(Thread::interrupt);
        try {
            for (Thread thread : threads) {
                thread.join(JOIN_MILLIS);
            }
        } catch (InterruptedException e) {
            // Keep the interrupt so the caller still knows about it
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return threads.stream().anyMatch(Thread::isAlive);
    }

    @Override
    public Snapshot snapshot() {
        return store.snapshot();
    }

    @Override
    public RunStats stats() {
        int finished = 0;
        int granted = 0;
        long waited = 0;
        for (Worker worker : workers) {
            if (worker.state() == Worker.State.FINISHED) {
                finished++;
            }
            granted += worker.requestsGranted();
            waited += worker.waitedNanos();
        }

        long end = endNanos != 0 ? endNanos : System.nanoTime();
        double seconds = startNanos == 0 ? 0 : (end - startNanos) / 1e9;
        double throughput = seconds > 0 ? finished / seconds : 0;
        double averageWait = granted > 0 ? waited / 1e6 / granted : 0;

        return new RunStats(throughput, averageWait,
                recovery == null ? 0 : recovery.deadlocksFound(),
                recovery == null ? 0 : recovery.workersStopped());
    }
}