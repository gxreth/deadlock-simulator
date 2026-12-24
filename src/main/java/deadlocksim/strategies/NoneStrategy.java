package deadlocksim.strategies;

import deadlocksim.allocator.Snapshot;

/** Grants whenever enough is free. Deadlock can happen. */
public class NoneStrategy implements Strategy {

    @Override
    public boolean canGrant(Snapshot state, int worker, int[] request) {
        int[] free = state.available();
        for (int r = 0; r < free.length; r++) {
            if (request[r] > free[r]) {
                return false;
            }
        }
        return true;
    }
}
