package deadlocksim.ui;

import deadlocksim.strategies.StrategyType;

/** A parsed "run" command. */
public record Command(String scenario, StrategyType strategy) {
}
