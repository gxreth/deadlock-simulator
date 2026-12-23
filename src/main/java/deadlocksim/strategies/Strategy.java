package deadlocksim.strategies;

import deadlocksim.allocator.Snapshot;

/** The one rule every strategy follows. Must not change anything. */
public interface Strategy {

    boolean canGrant(Snapshot state, int worker, int[] request);
}
