package deadlocksim.strategies;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Banker's algorithm, written procedurally: numbers in, answer out.
 *
 * Every method is static, keeps nothing between calls and never changes its
 * arguments. Rows are workers, columns are resource types.
 */
public final class Banker {

    private Banker() {
    }

    /** True if there is some order in which every worker can finish. */
    public static boolean isSafe(int[][] alloc, int[][] need, int[] avail) {
        return finishOrder(alloc, need, avail).size() == alloc.length;
    }

    /** The same check, with the safe sequence. Matches SafetyChecker. */
    public static SafetyResult check(int[][] alloc, int[][] need, int[] avail) {
        List<Integer> order = finishOrder(alloc, need, avail);
        boolean safe = order.size() == alloc.length;
        return new SafetyResult(safe, safe ? order : List.of());
    }

    /**
     * True if the request can be given now: enough is free, and the state afterwards is safe.
     *
     * @throws IllegalArgumentException if the request goes above the worker's remaining need
     */
    public static boolean canGrant(int[][] alloc, int[][] need, int[] avail,
                                   int worker, int[] request) {
        checkSizes(alloc, need, avail);
        checkRow("request", request, avail.length);

        // Pretend to grant it, on copies.
        int[][] newAlloc = copy(alloc);
        int[][] newNeed = copy(need);
        int[] newAvail = avail.clone();
        for (int r = 0; r < request.length; r++) {
            if (request[r] > need[worker][r]) {
                throw new IllegalArgumentException("P" + worker + " asked for more of R" + r
                        + " than its maximum claim allows");
            }
            newAlloc[worker][r] += request[r];
            newNeed[worker][r] -= request[r];
            newAvail[r] -= request[r];
        }
        for (int free : newAvail) {
            if (free < 0) {
                return false;   // not enough is free
            }
        }
        return isSafe(newAlloc, newNeed, newAvail);
    }

    /** What each worker may still ask for: maximum - alloc. */
    public static int[][] need(int[][] maximum, int[][] alloc) {
        int[][] need = copy(maximum);
        for (int w = 0; w < need.length; w++) {
            for (int r = 0; r < need[w].length; r++) {
                need[w][r] -= alloc[w][r];
            }
        }
        return need;
    }

    /**
     * The workers that can finish, in order. Any worker left out could get stuck.
     *
     * The scan carries on down the list and wraps to the top. It does not go back
     * to P0 after each success, so the textbook example gives P1, P3, P4, P0, P2.
     */
    private static List<Integer> finishOrder(int[][] alloc, int[][] need, int[] avail) {
        checkSizes(alloc, need, avail);
        int n = alloc.length;
        long[] work = Arrays.stream(avail).asLongStream().toArray();   // long: cannot overflow
        boolean[] finished = new boolean[n];
        List<Integer> order = new ArrayList<>();
        int misses = 0;   // workers passed over in a row

        for (int w = 0; misses < n; w = (w + 1) % n) {
            if (!finished[w] && fits(need[w], work)) {
                for (int r = 0; r < work.length; r++) {
                    work[r] += alloc[w][r];   // w finishes and gives everything back
                }
                finished[w] = true;
                order.add(w);
                misses = 0;
            } else {
                misses++;
            }
        }
        return order;
    }

    private static boolean fits(int[] wanted, long[] free) {
        for (int r = 0; r < wanted.length; r++) {
            if (wanted[r] > free[r]) {
                return false;
            }
        }
        return true;
    }

    private static int[][] copy(int[][] source) {
        return Arrays.stream(source).map(int[]::clone).toArray(int[][]::new);
    }

    private static void checkSizes(int[][] alloc, int[][] need, int[] avail) {
        if (alloc.length != need.length) {
            throw new IllegalArgumentException("alloc and need must have the same number of workers");
        }
        checkRow("avail", avail, avail.length);
        for (int w = 0; w < alloc.length; w++) {
            checkRow("alloc for P" + w, alloc[w], avail.length);
            checkRow("need for P" + w, need[w], avail.length);
        }
    }

    private static void checkRow(String name, int[] row, int types) {
        if (row.length != types) {
            throw new IllegalArgumentException(name + " must have " + types + " numbers");
        }
        for (int value : row) {
            if (value < 0) {
                throw new IllegalArgumentException(name + " has a negative number: " + value);
            }
        }
    }
}
