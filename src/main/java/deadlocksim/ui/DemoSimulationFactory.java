package deadlocksim.ui;

import deadlocksim.allocator.Snapshot;
import deadlocksim.metrics.RunStats;
import deadlocksim.process.Simulation;
import deadlocksim.process.SimulationFactory;
import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.StrategyType;

/**
 * Temporary stand-in so the screen has something to show: five philosophers each take one
 * fork, then wait for the next. Delete when the real factory is ready.
 */
public class DemoSimulationFactory implements SimulationFactory {

    @Override
    public Simulation create(Scenario scenario, StrategyType strategy) {
        return scenario.name().equals("textbook1") ? new Textbook() : new Demo();
    }

    /** The textbook state after P1's request, as a finished run. */
    private static class Textbook implements Simulation {
        @Override
        public void start() {
        }

        @Override
        public void stop() {
        }

        @Override
        public boolean isRunning() {
            return false;
        }

        @Override
        public Snapshot snapshot() {
            return new Snapshot(new int[] {2, 3, 0},
                    new int[][] {{0, 1, 0}, {3, 0, 2}, {3, 0, 2}, {2, 1, 1}, {0, 0, 2}},
                    new int[][] {{7, 5, 3}, {3, 2, 2}, {9, 0, 2}, {2, 2, 2}, {4, 3, 3}},
                    new int[5][3]);
        }

        @Override
        public RunStats stats() {
            return new RunStats(0, 0, 0, 0);
        }
    }

    private static class Demo implements Simulation {
        private boolean running;
        private int tick;

        @Override
        public void start() {
            running = true;
        }

        @Override
        public void stop() {
            running = false;
        }

        @Override
        public boolean isRunning() {
            return running;
        }

        @Override
        public Snapshot snapshot() {
            int[] free = new int[5];
            int[][] holds = new int[5][5];
            int[][] maximum = new int[5][5];
            int[][] waiting = new int[5][5];
            for (int w = 0; w < 5; w++) {
                maximum[w][w] = 1;
                maximum[w][(w + 1) % 5] = 1;
                if (w < tick) {
                    holds[w][w] = 1;
                } else {
                    free[w] = 1;
                }
                if (tick > 5) {
                    waiting[w][(w + 1) % 5] = 1;
                }
            }
            tick++;
            return new Snapshot(free, holds, maximum, waiting);
        }

        @Override
        public RunStats stats() {
            return new RunStats(0, 0, 0, 0);
        }
    }
}
