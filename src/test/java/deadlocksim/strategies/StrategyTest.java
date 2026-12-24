package deadlocksim.strategies;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import deadlocksim.allocator.Snapshot;
import org.junit.jupiter.api.Test;

class StrategyTest {

    private final Strategy none = new NoneStrategy();
    private final Strategy ordering = new OrderingStrategy();

    /** One worker, two resource types. */
    private Snapshot state(int[] free, int[] held) {
        return new Snapshot(free, new int[][] {held}, new int[][] {{2, 2}},
                new int[][] {{0, 0}});
    }

    @Test
    void noneGrantsOnlyWhatIsFree() {
        Snapshot state = state(new int[] {1, 0}, new int[] {0, 0});
        assertTrue(none.canGrant(state, 0, new int[] {1, 0}));
        assertFalse(none.canGrant(state, 0, new int[] {0, 1}));
    }

    @Test
    void orderingAllowsAHigherNumber() {
        Snapshot state = state(new int[] {1, 1}, new int[] {1, 0});
        assertTrue(ordering.canGrant(state, 0, new int[] {0, 1}));
    }

    @Test
    void orderingRejectsALowerNumber() {
        Snapshot state = state(new int[] {1, 1}, new int[] {0, 1});
        assertThrows(IllegalArgumentException.class,
                () -> ordering.canGrant(state, 0, new int[] {1, 0}));
    }

    @Test
    void orderingRejectsMoreOfAHeldType() {
        Snapshot state = state(new int[] {1, 1}, new int[] {1, 0});
        assertThrows(IllegalArgumentException.class,
                () -> ordering.canGrant(state, 0, new int[] {1, 0}));
    }
}
