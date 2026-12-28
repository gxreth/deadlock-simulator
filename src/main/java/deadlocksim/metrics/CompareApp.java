package deadlocksim.metrics;

import deadlocksim.allocator.ResourceStores;
import deadlocksim.process.WorkerSimulationFactory;
import deadlocksim.scenarios.FileScenarioLoader;
import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.StrategyType;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;

/**
 * Runs one scenario under all four strategies, prints one comparison table and saves
 * every run to a CSV file.
 */
public class CompareApp {

    static final String USAGE = "usage: CompareApp <scenario> [--runs N] [--timeout MS] [--csv FILE]\n"
            + "  scenario: philosophers, textbook1 or the path of a scenario file";

    private static final int DEFAULT_RUNS = 5;
    private static final long DEFAULT_TIMEOUT_MILLIS = 6000;

    record Options(String scenario, int runs, long timeoutMillis, Path csv) {
    }

    /** @throws IllegalArgumentException with a clear message if the arguments are bad */
    static Options parse(String[] args) {
        if (args.length == 0) {
            throw new IllegalArgumentException("give a scenario to compare");
        }
        String scenario = args[0];
        if (scenario.startsWith("--")) {
            throw new IllegalArgumentException("the scenario must come first, before " + scenario);
        }
        int runs = DEFAULT_RUNS;
        long timeout = DEFAULT_TIMEOUT_MILLIS;
        Path csv = null;

        for (int i = 1; i < args.length; i += 2) {
            String flag = args[i];
            if (i + 1 >= args.length) {
                throw new IllegalArgumentException("missing value after " + flag);
            }
            String value = args[i + 1];
            switch (flag) {
                case "--runs" -> runs = wholeNumber(flag, value);
                case "--timeout" -> timeout = wholeNumber(flag, value);
                case "--csv" -> csv = Path.of(value);
                default -> throw new IllegalArgumentException("unknown option " + flag);
            }
        }
        if (csv == null) {
            csv = Path.of("results", baseName(scenario) + ".csv");
        }
        return new Options(scenario, runs, timeout, csv);
    }

    private static int wholeNumber(String flag, String value) {
        try {
            int number = Integer.parseInt(value);
            if (number < 1) {
                throw new IllegalArgumentException(flag + " must be at least 1");
            }
            return number;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(flag + " needs a whole number, not " + value);
        }
    }

    /** "scenarios/two-printers.txt" becomes "two-printers". */
    private static String baseName(String scenario) {
        return Path.of(scenario).getFileName().toString().replaceFirst("\\.[^.]*$", "");
    }

    /** Returns 0 when it worked and 1 when the input was bad. */
    public static int run(String[] args, PrintStream out) throws InterruptedException {
        Options options;
        Scenario scenario;
        try {
            options = parse(args);
            scenario = new FileScenarioLoader().load(options.scenario());
        } catch (IllegalArgumentException e) {
            out.println(e.getMessage());
            out.println(USAGE);
            return 1;
        }

        StrategyComparison comparison = new StrategyComparison(
                new WorkerSimulationFactory(ResourceStores::create), options.timeoutMillis());
        out.println("Running " + options.runs() + " runs of each strategy on "
                + scenario.name() + "...");
        List<RunResult> results = comparison.compare(
                scenario, List.of(StrategyType.values()), options.runs());

        out.print(ComparisonTable.render(scenario.name(), results));
        try {
            StatsCsv.write(options.csv(), scenario.name(), results);
            out.println("Saved " + options.csv());
        } catch (IOException e) {
            out.println("Could not save the CSV file: " + e.getMessage());
            return 1;
        }
        return 0;
    }

    public static void main(String[] args) throws InterruptedException {
        int code = run(args, System.out);
        if (code != 0) {
            System.exit(code);
        }
    }
}