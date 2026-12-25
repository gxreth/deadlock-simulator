package deadlocksim.strategies;

import deadlocksim.allocator.Snapshot;

/**
 * Grants a request only if every worker could still finish afterwards.
 * The store calls this while holding its lock, so the counts cannot change
 * between the check and the grant.
 */
public class BankerStrategy implements Strategy {

    @Override
    public boolean canGrant(Snapshot state, int worker, int[] request) {
        int[][] alloc = state.allocation();
        int[][] need = Banker.need(state.maximum(), alloc);
        return Banker.canGrant(alloc, need, state.available(), worker, request);
    }
}
