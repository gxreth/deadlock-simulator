package deadlocksim.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CompareAppTest {

    private static final String TWO_PRINTERS = String.join("\n",
            "resources 1 1",
            "process 1 max 1 1", "request 1 0", "work", "request 0 1", "work",
            "process 2 max 1 1", "request 0 1", "work", "request 1 0", "work");

    /** What the app printed, and the exit code it returned. */
    private record Outcome(int code, String text) {
    }

    private static Outcome run(String... args) throws InterruptedException {
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        int code = CompareApp.run(args, new PrintStream(printed, true, StandardCharsets.UTF_8));
        return new Outcome(code, printed.toString(StandardCharsets.UTF_8));
    }

    @Test
    void usesDefaultsWhenOnlyTheScenarioIsGiven() {
        CompareApp.Options options = CompareApp.parse(new String[] {"philosophers"});
        assertEquals("philosophers", options.scenario());
        assertEquals(5, options.runs());
        assertEquals(6000, options.timeoutMillis());
        assertEquals(Path.of("results", "philosophers.csv"), options.csv());
    }

    @Test
    void readsEveryOption() {
        CompareApp.Options options = CompareApp.parse(new String[] {
                "textbook1", "--runs", "7", "--timeout", "2000", "--csv", "out.csv"});
        assertEquals(7, options.runs());
        assertEquals(2000, options.timeoutMillis());
        assertEquals(Path.of("out.csv"), options.csv());
    }

    @Test
    void aScenarioFileGivesTheCsvItsOwnName() {
        CompareApp.Options options = CompareApp.parse(new String[] {"scenarios/two-printers.txt"});
        assertEquals(Path.of("results", "two-printers.csv"), options.csv());
    }

    @Test
    void badInputGivesAClearMessageAndTheUsage() throws InterruptedException {
        String[][] bad = {
                {}, {"--runs", "3"}, {"philosophers", "--runs", "abc"},
                {"philosophers", "--runs", "0"}, {"philosophers", "--runs"},
                {"philosophers", "--speed", "3"}, {"nosuchscenario"}};
        String[] expected = {
                "give a scenario", "must come first", "whole number", "at least 1",
                "missing value", "unknown option", "cannot read scenario file"};
        for (int i = 0; i < bad.length; i++) {
            Outcome outcome = run(bad[i]);
            assertEquals(1, outcome.code(), outcome.text());
            assertTrue(outcome.text().contains(expected[i]), outcome.text());
            assertTrue(outcome.text().contains("usage:"), outcome.text());
        }
    }

    @Test
    void runsEveryStrategyPrintsTheTableAndSavesTheCsv(@TempDir Path folder)
            throws IOException, InterruptedException {
        Path scenario = folder.resolve("two-printers.txt");
        Files.writeString(scenario, TWO_PRINTERS);
        Path csv = folder.resolve("out.csv");

        Outcome outcome = run(scenario.toString(), "--runs", "1", "--timeout", "2000",
                "--csv", csv.toString());

        assertEquals(0, outcome.code(), outcome.text());
        assertTrue(outcome.text().contains("Strategy"), outcome.text());
        assertTrue(outcome.text().contains("Saved"), outcome.text());
        // a header, then 1 run of each of the 4 strategies
        assertEquals(5, Files.readAllLines(csv).size());
    }
}