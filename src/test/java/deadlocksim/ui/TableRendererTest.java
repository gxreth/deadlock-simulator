package deadlocksim.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import deadlocksim.allocator.Snapshot;
import org.junit.jupiter.api.Test;

class TableRendererTest {

    @Test
    void showsNeedsAndWhoIsWaiting() {
        String screen = TableRenderer.render(new Snapshot(new int[] {0},
                new int[][] {{1}, {0}}, new int[][] {{3}, {1}}, new int[][] {{0}, {1}}));
        assertTrue(screen.contains("P1 is waiting for 1 x R0"), screen);
        assertTrue(screen.contains("P0     2"), screen);
    }

    @Test
    void saysNobodyWhenNoOneWaits() {
        String screen = TableRenderer.render(new Snapshot(new int[] {1},
                new int[][] {{0}}, new int[][] {{1}}, new int[][] {{0}}));
        assertTrue(screen.contains("nobody"), screen);
    }
}
