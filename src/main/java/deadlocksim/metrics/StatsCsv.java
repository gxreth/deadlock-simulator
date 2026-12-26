package deadlocksim.metrics;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Saves run results as CSV, a plain table that opens in Excel. */
public final class StatsCsv {

    public static final String HEADER = "scenario,strategy,run,outcome,elapsed_ms,"
            + "throughput_per_s,avg_wait_ms,deadlocks_found,workers_stopped";

    private StatsCsv() {
    }

    /** One header line, then one line for each run. */
    public static String toCsv(String scenario, List<RunResult> results) {
        StringBuilder csv = new StringBuilder(HEADER).append('\n');
        for (RunResult r : results) {
            RunStats s = r.stats();
            csv.append(String.format(Locale.ROOT, "%s,%s,%d,%s,%d,%.3f,%.3f,%d,%d%n",
                    scenario, r.strategy(), r.run(), r.outcome(), r.elapsedMillis(),
                    s.throughput(), s.averageWaitMillis(),
                    s.deadlocksFound(), s.workersStopped()));
        }
        return csv.toString();
    }

    public static void write(Path file, String scenario, List<RunResult> results)
            throws IOException {
        Path folder = file.toAbsolutePath().getParent();
        if (folder != null) {
            Files.createDirectories(folder);
        }
        Files.writeString(file, toCsv(scenario, results), StandardCharsets.UTF_8);
    }
}