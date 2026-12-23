package deadlocksim.detector;

import deadlocksim.allocator.Snapshot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Finds a circle of workers who are waiting for each other.
 *
 * <p>There is an arrow from worker A to worker B when A is waiting for a resource that has
 * run short and B holds some of it. The arrows are searched depth first.
 *
 * <p>When a resource has several copies, a circle alone does not prove a deadlock. Use
 * {@link #findDeadlockCycle} to get only circles that are real deadlocks.
 */
public final class CycleFinder {

    private enum Mark {
        NEW, ON_PATH, DONE
    }

    private CycleFinder() {
    }

    /**
     * Returns the workers in one circle, in order, or an empty list if there is none.
     * [0, 1, 2] means P0 waits for P1, P1 waits for P2 and P2 waits for P0.
     */
    public static List<Integer> findCycle(Snapshot state) {
        return findCycle(arrows(state));
    }

    /** Like findCycle, but only returns a circle if its workers are really stuck forever. */
    public static List<Integer> findDeadlockCycle(Snapshot state) {
        return findCycle(arrowsBetween(new ReductionDetector().findDeadlocked(state), state));
    }

    /** Returns the stuck workers who are in a circle, leaving out those only queued behind one. */
    static List<Integer> inACircle(List<Integer> stuck, Snapshot state) {
        List<List<Integer>> arrows = arrowsBetween(stuck, state);
        List<Integer> result = new ArrayList<>();
        for (int worker : stuck) {
            if (canReachItself(worker, arrows)) {
                result.add(worker);
            }
        }
        return result;
    }

    private static boolean canReachItself(int start, List<List<Integer>> arrows) {
        boolean[] seen = new boolean[arrows.size()];
        List<Integer> toVisit = new ArrayList<>(arrows.get(start));
        while (!toVisit.isEmpty()) {
            int worker = toVisit.remove(toVisit.size() - 1);
            if (worker == start) {
                return true;
            }
            if (!seen[worker]) {
                seen[worker] = true;
                toVisit.addAll(arrows.get(worker));
            }
        }
        return false;
    }

    private static List<Integer> findCycle(List<List<Integer>> arrows) {
        Mark[] marks = new Mark[arrows.size()];
        Arrays.fill(marks, Mark.NEW);
        for (int worker = 0; worker < marks.length; worker++) {
            if (marks[worker] == Mark.NEW) {
                List<Integer> cycle = search(worker, arrows, marks, new ArrayList<>());
                if (!cycle.isEmpty()) {
                    return cycle;
                }
            }
        }
        return List.of();
    }

    /** arrows(state).get(a) lists every worker that worker a is waiting for. */
    static List<List<Integer>> arrows(Snapshot state) {
        int[] available = state.available();
        int[][] allocation = state.allocation();
        int[][] waiting = state.waiting();
        List<List<Integer>> arrows = new ArrayList<>();
        for (int a = 0; a < waiting.length; a++) {
            List<Integer> targets = new ArrayList<>();
            for (int b = 0; b < allocation.length; b++) {
                if (a != b && waitsFor(waiting[a], allocation[b], available)) {
                    targets.add(b);
                }
            }
            arrows.add(targets);
        }
        return arrows;
    }

    /** The same arrows, keeping only those that start and end at one of the given workers. */
    private static List<List<Integer>> arrowsBetween(List<Integer> workers, Snapshot state) {
        List<List<Integer>> arrows = arrows(state);
        for (int a = 0; a < arrows.size(); a++) {
            if (workers.contains(a)) {
                arrows.get(a).retainAll(workers);
            } else {
                arrows.get(a).clear();
            }
        }
        return arrows;
    }

    private static boolean waitsFor(int[] wanted, int[] held, int[] available) {
        for (int r = 0; r < available.length; r++) {
            if (wanted[r] > available[r] && held[r] > 0) {
                return true;
            }
        }
        return false;
    }

    private static List<Integer> search(int worker, List<List<Integer>> arrows, Mark[] marks,
                                        List<Integer> path) {
        marks[worker] = Mark.ON_PATH;
        path.add(worker);
        for (int next : arrows.get(worker)) {
            if (marks[next] == Mark.ON_PATH) {
                // We came back to a worker on the current path, so the circle starts there.
                return List.copyOf(path.subList(path.indexOf(next), path.size()));
            }
            if (marks[next] == Mark.NEW) {
                List<Integer> cycle = search(next, arrows, marks, path);
                if (!cycle.isEmpty()) {
                    return cycle;
                }
            }
        }
        marks[worker] = Mark.DONE;
        path.remove(path.size() - 1);
        return List.of();
    }
}
