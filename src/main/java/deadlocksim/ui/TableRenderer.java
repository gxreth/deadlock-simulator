package deadlocksim.ui;

import deadlocksim.allocator.Snapshot;
import java.util.Arrays;

/** Turns a snapshot into the text shown on screen. */
public final class TableRenderer {

    private TableRenderer() {
    }

    public static String render(Snapshot state) {
        int[][] holds = state.allocation();
        int[][] maximum = state.maximum();
        int[][] waiting = state.waiting();
        int[] free = state.available();

        int[][] needs = new int[holds.length][free.length];
        for (int w = 0; w < holds.length; w++) {
            for (int r = 0; r < free.length; r++) {
                needs[w][r] = maximum[w][r] - holds[w][r];
            }
        }

        StringBuilder out = new StringBuilder();
        table(out, "HOLDS", holds, free.length);
        table(out, "STILL NEEDS", needs, free.length);
        out.append("FREE\n");
        header(out, free.length);
        row(out, "", free);

        out.append("WAITING\n");
        boolean anyone = false;
        for (int w = 0; w < waiting.length; w++) {
            if (Arrays.stream(waiting[w]).anyMatch(amount -> amount > 0)) {
                out.append("  P").append(w).append(" is waiting for");
                for (int r = 0; r < waiting[w].length; r++) {
                    if (waiting[w][r] > 0) {
                        out.append(' ').append(waiting[w][r]).append(" x R").append(r);
                    }
                }
                out.append('\n');
                anyone = true;
            }
        }
        if (!anyone) {
            out.append("  nobody\n");
        }
        return out.toString();
    }

    private static void table(StringBuilder out, String title, int[][] rows, int columns) {
        out.append(title).append('\n');
        header(out, columns);
        for (int w = 0; w < rows.length; w++) {
            row(out, "P" + w, rows[w]);
        }
    }

    private static void header(StringBuilder out, int columns) {
        out.append("    ");
        for (int r = 0; r < columns; r++) {
            out.append(String.format("%4s", "R" + r));
        }
        out.append('\n');
    }

    private static void row(StringBuilder out, String label, int[] values) {
        out.append(String.format("%-4s", label));
        for (int value : values) {
            out.append(String.format("%4d", value));
        }
        out.append('\n');
    }
}
