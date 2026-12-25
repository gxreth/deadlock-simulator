package deadlocksim.strategies;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import deadlocksim.scenarios.BuiltInScenarioLoader;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class BankerTest {

    // Textbook example, totals A=10 B=5 C=7
    private static final int[][] MAX = {{7, 5, 3}, {3, 2, 2}, {9, 0, 2}, {2, 2, 2}, {4, 3, 3}};
    private static final int[][] ALLOC = {{0, 1, 0}, {2, 0, 0}, {3, 0, 2}, {2, 1, 1}, {0, 0, 2}};
    private static final int[] AVAIL = {3, 3, 2};

    // The same example after P1's request (1,0,2) is granted
    private static final int[][] ALLOC2 = {{0, 1, 0}, {3, 0, 2}, {3, 0, 2}, {2, 1, 1}, {0, 0, 2}};
    private static final int[] AVAIL2 = {2, 3, 0};

    @Test
    void textbookRequestIsGrantedWithTheSampleSequence() {
        assertTrue(Banker.canGrant(ALLOC, Banker.need(MAX, ALLOC), AVAIL, 1, new int[] {1, 0, 2}));
        assertEquals(new SafetyResult(true, List.of(1, 3, 4, 0, 2)),
                Banker.check(ALLOC2, Banker.need(MAX, ALLOC2), AVAIL2));
    }

    @Test
    void textbookFollowUpRequestsMustWait() {
        int[][] need = Banker.need(MAX, ALLOC2);
        // Not enough is free
        assertFalse(Banker.canGrant(ALLOC2, need, AVAIL2, 4, new int[] {3, 3, 0}));
        // Enough is free, but the state afterwards is unsafe
        assertFalse(Banker.canGrant(ALLOC2, need, AVAIL2, 0, new int[] {0, 2, 0}));
    }

    @Test
    void unsafeStateHasAnEmptySequence() {
        int[][] alloc = {{1}, {1}, {0}};
        int[][] need = {{1}, {1}, {0}};   // P2 can finish, P0 and P1 cannot
        assertFalse(Banker.isSafe(alloc, need, new int[] {0}));
        assertEquals(new SafetyResult(false, List.of()), Banker.check(alloc, need, new int[] {0}));
    }

    @Test
    void argumentsAreNeverChanged() {
        int[][] alloc = copy(ALLOC);
        int[][] need = Banker.need(MAX, ALLOC);
        int[][] needBefore = copy(need);
        int[] avail = AVAIL.clone();
        Banker.isSafe(alloc, need, avail);
        Banker.canGrant(alloc, need, avail, 1, new int[] {1, 0, 2});
        assertArrayEquals(ALLOC, alloc);
        assertArrayEquals(needBefore, need);
        assertArrayEquals(AVAIL, avail);
    }

    @Test
    void badInputIsRefused() {
        int[][] one = {{1}};
        int[] free = {1};
        assertBad(() -> Banker.isSafe(one, new int[][] {{1}, {1}}, free));
        assertBad(() -> Banker.isSafe(one, new int[][] {{1, 2}}, free));
        assertBad(() -> Banker.isSafe(one, one, new int[] {-1}));
        assertBad(() -> Banker.canGrant(one, one, free, 0, new int[] {-1}));
        assertBad(() -> Banker.canGrant(one, one, new int[] {9}, 0, new int[] {2}));   // above claim
    }

    @Test
    void veryLargeCountsDoNotOverflow() {
        int max = Integer.MAX_VALUE;
        assertTrue(Banker.isSafe(new int[][] {{max}, {max}}, new int[][] {{0}, {max}}, new int[] {1}));
    }

    /** Every state with 3 workers, 2 types and values 0..2: 3^14 = 4,782,969 states. */
    @Test
    void agreesWithSlowCheckerOnEverySmallCase() {
        int[][] alloc = new int[3][2];
        int[][] need = new int[3][2];
        int[] avail = new int[2];
        int states = 4_782_969;
        int safe = 0;
        for (int code = 0; code < states; code++) {
            int c = code;
            for (int w = 0; w < 3; w++) {
                for (int r = 0; r < 2; r++) {
                    alloc[w][r] = c % 3;
                    c /= 3;
                    need[w][r] = c % 3;
                    c /= 3;
                }
            }
            avail[0] = c % 3;
            avail[1] = c / 3;
            boolean expected = slowIsSafe(alloc, need, avail, new boolean[3], 0);
            if (expected != Banker.isSafe(alloc, need, avail)) {
                fail("Disagree on alloc=" + Arrays.deepToString(alloc) + " need="
                        + Arrays.deepToString(need) + " avail=" + Arrays.toString(avail));
            }
            safe += expected ? 1 : 0;
        }
        assertTrue(safe > 0 && safe < states);   // both answers were really tested
    }

    /** Tries every possible finishing order. Slow, but easy to trust. */
    private static boolean slowIsSafe(int[][] alloc, int[][] need, int[] free,
                                      boolean[] done, int doneCount) {
        if (doneCount == alloc.length) {
            return true;
        }
        for (int w = 0; w < alloc.length; w++) {
            if (done[w]) {
                continue;
            }
            boolean canFinish = true;
            int[] after = free.clone();
            for (int r = 0; r < free.length; r++) {
                canFinish &= need[w][r] <= free[r];
                after[r] += alloc[w][r];
            }
            if (canFinish) {
                done[w] = true;
                boolean ok = slowIsSafe(alloc, need, after, done, doneCount + 1);
                done[w] = false;
                if (ok) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    void demoUsesTheSameScenariosAsTheMainProgram() {
        BuiltInScenarioLoader loader = new BuiltInScenarioLoader();
        assertTrue(BankerCheck.report(loader.load("textbook1"))
                .contains("P1 request (1,0,2) granted; safe sequence <P1, P3, P4, P0, P2>"));
        // Everyone holding one fork is the deadlock state
        assertTrue(BankerCheck.report(loader.load("philosophers")).contains("UNSAFE"));
    }

    private static void assertBad(Executable call) {
        assertThrows(IllegalArgumentException.class, call);
    }

    private static int[][] copy(int[][] source) {
        return Arrays.stream(source).map(int[]::clone).toArray(int[][]::new);
    }
}
