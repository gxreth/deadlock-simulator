package deadlocksim.detector;

import deadlocksim.allocator.Snapshot;
import java.util.Random;

/** Snapshots shared by the detector tests. */
final class States {

    private States() {
    }

    static Snapshot of(int[] available, int[][] allocation, int[][] waiting) {
        int[][] maximum = new int[allocation.length][available.length];
        for (int w = 0; w < allocation.length; w++) {
            for (int r = 0; r < available.length; r++) {
                maximum[w][r] = allocation[w][r] + waiting[w][r];
            }
        }
        return new Snapshot(available, allocation, maximum, waiting);
    }

    /** Every worker holds its own fork and waits for the next one. */
    static Snapshot philosophers(int n) {
        int[][] allocation = new int[n][n];
        int[][] waiting = new int[n][n];
        for (int w = 0; w < n; w++) {
            allocation[w][w] = 1;
            waiting[w][(w + 1) % n] = 1;
        }
        return of(new int[n], allocation, waiting);
    }

    /** P0 and P1 form a circle over R0 and R1, but P2 is running and holds a spare R0. */
    static Snapshot circleWithoutDeadlock() {
        return of(new int[] {0, 0},
                new int[][] {{0, 1}, {1, 0}, {1, 0}},
                new int[][] {{1, 0}, {0, 1}, {0, 0}});
    }

    /** The same state after one worker was stopped and gave everything back. */
    static Snapshot without(Snapshot state, int worker) {
        int[] free = state.available();
        int[][] allocation = state.allocation();
        int[][] waiting = state.waiting();
        for (int r = 0; r < free.length; r++) {
            free[r] += allocation[worker][r];
        }
        allocation[worker] = new int[free.length];
        waiting[worker] = new int[free.length];
        return of(free, allocation, waiting);
    }

    /** A small legal state: nobody holds and wants more than exists in total. */
    static Snapshot random(Random random) {
        int workers = 1 + random.nextInt(5);
        int types = 1 + random.nextInt(3);
        int[] free = new int[types];
        int[][] allocation = new int[workers][types];
        int[][] waiting = new int[workers][types];
        for (int r = 0; r < types; r++) {
            int total = 1 + random.nextInt(4);
            free[r] = total;
            for (int w = 0; w < workers; w++) {
                allocation[w][r] = random.nextInt(free[r] + 1);
                free[r] -= allocation[w][r];
            }
            for (int w = 0; w < workers; w++) {
                waiting[w][r] = random.nextInt(total - allocation[w][r] + 1);
            }
        }
        return of(free, allocation, waiting);
    }
}
