package deadlocksim.allocator;

import java.util.Arrays;

/**
 * A frozen copy of the store. Rows are workers, columns are resource types.
 * waiting[w] holds what worker w is currently waiting for (all zeros if it is not waiting).
 */
public record Snapshot(int[] available, int[][] allocation, int[][] maximum, int[][] waiting) {

    public Snapshot {
        available = available.clone();
        allocation = copy(allocation);
        maximum = copy(maximum);
        waiting = copy(waiting);
    }

    @Override
    public int[] available() {
        return available.clone();
    }

    @Override
    public int[][] allocation() {
        return copy(allocation);
    }

    @Override
    public int[][] maximum() {
        return copy(maximum);
    }

    @Override
    public int[][] waiting() {
        return copy(waiting);
    }

    private static int[][] copy(int[][] source) {
        return Arrays.stream(source).map(int[]::clone).toArray(int[][]::new);
    }
}
