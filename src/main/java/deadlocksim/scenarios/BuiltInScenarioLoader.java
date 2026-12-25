package deadlocksim.scenarios;

import deadlocksim.process.Step;
import java.util.ArrayList;
import java.util.List;

/** The two scenarios that come with the program. */
public class BuiltInScenarioLoader implements ScenarioLoader {

    private static final int PHILOSOPHERS = 5;

    @Override
    public Scenario load(String name) {
        return switch (name) {
            case "philosophers" -> philosophers(PHILOSOPHERS);
            case "textbook1" -> textbook1();
            default -> throw new IllegalArgumentException(
                    "unknown scenario, use philosophers or textbook1");
        };
    }

    /** n philosophers round a table with n forks. Each takes the left fork, then the right. */
    public static Scenario philosophers(int n) {
        if (n < 2) {
            throw new IllegalArgumentException("there must be at least 2 philosophers");
        }
        int[] totals = new int[n];
        int[][] maximum = new int[n][n];
        int[] priorities = new int[n];
        List<List<Step>> steps = new ArrayList<>();

        for (int p = 0; p < n; p++) {
            int left = p;
            int right = (p + 1) % n;
            totals[p] = 1;
            maximum[p][left] = 1;
            maximum[p][right] = 1;
            priorities[p] = p;
            steps.add(List.of(
                    request(one(n, left)),
                    work(), // gives everyone time to pick up their left fork
                    request(one(n, right)),
                    work(),
                    finish()));
        }
        return new Scenario("philosophers", totals, maximum, priorities, steps);
    }

    /** The classic Banker's example: 5 processes, resources A=10, B=5, C=7. */
    public static Scenario textbook1() {
        int[] totals = {10, 5, 7};
        int[][] maximum = {{7, 5, 3}, {3, 2, 2}, {9, 0, 2}, {2, 2, 2}, {4, 3, 3}};
        int[][] start = {{0, 1, 0}, {2, 0, 0}, {3, 0, 2}, {2, 1, 1}, {0, 0, 2}};
        int[] priorities = {0, 1, 2, 3, 4};
        List<List<Step>> steps = new ArrayList<>();

        for (int p = 0; p < maximum.length; p++) {
            List<Step> list = new ArrayList<>();
            list.add(request(start[p]));
            list.add(work());
            int[] rest = new int[totals.length];
            for (int r = 0; r < totals.length; r++) {
                rest[r] = maximum[p][r] - start[p][r];
            }
            if (p == 1) {
                // The request from the textbook question comes first
                int[] asked = {1, 0, 2};
                list.add(request(asked));
                list.add(work());
                for (int r = 0; r < totals.length; r++) {
                    rest[r] -= asked[r];
                }
            } else {
                list.add(work()); // let P1 ask before the others
            }
            list.add(request(rest));
            list.add(work());
            list.add(finish());
            steps.add(list);
        }
        return new Scenario("textbook1", totals, maximum, priorities, steps);
    }

    private static int[] one(int size, int index) {
        int[] amounts = new int[size];
        amounts[index] = 1;
        return amounts;
    }

    private static Step request(int[] amounts) {
        return new Step(Step.Action.REQUEST, amounts);
    }

    private static Step work() {
        return new Step(Step.Action.WORK, new int[0]);
    }

    private static Step finish() {
        return new Step(Step.Action.FINISH, new int[0]);
    }
}