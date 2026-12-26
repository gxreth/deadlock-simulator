package deadlocksim.metrics;

import deadlocksim.strategies.StrategyType;

/** What happened in one run of a scenario under one strategy. */
public record RunResult(StrategyType strategy, int run, Outcome outcome,
                        long elapsedMillis, RunStats stats) {

    public enum Outcome {
        /** Every worker ended: finished, or was stopped by deadlock recovery. */
        COMPLETED,
        /** Workers were still stuck when the time limit passed. */
        DEADLOCKED
    }
}