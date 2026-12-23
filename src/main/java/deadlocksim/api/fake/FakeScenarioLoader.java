package deadlocksim.api.fake;

import deadlocksim.scenarios.Scenario;
import deadlocksim.scenarios.ScenarioLoader;
import java.util.List;

/** Stand-in until the real loader is ready. The scenarios it returns are empty. */
public class FakeScenarioLoader implements ScenarioLoader {

    @Override
    public Scenario load(String name) {
        if (!name.equals("philosophers") && !name.equals("textbook1")) {
            throw new IllegalArgumentException("unknown scenario, use philosophers or textbook1");
        }
        return new Scenario(name, new int[0], new int[0][0], new int[0], List.of());
    }
}
