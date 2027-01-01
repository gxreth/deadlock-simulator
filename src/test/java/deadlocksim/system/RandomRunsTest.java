package deadlocksim.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import deadlocksim.allocator.ResourceStores;
import deadlocksim.allocator.Snapshot;
import deadlocksim.detector.ReductionDetector;
import deadlocksim.metrics.RunStats;
import deadlocksim.process.Simulation;
import deadlocksim.process.WorkerSimulation;
import deadlocksim.scenarios.RandomScenarioLoader;
import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.StrategyType;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/**
 * 1,000 random runs for each of the four strategies, with real threads.
 *
 * Every run has a time limit, so a stuck run fails instead of hanging. A failure
 * names its seed, and RandomScenarioLoader.generate(seed) gives that scenario again.
 */
class RandomRunsTest {

    private static final int RUNS = 1000;
    private static final int AT_ONCE = 20;
    private static final long LIMIT_MILLIS = 20_000;
    private static final long WORK_MILLIS = 1;   // lets the workers overlap

    private enum Ending { FINISHED, DEADLOCKED, TIMED_OUT }

    private record Result(long seed, Ending ending, RunStats stats, String problem) {
    }

    @Test
    void orderingNeverDeadlocks() throws Exception {
        assertAllFinish(runAll(StrategyType.ORDERING));
    }

    @Test
    void bankerNeverDeadlocks() throws Exception {
        assertAllFinish(runAll(StrategyType.BANKER));
    }

    @Test
    void detectAlwaysRecovers() throws Exception {
        List<Result> results = runAll(StrategyType.DETECT);
        assertAllFinish(results);
        long deadlocks = results.stream().mapToLong(r -> r.stats().deadlocksFound()).sum();
        long stopped = results.stream().mapToLong(r -> r.stats().workersStopped()).sum();
        assertTrue(deadlocks > 0, "no run deadlocked, so recovery was never tested");
        assertTrue(stopped >= deadlocks, "every deadlock needs at least one worker stopped");
        System.out.println("DETECT: " + deadlocks + " deadlocks found, " + stopped + " workers stopped");
    }

    /** The same seeds do deadlock without protection, so the tests above are not too easy. */
    @Test
    void noneDeadlocksOnSomeOfTheSameSeeds() throws Exception {
        List<Result> results = runAll(StrategyType.NONE);
        assertEquals(List.of(), problems(results));
        assertTrue(count(results, Ending.DEADLOCKED) > 0, "no run deadlocked");
        assertTrue(count(results, Ending.FINISHED) > 0, "no run finished");
    }

    private static void assertAllFinish(List<Result> results) {
        assertEquals(List.of(), problems(results));
        assertEquals(RUNS, count(results, Ending.FINISHED));
    }

    private static List<String> problems(List<Result> results) {
        return results.stream().filter(r -> !r.problem().isEmpty())
                .map(r -> "seed " + r.seed() + ": " + r.problem()).toList();
    }

    private static long count(List<Result> results, Ending ending) {
        return results.stream().filter(r -> r.ending() == ending).count();
    }

    private static List<Result> runAll(StrategyType strategy) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(AT_ONCE);
        PrintStream original = System.err;
        ByteArrayOutputStream errors = new ByteArrayOutputStream();
        System.setErr(new PrintStream(errors, true, StandardCharsets.UTF_8));
        List<Result> results = new ArrayList<>();
        try {
            List<Future<Result>> waiting = new ArrayList<>();
            for (int i = 0; i < RUNS; i++) {
                long seed = i;
                waiting.add(pool.submit(() -> runOnce(seed, strategy)));
            }
            for (Future<Result> result : waiting) {
                results.add(result.get());
            }
        } finally {
            pool.shutdownNow();
            System.setErr(original);
        }
        // A rejected worker or a failed detector check only shows up as an error message.
        assertEquals("", errors.toString(StandardCharsets.UTF_8), strategy + " printed errors");
        System.out.println(strategy + ": " + count(results, Ending.FINISHED) + " finished, "
                + count(results, Ending.DEADLOCKED) + " deadlocked, "
                + count(results, Ending.TIMED_OUT) + " timed out");
        return results;
    }

    private static Result runOnce(long seed, StrategyType strategy) throws InterruptedException {
        Scenario scenario = RandomScenarioLoader.generate(seed);
        Simulation simulation = new WorkerSimulation(
                scenario, strategy, ResourceStores.create(scenario, strategy), WORK_MILLIS);
        simulation.start();
        Ending ending;
        try {
            ending = waitForEnd(simulation, strategy);
        } finally {
            simulation.stop();
        }

        String problem = "";
        if (ending == Ending.TIMED_OUT) {
            problem = "still running after " + LIMIT_MILLIS + " ms";
        } else if (simulation.isRunning()) {
            problem = "threads still alive after stop";
        } else if (!sameCounts(scenario.totals(), simulation.snapshot())) {
            problem = "resources were lost";
        } else if (simulation.stats().workersStopped() >= scenario.steps().size()) {
            problem = "recovery stopped every worker";
        }
        return new Result(seed, ending, simulation.stats(), problem);
    }

    private static Ending waitForEnd(Simulation simulation, StrategyType strategy)
            throws InterruptedException {
        long deadline = System.nanoTime() + LIMIT_MILLIS * 1_000_000;
        while (System.nanoTime() < deadline) {
            if (!simulation.isRunning()) {
                return Ending.FINISHED;
            }
            // With None, stop as soon as the deadlock is certain instead of waiting for the limit.
            if (strategy == StrategyType.NONE
                    && !new ReductionDetector().findDeadlocked(simulation.snapshot()).isEmpty()) {
                return Ending.DEADLOCKED;
            }
            Thread.sleep(2);
        }
        return Ending.TIMED_OUT;
    }

    private static boolean sameCounts(int[] totals, Snapshot state) {
        return Arrays.equals(totals, state.available());
    }
}
