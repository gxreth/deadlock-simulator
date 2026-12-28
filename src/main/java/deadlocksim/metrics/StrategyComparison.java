package deadlocksim.metrics;

import deadlocksim.process.Simulation;
import deadlocksim.process.SimulationFactory;
import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.StrategyType;
import java.util.ArrayList;
import java.util.List;

/** Runs one scenario under several strategies, several times each. */
public class StrategyComparison {

    private static final long POLL_MILLIS = 10;

    private final SimulationFactory factory;
    private final long timeLimitMillis;

    /** A run still going after timeLimitMillis counts as deadlocked. */
    public StrategyComparison(SimulationFactory factory, long timeLimitMillis) {
        if (timeLimitMillis <= 0) {
            throw new IllegalArgumentException("the time limit must be above 0");
        }
        this.factory = factory;
        this.timeLimitMillis = timeLimitMillis;
    }

    public List<RunResult> compare(Scenario scenario, List<StrategyType> strategies, int runs)
            throws InterruptedException {
        if (runs < 1) {
            throw new IllegalArgumentException("runs must be at least 1");
        }
        if (strategies.isEmpty()) {
            throw new IllegalArgumentException("give at least one strategy");
        }
        List<RunResult> results = new ArrayList<>();
        for (StrategyType strategy : strategies) {
            for (int run = 1; run <= runs; run++) {
                results.add(runOnce(scenario, strategy, run));
            }
        }
        return results;
    }

    private RunResult runOnce(Scenario scenario, StrategyType strategy, int run)
            throws InterruptedException {
        Simulation simulation = factory.create(scenario, strategy);
        long start = System.nanoTime();
        long deadline = start + timeLimitMillis * 1_000_000L;
        simulation.start();
        try {
            while (simulation.isRunning() && System.nanoTime() < deadline) {
                Thread.sleep(POLL_MILLIS);
            }
            boolean stuck = simulation.isRunning();
            long elapsed = (System.nanoTime() - start) / 1_000_000L;
            RunResult.Outcome outcome = stuck
                    ? RunResult.Outcome.DEADLOCKED : RunResult.Outcome.COMPLETED;
            return new RunResult(strategy, run, outcome, elapsed, simulation.stats());
        } finally {
            // Frees the threads of a stuck run; harmless for a run that has finished
            simulation.stop();
        }
    }
}