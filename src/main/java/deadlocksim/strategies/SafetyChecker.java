package deadlocksim.strategies;

/** Banker's safety check. Only reads its arguments and changes nothing outside itself. */
public interface SafetyChecker {

    SafetyResult isSafe(int[][] allocation, int[][] need, int[] available);
}
