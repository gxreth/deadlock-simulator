package deadlocksim.allocator;

/** The shared store of resources. Implementations must be thread safe. */
public interface ResourceStore {

    /**
     * Blocks until the request is granted.
     *
     * @throws IllegalArgumentException if the request goes above the worker's maximum claim
     * @throws InterruptedException if the worker is stopped while waiting; the store
     *         takes back everything the worker holds
     */
    void request(int worker, int[] amounts) throws InterruptedException;

    /** Returns resources and wakes waiting workers. */
    void release(int worker, int[] amounts);

    /** Returns everything the worker holds. */
    void releaseAll(int worker);

    Snapshot snapshot();
}
