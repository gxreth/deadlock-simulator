package deadlocksim.process;

import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.StrategyType;

public interface SimulationFactory {

    Simulation create(Scenario scenario, StrategyType strategy);
}
