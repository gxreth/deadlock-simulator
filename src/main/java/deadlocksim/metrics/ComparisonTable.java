package deadlocksim.metrics;

import deadlocksim.strategies.StrategyType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/** One table that shows how the strategies differ on the same scenario. */
public final class ComparisonTable {

    private static final String ROW = "%-9s %4s %10s %9s %12s %11s %6s %7s%n";

    private ComparisonTable() {
    }

    public static String render(String scenario, List<RunResult> results) {
        Map<StrategyType, List<RunResult>> byStrategy = new LinkedHashMap<>();
        for (RunResult r : results) {
            byStrategy.computeIfAbsent(r.strategy(), k -> new ArrayList<>()).add(r);
        }

        StringBuilder table = new StringBuilder("Scenario: " + scenario + "\n");
        table.append(String.format(Locale.ROOT, ROW, "Strategy", "Runs", "Deadlocked",
                "Avg ms", "Throughput/s", "Avg wait ms", "Found", "Stopped"));

        for (Map.Entry<StrategyType, List<RunResult>> entry : byStrategy.entrySet()) {
            List<RunResult> runs = entry.getValue();
            long deadlocked = runs.stream()
                    .filter(r -> r.outcome() == RunResult.Outcome.DEADLOCKED).count();
            int found = runs.stream().mapToInt(r -> r.stats().deadlocksFound()).sum();
            int stopped = runs.stream().mapToInt(r -> r.stats().workersStopped()).sum();

            table.append(String.format(Locale.ROOT, ROW, entry.getKey(), runs.size(),
                    deadlocked + "/" + runs.size(),
                    String.format(Locale.ROOT, "%.0f", mean(runs, r -> r.elapsedMillis())),
                    String.format(Locale.ROOT, "%.2f", mean(runs, r -> r.stats().throughput())),
                    String.format(Locale.ROOT, "%.1f", mean(runs, r -> r.stats().averageWaitMillis())),
                    found, stopped));
        }
        table.append("Avg ms, Throughput/s and Avg wait ms are means over the runs. "
                + "Found and Stopped are totals.\n");
        return table.toString();
    }

    private static double mean(List<RunResult> runs, ToDoubleFunction<RunResult> value) {
        return runs.stream().mapToDouble(value).average().orElse(0);
    }
}