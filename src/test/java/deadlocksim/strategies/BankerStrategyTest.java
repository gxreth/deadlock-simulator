package deadlocksim.strategies;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import deadlocksim.allocator.ResourceStore;
import deadlocksim.allocator.ResourceStores;
import deadlocksim.process.Step;
import deadlocksim.process.Worker;
import deadlocksim.scenarios.BuiltInScenarioLoader;
import deadlocksim.scenarios.Scenario;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Banker working inside the real store, with real worker threads. */
@Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class BankerStrategyTest {

    @Test
    void lastForkIsNotGivenOut() throws Exception {
        ResourceStore store = ResourceStores.create(
                BuiltInScenarioLoader.philosophers(5), StrategyType.BANKER);
        for (int p = 0; p < 4; p++) {
            store.request(p, oneOf(5, p));
        }
        Strategy banker = new BankerStrategy();
        // The fifth left fork is free, but taking it would complete the circle
        assertFalse(banker.canGrant(store.snapshot(), 4, oneOf(5, 4)));
        // P3 may have it: that is its second fork, so it can finish
        assertTrue(banker.canGrant(store.snapshot(), 3, oneOf(5, 4)));
    }

    @Test
    void bothBuiltInScenariosFinish() throws Exception {
        for (String name : List.of("philosophers", "textbook1")) {
            assertEveryoneFinishes(new BuiltInScenarioLoader().load(name), 10, name);
        }
    }

    @Test
    void thousandRandomRunsNeverDeadlock() throws Exception {
        for (int seed = 0; seed < 1000; seed++) {
            assertEveryoneFinishes(randomScenario(seed), 0, "seed " + seed);
        }
    }

    private static void assertEveryoneFinishes(Scenario scenario, long workMillis, String label)
            throws InterruptedException {
        ResourceStore store = ResourceStores.create(scenario, StrategyType.BANKER);
        List<Worker> workers = new ArrayList<>();
        List<Thread> threads = new ArrayList<>();
        for (int w = 0; w < scenario.steps().size(); w++) {
            Worker worker = new Worker(w, scenario.steps().get(w), store, workMillis);
            Thread thread = new Thread(worker, "banker-P" + w);
            thread.setDaemon(true);
            workers.add(worker);
            threads.add(thread);
        }
        threads.forEach(Thread::start);

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        for (Thread thread : threads) {
            thread.join(Math.max(1, TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())));
            assertFalse(thread.isAlive(), "stuck: " + label);
        }
        for (Worker worker : workers) {
            assertEquals(Worker.State.FINISHED, worker.state(), label);
        }
        assertArrayEquals(scenario.totals(), store.snapshot().available(), label);
    }

    /** Workers ask for one unit at a time, in a random order, up to a random maximum. */
    private static Scenario randomScenario(int seed) {
        Random random = new Random(seed);
        int workers = 2 + random.nextInt(5);
        int types = 1 + random.nextInt(3);
        int[] totals = new int[types];
        for (int r = 0; r < types; r++) {
            totals[r] = 1 + random.nextInt(4);
        }
        int[][] maximum = new int[workers][types];
        List<List<Step>> steps = new ArrayList<>();
        for (int w = 0; w < workers; w++) {
            List<Step> list = new ArrayList<>();
            for (int r = 0; r < types; r++) {
                maximum[w][r] = random.nextInt(totals[r] + 1);
                for (int i = 0; i < maximum[w][r]; i++) {
                    int at = random.nextInt(list.size() + 1);
                    list.add(at, new Step(Step.Action.REQUEST, oneOf(types, r)));
                }
            }
            list.add(new Step(Step.Action.FINISH, new int[0]));
            steps.add(list);
        }
        return new Scenario("random", totals, maximum, new int[workers], steps);
    }

    private static int[] oneOf(int size, int index) {
        int[] amounts = new int[size];
        amounts[index] = 1;
        return amounts;
    }
}
