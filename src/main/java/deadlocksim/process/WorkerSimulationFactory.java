package deadlocksim.process;

import deadlocksim.allocator.ResourceStore;
import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.StrategyType;
import java.util.function.BiFunction;

/** Builds runs made of real worker threads. */
public class WorkerSimulationFactory implements SimulationFactory {

    private static final long WORK_MILLIS = 100;

    private final BiFunction<Scenario, StrategyType, ResourceStore> stores;

    /** stores builds a new, empty-handed store for each run. */
    public WorkerSimulationFactory(BiFunction<Scenario, StrategyType, ResourceStore> stores) {
        this.stores = stores;
    }

    @Override
    public Simulation create(Scenario scenario, StrategyType strategy) {
        return new WorkerSimulation(scenario, strategy,
                stores.apply(scenario, strategy), WORK_MILLIS);
    }
}