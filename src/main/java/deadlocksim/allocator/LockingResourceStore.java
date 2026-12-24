package deadlocksim.allocator;

import deadlocksim.strategies.Strategy;
import java.util.Arrays;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * The shared store of resources. One lock guards every count, so only one
 * thread changes them at a time.
 *
 * Always true: available + everything held = the starting total, for each type.
 */
public final class LockingResourceStore implements ResourceStore {

    private final ReentrantLock lock = new ReentrantLock();
    private final Condition changed = lock.newCondition();
    private final Strategy strategy;

    // Guarded by lock. Rows are workers, columns are resource types.
    private final int[] available;
    private final int[][] maximum;
    private final int[][] allocation;
    private final int[][] waiting;   // all zeros when the worker is not waiting

    /**
     * @param total    how many of each resource type exist
     * @param maximum  the most each worker will ever hold: [worker][type]
     * @param strategy decides whether a request can be given now
     */
    public LockingResourceStore(int[] total, int[][] maximum, Strategy strategy) {
        if (strategy == null) {
            throw new IllegalArgumentException("A strategy is required");
        }
        checkNotNegative(total, "Total");
        for (int w = 0; w < maximum.length; w++) {
            checkSize(maximum[w], total.length);
            checkNotNegative(maximum[w], "Maximum for P" + w);
            for (int r = 0; r < total.length; r++) {
                if (maximum[w][r] > total[r]) {
                    throw new IllegalArgumentException("P" + w + " claims " + maximum[w][r]
                            + " of R" + r + " but only " + total[r] + " exist");
                }
            }
        }
        this.strategy = strategy;
        this.available = total.clone();
        this.maximum = Arrays.stream(maximum).map(int[]::clone).toArray(int[][]::new);
        this.allocation = new int[maximum.length][total.length];
        this.waiting = new int[maximum.length][total.length];
    }

    @Override
    public void request(int worker, int[] amounts) throws InterruptedException {
        lock.lock();
        try {
            int[] wanted = amounts.clone();
            checkClaim(worker, wanted);
            // while, not if: another worker may take the resources before we wake.
            while (!canGrantNow(worker, wanted)) {
                waiting[worker] = wanted;
                changed.await();
            }
            grant(worker, wanted);
        } catch (InterruptedException e) {
            giveBackAll(worker);
            throw e;
        } finally {
            if (worker >= 0 && worker < waiting.length) {
                waiting[worker] = new int[available.length];
            }
            lock.unlock();
        }
    }

    @Override
    public void release(int worker, int[] amounts) {
        lock.lock();
        try {
            int[] returned = amounts.clone();
            checkWorker(worker);
            checkSize(returned, available.length);
            checkNotNegative(returned, "Return from P" + worker);
            for (int r = 0; r < returned.length; r++) {
                if (returned[r] > allocation[worker][r]) {
                    throw new IllegalArgumentException("P" + worker + " returned " + returned[r]
                            + " of R" + r + " but holds " + allocation[worker][r]);
                }
            }
            takeBack(worker, returned);
        } finally {
            lock.unlock();
        }
    }

    /** Safe to call twice, so workers can use it in a finally block. */
    @Override
    public void releaseAll(int worker) {
        lock.lock();
        try {
            checkWorker(worker);
            giveBackAll(worker);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Snapshot snapshot() {
        lock.lock();
        try {
            return copyOfState();
        } finally {
            lock.unlock();
        }
    }

    // ---- Everything below is called only while holding the lock. ----

    private Snapshot copyOfState() {
        return new Snapshot(available, allocation, maximum, waiting);   // Snapshot copies the arrays
    }

    private boolean canGrantNow(int worker, int[] wanted) {
        for (int r = 0; r < wanted.length; r++) {
            if (wanted[r] > available[r]) {
                return false;   // the store itself never lets a count go below zero
            }
        }
        return strategy.canGrant(copyOfState(), worker, wanted.clone());
    }

    private void grant(int worker, int[] wanted) {
        for (int r = 0; r < wanted.length; r++) {
            available[r] -= wanted[r];
            allocation[worker][r] += wanted[r];
        }
    }

    private void takeBack(int worker, int[] returned) {
        for (int r = 0; r < returned.length; r++) {
            allocation[worker][r] -= returned[r];
            available[r] += returned[r];
        }
        changed.signalAll();
    }

    private void giveBackAll(int worker) {
        takeBack(worker, allocation[worker].clone());
    }

    private void checkClaim(int worker, int[] wanted) {
        checkWorker(worker);
        checkSize(wanted, available.length);
        checkNotNegative(wanted, "Request from P" + worker);
        for (int r = 0; r < wanted.length; r++) {
            // Subtract rather than add, so a huge request cannot overflow.
            if (wanted[r] > maximum[worker][r] - allocation[worker][r]) {
                throw new IllegalArgumentException("P" + worker + " asked for " + wanted[r]
                        + " of R" + r + " while holding " + allocation[worker][r]
                        + ", above its maximum of " + maximum[worker][r]);
            }
        }
    }

    private void checkWorker(int worker) {
        if (worker < 0 || worker >= allocation.length) {
            throw new IllegalArgumentException("No such worker: P" + worker);
        }
    }

    private static void checkSize(int[] values, int expected) {
        if (values.length != expected) {
            throw new IllegalArgumentException("Expected " + expected
                    + " resource types but got " + values.length);
        }
    }

    private static void checkNotNegative(int[] values, String what) {
        for (int value : values) {
            if (value < 0) {
                throw new IllegalArgumentException(what + " has a negative count: " + value);
            }
        }
    }
}