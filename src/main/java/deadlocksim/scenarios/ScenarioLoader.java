package deadlocksim.scenarios;

public interface ScenarioLoader {

    /**
     * @param name a built-in name (philosophers, textbook1) or a file path
     * @throws IllegalArgumentException with a clear message if the scenario is bad
     */
    Scenario load(String name);
}
