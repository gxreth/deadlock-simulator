package deadlocksim.strategies;

import java.util.List;

/** sequence is the order in which workers can finish; it is empty when the state is unsafe. */
public record SafetyResult(boolean safe, List<Integer> sequence) {

    public SafetyResult {
        sequence = List.copyOf(sequence);
    }
}
