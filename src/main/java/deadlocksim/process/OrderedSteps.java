package deadlocksim.process;

import java.util.ArrayList;
import java.util.List;

/**
 * Rewrites a worker's list so that it obeys the resource order: each type is asked for
 * once, lowest number first, in the largest amount the worker will ever hold.
 */
final class OrderedSteps {

    private OrderedSteps() {
    }

    static List<Step> of(List<Step> steps, int types) {
        int[] held = new int[types];
        int[] peak = new int[types];
        for (Step step : steps) {
            int[] amounts = step.amounts();
            for (int r = 0; r < amounts.length; r++) {
                held[r] += step.action() == Step.Action.REQUEST ? amounts[r] : -amounts[r];
                peak[r] = Math.max(peak[r], held[r]);
            }
        }

        List<Step> ordered = new ArrayList<>();
        for (int r = 0; r < types; r++) {
            if (peak[r] > 0) {
                int[] amounts = new int[types];
                amounts[r] = peak[r];
                ordered.add(new Step(Step.Action.REQUEST, amounts));
                ordered.add(new Step(Step.Action.WORK, new int[0]));
            }
        }
        // Keep the work; everything is returned at the end
        steps.stream().filter(s -> s.action() == Step.Action.WORK).forEach(ordered::add);
        ordered.add(new Step(Step.Action.FINISH, new int[0]));
        return ordered;
    }
}