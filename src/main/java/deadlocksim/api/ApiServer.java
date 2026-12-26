package deadlocksim.api;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import deadlocksim.allocator.ResourceStores;
import deadlocksim.allocator.Snapshot;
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

/** Web API for starting runs and reading results. Listens on this machine only. */
public class ApiServer {

    private final HttpServer server;
    private final ExecutorService executor = Executors.newFixedThreadPool(4);

    private static final int MAX_BODY_BYTES = 10_000;

    private final ScenarioLoader loader;
    private final SimulationFactory factory;
    private final SafetyChecker checker;
    private final Gson gson = new Gson();
    private final Map<String, Simulation> simulations = new ConcurrentHashMap<>();

    /** Port 0 picks any free port. */
    public ApiServer(int port, ScenarioLoader loader, SimulationFactory factory,
                     SafetyChecker checker) throws IOException {
        this.checker = checker;
        this.loader = loader;
        this.factory = factory;
        InetSocketAddress address =
                new InetSocketAddress(InetAddress.getLoopbackAddress(), port);
        server = HttpServer.create(address, 0);
        server.createContext("/health", this::health);
        server.createContext("/simulations", this::simulations);
        server.createContext("/banker/check", this::bankerCheck);
        server.setExecutor(executor);
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
        simulations.values().forEach(Simulation::stop);
        executor.shutdown();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    private void health(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestURI().getPath().equals("/health")) {
            send(exchange, 404, "{\"error\":\"not found\"}");
        } else if (!exchange.getRequestMethod().equals("GET")) {
            exchange.getResponseHeaders().set("Allow", "GET");
            send(exchange, 405, "{\"error\":\"method not allowed\"}");
        } else {
            send(exchange, 200, "{\"status\":\"ok\"}");
        }
    }

    /** Handles /simulations and /simulations/{id}/{state, stats or stop}. */
    private void simulations(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        if (path.equals("/simulations")) {
            if (allow(exchange, "POST")) {
                startSimulation(exchange);
            }
            return;
        }

        // "/simulations/{id}/state" splits into "", "simulations", id, "state"
        String[] parts = path.split("/", -1);
        if (parts.length != 4 || !parts[1].equals("simulations")
                || !List.of("state", "stats", "stop").contains(parts[3])) {
            sendError(exchange, 404, "not found");
            return;
        }
        String action = parts[3];
        if (!allow(exchange, action.equals("stop") ? "POST" : "GET")) {
            return;
        }
        Simulation simulation = simulations.get(parts[2]);
        if (simulation == null) {
            sendError(exchange, 404, "no simulation with that id");
            return;
        }

        switch (action) {
            case "state" -> send(exchange, 200, gson.toJson(state(simulation)));
            case "stats" -> send(exchange, 200, gson.toJson(simulation.stats()));
            default -> {
                simulation.stop();
                send(exchange, 200, gson.toJson(Map.of("running", simulation.isRunning())));
            }
        }
    }

    private JsonObject state(Simulation simulation) {
        Snapshot snapshot = simulation.snapshot();
        int[][] holds = snapshot.allocation();
        int[][] maximum = snapshot.maximum();
        int[][] waiting = snapshot.waiting();

        int[][] needs = new int[holds.length][];
        List<Integer> waitingWorkers = new ArrayList<>();
        for (int w = 0; w < holds.length; w++) {
            needs[w] = new int[holds[w].length];
            for (int r = 0; r < holds[w].length; r++) {
                needs[w][r] = maximum[w][r] - holds[w][r];
            }
            if (Arrays.stream(waiting[w]).anyMatch(amount -> amount > 0)) {
                waitingWorkers.add(w);
            }
        }

        JsonObject reply = new JsonObject();
        reply.addProperty("running", simulation.isRunning());
        reply.add("available", gson.toJsonTree(snapshot.available()));
        reply.add("holds", gson.toJsonTree(holds));
        reply.add("needs", gson.toJsonTree(needs));
        reply.add("waitingWorkers", gson.toJsonTree(waitingWorkers));
        return reply;
    }

    private void bankerCheck(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestURI().getPath().equals("/banker/check")) {
            sendError(exchange, 404, "not found");
            return;
        }
        if (!allow(exchange, "POST")) {
            return;
        }
        String text = readBody(exchange);
        if (text == null) {
            return;
        }

