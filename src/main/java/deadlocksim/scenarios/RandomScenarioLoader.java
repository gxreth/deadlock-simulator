package deadlocksim.scenarios;

import deadlocksim.process.Step;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Loads "random" or "random:SEED", and passes every other name to the file loader.
 * The same seed always gives the same scenario, so a failed run can be repeated.
 */
public class RandomScenarioLoader implements ScenarioLoader {

    private static final String PREFIX = "random:";

    private final ScenarioLoader others = new FileScenarioLoader();

    @Override
    public Scenario load(String name) {
        if (name.equals("random")) {
            return generate(new Random().nextInt(1_000_000));
        }
        if (name.startsWith(PREFIX)) {
            try {
                return generate(Long.parseLong(name.substring(PREFIX.length())));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("expected random:NUMBER, got " + name);
            }
        }
        return others.load(name);
    }

    /** 2 to 6 workers sharing 2 to 4 resource types, never asking above their claims. */
    public static Scenario generate(long seed) {
        Random random = new Random(seed);
        int types = 2 + random.nextInt(3);
        int count = 2 + random.nextInt(5);

        int[] totals = new int[types];
        for (int r = 0; r < types; r++) {
            totals[r] = 1 + random.nextInt(4);
        }

        int[][] maximum = new int[count][types];
        int[] priorities = new int[count];
        List<List<Step>> steps = new ArrayList<>();
        for (int w = 0; w < count; w++) {
            for (int r = 0; r < types; r++) {
                maximum[w][r] = random.nextInt(totals[r] + 1);
            }
            priorities[w] = random.nextInt(10);
            steps.add(randomSteps(random, maximum[w]));
        }
        return new Scenario(PREFIX + seed, totals, maximum, priorities, steps);
    }

    private static List<Step> randomSteps(Random random, int[] claim) {
        int[] held = new int[claim.length];
        List<Step> steps = new ArrayList<>();
        int rounds = 2 + random.nextInt(4);

        for (int i = 0; i < rounds; i++) {
            // Sometimes give some back, otherwise ask for more
            boolean release = random.nextInt(4) == 0;
            int[] amounts = new int[claim.length];
            boolean any = false;
            for (int r = 0; r < claim.length; r++) {
                int limit = release ? held[r] : claim[r] - held[r];
                amounts[r] = random.nextInt(limit + 1);
                held[r] += release ? -amounts[r] : amounts[r];
                any |= amounts[r] > 0;
            }
            if (any) {
                Step.Action action = release ? Step.Action.RELEASE : Step.Action.REQUEST;
                steps.add(new Step(action, amounts));
                steps.add(new Step(Step.Action.WORK, new int[0]));
            }
        }
        steps.add(new Step(Step.Action.FINISH, new int[0]));
        return steps;
    }
}