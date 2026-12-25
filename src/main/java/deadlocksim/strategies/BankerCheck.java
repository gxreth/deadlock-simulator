package deadlocksim.strategies;

import deadlocksim.process.Step;
import deadlocksim.scenarios.BuiltInScenarioLoader;
import deadlocksim.scenarios.Scenario;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The procedural version on its own: runs the Banker's check on the same scenarios
 * as the main program, with no threads and no store.
 *
 * It gives every worker its first request with no protection, checks that state,
 * then tests each worker's second request against it.
 */
public final class BankerCheck {

    private BankerCheck() {
    }

    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("Usage: BankerCheck <philosophers|textbook1>");
            System.exit(2);
        }
        try {
            System.out.print(report(new BuiltInScenarioLoader().load(args[0])));
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }

    static String report(Scenario scenario) {
        int workers = scenario.maximum().length;
        int[] avail = scenario.totals().clone();
        int[][] alloc = new int[workers][avail.length];
        for (int w = 0; w < workers; w++) {
            List<int[]> requests = requests(scenario, w);
            if (!requests.isEmpty() && enoughFree(requests.get(0), avail)) {
                give(alloc[w], avail, requests.get(0));
            }
        }
        int[][] need = Banker.need(scenario.maximum(), alloc);

        StringBuilder out = new StringBuilder("After every first request: ");
        out.append(describe(Banker.check(alloc, need, avail))).append('\n');
        for (int w = 0; w < workers; w++) {
            List<int[]> requests = requests(scenario, w);
            if (requests.size() < 2) {
                continue;
            }
            int[] request = requests.get(1);
            out.append("P").append(w).append(" request ").append(tuple(request));
            if (Banker.canGrant(alloc, need, avail, w, request)) {
                int[][] newAlloc = Arrays.stream(alloc).map(int[]::clone).toArray(int[][]::new);
                int[] newAvail = avail.clone();
                give(newAlloc[w], newAvail, request);
                int[][] newNeed = Banker.need(scenario.maximum(), newAlloc);
                out.append(" granted; ").append(describe(Banker.check(newAlloc, newNeed, newAvail)));
            } else {
                out.append(enoughFree(request, avail)
                        ? " must wait: unsafe" : " must wait: not enough free");
            }
            out.append('\n');
        }
        return out.toString();
    }

    private static List<int[]> requests(Scenario scenario, int worker) {
        List<int[]> found = new ArrayList<>();
        for (Step step : scenario.steps().get(worker)) {
            if (step.action() == Step.Action.REQUEST) {
                found.add(step.amounts());
            }
        }
        return found;
    }

    private static boolean enoughFree(int[] request, int[] avail) {
        for (int r = 0; r < avail.length; r++) {
            if (request[r] > avail[r]) {
                return false;
            }
        }
        return true;
    }

    private static void give(int[] held, int[] avail, int[] request) {
        for (int r = 0; r < avail.length; r++) {
            avail[r] -= request[r];
            held[r] += request[r];
        }
    }

    private static String describe(SafetyResult result) {
        return result.safe()
                ? "safe sequence " + result.sequence().stream().map(w -> "P" + w)
                        .collect(Collectors.joining(", ", "<", ">"))
                : "UNSAFE";
    }

    private static String tuple(int[] values) {
        return Arrays.stream(values).mapToObj(String::valueOf)
                .collect(Collectors.joining(",", "(", ")"));
    }
}