        int[][] allocation;
        int[][] need;
        int[] available;
        try {
            JsonObject body = parseObject(text);
            available = numbers(body.get("available"), "available");
            allocation = table(body.get("allocation"), "allocation", available.length);
            need = table(body.get("need"), "need", available.length);
            if (allocation.length != need.length) {
                throw new IllegalArgumentException(
                        "allocation and need must have the same number of workers");
            }
        } catch (IllegalArgumentException e) {
            sendError(exchange, 400, e.getMessage());
            return;
        }

        SafetyResult result = checker.isSafe(allocation, need, available);
        send(exchange, 200, gson.toJson(result));
    }

    /** Sends 405 and returns false if the request uses the wrong method. */
    private boolean allow(HttpExchange exchange, String method) throws IOException {
        if (exchange.getRequestMethod().equals(method)) {
            return true;
        }
        exchange.getResponseHeaders().set("Allow", method);
        sendError(exchange, 405, "method not allowed");
        return false;
    }

    /** Sends 413 and returns null if the body is too large. */
    private String readBody(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
        if (bytes.length > MAX_BODY_BYTES) {
            sendError(exchange, 413, "request body is too large");
            return null;
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private void startSimulation(HttpExchange exchange) throws IOException {
        String text = readBody(exchange);
        if (text == null) {
            return;
        }

        Scenario scenario;
        StrategyType strategy;
        try {
            JsonObject body = parseObject(text);
            strategy = parseStrategy(requireText(body, "strategy"));
            scenario = loader.load(requireText(body, "scenario"));
        } catch (IllegalArgumentException e) {
            sendError(exchange, 400, e.getMessage());
            return;
        }

        Simulation simulation = factory.create(scenario, strategy);
        simulation.start();
        String id = UUID.randomUUID().toString();
        simulations.put(id, simulation);

        JsonObject reply = new JsonObject();
        reply.addProperty("id", id);
        send(exchange, 201, reply.toString());
    }

    private static JsonObject parseObject(String text) {
        try {
            JsonElement element = JsonParser.parseString(text);
            if (element.isJsonObject()) {
                return element.getAsJsonObject();
            }
        } catch (JsonParseException e) {
            // reported below
        }
        throw new IllegalArgumentException("body must be a JSON object");
    }

    private static String requireText(JsonObject body, String field) {
        JsonElement value = body.get(field);
        if (value == null || !value.isJsonPrimitive()
                || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("\"" + field + "\" is required and must be text");
        }
        return value.getAsString();
    }

    private static int[][] table(JsonElement value, String field, int columns) {
        if (value == null || !value.isJsonArray() || value.getAsJsonArray().isEmpty()) {
            throw new IllegalArgumentException("\"" + field + "\" must be a list of rows");
        }
        JsonArray rows = value.getAsJsonArray();
        int[][] result = new int[rows.size()][];
        for (int i = 0; i < result.length; i++) {
            result[i] = numbers(rows.get(i), field);
            if (result[i].length != columns) {
                throw new IllegalArgumentException(
                        "every row of \"" + field + "\" must be as long as \"available\"");
            }
        }
        return result;
    }

    private static int[] numbers(JsonElement value, String field) {
        String message = "\"" + field + "\" must contain whole numbers, 0 or more";
        if (value == null || !value.isJsonArray() || value.getAsJsonArray().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        JsonArray array = value.getAsJsonArray();
        int[] result = new int[array.size()];
        for (int i = 0; i < result.length; i++) {
            JsonElement item = array.get(i);
            if (!item.isJsonPrimitive() || !item.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException(message);
            }
            try {
                result[i] = item.getAsBigDecimal().intValueExact();
            } catch (ArithmeticException | NumberFormatException e) {
                throw new IllegalArgumentException(message);
            }
            if (result[i] < 0) {
                throw new IllegalArgumentException(message);
            }
        }
        return result;
    }

    private static StrategyType parseStrategy(String name) {
        try {
            return StrategyType.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "unknown strategy, use none, ordering, banker or detect");
        }
    }

    private void sendError(HttpExchange exchange, int status, String message)
            throws IOException {
        JsonObject reply = new JsonObject();
        reply.addProperty("error", message);
        send(exchange, status, reply.toString());
    }

    private void send(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        // Swap the fakes for the real classes when they are ready.
        ApiServer api = new ApiServer(port, new FileScenarioLoader(),
        new WorkerSimulationFactory(ResourceStores::create), Banker::check);
        api.start();
        System.out.println("API running on http://localhost:" + api.port());
    }
}
