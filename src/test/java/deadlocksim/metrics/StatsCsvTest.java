package deadlocksim.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import deadlocksim.strategies.StrategyType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StatsCsvTest {

    private static final List<RunResult> RESULTS = List.of(
            new RunResult(StrategyType.NONE, 1, RunResult.Outcome.DEADLOCKED, 6012,
                    new RunStats(0, 0.0, 0, 0)),
            new RunResult(StrategyType.DETECT, 1, RunResult.Outcome.COMPLETED, 812,
                    new RunStats(5.4321, 120.5, 1, 1)));

    @Test
    void hasAHeaderAndOneLineForEachRun() {
        String[] lines = StatsCsv.toCsv("philosophers", RESULTS).split("\n");
        assertEquals(3, lines.length);
        assertEquals(StatsCsv.HEADER, lines[0]);
        assertEquals("philosophers,NONE,1,DEADLOCKED,6012,0.000,0.000,0,0", lines[1]);
        assertEquals("philosophers,DETECT,1,COMPLETED,812,5.432,120.500,1,1", lines[2]);
    }

    @Test
    void usesTheSameLineEndingOnEveryLine() {
        assertFalse(StatsCsv.toCsv("philosophers", RESULTS).contains("\r"));
    }

    @Test
    void numbersUseADotSoExcelKeepsEachOnOneColumn() {
        String csv = StatsCsv.toCsv("philosophers", RESULTS);
        // 9 columns means 8 commas on every line, so no number was written as 5,432
        for (String line : csv.split("\n")) {
            assertEquals(8, line.chars().filter(c -> c == ',').count(), line);
        }
    }

    @Test
    void noResultsGivesOnlyTheHeader() {
        assertEquals(StatsCsv.HEADER + "\n", StatsCsv.toCsv("philosophers", List.of()));
    }

    @Test
    void writeCreatesMissingFoldersAndSavesTheFile(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("results").resolve("out.csv");
        StatsCsv.write(file, "philosophers", RESULTS);
        assertTrue(Files.exists(file));
        assertEquals(StatsCsv.toCsv("philosophers", RESULTS), Files.readString(file));
    }
}