package deadlocksim.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import deadlocksim.strategies.StrategyType;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class ComparisonTableTest {

    private static RunResult result(StrategyType strategy, int run, RunResult.Outcome outcome,
                                    long millis, RunStats stats) {
        return new RunResult(strategy, run, outcome, millis, stats);
    }

    private static final List<RunResult> RESULTS = List.of(
            result(StrategyType.NONE, 1, RunResult.Outcome.DEADLOCKED, 6000, new RunStats(0, 1, 0, 0)),
            result(StrategyType.NONE, 2, RunResult.Outcome.DEADLOCKED, 6000, new RunStats(0, 1, 0, 0)),
            result(StrategyType.ORDERING, 1, RunResult.Outcome.COMPLETED, 400, new RunStats(10, 30, 0, 0)),
            result(StrategyType.ORDERING, 2, RunResult.Outcome.COMPLETED, 500, new RunStats(12, 40, 0, 0)),
            result(StrategyType.DETECT, 1, RunResult.Outcome.COMPLETED, 900, new RunStats(4, 300, 1, 1)),
            result(StrategyType.DETECT, 2, RunResult.Outcome.COMPLETED, 900, new RunStats(4, 300, 2, 3)));

    /** The words on the row that starts with the given strategy name. */
    private static List<String> row(String table, String strategy) {
        return Arrays.stream(table.split("\n"))
                .filter(line -> line.startsWith(strategy))
                .map(line -> Arrays.asList(line.trim().split("\\s+")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no row for " + strategy + " in\n" + table));
    }

    @Test
    void showsOneRowForEachStrategyInTheOrderGiven() {
        String table = ComparisonTable.render("philosophers", RESULTS);
        assertTrue(table.startsWith("Scenario: philosophers"));
        int none = table.indexOf("\nNONE");
        int ordering = table.indexOf("\nORDERING");
        int detect = table.indexOf("\nDETECT");
        assertTrue(none > 0 && none < ordering && ordering < detect, table);
    }

    @Test
    void countsDeadlockedRunsForEachStrategy() {
        String table = ComparisonTable.render("philosophers", RESULTS);
        assertEquals("2/2", row(table, "NONE").get(2));
        assertEquals("0/2", row(table, "ORDERING").get(2));
        assertEquals("0/2", row(table, "DETECT").get(2));
    }

    @Test
    void averagesTheNumbersOverTheRuns() {
        List<String> ordering = row(ComparisonTable.render("philosophers", RESULTS), "ORDERING");
        assertEquals("450", ordering.get(3));    // mean of 400 and 500 ms
        assertEquals("11.00", ordering.get(4));  // mean of 10 and 12 workers per second
        assertEquals("35.0", ordering.get(5));   // mean of 30 and 40 ms waiting
    }

    @Test
    void addsUpDeadlocksFoundAndWorkersStopped() {
        List<String> detect = row(ComparisonTable.render("philosophers", RESULTS), "DETECT");
        assertEquals("3", detect.get(6));  // 1 + 2 deadlocks found
        assertEquals("4", detect.get(7));  // 1 + 3 workers stopped
    }

    @Test
    void noResultsStillGivesTheHeaders() {
        String table = ComparisonTable.render("philosophers", List.of());
        assertTrue(table.contains("Strategy"));
        assertTrue(table.contains("Deadlocked"));
    }
}