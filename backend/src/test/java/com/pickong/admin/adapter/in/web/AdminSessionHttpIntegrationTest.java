package com.pickong.admin.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.auth.adapter.in.security.AuthCookies;
import com.pickong.auth.application.port.in.TokenUseCase;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1", "server.servlet.session.cookie.secure=false", "pickong.auth.cookie.secure=false" })
@Import(TestcontainersConfiguration.class)
class AdminSessionHttpIntegrationTest {
    private static final String ADMIN = "/admin/auth";
    private static final String PLACES = "/admin/places";
    private static final String SESSION = "pickong_admin_sid";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired TokenUseCase tokens;

    @Test
    void realAdministratorSessionChecksCredentialsRoleCsrfAccountStatusAndLogout() throws Exception {
        try (var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            String password = UUID.randomUUID().toString();
            String operator = admin("OPERATOR", "ACTIVE", password);
            String disabled = admin("OPERATOR", "DISABLED", password);
            var csrf = cookie(send(client, "GET", ADMIN + "/csrf", null, null, null), "XSRF-TOKEN");
            assertThat(send(client, "POST", ADMIN + "/login", login(operator, password), csrf, "wrong").statusCode()).isEqualTo(403);
            assertThat(send(client, "POST", ADMIN + "/login", login(operator, "wrong"), csrf, value(csrf)).statusCode()).isEqualTo(401);
            assertThat(send(client, "POST", ADMIN + "/login", login(disabled, password), csrf, value(csrf)).statusCode()).isEqualTo(401);

            var loggedIn = send(client, "POST", ADMIN + "/login", login(operator, password), csrf, value(csrf));
            assertThat(loggedIn.statusCode()).isEqualTo(200);
            var loginBody = JSON.readTree(loggedIn.body());
            assertThat(loginBody.path("role").asString()).isEqualTo("OPERATOR");
            assertThat(loginBody.path("sessionKey").asString()).isNotBlank();
            String session = cookie(loggedIn, SESSION);
            assertThat(loggedIn.headers().allValues("Set-Cookie").stream().anyMatch(header -> header.startsWith(SESSION + "=")
                    && header.contains("HttpOnly") && header.contains("Path=/api/v1/admin") && header.contains("SameSite=Lax"))).isTrue();
            assertThat(loginBody.path("sessionKey").asString()).isNotEqualTo(value(session));
            assertThat(send(client, "GET", ADMIN + "/me", null, session, null).statusCode()).isEqualTo(200);
            assertThat(send(client, "GET", PLACES, null, session, null).statusCode()).isEqualTo(200);
            assertThat(send(client, "GET", "/me", null, session, null).statusCode()).isEqualTo(401);
            assertThat(send(client, "POST", PLACES, place(), session, null).statusCode()).isEqualTo(403);
            assertThat(send(client, "POST", PLACES, place(), session + "; " + csrf, value(csrf)).statusCode()).isEqualTo(201);

            assertThat(send(client, "POST", ADMIN + "/logout", null, session + "; " + csrf, value(csrf)).statusCode()).isEqualTo(204);
            assertThat(send(client, "GET", ADMIN + "/me", null, session, null).statusCode()).isEqualTo(401);
            assertThat(send(client, "GET", PLACES, null, session, null).statusCode()).isEqualTo(401);

            String cs = authorizationCookie(client, admin("STAFF", "ACTIVE", password), password, csrf);
            assertThat(send(client, "GET", PLACES, null, cs, null).statusCode()).isEqualTo(200);
            assertThat(send(client, "POST", PLACES, place(), cs + "; " + csrf, value(csrf)).statusCode()).isEqualTo(403);

            String superAdmin = admin("SUPER_ADMIN", "ACTIVE", password);
            String superSession = authorizationCookie(client, superAdmin, password, csrf);
            assertThat(send(client, "POST", PLACES, place(), superSession + "; " + csrf, value(csrf)).statusCode()).isEqualTo(201);
            jdbc.update("UPDATE admins SET status='DISABLED' WHERE username = ?", superAdmin);
            assertThat(send(client, "GET", PLACES, null, superSession, null).statusCode()).isEqualTo(401);

            assertThat(send(client, "GET", ADMIN + "/me", null, member().cookie(), null).statusCode()).isEqualTo(403);
        }
    }

