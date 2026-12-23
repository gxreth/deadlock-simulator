package deadlocksim.detector;

import deadlocksim.allocator.Snapshot;
import java.util.List;

public interface DeadlockDetector {

    /** Returns the stuck workers, or an empty list if there is no deadlock. */
    List<Integer> findDeadlocked(Snapshot state);
}
