package deadlocksim.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import deadlocksim.api.fake.FakeSafetyChecker;
import deadlocksim.api.fake.FakeScenarioLoader;
import deadlocksim.api.fake.FakeSimulationFactory;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ApiServerTest {

    private final HttpClient client = HttpClient.newBuilder()
            .proxy(HttpClient.Builder.NO_PROXY)
            .build();
    private ApiServer api;

    @BeforeEach
    void startServer() throws IOException {
        api = new ApiServer(0, new FakeScenarioLoader(), new FakeSimulationFactory(),
                new FakeSafetyChecker());
        api.start();
    }

    @AfterEach
    void stopServer() {
        api.stop();
    }

    @Test
    void healthRepliesOk() throws Exception {
        HttpResponse<String> response = call("GET", "/health");
        assertEquals(200, response.statusCode());
        assertEquals("{\"status\":\"ok\"}", response.body());
    }

    @Test
    void wrongMethodIsRejected() throws Exception {
        assertEquals(405, call("POST", "/health").statusCode());
    }

    @Test
    void unknownAddressIsNotFound() throws Exception {
        assertEquals(404, call("GET", "/healthz").statusCode());
    }

    @Test
    void goodRequestStartsRunAndReturnsId() throws Exception {
        String body = "{\"scenario\":\"philosophers\",\"strategy\":\"none\"}";
        HttpResponse<String> first = call("POST", "/simulations", body);
        HttpResponse<String> second = call("POST", "/simulations", body);

        assertEquals(201, first.statusCode());
        assertEquals(201, second.statusCode());
        assertNotEquals(id(first), id(second));
    }

    @Test
    void wrongStrategyIsRejected() throws Exception {
        HttpResponse<String> response = call("POST", "/simulations",
                "{\"scenario\":\"philosophers\",\"strategy\":\"magic\"}");
        assertEquals(400, response.statusCode());
        assertTrue(response.body().contains("unknown strategy"));
    }

    @Test
    void unknownScenarioIsRejected() throws Exception {
        assertEquals(400, call("POST", "/simulations",
                "{\"scenario\":\"nothing\",\"strategy\":\"none\"}").statusCode());
    }

    @Test
    void badBodiesAreRejected() throws Exception {
        String[] bodies = {"", "not json", "[1,2]", "{", "{\"strategy\":\"none\"}",
            "{\"scenario\":\"philosophers\",\"strategy\":5}"};
        for (String body : bodies) {
            assertEquals(400, call("POST", "/simulations", body).statusCode(), body);
        }
    }

    @Test
    void hugeBodyIsRejected() throws Exception {
        assertEquals(413, call("POST", "/simulations", "x".repeat(10_001)).statusCode());
    }

    @Test
    void onlyPostCanStartARun() throws Exception {
        assertEquals(405, call("GET", "/simulations").statusCode());
    }

    @Test
    void stateAndStatsCanBeRead() throws Exception {
        String id = startRun();
        HttpResponse<String> state = call("GET", "/simulations/" + id + "/state");
        HttpResponse<String> stats = call("GET", "/simulations/" + id + "/stats");

        assertEquals(200, state.statusCode());
        assertTrue(state.body().contains("\"running\":true"));
        assertTrue(state.body().contains("\"waitingWorkers\":[]"));
        assertEquals(200, stats.statusCode());
        assertTrue(stats.body().contains("\"deadlocksFound\":0"));
    }

    @Test
    void stopEndsTheRun() throws Exception {
        String id = startRun();
        assertEquals(200, call("POST", "/simulations/" + id + "/stop").statusCode());
        assertTrue(call("GET", "/simulations/" + id + "/state")
                .body().contains("\"running\":false"));
    }

    @Test
    void wrongIdIsNotFound() throws Exception {
        assertEquals(404, call("GET", "/simulations/nope/state").statusCode());
        assertEquals(404, call("GET", "/simulations/nope/stats").statusCode());
        assertEquals(404, call("POST", "/simulations/nope/stop").statusCode());
    }

    @Test
    void wrongPathOrMethodOnARunIsRejected() throws Exception {
        String id = startRun();
        assertEquals(404, call("GET", "/simulations/" + id).statusCode());
        assertEquals(404, call("GET", "/simulations/" + id + "/other").statusCode());
        assertEquals(405, call("GET", "/simulations/" + id + "/stop").statusCode());
        assertEquals(405, call("POST", "/simulations/" + id + "/state").statusCode());
    }

    @Test
    void bankerCheckAcceptsGoodSizes() throws Exception {
        HttpResponse<String> response = call("POST", "/banker/check",
                "{\"allocation\":[[0,1],[2,0]],\"need\":[[1,0],[0,1]],\"available\":[1,1]}");
        assertEquals(200, response.statusCode());
        assertEquals("{\"safe\":true,\"sequence\":[0,1]}", response.body());
    }

    @Test
    void bankerCheckRejectsBadInput() throws Exception {
        String[] bodies = {
            "{}",
            "{\"allocation\":[[0]],\"need\":[[1]],\"available\":[1,1]}",
            "{\"allocation\":[[0],[0]],\"need\":[[1]],\"available\":[1]}",
            "{\"allocation\":[[-1]],\"need\":[[1]],\"available\":[1]}",
            "{\"allocation\":[[1.5]],\"need\":[[1]],\"available\":[1]}",
            "{\"allocation\":[[\"1\"]],\"need\":[[1]],\"available\":[1]}",
            "{\"allocation\":[],\"need\":[],\"available\":[1]}"
        };
        for (String body : bodies) {
            assertEquals(400, call("POST", "/banker/check", body).statusCode(), body);
        }
    }

    private String startRun() throws Exception {
        return id(call("POST", "/simulations",
                "{\"scenario\":\"philosophers\",\"strategy\":\"none\"}"));
    }

    private String id(HttpResponse<String> response) {
        return JsonParser.parseString(response.body()).getAsJsonObject().get("id").getAsString();
    }

    private HttpResponse<String> call(String method, String path) throws Exception {
        return call(method, path, "");
    }

    private HttpResponse<String> call(String method, String path, String body) throws Exception {
        String host = InetAddress.getLoopbackAddress().getHostAddress();
        if (host.contains(":")) {
            host = "[" + host + "]";
        }
        URI uri = URI.create("http://" + host + ":" + api.port() + path);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .method(method, HttpRequest.BodyPublishers.ofString(body))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
