package deadlocksim.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import deadlocksim.allocator.Snapshot;
import deadlocksim.process.Simulation;
import deadlocksim.process.SimulationFactory;
import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.StrategyType;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StrategyComparisonTest {

    private static final Scenario SCENARIO =
            new Scenario("test", new int[] {1}, new int[][] {{1}}, new int[] {0}, List.of());
    private static final RunStats STATS = new RunStats(2.5, 10, 0, 0);

    /** A run that ends at once, or never ends until it is stopped. */
    private static class FakeSimulation implements Simulation {
        private final boolean stuck;
        private volatile boolean running;
        volatile boolean stopped;

        FakeSimulation(boolean stuck) {
            this.stuck = stuck;
        }

        @Override
        public void start() {
            running = stuck;
        }

        @Override
        public void stop() {
            stopped = true;
            running = false;
        }

        @Override
        public boolean isRunning() {
            return running;
        }

        @Override
        public Snapshot snapshot() {
            return null;
        }

        @Override
        public RunStats stats() {
            return STATS;
        }
    }

    /** Hands out fake runs and remembers them. */
    private static class FakeFactory implements SimulationFactory {
        private final boolean stuck;
        final List<FakeSimulation> created = new ArrayList<>();

        FakeFactory(boolean stuck) {
            this.stuck = stuck;
        }

        @Override
        public Simulation create(Scenario scenario, StrategyType strategy) {
            FakeSimulation simulation = new FakeSimulation(stuck);
            created.add(simulation);
            return simulation;
        }
    }

    @Test
    void aRunThatEndsIsCompleted() throws InterruptedException {
        List<RunResult> results = new StrategyComparison(new FakeFactory(false), 1000)
                .compare(SCENARIO, List.of(StrategyType.ORDERING), 2);
        assertEquals(2, results.size());
        for (RunResult result : results) {
            assertEquals(RunResult.Outcome.COMPLETED, result.outcome());
            assertEquals(STATS, result.stats());
        }
    }

    @Test
    void aRunStillGoingAtTheTimeLimitIsDeadlockedAndStopped() throws InterruptedException {
        FakeFactory factory = new FakeFactory(true);
        List<RunResult> results = new StrategyComparison(factory, 100)
                .compare(SCENARIO, List.of(StrategyType.NONE), 1);
        assertEquals(RunResult.Outcome.DEADLOCKED, results.get(0).outcome());
        assertTrue(results.get(0).elapsedMillis() >= 100);
        assertTrue(factory.created.get(0).stopped);
    }

    @Test
    void everyRunGetsItsOwnSimulationAndRunNumber() throws InterruptedException {
        FakeFactory factory = new FakeFactory(false);
        List<RunResult> results = new StrategyComparison(factory, 1000).compare(
                SCENARIO, List.of(StrategyType.NONE, StrategyType.BANKER), 3);
        assertEquals(6, factory.created.size());
        assertEquals(StrategyType.NONE, results.get(0).strategy());
        assertEquals(1, results.get(0).run());
        assertEquals(StrategyType.BANKER, results.get(5).strategy());
        assertEquals(3, results.get(5).run());
    }

    @Test
    void everyRunIsStoppedEvenWhenItFinished() throws InterruptedException {
        FakeFactory factory = new FakeFactory(false);
        new StrategyComparison(factory, 1000).compare(SCENARIO, List.of(StrategyType.NONE), 2);
        assertTrue(factory.created.stream().allMatch(s -> s.stopped));
        assertFalse(factory.created.isEmpty());
    }

    @Test
    void badInputIsRefused() {
        StrategyComparison comparison = new StrategyComparison(new FakeFactory(false), 1000);
        assertThrows(IllegalArgumentException.class,
                () -> comparison.compare(SCENARIO, List.of(StrategyType.NONE), 0));
        assertThrows(IllegalArgumentException.class,
                () -> comparison.compare(SCENARIO, List.of(), 1));
        assertThrows(IllegalArgumentException.class,
                () -> new StrategyComparison(new FakeFactory(false), 0));
    }
}