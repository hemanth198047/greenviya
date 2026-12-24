package com.greenviya.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Rules that must hold over HTTP. Needs an empty or disposable PostgreSQL database in TEST_DB_URL. */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=${TEST_DB_URL}", "app.security.jwt-secret=integration-test-secret-not-for-real-use-0123",
        "app.security.auth-requests-per-minute=1000", "app.storage-dir=target/test-uploads"})
class ApiIT {
    @LocalServerPort int port;
    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    private record Reply(int status, JsonNode body) {}

    private Reply call(String token, String method, String path, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                .header("Content-Type", "application/json").header("X-Client", "mobile")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) request.header("Authorization", "Bearer " + token);
        var response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body().isBlank() ? null : json.readTree(response.body()));
    }

    private String register() throws Exception {
        var reply = call(null, "POST", "/auth/register", "{\"email\":\"" + UUID.randomUUID() + "@example.com\","
                + "\"password\":\"green-leaf-monsoon-42\",\"displayName\":\"T\",\"adultConfirmed\":true}");
        assertEquals(200, reply.status());
        return reply.body().get("accessToken").asString();
    }

    @Test
    void gardensAreInvisibleToOtherPeople() throws Exception {
        String owner = register(), other = register();
        var garden = call(owner, "POST", "/gardens", "{\"name\":\"G\",\"gardenType\":\"BALCONY\",\"sunlight\":\"FULL\"}");
        String path = "/gardens/" + garden.body().get("id").asString();
        assertEquals(200, call(owner, "GET", path, null).status());
        assertEquals(404, call(other, "GET", path, null).status());
        assertEquals(401, call(null, "GET", path, null).status());
    }

    @Test
    void replayedOfflineRecordsAreStoredOnce() throws Exception {
        String me = register();
        String entry = "{\"entryDate\":\"2026-01-01\",\"title\":\"once\",\"body\":\"b\",\"clientRef\":\"r1\"}";
        call(me, "POST", "/journal", entry);
        call(me, "POST", "/journal", entry);
        assertEquals(1, call(me, "GET", "/journal", null).body().size());
    }

    @Test
    void adultConfirmationIsRequired() throws Exception {
        var reply = call(null, "POST", "/auth/register",
                "{\"email\":\"child@example.com\",\"password\":\"green-leaf-monsoon-42\",\"displayName\":\"C\"}");
        assertEquals(400, reply.status());
    }
}
