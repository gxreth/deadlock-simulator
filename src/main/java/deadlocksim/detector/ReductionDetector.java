package deadlocksim.detector;

import deadlocksim.allocator.Snapshot;
import java.util.ArrayList;
import java.util.List;

/**
 * Finds the stuck workers, and is correct even when a resource has several copies.
 *
 * <p>It pretends to finish every worker whose current request fits in what is free, and
 * takes back what that worker holds. It repeats until nobody else can finish. Whoever is
 * left over is stuck. A worker that is not waiting is assumed to finish.
 *
 * <p>The result can include a worker that holds nothing and is only queued behind the
 * deadlock. It keeps no state, so it is safe to share between threads.
 */
public class ReductionDetector implements DeadlockDetector {

    @Override
    public List<Integer> findDeadlocked(Snapshot state) {
        int[] free = state.available();
        int[][] allocation = state.allocation();
        int[][] waiting = state.waiting();
        boolean[] finished = new boolean[allocation.length];

        boolean progress = true;
        while (progress) {
            progress = false;
            for (int w = 0; w < finished.length; w++) {
                if (!finished[w] && fits(waiting[w], free)) {
                    giveBack(allocation[w], free);
                    finished[w] = true;
                    progress = true;
                }
            }
        }

        List<Integer> stuck = new ArrayList<>();
        for (int w = 0; w < finished.length; w++) {
            if (!finished[w]) {
                stuck.add(w);
            }
        }
        return List.copyOf(stuck);
    }

    private static boolean fits(int[] request, int[] free) {
        for (int r = 0; r < free.length; r++) {
            if (request[r] > free[r]) {
                return false;
            }
        }
        return true;
    }

    private static void giveBack(int[] held, int[] free) {
        for (int r = 0; r < free.length; r++) {
            free[r] += held[r];
        }
    }
}
