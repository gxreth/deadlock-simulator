package deadlocksim.api.fake;

import deadlocksim.allocator.Snapshot;
import deadlocksim.metrics.RunStats;
import deadlocksim.process.Simulation;
import deadlocksim.process.SimulationFactory;
import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.StrategyType;

/** Stand-in until the real workers are ready. Its runs do nothing. */
public class FakeSimulationFactory implements SimulationFactory {

    @Override
    public Simulation create(Scenario scenario, StrategyType strategy) {
        return new FakeSimulation();
    }

    private static class FakeSimulation implements Simulation {

        private volatile boolean running;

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
            return new Snapshot(new int[0], new int[0][0], new int[0][0], new int[0][0]);
        }

        @Override
        public RunStats stats() {
            return new RunStats(0, 0, 0, 0);
        }
    }
}
