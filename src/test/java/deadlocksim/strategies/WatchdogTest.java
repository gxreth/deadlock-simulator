package deadlocksim.strategies;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import deadlocksim.allocator.Snapshot;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class WatchdogTest {

    /** Two workers, each holding one resource and waiting for the other's. */
    private final Snapshot stuck = new Snapshot(new int[] {0, 0},
            new int[][] {{1, 0}, {0, 1}}, new int[][] {{1, 1}, {1, 1}},
            new int[][] {{0, 1}, {1, 0}});

    @Test
    void reportsTheCircle() throws InterruptedException {
        List<String> reports = new ArrayList<>();
        Thread thread = new Thread(new Watchdog(() -> stuck, w -> false, 200, reports::add));
        thread.start();
        thread.join(3000);
        assertEquals(1, reports.size());
        assertTrue(reports.get(0).endsWith("P0 -> P1 -> P0"), reports.get(0));
    }

    @Test
    void staysQuietWhileSomeoneCanMove() throws InterruptedException {
        Snapshot moving = new Snapshot(new int[] {0, 0},
                new int[][] {{1, 0}, {0, 1}}, new int[][] {{1, 1}, {1, 1}},
                new int[][] {{0, 1}, {0, 0}});
        List<String> reports = new ArrayList<>();
        Thread thread = new Thread(new Watchdog(() -> moving, w -> false, 200, reports::add));
        thread.start();
        Thread.sleep(600);
        thread.interrupt();
        thread.join(3000);
        assertTrue(reports.isEmpty());
    }

    @Test
    void formatsLikeTheSample() {
        assertEquals("DEADLOCK after 3.2 s: P0 -> P1 -> P0",
                Watchdog.message(3200, List.of(0, 1)));
    }
}
