package deadlocksim.process;

import deadlocksim.allocator.ResourceStore;
import java.util.List;

/** One simulated process: follows its list of steps on its own thread. */
public class Worker implements Runnable {

    public enum State { READY, RUNNING, WAITING, FINISHED, STOPPED, FAILED }

    private final int id;
    private final List<Step> steps;
    private final ResourceStore store;
    private final long workMillis;

    // volatile: written by this worker's thread, read by other threads
    private volatile State state = State.READY;
    private volatile long waitedNanos;
    private volatile int requestsGranted;

    public Worker(int id, List<Step> steps, ResourceStore store, long workMillis) {
        this.id = id;
        this.steps = List.copyOf(steps);
        this.store = store;
        this.workMillis = workMillis;
    }

    @Override
    public void run() {
        state = State.RUNNING;
        try {
            for (Step step : steps) {
                // Notice a stop request even between blocking calls
                if (Thread.currentThread().isInterrupted()) {
                    throw new InterruptedException();
                }
                switch (step.action()) {
                    case REQUEST -> request(step.amounts());
                    case WORK -> Thread.sleep(workMillis);
                    case RELEASE -> store.release(id, step.amounts());
                    case FINISH -> {
                        finish();
                        return;
                    }
                }
            }
            finish();
        } catch (InterruptedException e) {
            // Stopped by the user or by deadlock recovery: give everything back
            store.releaseAll(id);
            state = State.STOPPED;
        } catch (IllegalArgumentException e) {
            // A bad request, such as one above the maximum claim
            store.releaseAll(id);
            state = State.FAILED;
            System.err.println("Worker P" + id + " rejected: " + e.getMessage());
        }
    }

    private void request(int[] amounts) throws InterruptedException {
        state = State.WAITING;
        long start = System.nanoTime();
        try {
            store.request(id, amounts);
            requestsGranted++;
        } finally {
            waitedNanos += System.nanoTime() - start;
        }
        state = State.RUNNING;
    }

    private void finish() {
        store.releaseAll(id);
        state = State.FINISHED;
    }

    public int id() {
        return id;
    }

    public State state() {
        return state;
    }

    public long waitedNanos() {
        return waitedNanos;
    }

    public int requestsGranted() {
        return requestsGranted;
    }
}