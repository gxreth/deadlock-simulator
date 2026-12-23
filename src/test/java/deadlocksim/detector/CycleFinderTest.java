package deadlocksim.detector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import deadlocksim.allocator.Snapshot;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class CycleFinderTest {

    @Test
    void findsThePhilosophersCircleInOrder() {
        assertEquals(List.of(0, 1, 2, 3, 4), CycleFinder.findCycle(States.philosophers(5)));
    }

    @Test
    void aStraightLineIsNotACircle() {
        Snapshot line = States.of(new int[] {0, 0},
                new int[][] {{0, 0}, {1, 0}, {0, 1}},
                new int[][] {{1, 0}, {0, 1}, {0, 0}});
        assertEquals(List.of(), CycleFinder.findCycle(line));
    }

    @Test
    void leavesOutAWorkerWhoOnlyPointsAtTheCircle() {
        Snapshot state = States.of(new int[] {0, 0},
                new int[][] {{0, 0}, {1, 0}, {0, 1}},
                new int[][] {{1, 0}, {0, 1}, {1, 0}});
        assertEquals(List.of(1, 2), CycleFinder.findCycle(state));
    }

    @Test
    void theDeadlockCircleIgnoresAFakeDeadlock() {
        Snapshot fake = States.circleWithoutDeadlock();
        assertFalse(CycleFinder.findCycle(fake).isEmpty());
        assertEquals(List.of(), CycleFinder.findDeadlockCycle(fake));
        assertEquals(List.of(0, 1, 2, 3, 4),
                CycleFinder.findDeadlockCycle(States.philosophers(5)));
    }

    @Test
    void noWorkersMeansNoCircle() {
        assertEquals(List.of(),
                CycleFinder.findCycle(States.of(new int[0], new int[0][0], new int[0][0])));
    }

    @Test
    void everyRealDeadlockContainsACircle() {
        Random random = new Random(53);
        for (int i = 0; i < 20_000; i++) {
            Snapshot state = States.random(random);
            List<Integer> cycle = CycleFinder.findCycle(state);
            List<Integer> stuck = new ReductionDetector().findDeadlocked(state);
            List<Integer> real = CycleFinder.findDeadlockCycle(state);
            assertEquals(stuck.isEmpty(), real.isEmpty(), "wrong answer in state " + i);
            assertTrue(stuck.containsAll(real), "circle has a free worker in state " + i);
            List<List<Integer>> arrows = CycleFinder.arrows(state);
            for (int k = 0; k < cycle.size(); k++) {
                int next = cycle.get((k + 1) % cycle.size());
                assertTrue(arrows.get(cycle.get(k)).contains(next), "bad circle in state " + i);
            }
        }
    }
}
