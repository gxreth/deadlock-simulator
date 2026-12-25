package deadlocksim.process;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import deadlocksim.allocator.ResourceStores;
import deadlocksim.scenarios.BuiltInScenarioLoader;
import deadlocksim.strategies.StrategyType;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class WatchdogRunTest {

    /** Runs the philosophers for up to the given time and returns what was printed. */
    private String run(StrategyType strategy, long millis, boolean[] running)
            throws InterruptedException {
        PrintStream original = System.out;
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        Simulation simulation = new WorkerSimulationFactory(ResourceStores::create)
                .create(new BuiltInScenarioLoader().load("philosophers"), strategy);
        try {
            simulation.start();
            long end = System.currentTimeMillis() + millis;
            while (simulation.isRunning() && System.currentTimeMillis() < end) {
                Thread.sleep(50);
            }
            running[0] = simulation.isRunning();
        } finally {
            simulation.stop();
            System.setOut(original);
        }
        String text = printed.toString(StandardCharsets.UTF_8);
        original.println(strategy + ": " + (text.isBlank() ? "finished, no deadlock" : text.strip()));
        return text;
    }

    @Test
    void noneDeadlocksAndIsReported() throws InterruptedException {
        boolean[] running = new boolean[1];
        String text = run(StrategyType.NONE, 5000, running);
        assertTrue(running[0]);
        assertTrue(text.contains("DEADLOCK after 3."), text);
    }

    @Test
    void orderingFinishesWithoutDeadlock() throws InterruptedException {
        boolean[] running = new boolean[1];
        String text = run(StrategyType.ORDERING, 10000, running);
        assertFalse(running[0]);
        assertFalse(text.contains("DEADLOCK"), text);
    }
}
