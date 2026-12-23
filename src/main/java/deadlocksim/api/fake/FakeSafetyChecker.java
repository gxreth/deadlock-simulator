package deadlocksim.api.fake;

import deadlocksim.strategies.SafetyChecker;
import deadlocksim.strategies.SafetyResult;
import java.util.stream.IntStream;

/** Stand-in until the real Banker's check is ready. Always answers safe. */
public class FakeSafetyChecker implements SafetyChecker {

    @Override
    public SafetyResult isSafe(int[][] allocation, int[][] need, int[] available) {
        return new SafetyResult(true,
                IntStream.range(0, allocation.length).boxed().toList());
    }
}
