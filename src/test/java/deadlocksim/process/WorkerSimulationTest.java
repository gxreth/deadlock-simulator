package deadlocksim.process;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import deadlocksim.allocator.ResourceStores;
import deadlocksim.scenarios.BuiltInScenarioLoader;
import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.StrategyType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class WorkerSimulationTest {

    private final BuiltInScenarioLoader loader = new BuiltInScenarioLoader();

    private Simulation start(String name, StrategyType strategy) {
        Scenario scenario = loader.load(name);
        Simulation simulation =
                new WorkerSimulationFactory(ResourceStores::create).create(scenario, strategy);
        simulation.start();
        return simulation;
    }

    private static void waitForEnd(Simulation simulation) throws InterruptedException {
        while (simulation.isRunning()) {
            Thread.sleep(20);
        }
    }

    @Test
    void philosophersDeadlockWithNoProtection() throws InterruptedException {
        Simulation simulation = start("philosophers", StrategyType.NONE);
        Thread.sleep(1000);

        assertTrue(simulation.isRunning());
        assertArrayEquals(new int[5], simulation.snapshot().available()); // every fork is held

        simulation.stop();
        assertFalse(simulation.isRunning());
        assertArrayEquals(new int[] {1, 1, 1, 1, 1}, simulation.snapshot().available());
    }

    @Test
    void orderingPreventsDeadlock() throws InterruptedException {
        Simulation simulation = start("philosophers", StrategyType.ORDERING);
        waitForEnd(simulation);

        assertArrayEquals(new int[] {1, 1, 1, 1, 1}, simulation.snapshot().available());
        assertEquals(0, simulation.stats().deadlocksFound());
    }

    @Test
    void detectionRecoversByStoppingOneWorker() throws InterruptedException {
        Simulation simulation = start("philosophers", StrategyType.DETECT);
        waitForEnd(simulation);

        assertEquals(1, simulation.stats().deadlocksFound());
        assertEquals(1, simulation.stats().workersStopped());
        assertArrayEquals(new int[] {1, 1, 1, 1, 1}, simulation.snapshot().available());
    }

    @Test
    void textbookScenarioReturnsEverything() throws InterruptedException {
        Simulation simulation = start("textbook1", StrategyType.NONE);
        waitForEnd(simulation);

        assertArrayEquals(new int[] {10, 5, 7}, simulation.snapshot().available());
    }

    @Test
    void unknownScenarioIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> loader.load("nothing"));
    }
}