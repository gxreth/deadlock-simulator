package deadlocksim.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import deadlocksim.api.fake.FakeScenarioLoader;
import deadlocksim.api.fake.FakeSimulationFactory;
import deadlocksim.process.Simulation;
import deadlocksim.process.SimulationFactory;
import deadlocksim.scenarios.Scenario;
import deadlocksim.scenarios.ScenarioLoader;
import deadlocksim.strategies.StrategyType;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Web API for starting runs and reading results. Listens on this machine only. */
public class ApiServer {

    private final HttpServer server;
    private final ExecutorService executor = Executors.newFixedThreadPool(4);

    private static final int MAX_BODY_BYTES = 10_000;

    private final ScenarioLoader loader;
    private final SimulationFactory factory;
    private final Map<String, Simulation> simulations = new ConcurrentHashMap<>();

    /** Port 0 picks any free port. */
    public ApiServer(int port, ScenarioLoader loader, SimulationFactory factory)
            throws IOException {
        this.loader = loader;
        this.factory = factory;
        InetSocketAddress address =
                new InetSocketAddress(InetAddress.getLoopbackAddress(), port);
        server = HttpServer.create(address, 0);
        server.createContext("/health", this::health);
        server.createContext("/simulations", this::simulations);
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

    private void simulations(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestURI().getPath().equals("/simulations")) {
            sendError(exchange, 404, "not found");
        } else if (!exchange.getRequestMethod().equals("POST")) {
            exchange.getResponseHeaders().set("Allow", "POST");
            sendError(exchange, 405, "method not allowed");
        } else {
            startSimulation(exchange);
        }
    }

    private void startSimulation(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
        if (bytes.length > MAX_BODY_BYTES) {
            sendError(exchange, 413, "request body is too large");
            return;
        }

        Scenario scenario;
        StrategyType strategy;
        try {
            JsonObject body = parseObject(new String(bytes, StandardCharsets.UTF_8));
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
        // Swap the fakes for the real loader and factory when they are ready.
        ApiServer api =
                new ApiServer(port, new FakeScenarioLoader(), new FakeSimulationFactory());
        api.start();
        System.out.println("API running on http://localhost:" + api.port());
    }
}
