package deadlocksim.process;

import deadlocksim.allocator.LockingResourceStore;
import deadlocksim.allocator.ResourceStore;
import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.NoneStrategy;
import deadlocksim.strategies.OrderingStrategy;
import deadlocksim.strategies.Strategy;
import deadlocksim.strategies.StrategyType;

/** Builds a fresh store for a run, using the rule that matches the chosen strategy. */
public final class StoreBuilder {

    private StoreBuilder() {
    }

    public static ResourceStore build(Scenario scenario, StrategyType type) {
        Strategy rule = switch (type) {
            // DETECT grants freely too: deadlocks are allowed, then broken
            case NONE, DETECT -> new NoneStrategy();
            case ORDERING -> new OrderingStrategy();
            case BANKER -> throw new IllegalArgumentException("banker is not ready yet");
        };
        return new LockingResourceStore(scenario.totals(), scenario.maximum(), rule);
    }
}