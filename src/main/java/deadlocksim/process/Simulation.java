package deadlocksim.process;

import deadlocksim.allocator.Snapshot;
import deadlocksim.metrics.RunStats;

/**
 * One run. Each run owns its store, workers and counters (nothing shared through static
 * fields), so several runs can exist at once.
 */
public interface Simulation {

    void start();

    /** Stops all worker threads. */
    void stop();

    boolean isRunning();

    Snapshot snapshot();

    RunStats stats();
}
