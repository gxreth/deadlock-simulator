package deadlocksim.scenarios;

import deadlocksim.process.Step;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads a built-in scenario by name, or any other scenario from a text file:
 *
 * <pre>
 * # a comment
 * resources 1 1            how many of each type exist
 * process 2 max 1 1        starts a worker: its priority and maximum claim
 * request 1 0
 * work
 * release 1 0
 * </pre>
 */
public class FileScenarioLoader implements ScenarioLoader {

    private final ScenarioLoader builtIn = new BuiltInScenarioLoader();

    @Override
    public Scenario load(String name) {
        if (name.equals("philosophers") || name.equals("textbook1")) {
            return builtIn.load(name);
        }
        try {
            return parse(name, Files.readAllLines(Path.of(name)));
        } catch (IOException e) {
            throw new IllegalArgumentException("cannot read scenario file: " + name);
        }
    }

    private Scenario parse(String name, List<String> lines) {
        int[] totals = null;
        List<int[]> maximum = new ArrayList<>();
        List<Integer> priorities = new ArrayList<>();
        List<List<Step>> steps = new ArrayList<>();
        int[] held = null; // what the current worker holds at this line

        for (int number = 1; number <= lines.size(); number++) {
            String line = lines.get(number - 1).replaceFirst("#.*", "").trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] words = line.split("\\s+");
            switch (words[0]) {
                case "resources" -> {
                    check(totals == null, number, "resources is given twice");
                    check(words.length > 1, number, "resources needs at least one number");
                    totals = numbers(words, 1, words.length - 1, number);
                }
                case "process" -> {
                    check(totals != null, number, "resources must come first");
                    check(words.length == 3 + totals.length && words[2].equals("max"), number,
                            "expected: process PRIORITY max, then one number for each type");
                    int[] claim = numbers(words, 3, totals.length, number);
                    for (int r = 0; r < totals.length; r++) {
                        check(claim[r] <= totals[r], number, "claims more than exists");
                    }
                    priorities.add(numbers(words, 1, 1, number)[0]);
                    maximum.add(claim);
                    steps.add(new ArrayList<>());
                    held = new int[totals.length];
                }
                case "request", "release" -> {
                    check(held != null, number, "a process line must come first");
                    check(words.length == 1 + totals.length, number,
                            "expected one number for each type");
                    int[] amounts = numbers(words, 1, totals.length, number);
                    boolean asking = words[0].equals("request");
                    int[] claim = maximum.get(maximum.size() - 1);
                    for (int r = 0; r < totals.length; r++) {
                        if (asking) {
                            check(amounts[r] <= claim[r] - held[r], number,
                                    "request goes above the maximum claim");
                            held[r] += amounts[r];
                        } else {
                            check(amounts[r] <= held[r], number, "returns more than it holds");
                            held[r] -= amounts[r];
                        }
                    }
                    Step.Action action = asking ? Step.Action.REQUEST : Step.Action.RELEASE;
                    steps.get(steps.size() - 1).add(new Step(action, amounts));
                }
                case "work" -> {
                    check(held != null, number, "a process line must come first");
                    check(words.length == 1, number, "work takes no numbers");
                    steps.get(steps.size() - 1).add(new Step(Step.Action.WORK, new int[0]));
                }
                default -> check(false, number, "unknown word: " + words[0]);
            }
        }

        if (steps.isEmpty()) {
            throw new IllegalArgumentException("the scenario has no processes: " + name);
        }
        return new Scenario(name, totals, maximum.toArray(int[][]::new),
                priorities.stream().mapToInt(Integer::intValue).toArray(), steps);
    }

    private static int[] numbers(String[] words, int from, int count, int line) {
        int[] values = new int[count];
        for (int i = 0; i < count; i++) {
            try {
                values[i] = Integer.parseInt(words[from + i]);
            } catch (NumberFormatException e) {
                check(false, line, "not a whole number: " + words[from + i]);
            }
            check(values[i] >= 0, line, "numbers cannot be negative");
        }
        return values;
    }

    private static void check(boolean ok, int line, String problem) {
        if (!ok) {
            throw new IllegalArgumentException("line " + line + ": " + problem);
        }
    }
}