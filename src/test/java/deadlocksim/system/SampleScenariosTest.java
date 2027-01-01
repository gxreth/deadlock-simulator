package deadlocksim.system;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import deadlocksim.allocator.ResourceStores;
import deadlocksim.api.ApiServer;
import deadlocksim.process.Simulation;
import deadlocksim.process.WorkerSimulationFactory;
import deadlocksim.scenarios.FileScenarioLoader;
import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.Banker;
import deadlocksim.strategies.StrategyType;
import deadlocksim.ui.ConsoleApp;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Both sample scenarios from start to finish, with the real parts joined together. */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class SampleScenariosTest {

    private static final WorkerSimulationFactory FACTORY =
            new WorkerSimulationFactory(ResourceStores::create);

    // ---- typed into the console, like a user ----

    @Test
    void philosophersWithNoneReportsTheCircle() throws Exception {
        try (Console console = new Console()) {
            console.type("run philosophers --n 5 --strategy none");
            console.waitFor("DEADLOCK after \\d+\\.\\d s: P0 -> P1 -> P2 -> P3 -> P4 -> P0");
            console.type("");   // Enter stops the run
            console.waitFor("Run ended");
        }
    }

    @Test
    void textbookWithBankerPrintsTheSafeSequence() throws Exception {
        try (Console console = new Console()) {
            console.type("run textbook1 --strategy banker");
            console.waitFor("P1's request \\(1,0,2\\) is granted\\. "
                    + "Safe sequence: P1, P3, P4, P0, P2");
            console.waitFor("Run ended\\. Deadlocks found: 0");
            assertFalse(console.text().contains("DEADLOCK"), console.text());
        }
    }

    @Test
    void badCommandsGiveAMessageAndTheConsoleCarriesOn() throws Exception {
        try (Console console = new Console()) {
            console.type("run philosophers --strategy magic");
            console.waitFor("Unknown strategy");
            console.type("run missing.txt --strategy none");
            console.waitFor("cannot read scenario file: missing\\.txt");
            console.type("run textbook1 --strategy banker");
            console.waitFor("Run ended");
        }
    }

    // ---- every strategy that should finish ----

    @Test
    void bothScenariosFinishWithEveryProtection() throws Exception {
        for (String name : new String[] {"philosophers", "textbook1"}) {
            for (StrategyType strategy : new StrategyType[] {
                StrategyType.ORDERING, StrategyType.BANKER, StrategyType.DETECT}) {
                String label = name + " with " + strategy;
                Scenario scenario = new FileScenarioLoader().load(name);
                Simulation simulation = FACTORY.create(scenario, strategy);
                simulation.start();
                while (simulation.isRunning()) {
                    Thread.sleep(20);   // the class time limit ends a stuck run
                }
                boolean recovers = name.equals("philosophers") && strategy == StrategyType.DETECT;
                assertEquals(recovers ? 1 : 0, simulation.stats().deadlocksFound(), label);
                assertEquals(recovers ? 1 : 0, simulation.stats().workersStopped(), label);
                assertArrayEquals(scenario.totals(), simulation.snapshot().available(), label);
            }
        }
    }

    // ---- over the web API ----

    @Test
    void philosophersWithNoneOverTheApi() throws Exception {
        ApiServer api = new ApiServer(0, new FileScenarioLoader(), FACTORY, Banker::check);
        api.start();
        try {
            JsonObject started = call(api, "POST", "/simulations",
                    "{\"scenario\":\"philosophers\",\"strategy\":\"none\"}");
            String path = "/simulations/" + started.get("id").getAsString();

            JsonObject state = call(api, "GET", path + "/state", "");
            while (state.getAsJsonArray("waitingWorkers").size() < 5) {
                Thread.sleep(50);
                state = call(api, "GET", path + "/state", "");
            }
            assertEquals("[0,0,0,0,0]", state.get("available").toString());
            assertTrue(state.get("running").getAsBoolean());

            assertFalse(call(api, "POST", path + "/stop", "").get("running").getAsBoolean());
            state = call(api, "GET", path + "/state", "");
            assertEquals("[1,1,1,1,1]", state.get("available").toString());
        } finally {
            api.stop();
        }
    }

    private static JsonObject call(ApiServer api, String method, String path, String body)
            throws Exception {
        URI uri = new URI("http", null, InetAddress.getLoopbackAddress().getHostAddress(),
                api.port(), path, null, null);
        HttpResponse<String> response = HttpClient.newBuilder()
                .proxy(HttpClient.Builder.NO_PROXY).build()
                .send(HttpRequest.newBuilder(uri)
                        .method(method, HttpRequest.BodyPublishers.ofString(body)).build(),
                        HttpResponse.BodyHandlers.ofString());
        assertEquals(2, response.statusCode() / 100, response.body());
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    /** The real console program on its own thread, with typed input and captured output. */
    private static class Console implements AutoCloseable {

        private final PrintStream original = System.out;
        private final ByteArrayOutputStream printed = new ByteArrayOutputStream();
        private final PipedOutputStream keyboard = new PipedOutputStream();
        private final Thread thread;

        Console() throws Exception {
            PrintStream out = new PrintStream(printed, true, StandardCharsets.UTF_8);
            System.setOut(out);   // the watchdog prints here
            BufferedReader in = new BufferedReader(new InputStreamReader(
                    new PipedInputStream(keyboard), StandardCharsets.UTF_8));
            ConsoleApp app = new ConsoleApp(new FileScenarioLoader(), FACTORY, Banker::check,
                    in, out, 50);
            thread = new Thread(() -> {
                try {
                    app.run();
                } catch (Exception e) {
                    e.printStackTrace(out);
                }
            }, "console");
            thread.setDaemon(true);
            thread.start();
        }

        void type(String line) throws Exception {
            keyboard.write((line + "\n").getBytes(StandardCharsets.UTF_8));
            keyboard.flush();
        }

        String text() {
            return printed.toString(StandardCharsets.UTF_8);
        }

        void waitFor(String regex) throws InterruptedException {
            Pattern pattern = Pattern.compile(regex);
            long deadline = System.nanoTime() + 15_000_000_000L;
            while (!pattern.matcher(text()).find()) {
                assertTrue(System.nanoTime() < deadline, "never saw: " + regex + "\n" + text());
                Thread.sleep(20);
            }
        }

        @Override
        public void close() throws Exception {
            try {
                type("exit");
                thread.join(5000);
            } finally {
                System.setOut(original);
            }
            assertFalse(thread.isAlive(), "the console did not exit");
        }
    }
}
