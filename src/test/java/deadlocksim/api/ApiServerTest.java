package deadlocksim.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
        api = new ApiServer(0);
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

    private HttpResponse<String> call(String method, String path) throws Exception {
        String host = InetAddress.getLoopbackAddress().getHostAddress();
        if (host.contains(":")) {
            host = "[" + host + "]";
        }
        URI uri = URI.create("http://" + host + ":" + api.port() + path);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
