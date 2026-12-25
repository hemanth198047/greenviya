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
    void grasslandCannotBePlantedWithoutAnIndependentExpert() throws Exception {
        String lead = register();
        String project = call(lead, "POST", "/projects", "{\"name\":\"P\",\"goal\":\"g\",\"category\":\"TREE_PLANTING\",\"visibility\":\"PUBLIC\"}")
                .body().get("id").asString();
        String base = "/projects/" + project;
        var site = call(lead, "POST", base + "/sites", "{\"name\":\"S\",\"boundary\":[[12.0,77.0],[12.0,77.0005],[12.0005,77.0005]]}");
        String siteId = site.body().get("id").asString();
        String trees = "{\"siteId\":\"" + siteId + "\",\"speciesName\":\"Neem\",\"tagPrefix\":\"N\",\"count\":1,\"plantedOn\":\"2026-01-01\"}";
        assertEquals(400, call(lead, "POST", base + "/trees", trees).status(), "not assessed");
        String assessment = base + "/sites/" + siteId + "/assessment";
        assertEquals(204, call(lead, "PUT", assessment, "{\"ecosystem\":\"GRASSLAND\",\"permission\":\"OWNED\"}").status());
        assertEquals(400, call(lead, "POST", base + "/trees", trees).status(), "needs an expert");
        assertEquals(204, call(lead, "PUT", assessment, "{\"ecosystem\":\"DEGRADED\",\"permission\":\"PENDING\"}").status());
        assertEquals(400, call(lead, "POST", base + "/trees", trees).status(), "no permission");
        assertEquals(204, call(lead, "PUT", assessment, "{\"ecosystem\":\"DEGRADED\",\"permission\":\"GRANTED\"}").status());
        assertEquals(201, call(lead, "POST", base + "/trees", trees).status());
        assertEquals(200, call(lead, "GET", base + "/survival", null).status());
        assertEquals(1, call(lead, "GET", base + "/stages", null).body().get("planted").asInt());
        assertEquals(403, call(lead, "GET", "/reviews/pending", null).status());
        assertEquals(204, call(lead, "POST", base + "/template", "{\"template\":\"CLEANUP\"}").status());
        assertEquals(5, call(lead, "GET", base + "/plan-board", null).body().get("milestones").size());
    }

    @Test
    void gardenToolsAndFoodEndpointsAnswer() throws Exception {
        String me = register();
        String garden = call(me, "POST", "/gardens",
                "{\"name\":\"G\",\"gardenType\":\"ROOFTOP\",\"sunlight\":\"FULL\",\"soilType\":\"SANDY\"}").body().get("id").asString();
        String base = "/gardens/" + garden;
        for (String path : new String[] {"/zones", "/equipment", "/photos", "/health-score", "/weather", "/planting-windows", "/food"}) {
            assertEquals(200, call(me, "GET", base + path, null).status(), path);
        }
        String bed = "{\"bed\":\"A\",\"cropFamily\":\"Solanaceae\",\"crop\":\"Tomato\",\"plantedOn\":\"2026-03-01\"}";
        assertEquals(201, call(me, "POST", base + "/beds", bed).status());
        assertEquals(true, call(me, "POST", base + "/beds", bed).body().get("warning").isString());
        assertEquals(404, call(register(), "GET", base + "/food", null).status());
        assertEquals(200, call(me, "GET", "/food-plan?people=3", null).status());
        assertEquals(200, call(me, "GET", "/recommendations?fragrant=true&shade=true&nativeTo=india", null).status());
        assertEquals(403, call(me, "GET", "/consultations/open", null).status());
    }

    @Test
    void knowledgeAndSummaryEndpointsAnswer() throws Exception {
        String me = register();
        for (String path : new String[] {"/topics", "/journal/summary?year=2026&month=12", "/journal/summary?year=2026",
                "/briefing/weekly", "/observations", "/places?lat=12.9&lon=77.6&radiusKm=5"}) {
            assertEquals(200, call(me, "GET", path, null).status(), path);
        }
        assertEquals("NOT_CONFIGURED", call(me, "GET", "/taxonomy?name=Neem", null).body().get("status").asString());
        assertEquals(403, call(me, "POST", "/topics",
                "{\"kind\":\"BIRD\",\"title\":\"t\",\"readingLevel\":\"CHILD\",\"body\":\"b\",\"references\":\"r\"}").status());
    }

    @Test
    void communityAndMarketAdditionsAreGuarded() throws Exception {
        String me = register();
        for (String path : new String[] {"/messages", "/companion-planting", "/notifications", "/notifications/preferences",
                "/market/nearby?lat=12.9&lon=77.6", "/me/analytics-consent", "/me/plan"}) {
            assertEquals(200, call(me, "GET", path, null).status(), path);
        }
        assertEquals(404, call(me, "GET", "/admin/system", null).status());
        assertEquals(404, call(me, "GET", "/messages/" + java.util.UUID.randomUUID(), null).status());
    }

    @Test
    void learningHomeAndSensorAdditionsWork() throws Exception {
        String me = register();
        for (String path : new String[] {"/academy/courses", "/academy/paths", "/academy/teaching", "/home/feed", "/me/space", "/kids"}) {
            assertEquals(200, call(me, "GET", path, null).status(), path);
        }
        assertEquals(403, call(me, "POST", "/academy/courses", "{\"title\":\"a\",\"level\":\"BEGINNER\",\"summary\":\"b\"}").status());
        String garden = call(me, "POST", "/gardens", "{\"name\":\"Roof\",\"gardenType\":\"TERRACE\",\"sunlight\":\"FULL\"}").body().get("id").asString();
        assertEquals(404, call(register(), "GET", "/gardens/" + garden + "/devices/" + java.util.UUID.randomUUID() + "/control", null).status());
        call(me, "POST", "/gardens/" + garden + "/devices", "{\"name\":\"Probe\",\"simulated\":false}");
        String device = call(me, "GET", "/gardens/" + garden + "/devices", null).body().get(0).get("id").asString();
        String base = "/gardens/" + garden + "/devices/" + device;
        assertEquals(400, call(me, "POST", base + "/commands", "{\"seconds\":30}").status(), "commands are off by default");
        assertEquals(204, call(me, "PUT", base + "/control", "{\"acceptsCommands\":true,\"quietAlertHours\":12}").status());
        assertEquals(201, call(me, "POST", base + "/commands", "{\"seconds\":30}").status());
        assertEquals(400, call(me, "POST", base + "/commands", "{\"seconds\":30}").status(), "one at a time");
        assertEquals(200, call(me, "GET", base + "/control", null).status());
    }

    @Test
    void platformAdditionsWorkAndAreGuarded() throws Exception {
        String me = register();
        for (String path : new String[] {"/ai/status", "/journal/timeline", "/me/roles", "/citizen-science/nearby?lat=12.9&lon=77.6"}) {
            assertEquals(200, call(me, "GET", path, null).status(), path);
        }
        for (String path : new String[] {"/admin/staff", "/admin/requests", "/admin/ai-cost", "/admin/support"}) {
            assertEquals(404, call(me, "GET", path, null).status(), path);
        }
        String garden = call(me, "POST", "/gardens", "{\"name\":\"Roof\",\"gardenType\":\"TERRACE\",\"sunlight\":\"FULL\"}").body().get("id").asString();
        String plant = call(me, "POST", "/gardens/" + garden + "/plants", "{\"nickname\":\"Tulsi\",\"status\":\"ACTIVE\"}").body().get("id").asString();
        String edit = "{\"nickname\":\"%s\",\"baseVersion\":0}";
        assertEquals(200, call(me, "POST", "/plants/" + plant + "/notes", edit.formatted("Holy basil")).status());
        assertEquals(200, call(me, "POST", "/plants/" + plant + "/notes", edit.formatted("Holy basil")).status(), "a repeat is not a conflict");
        assertEquals(409, call(me, "POST", "/plants/" + plant + "/notes", edit.formatted("Basil")).status());
    }

    @Test
    void twoStepSignInAndNewAreasAreGuarded() throws Exception {
        String me = register();
        for (String path : new String[] {"/specialists", "/me/billing", "/account/mfa", "/recommendations"}) {
            assertEquals(200, call(me, "GET", path, null).status(), path);
        }
        assertEquals(503, call(me, "POST", "/specialists/care", "{\"question\":\"what now\"}").status(), "no AI configured");
        assertEquals(404, call(me, "POST", "/specialists/nothing", "{\"question\":\"x\"}").status());
        for (String path : new String[] {"/admin/commission", "/admin/retention"}) {
            assertEquals(404, call(me, "GET", path, null).status(), path);
        }
        String secret = call(me, "POST", "/account/mfa/setup", null).body().get("secret").asString();
        assertEquals(400, call(me, "POST", "/account/mfa/confirm", "{\"code\":\"abc\"}").status());
        org.junit.jupiter.api.Assertions.assertTrue(secret.length() >= 32);
    }

    @Test
    void currenciesAndStorePurchasesAreGuarded() throws Exception {
        String seller = register();
        var made = call(seller, "POST", "/market/businesses", "{\"kind\":\"NURSERY\",\"name\":\"Currency nursery\",\"description\":\"d\"}");
        String id = made.body().get("id").asString();
        assertEquals(204, call(seller, "PUT", "/market/businesses/" + id + "/currency", "{\"currency\":\"USD\"}").status());
        assertEquals(404, call(register(), "PUT", "/market/businesses/" + id + "/currency", "{\"currency\":\"EUR\"}").status());
        assertEquals(400, call(seller, "PUT", "/market/businesses/" + id + "/currency", "{\"currency\":\"JPY\"}").status());
        assertEquals("USD", call(seller, "GET", "/market/businesses/mine", null).body().get(0).get("currency").asString());
        assertEquals(200, call(seller, "GET", "/market/sales", null).status());
        assertEquals(200, call(seller, "GET", "/market/nearby?lat=12.9&lon=77.6", null).status());
        assertEquals(503, call(seller, "POST", "/me/billing/store", "{\"store\":\"APPLE\",\"token\":\"1\"}").status());
    }

    @Test
    void openItemsFromBatch21() throws Exception {
        String me = register();
        assertEquals(200, call(me, "GET", "/impact/community", null).status());
        assertEquals(200, call(me, "GET", "/me/appeal", null).status());
        assertEquals(400, call(me, "POST", "/me/appeal", "{\"message\":\"please\"}").status(), "not suspended");
        assertEquals(404, call(me, "GET", "/admin/appeals", null).status());
        var group = call(me, "POST", "/groups", "{\"name\":\"Split\",\"groupType\":\"NEIGHBOURHOOD\",\"visibility\":\"PRIVATE\"}");
        String g = group.body().get("id").asString();
        assertEquals(201, call(me, "POST", "/groups/" + g + "/expenses",
                "{\"spentOn\":\"2026-12-01\",\"description\":\"soil\",\"amount\":100,\"currency\":\"INR\"}").status());
        assertEquals(200, call(me, "GET", "/groups/" + g + "/expenses/shares", null).status());
        var project = call(me, "POST", "/projects",
                "{\"name\":\"P\",\"goal\":\"g\",\"category\":\"SOIL\",\"visibility\":\"PUBLIC\"}");
        String p = project.body().get("id").asString();
        assertEquals(204, call(me, "PUT", "/projects/" + p,
                "{\"name\":\"Renamed\",\"goal\":\"g\",\"category\":\"SOIL\",\"visibility\":\"PUBLIC\"}").status());
        assertEquals(403, call(register(), "PUT", "/projects/" + p,
                "{\"name\":\"No\",\"goal\":\"g\",\"category\":\"SOIL\",\"visibility\":\"PUBLIC\"}").status());
        assertEquals(200, call(me, "GET", "/projects/" + p + "/trees?q=a&page=0", null).status());
        assertEquals(200, call(me, "GET", "/account/export", null).status());
    }

    @Test
    void oneAccountIsPausedAfterRepeatedWrongPasswords() throws Exception {
        String wrong = "{\"email\":\"guessed@example.com\",\"password\":\"not-the-password\"}";
        for (int i = 0; i < 10; i++) call(null, "POST", "/auth/login", wrong);
        assertEquals(429, call(null, "POST", "/auth/login", wrong).status());
    }

    @Test
    void signingOutEndsTheAccessTokenToo() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        var made = call(null, "POST", "/auth/register", "{\"email\":\"" + email + "\",\"password\":\"green-leaf-monsoon-42\","
                + "\"displayName\":\"Out\",\"adultConfirmed\":true}");
        String token = made.body().get("accessToken").asString();
        assertEquals(200, call(token, "GET", "/me/id", null).status());
        var login = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(
                java.net.URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                .header("Content-Type", "application/json").header("X-Client", "mobile")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(
                        "{\"email\":\"" + email + "\",\"password\":\"green-leaf-monsoon-42\"}")).build(),
                java.net.http.HttpResponse.BodyHandlers.ofString()).body();
        var session = json.readTree(login);
        org.junit.jupiter.api.Assertions.assertNotNull(session.get("refreshToken"), login);
        String second = session.get("accessToken").asString();
        call(null, "POST", "/auth/logout", "{\"refreshToken\":\"" + session.get("refreshToken").asString() + "\"}");
        assertEquals(401, call(second, "GET", "/me/id", null).status(), "signed-out session");
        assertEquals(200, call(token, "GET", "/me/id", null).status(), "other session stays");
    }

    @Test
    void zipExportCanBeDownloaded() throws Exception {
        String token = register();
        var res = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(
                java.net.URI.create("http://localhost:" + port + "/api/v1/account/export.zip"))
                .header("Authorization", "Bearer " + token).GET().build(), java.net.http.HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, res.statusCode());
        var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(res.body()));
        assertEquals("data.json", zip.getNextEntry().getName());
        org.junit.jupiter.api.Assertions.assertTrue(new String(zip.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).startsWith("{"));
    }

    @Test
    void batch22CommunityProfilesAndChallenges() throws Exception {
        String owner = register(), member = register();
        String id = call(member, "GET", "/me/id", null).body().get("id").asString();
        assertEquals(404, call(owner, "GET", "/users/" + id + "/profile", null).status());
        assertEquals(204, call(member, "PUT", "/me/public-profile", "{\"visible\":true,\"bio\":\"Grows chillies\"}").status());
        assertEquals(200, call(owner, "GET", "/users/" + id + "/profile", null).status());

        var group = call(owner, "POST", "/groups", "{\"name\":\"B22 " + UUID.randomUUID() + "\",\"groupType\":\"CLUB\",\"visibility\":\"PUBLIC\"}");
        assertTrue2(group.status() < 300, group);
        String g = group.body().get("id").asString();
        assertTrue2(call(member, "POST", "/groups/" + g + "/join", "{}").status() < 300, group);
        var made = call(owner, "POST", "/groups/" + g + "/challenges",
                "{\"title\":\"Look around\",\"metric\":\"OBSERVATION\",\"target\":10,\"startsOn\":\"2026-01-01\",\"endsOn\":\"2027-12-31\"}");
        assertEquals(201, made.status());
        String c = call(member, "GET", "/groups/" + g + "/challenges", null).body().get(0).get("id").asString();
        assertEquals(204, call(member, "PUT", "/groups/" + g + "/challenges/" + c + "/membership", null).status());
        assertEquals(1, call(owner, "GET", "/groups/" + g + "/challenges", null).body().get(0).get("members").asInt());
        assertEquals(201, call(owner, "POST", "/groups/" + g + "/posts", "{\"kind\":\"ANNOUNCEMENT\",\"body\":\"Meet on Sunday\"}").status());
        assertTrue2(call(member, "GET", "/notifications", null).body().toString().contains("Meet on Sunday"), group);
        assertEquals(200, call(member, "GET", "/volunteering/matches", null).status());
        assertEquals(404, call(member, "GET", "/attachments/group/" + g, null).status());

        var org = call(owner, "POST", "/organizations", "{\"name\":\"Org\",\"orgType\":\"NGO\"}");
        var csv = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(
                "http://localhost:" + port + "/api/v1/organizations/" + org.body().get("id").asString() + "/report.csv"))
                .header("Authorization", "Bearer " + owner).GET().build(), java.net.http.HttpResponse.BodyHandlers.ofString());
        assertEquals(200, csv.statusCode(), csv.body());
    }

    private void assertTrue2(boolean ok, Object context) {
        org.junit.jupiter.api.Assertions.assertTrue(ok, String.valueOf(context));
    }

    @Test
    void adultConfirmationIsRequired() throws Exception {
        var reply = call(null, "POST", "/auth/register",
                "{\"email\":\"child@example.com\",\"password\":\"green-leaf-monsoon-42\",\"displayName\":\"C\"}");
        assertEquals(400, reply.status());
    }
}
