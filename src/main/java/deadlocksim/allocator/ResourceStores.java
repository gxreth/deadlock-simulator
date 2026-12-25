package deadlocksim.allocator;

import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.NoneStrategy;
import deadlocksim.strategies.OrderingStrategy;
import deadlocksim.strategies.Strategy;
import deadlocksim.strategies.StrategyType;

/** Builds the store for a run. */
public final class ResourceStores {

    private ResourceStores() {
    }

    /**
     * Returns a new store with everything free, so runs never share counts.
     *
     * @throws IllegalArgumentException if the scenario's numbers are bad
     */
    public static ResourceStore create(Scenario scenario, StrategyType type) {
        return new LockingResourceStore(scenario.totals(), scenario.maximum(), strategyFor(type));
    }

    private static Strategy strategyFor(StrategyType type) {
        return switch (type) {
            // Detect grants like None; the detector breaks any deadlock afterwards.
            case NONE, DETECT -> new NoneStrategy();
            case ORDERING -> new OrderingStrategy();
            // Replace with Emmanuel's strategy when it is merged.
            case BANKER -> throw new IllegalArgumentException("Banker is not ready yet");
        };
    }
}