    @Test
    void memberDetailsFollowAdministratorUpdatesWithoutLeakingOtherMembersSavedState() throws Exception {
        try (var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            String password = UUID.randomUUID().toString();
            String csrf = cookie(send(client, "GET", ADMIN + "/csrf", null, null, null), "XSRF-TOKEN");
            String admin = authorizationCookie(client, admin("OPERATOR", "ACTIVE", password), password, csrf) + "; " + csrf;
            var created = send(client, "POST", PLACES, place(), admin, value(csrf));
            assertThat(created.statusCode()).isEqualTo(201);
            String id = JSON.readTree(created.body()).path("id").asString();
            String path = "/places/" + id;
            String map = "/places?bbox=126.977,37.565,126.979,37.568&cluster=false";
            Member first = member();
            Member second = member();
            String placeUuid = UUID.fromString(id).toString();
            String mediaUrl = "https://example.invalid/test-cover.png";
            jdbc.update("UPDATE places SET image_url=? WHERE public_id=?::uuid", mediaUrl, placeUuid);
            jdbc.update("""
                    INSERT INTO saved_places(user_id, place_id, source_type)
                    SELECT ?, id, 'SEARCH' FROM places WHERE public_id = ?::uuid
                    """, second.id(), placeUuid);
            assertThat(send(client, "GET", path, null, null, null).statusCode()).isEqualTo(401);
            JsonNode before = getDetail(client, path, first.cookie());
            assertThat(before.path("place").path("id").asString()).isEqualTo(id);
            assertThat(before.path("saved").isNull()).isTrue();
            assertThat(before.path("place").path("imageUrl").asString()).isEqualTo(mediaUrl);
            assertThat(before.path("weeklyHours").get(0).path("closeTime").asInt()).isEqualTo(1500);
            assertThat(before.path("hoursExceptions").get(0).path("openTime").isNull()).isTrue();
            assertThat(getDetail(client, path, second.cookie()).path("saved").path("id").asString()).isNotBlank();
            assertThat(send(client, "GET", "/places/invalid-id", null, first.cookie(), null).statusCode()).isEqualTo(400);
            assertThat(send(client, "GET", "/places/" + UUID.randomUUID(), null, first.cookie(), null).statusCode()).isEqualTo(404);
            String memberCookies = first.cookie() + "; " + csrf;
            String save = JSON.writeValueAsString(Map.of("placeIds", java.util.List.of(id), "collectionIds", java.util.List.of()));
            assertThat(send(client, "POST", "/saved-places", save, memberCookies, value(csrf)).statusCode()).isEqualTo(200);
            String firstSaved = getDetail(client, path, first.cookie()).path("saved").path("id").asString();
            assertThat(firstSaved).isNotBlank();
            String remove = JSON.writeValueAsString(Map.of("ids", java.util.List.of(firstSaved)));
            assertThat(send(client, "DELETE", "/saved-places", remove, memberCookies, value(csrf)).statusCode()).isEqualTo(204);
            assertThat(getDetail(client, path, first.cookie()).path("saved").isNull()).isTrue();
            assertThat(getDetail(client, path, second.cookie()).path("saved").path("id").asString()).isNotEqualTo(firstSaved);
            assertThat(mapContains(client, map, second.cookie(), id)).isTrue();
            assertThat(before.has("adminId")).isFalse();
            assertThat(before.has("mediaId")).isFalse();

            assertThat(send(client, "PATCH", PLACES + "/" + id, "{\"name\":\"Revised\",\"businessHours\":[],\"hoursExceptions\":[]}", admin,
                    value(csrf)).statusCode()).isEqualTo(200);
            JsonNode after = getDetail(client, path, second.cookie());
            assertThat(after.path("place").path("name").asString()).isEqualTo("Revised");
            assertThat(after.path("weeklyHours").size()).isZero();
            assertThat(after.path("hoursExceptions").size()).isZero();

            jdbc.update("UPDATE places SET visibility='PRIVATE' WHERE public_id=?::uuid", placeUuid);
            assertThat(send(client, "GET", path, null, second.cookie(), null).statusCode()).isEqualTo(404);
            jdbc.update("UPDATE places SET visibility='PUBLIC' WHERE public_id=?::uuid", placeUuid);

            assertThat(send(client, "DELETE", PLACES + "/" + id, null, admin, value(csrf)).statusCode()).isEqualTo(204);
            assertThat(send(client, "GET", path, null, second.cookie(), null).statusCode()).isEqualTo(404);
            assertThat(mapContains(client, map, second.cookie(), id)).isFalse();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM saved_places s JOIN places p ON p.id=s.place_id WHERE p.public_id=?::uuid",
                    Integer.class, placeUuid)).isEqualTo(1);
        }
    }

    @Test
    void usernameRateLimitDoesNotBlockOtherAdminsSharingThePeer() throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            String csrf = cookie(send(client, "GET", ADMIN + "/csrf", null, null, null), "XSRF-TOKEN");
            String operator = admin("OPERATOR", "ACTIVE", UUID.randomUUID().toString());
            for (int attempt = 0; attempt < 10; attempt++) {
                assertThat(send(client, "POST", ADMIN + "/login", login(operator, "wrong"), csrf, value(csrf)).statusCode())
                        .isEqualTo(401);
            }
            var limited = send(client, "POST", ADMIN + "/login", login(operator, "wrong"), csrf, value(csrf));
            assertThat(limited.statusCode()).isEqualTo(429);
            assertThat(JSON.readTree(limited.body()).path("code").asString()).isEqualTo("TOO_MANY_REQUESTS");
            String otherPassword = UUID.randomUUID().toString();
            assertThat(authorizationCookie(client, admin("STAFF", "ACTIVE", otherPassword), otherPassword, csrf)).isNotBlank();
        }
    }

    private Member member() {
        String username = "member" + UUID.randomUUID().toString().substring(0, 8);
        long id = jdbc.queryForObject("INSERT INTO users(username) VALUES (?) RETURNING id", Long.class, username);
        jdbc.update("INSERT INTO user_terms_agreements(user_id,terms_id,agreed_at) SELECT ?,id,now() FROM terms WHERE is_required", id);
        return new Member(id, AuthCookies.ACCESS_TOKEN + "=" + tokens.issue(id).accessToken());
    }

    private record Member(long id, String cookie) { }

    private String admin(String role, String status, String password) {
        String name = "admin" + UUID.randomUUID();
        jdbc.update("INSERT INTO admins(username,password_hash,role,status) VALUES (?,?,?,?)", name,
                new BCryptPasswordEncoder().encode(password), role, status);
        return name;
    }

    private String authorizationCookie(HttpClient client, String name, String password, String csrf) throws Exception {
        var response = send(client, "POST", ADMIN + "/login", login(name, password), csrf, value(csrf));
        assertThat(response.statusCode()).isEqualTo(200);
        return cookie(response, SESSION);
    }

    private JsonNode getDetail(HttpClient client, String path, String member) throws Exception {
        var response = send(client, "GET", path, null, member, null);
        assertThat(response.statusCode()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private boolean mapContains(HttpClient client, String path, String member, String id) throws Exception {
        for (JsonNode place : getDetail(client, path, member).path("places")) {
            if (place.path("id").asString().equals(id)) return true;
        }
        return false;
    }

    private HttpResponse<String> send(HttpClient client, String method, String path, String body, String cookies, String csrf) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path)).timeout(Duration.ofSeconds(15));
        if (cookies != null) request.header("Cookie", cookies);
        if (csrf != null) request.header("X-XSRF-TOKEN", csrf);
        if (body != null) request.header("Content-Type", "application/json");
        request.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String cookie(HttpResponse<String> response, String name) {
        return response.headers().allValues("Set-Cookie").stream().filter(header -> header.startsWith(name + "="))
                .findFirst().orElseThrow().split(";", 2)[0];
    }

    private static String value(String cookie) {
        return cookie.split("=", 2)[1];
    }

    private static String login(String name, String password) {
        return JSON.writeValueAsString(Map.of("username", name, "password", password));
    }

    private static String place() {
        return """
                {"name":"Fixture","address":"Fixture address","category":"CAFE","lat":37.5665,"lng":126.978,
                 "businessHours":[{"dayOfWeek":1,"openTime":1200,"closeTime":1500,"closed":false}],
                 "hoursExceptions":[{"exceptionDate":"2026-12-25","closed":true,"openTime":null,"closeTime":null}]}
                """;
    }
}
