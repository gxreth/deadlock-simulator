package deadlocksim.ui;

import deadlocksim.strategies.StrategyType;
import java.util.Locale;

/** Turns a typed line into a Command. Bad input gives an IllegalArgumentException. */
public final class CommandParser {

    public static final String USAGE =
            "Usage: run <philosophers|textbook1|file> [--n 5] --strategy <none|ordering|banker|detect>";

    private CommandParser() {
    }

    public static Command parse(String line) {
        String[] words = line.trim().split("\\s+");
        if (words.length < 2 || !words[0].equals("run") || words[1].startsWith("--")) {
            throw new IllegalArgumentException(USAGE);
        }
        String scenario = words[1];
        StrategyType strategy = null;
        for (int i = 2; i < words.length; i += 2) {
            if (i + 1 >= words.length) {
                throw new IllegalArgumentException("Missing value after " + words[i] + ". " + USAGE);
            }
            String value = words[i + 1];
            switch (words[i]) {
                case "--strategy" -> strategy = strategy(value);
                case "--n" -> {
                    // The scenario loader only takes a name, so only 5 works for now.
                    if (!scenario.equals("philosophers") || !value.equals("5")) {
                        throw new IllegalArgumentException("Only philosophers --n 5 is supported");
                    }
                }
                default -> throw new IllegalArgumentException("Unknown option " + words[i] + ". " + USAGE);
            }
        }
        if (strategy == null) {
            throw new IllegalArgumentException("--strategy is required. " + USAGE);
        }
        return new Command(scenario, strategy);
    }

    private static StrategyType strategy(String name) {
        try {
            return StrategyType.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown strategy: use none, ordering, banker or detect");
        }
    }
}
