package deadlocksim.detector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import deadlocksim.allocator.Snapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ReductionDetectorTest {

    private final DeadlockDetector detector = new ReductionDetector();

    @Test
    void allPhilosophersAreStuck() {
        assertEquals(List.of(0, 1, 2, 3, 4), detector.findDeadlocked(States.philosophers(5)));
    }

    @Test
    void aCircleIsNotADeadlockWhenAnotherCopyWillComeBack() {
        Snapshot state = States.circleWithoutDeadlock();
        assertFalse(CycleFinder.findCycle(state).isEmpty());
        assertEquals(List.of(), detector.findDeadlocked(state));
    }

    @Test
    void onlyTheStuckWorkersAreReported() {
        // P0 has the pen and wants the book, P1 the other way round, P2 wants the free ruler.
        Snapshot state = States.of(new int[] {0, 0, 1},
                new int[][] {{1, 0, 0}, {0, 1, 0}, {0, 0, 0}},
                new int[][] {{0, 1, 0}, {1, 0, 0}, {0, 0, 1}});
        assertEquals(List.of(0, 1), detector.findDeadlocked(state));
    }

    @Test
    void noWorkersMeansNoDeadlock() {
        assertEquals(List.of(),
                detector.findDeadlocked(States.of(new int[0], new int[0][0], new int[0][0])));
    }

    @Test
    void agreesWithASlowCheckerThatTriesEveryOrder() {
        Random random = new Random(53);
        int deadlocks = 0;
        for (int i = 0; i < 20_000; i++) {
            Snapshot state = States.random(random);
            boolean[] canFinish = new boolean[state.allocation().length];
            tryEveryOrder(state, state.available(), new boolean[canFinish.length], canFinish);
            List<Integer> expected = new ArrayList<>();
            for (int w = 0; w < canFinish.length; w++) {
                if (!canFinish[w]) {
                    expected.add(w);
                }
            }
            assertEquals(expected, detector.findDeadlocked(state), "state " + i);
            deadlocks += expected.isEmpty() ? 0 : 1;
        }
        assertTrue(deadlocks > 1_000 && deadlocks < 19_000, "both kinds must be tested");
    }

    private static void tryEveryOrder(Snapshot state, int[] free, boolean[] done,
                                      boolean[] canFinish) {
        for (int w = 0; w < done.length; w++) {
            boolean fits = !done[w];
            for (int r = 0; r < free.length; r++) {
                fits &= state.waiting()[w][r] <= free[r];
            }
            if (fits) {
                int[] after = free.clone();
                for (int r = 0; r < free.length; r++) {
                    after[r] += state.allocation()[w][r];
                }
                canFinish[w] = true;
                done[w] = true;
                tryEveryOrder(state, after, done, canFinish);
                done[w] = false;
            }
        }
    }
}
