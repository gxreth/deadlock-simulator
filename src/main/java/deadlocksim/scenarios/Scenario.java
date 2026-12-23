package deadlocksim.scenarios;

import deadlocksim.process.Step;
import java.util.List;

/**
 * totals[r] is how many of resource r exist. maximum, priorities and steps are
 * indexed by worker.
 */
public record Scenario(String name, int[] totals, int[][] maximum, int[] priorities,
                       List<List<Step>> steps) {
}
