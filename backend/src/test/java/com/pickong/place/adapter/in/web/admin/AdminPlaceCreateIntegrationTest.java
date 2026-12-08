package com.pickong.place.adapter.in.web.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.auth.adapter.in.security.AuthCookies;
import com.pickong.auth.application.port.in.TokenUseCase;
import com.pickong.common.security.AdminPrincipal;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "spring.datasource.hikari.pool-name=admin-place-create-tests")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminPlaceCreateIntegrationTest {

    private static final String PATH = "/api/v1/admin/places";
    private static final String REQUIRED = """
            {"name":"찜콩 카페","address":"서울 중구 예시로 12","category":"CAFE","lat":37.5665,"lng":126.978}
            """.strip();
    private static final String WEEKLY = """
            "businessHours":[{"dayOfWeek":6,"openTime":1439,"closeTime":2879,"closed":false},
                             {"dayOfWeek":3,"openTime":0,"closeTime":0,"closed":true},
                             {"dayOfWeek":1,"openTime":0,"closeTime":1440,"closed":false}]
            """;
    private static final String EXCEPTIONS = """
            "hoursExceptions":[{"exceptionDate":"2026-12-26","closed":false,"openTime":1080,"closeTime":1560},
                               {"exceptionDate":"2026-12-25","closed":true,"openTime":null,"closeTime":null,
                                "note":"  임시 휴무  "},
                               {"exceptionDate":"2026-12-24","closed":false,"openTime":0,"closeTime":1440,"note":"　 "}]
            """;
    private static final String FULL = withFields(WEEKLY + "," + EXCEPTIONS);
    private static final String INVALID = """
            {"status":400,"code":"INVALID_INPUT","message":"입력값을 확인해 주세요."}
            """;
    private static final List<String> MEMBER_TABLES = List.of("saved_places", "place_submissions", "feed_places",
            "collection_places", "media_files");
    private static final List<String> CHANGED_TABLES = List.of("places", "place_business_hours",
            "place_hours_exceptions", "admin_action_logs");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired TokenUseCase tokens;

    @ParameterizedTest
    @ValueSource(strings = {"SUPER_ADMIN", "OPERATOR"})
    void createsAPublicSystemPlaceFromRequiredFieldsOnly(String role) throws Exception {
        long adminId = admin(role, "ACTIVE");
        UUID id = createdId(create(adminId, REQUIRED)
                .andExpect(jsonPath("$.sourceType").value("SYSTEM"))
                .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.imageUrl").hasJsonPath())
                .andExpect(jsonPath("$.businessHours").isEmpty())
                .andExpect(jsonPath("$.hoursExceptions").isEmpty()));
        assertThat(id.version()).isEqualTo(4);
        assertThat(jdbc.queryForObject("""
                SELECT owner_id IS NULL AND image_media_id IS NULL AND image_url IS NULL AND deleted_at IS NULL
                FROM places WHERE public_id = ?
                """, Boolean.class, id)).isTrue();
    }

    @ParameterizedTest
    @MethodSource("individualSchedules")
    void acceptsEmptyOrIndividualSchedules(String fields, int weeklyCount, int exceptionCount) throws Exception {
        create(admin("OPERATOR", "ACTIVE"), withFields(fields))
                .andExpect(jsonPath("$.businessHours.length()").value(weeklyCount))
                .andExpect(jsonPath("$.hoursExceptions.length()").value(exceptionCount));
    }

    private static Stream<Arguments> individualSchedules() {
        return Stream.of(Arguments.of("\"businessHours\":[],\"hoursExceptions\":[]", 0, 0),
                Arguments.of(WEEKLY, 3, 0), Arguments.of(EXCEPTIONS, 0, 3));
    }

    @Test
    void storesHoursAndAuditAndReturnsTheSamePlaceInAdminAndMemberReads() throws Exception {
        long adminId = admin("OPERATOR", "ACTIVE");
        String response = create(adminId, FULL)
                .andExpect(jsonPath("$.businessHours[0].closeTime").value(1440))
                .andExpect(jsonPath("$.businessHours[1].closed").value(true))
                .andExpect(jsonPath("$.businessHours[1].openTime").value(0))
                .andExpect(jsonPath("$.businessHours[1].closeTime").value(0))
                .andExpect(jsonPath("$.businessHours[2].closeTime").value(2879))
                .andExpect(jsonPath("$.hoursExceptions[0].exceptionDate").value("2026-12-24"))
                .andExpect(jsonPath("$.hoursExceptions[0].note").value(nullValue()))
                .andExpect(jsonPath("$.hoursExceptions[1].openTime").value(nullValue()))
                .andExpect(jsonPath("$.hoursExceptions[1].closeTime").value(nullValue()))
                .andExpect(jsonPath("$.hoursExceptions[1].note").value("임시 휴무"))
                .andExpect(jsonPath("$.hoursExceptions[2].closeTime").value(1560))
                .andExpect(jsonPath("$.hoursExceptions[2].note").value(nullValue()))
                .andExpect(jsonPath("$.imageMediaId").doesNotHaveJsonPath())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        UUID id = UUID.fromString(JSON.readTree(response).get("id").asString());

        mvc.perform(get(PATH + "/" + id).servletPath("/api/v1").with(authentication(principal(adminId))))
                .andExpect(status().isOk()).andExpect(content().json(response, JsonCompareMode.STRICT));
        String list = mvc.perform(get(PATH).servletPath("/api/v1").with(authentication(principal(adminId))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(JSON.readTree(list).findValuesAsString("id")).contains(id.toString());

        var stored = jdbc.queryForMap("""
                SELECT id, source_type, visibility, ST_SRID(location::geometry) AS srid,
                       ST_Y(location::geometry) AS lat, ST_X(location::geometry) AS lng
                  FROM places WHERE public_id = ?
                """, id);
        long internalId = (Long) stored.get("id");
        assertThat(stored).containsEntry("source_type", "SYSTEM").containsEntry("visibility", "PUBLIC")
                .containsEntry("srid", 4326).containsEntry("lat", 37.5665).containsEntry("lng", 126.978);
        assertThat(jdbc.queryForList("""
                SELECT day_of_week, open_time, close_time, is_closed FROM place_business_hours
                WHERE place_id = ? ORDER BY day_of_week
                """, internalId)).containsExactly(
                Map.of("day_of_week", 1, "open_time", 0, "close_time", 1440, "is_closed", false),
                Map.of("day_of_week", 3, "open_time", 0, "close_time", 0, "is_closed", true),
                Map.of("day_of_week", 6, "open_time", 1439, "close_time", 2879, "is_closed", false));
        assertThat(jdbc.queryForMap("""
                SELECT open_time, close_time, is_closed, note FROM place_hours_exceptions
                WHERE place_id = ? AND exception_date = DATE '2026-12-25'
                """, internalId)).containsEntry("open_time", null).containsEntry("close_time", null)
                .containsEntry("is_closed", true).containsEntry("note", "임시 휴무");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM place_hours_exceptions WHERE place_id = ?", Long.class,
                internalId)).isEqualTo(3);
        assertThat(jdbc.queryForList("""
                SELECT admin_id, action_type, target_type, source_report_id, reason FROM admin_action_logs WHERE target_id = ?
                """, internalId)).singleElement().satisfies(row -> assertThat(row).containsEntry("admin_id", adminId)
                        .containsEntry("action_type", "CREATE_PLACE").containsEntry("target_type", "PLACE")
                        .containsEntry("source_report_id", null).containsEntry("reason", null));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM saved_places WHERE place_id = ?", Long.class, internalId))
                .isZero();

        Cookie member = memberCookie(member());
        String map = mvc.perform(get("/api/v1/places").servletPath("/api/v1").cookie(member)
                        .param("bbox", "126.97,37.56,126.99,37.58").param("cluster", "false"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.clusters").isEmpty())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(JSON.readTree(map).get("places").findValuesAsString("id")).contains(id.toString());
    }

    @ParameterizedTest
    @MethodSource("invalidBodies")
    void malformedAndInvalidRequestsWriteNothing(String body) throws Exception {
        long adminId = admin("OPERATOR", "ACTIVE");
        var before = snapshot(CHANGED_TABLES);
        mvc.perform(createRequest(body).with(authentication(principal(adminId))).with(csrf()))
                .andExpect(status().isBadRequest()).andExpect(content().json(INVALID, JsonCompareMode.STRICT));
        assertThat(snapshot(CHANGED_TABLES)).isEqualTo(before);
    }

    private static Stream<String> invalidBodies() {
        return Stream.of("{", "[]", "null", REQUIRED + " {}", REQUIRED.replace("\"name\":\"찜콩 카페\",", ""),
                REQUIRED.replace("\"찜콩 카페\"", "null"), REQUIRED.replace("찜콩 카페", ""),
                REQUIRED.replace("찜콩 카페", "　"), REQUIRED.replace("\"찜콩 카페\"", "3"),
                REQUIRED.replace("\"address\":\"서울 중구 예시로 12\",", ""),
                REQUIRED.replace("\"서울 중구 예시로 12\"", "null"),
                REQUIRED.replace("서울 중구 예시로 12", ""), REQUIRED.replace("서울 중구 예시로 12", "　"),
                REQUIRED.replace("\"category\":\"CAFE\",", ""), REQUIRED.replace("\"CAFE\"", "null"),
                REQUIRED.replace("CAFE", "OLD_IMPORT"), REQUIRED.replace("\"lat\":37.5665,", ""),
                REQUIRED.replace(",\"lng\":126.978", ""), REQUIRED.replace("37.5665", "null"),
                REQUIRED.replace("37.5665", "91"), REQUIRED.replace("126.978", "-181"),
                REQUIRED.replace("37.5665", "\"37.5665\""), REQUIRED.replace("126.978", "true"),
                REQUIRED.replace("126.978", "1e999"), REQUIRED.replace("126.978", "NaN"),
                withFields("\"businessHours\":null"), withFields("\"hoursExceptions\":null"),
                withFields("\"businessHours\":[null]"), withFields("\"hoursExceptions\":[null]"),
                withFields("\"businessHours\":{}"), withFields("\"hoursExceptions\":false"),
                withFields(WEEKLY.replace("\"dayOfWeek\":3", "\"dayOfWeek\":6")),
                withFields(EXCEPTIONS.replace("2026-12-26", "2026-12-25")),
                withFields(WEEKLY.replace("\"dayOfWeek\":6", "\"dayOfWeek\":7")),
                withFields(WEEKLY.replace("\"openTime\":1439,", "")),
                withFields(WEEKLY.replace(",\"closed\":false", "")),
                withFields(WEEKLY.replace("2879", "2880")), withFields(WEEKLY.replace("1439", "1439.0")),
                withFields(WEEKLY.replace("2879", "\"2879\"")), withFields(WEEKLY.replace("false", "0")),
                withFields(WEEKLY.replace("\"closeTime\":0", "\"closeTime\":1")),
                withFields(EXCEPTIONS.replace("\"openTime\":null", "\"openTime\":0")),
                withFields(EXCEPTIONS.replace("\"openTime\":1080", "\"openTime\":null")),
                withFields(EXCEPTIONS.replace("2026-12-26", "2026-02-29")),
                withFields(EXCEPTIONS.replace("2026-12-26", "2026-1-01")),
                withFields("\"id\":17"), withFields("\"adminId\":17"), withFields("\"sourceType\":\"CUSTOM\""),
                withFields("\"visibility\":\"PRIVATE\""), withFields("\"imageUrl\":null"),
                withFields("\"mediaId\":42"), withFields("\"mediaId\":null"),
                withFields("\"mediaId\":\"9223372036854775808\""));
    }

    @Test
    void requiresAuthenticationPermissionAndValidCsrfWithoutWriting() throws Exception {
        long operator = admin("OPERATOR", "ACTIVE");
        long disabled = admin("OPERATOR", "DISABLED");
        long cs = admin("STAFF", "ACTIVE");
        Cookie member = memberCookie(member());
        UUID existing = createdId(create(operator, REQUIRED));
        var before = snapshot(CHANGED_TABLES);
        mvc.perform(createRequest(REQUIRED)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INVALID_CSRF_TOKEN"));
        mvc.perform(createRequest(REQUIRED).with(csrf())).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(createRequest(REQUIRED).cookie(member).with(csrf())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(createRequest(REQUIRED).with(authentication(principal(disabled))).with(csrf()))
                .andExpect(status().isUnauthorized());
        mvc.perform(createRequest(REQUIRED).with(authentication(principal(cs))).with(csrf()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(createRequest(REQUIRED).with(authentication(principal(operator))))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("INVALID_CSRF_TOKEN"));
        mvc.perform(createRequest(REQUIRED).with(authentication(principal(operator))).with(csrf().useInvalidToken()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("INVALID_CSRF_TOKEN"));
        mvc.perform(get(PATH).servletPath("/api/v1").with(authentication(principal(cs)))).andExpect(status().isOk());
        mvc.perform(get(PATH + "/" + existing).servletPath("/api/v1").with(authentication(principal(cs))))
                .andExpect(status().isOk());
        assertThat(snapshot(CHANGED_TABLES)).isEqualTo(before);
    }

    @ParameterizedTest
    @CsvSource({
        "place_business_hours,place_id < 0",
        "place_hours_exceptions,place_id < 0",
        "admin_action_logs,action_type <> 'CREATE_PLACE'"
    })
    void rollsBackAllWritesWhenALaterDatabaseInsertFails(String table, String predicate) throws Exception {
        long adminId = admin("OPERATOR", "ACTIVE");
        UUID existing = createdId(create(adminId, FULL));
        long existingId = jdbc.queryForObject("SELECT id FROM places WHERE public_id = ?", Long.class, existing);
        jdbc.update("INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH')", member(), existingId);
        var existingPlaceRows = snapshot(CHANGED_TABLES);
        var existingMemberRows = snapshot(MEMBER_TABLES);
        // NOT VALID leaves the fixture rows alone but rejects inserts in the service's separate transaction.
        jdbc.execute("ALTER TABLE " + table + " ADD CONSTRAINT reject_new_place_test CHECK (" + predicate + ") NOT VALID");
        try {
            mvc.perform(createRequest(FULL).with(authentication(principal(adminId))).with(csrf()))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"));
            assertThat(snapshot(CHANGED_TABLES)).isEqualTo(existingPlaceRows);
            assertThat(snapshot(MEMBER_TABLES)).isEqualTo(existingMemberRows);
        } finally {
            jdbc.execute("ALTER TABLE " + table + " DROP CONSTRAINT reject_new_place_test");
        }
    }

    @Test
    void successfulCreationLeavesExistingPlacesAndMemberRecordsAlone() throws Exception {
        long adminId = admin("OPERATOR", "ACTIVE");
        UUID existing = createdId(create(adminId, FULL));
        var existingPlace = jdbc.queryForMap("SELECT * FROM places WHERE public_id = ?", existing);
        jdbc.update("INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH')", member(), existingPlace.get("id"));
        var before = snapshot(MEMBER_TABLES);

        create(adminId, FULL);

        assertThat(jdbc.queryForMap("SELECT * FROM places WHERE public_id = ?", existing)).isEqualTo(existingPlace);
        assertThat(snapshot(MEMBER_TABLES)).isEqualTo(before);
    }

    private long admin(String role, String state) {
        return jdbc.queryForObject("""
                INSERT INTO admins (username, password_hash, role, status) VALUES (?, 'test-only', ?, ?) RETURNING id
                """, Long.class, "adm-" + UUID.randomUUID(), role, state);
    }

    private long member() {
        return jdbc.queryForObject("INSERT INTO users (username) VALUES (?) RETURNING id", Long.class,
                "test" + UUID.randomUUID().toString().substring(0, 8));
    }

    private Cookie memberCookie(long id) {
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required
                """, id);
        return new Cookie(AuthCookies.ACCESS_TOKEN, tokens.issue(id).accessToken());
    }

    private Map<String, List<Map<String, Object>>> snapshot(List<String> tables) {
        Map<String, List<Map<String, Object>>> rows = new LinkedHashMap<>();
        for (String table : tables) {
            rows.put(table, jdbc.queryForList("SELECT * FROM " + table + " ORDER BY id"));
        }
        return rows;
    }

    private ResultActions create(long adminId, String body) throws Exception {
        return mvc.perform(createRequest(body).with(authentication(principal(adminId))).with(csrf()))
                .andExpect(status().isCreated());
    }

    private static UUID createdId(ResultActions result) throws Exception {
        String json = result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return UUID.fromString(JSON.readTree(json).get("id").asString());
    }

    private static UsernamePasswordAuthenticationToken principal(long adminId) {
        return UsernamePasswordAuthenticationToken.authenticated(new AdminPrincipal(adminId), null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    private static MockHttpServletRequestBuilder createRequest(String body) {
        return post(PATH).servletPath("/api/v1").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String withFields(String fields) {
        return REQUIRED.substring(0, REQUIRED.length() - 1) + "," + fields + "}";
    }
}
