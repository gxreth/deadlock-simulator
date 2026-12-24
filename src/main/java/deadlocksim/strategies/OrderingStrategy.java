package deadlocksim.strategies;

import deadlocksim.allocator.Snapshot;

/** A worker may only ask for types numbered higher than any it already holds. */
public class OrderingStrategy extends NoneStrategy {

    @Override
    public boolean canGrant(Snapshot state, int worker, int[] request) {
        int[] held = state.allocation()[worker];
        int highest = -1;
        for (int r = 0; r < held.length; r++) {
            if (held[r] > 0) {
                highest = r;
            }
        }
        for (int r = 0; r <= highest; r++) {
            if (request[r] > 0) {
                throw new IllegalArgumentException("P" + worker + " broke the resource order");
            }
        }
        return super.canGrant(state, worker, request);
    }
}
