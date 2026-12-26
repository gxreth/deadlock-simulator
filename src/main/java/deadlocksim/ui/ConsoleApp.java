package deadlocksim.ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.util.stream.Collectors;

import deadlocksim.allocator.ResourceStores;
import deadlocksim.process.Simulation;
import deadlocksim.process.SimulationFactory;
import deadlocksim.process.WorkerSimulationFactory;
import deadlocksim.scenarios.FileScenarioLoader;
import deadlocksim.scenarios.Scenario;
import deadlocksim.scenarios.ScenarioLoader;
import deadlocksim.strategies.Banker;
import deadlocksim.strategies.SafetyChecker;
import deadlocksim.strategies.SafetyResult;
import deadlocksim.strategies.StrategyType;

/** The console program: reads commands and shows a live view of each run. */
public class ConsoleApp {

    private final ScenarioLoader loader;
    private final SimulationFactory factory;
    private final SafetyChecker checker;
    private final BufferedReader in;
    private final PrintStream out;
    private final long refreshMillis;

    public ConsoleApp(ScenarioLoader loader, SimulationFactory factory, SafetyChecker checker,
                      BufferedReader in, PrintStream out, long refreshMillis) {
        this.loader = loader;
        this.factory = factory;
        this.checker = checker;
        this.in = in;
        this.out = out;
        this.refreshMillis = refreshMillis;
    }

    public void run() throws IOException, InterruptedException {
        out.println(CommandParser.USAGE);
        out.println("Press Enter to stop a run. Type exit to quit.");
        while (true) {
            out.print("> ");
            String line = in.readLine();
            if (line == null || line.trim().equals("exit")) {
                return;
            }
            try {
                Command command = CommandParser.parse(line);
                Scenario scenario = loader.load(command.scenario());
                if (command.scenario().equals("textbook1") && command.strategy() == StrategyType.BANKER) {
                    showTextbookCheck();
                }
                watch(factory.create(scenario, command.strategy()));
            } catch (IllegalArgumentException e) {
                out.println(e.getMessage());
            }
        }
    }

    private void watch(Simulation simulation) throws IOException, InterruptedException {
        simulation.start();
        String last = "";
        while (true) {
            boolean running = simulation.isRunning();
            String screen = TableRenderer.render(simulation.snapshot());
            if (!screen.equals(last)) {
                out.println(screen);
                last = screen;
            }
            if (!running) {
                break;
            }
            if (in.ready()) {
                in.readLine();
                simulation.stop();
            }
            Thread.sleep(refreshMillis);
        }
        out.println("Run ended. Deadlocks found: " + simulation.stats().deadlocksFound());
    }

    /** The standard Banker's example, after P1 asks for (1,0,2). */
    private void showTextbookCheck() {
        int[][] allocation = {{0, 1, 0}, {3, 0, 2}, {3, 0, 2}, {2, 1, 1}, {0, 0, 2}};
        int[][] need = {{7, 4, 3}, {0, 2, 0}, {6, 0, 0}, {0, 1, 1}, {4, 3, 1}};
        int[] available = {2, 3, 0};
        SafetyResult result = checker.isSafe(allocation, need, available);
        if (result.safe()) {
            out.println("P1's request (1,0,2) is granted. Safe sequence: "
                    + result.sequence().stream().map(w -> "P" + w).collect(Collectors.joining(", ")));
        } else {
            out.println("P1's request (1,0,2) is refused: the state would be unsafe.");
        }
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        // Swap the stand-ins for the real classes when they are ready.
        new ConsoleApp(new FileScenarioLoader(),
        new WorkerSimulationFactory(ResourceStores::create), Banker::check,
        new BufferedReader(new InputStreamReader(System.in)), System.out, 500).run();
    }
}
