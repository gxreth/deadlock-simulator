package deadlocksim.process;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import deadlocksim.allocator.ResourceStores;
import deadlocksim.scenarios.RandomScenarioLoader;
import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.StrategyType;
import org.junit.jupiter.api.Test;

/** 1000 random runs for each strategy that promises no deadlock. */
class StressTest {

    private static final int RUNS = 1000;
    private static final long LIMIT_MILLIS = 5000;

    @Test
    void orderingNeverDeadlocks() throws InterruptedException {
        runMany(StrategyType.ORDERING);
    }

    @Test
    void bankerNeverDeadlocks() throws InterruptedException {
        runMany(StrategyType.BANKER);
    }

    private static void runMany(StrategyType strategy) throws InterruptedException {
        for (int seed = 0; seed < RUNS; seed++) {
            Scenario scenario = RandomScenarioLoader.generate(seed);
            // No work time, so that the runs are quick
            Simulation simulation = new WorkerSimulation(
                    scenario, strategy, ResourceStores.create(scenario, strategy), 0);
            simulation.start();

            long deadline = System.currentTimeMillis() + LIMIT_MILLIS;
            while (simulation.isRunning() && System.currentTimeMillis() < deadline) {
                Thread.sleep(1);
            }
            boolean stuck = simulation.isRunning();
            simulation.stop();

            assertFalse(stuck, strategy + " got stuck with seed " + seed);
            assertArrayEquals(scenario.totals(), simulation.snapshot().available(),
                    "resources were lost with seed " + seed);
        }
    }
}