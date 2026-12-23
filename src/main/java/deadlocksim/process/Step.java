package deadlocksim.process;

/** One line of a worker's list. amounts is empty for WORK and FINISH. */
public record Step(Action action, int[] amounts) {

    public enum Action {
        REQUEST, WORK, RELEASE, FINISH
    }

    public Step {
        amounts = amounts.clone();
    }

    @Override
    public int[] amounts() {
        return amounts.clone();
    }
}
