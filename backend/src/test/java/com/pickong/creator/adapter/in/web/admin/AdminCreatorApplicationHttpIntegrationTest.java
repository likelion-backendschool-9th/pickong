package com.pickong.creator.adapter.in.web.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;

import com.pickong.TestcontainersConfiguration;
import com.pickong.auth.adapter.in.security.AuthCookies;
import com.pickong.auth.adapter.out.external.jwt.JwtCodec;
import com.pickong.auth.adapter.out.external.jwt.JwtProperties;
import com.pickong.auth.application.port.in.TokenUseCase;
import com.pickong.creator.application.port.in.PayoutAccountUseCase;
import com.pickong.creator.application.port.in.PayoutAccountUseCase.SaveCommand;
import com.pickong.creator.application.port.out.AdminCreatorApplicationQueryPort;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.apache.catalina.Context;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.tomcat.TomcatWebServer;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1", "server.servlet.session.cookie.secure=false", "pickong.auth.cookie.secure=false" })
@Import(TestcontainersConfiguration.class)
class AdminCreatorApplicationHttpIntegrationTest {

    private static final String URL = "/admin/creators/apply";
    private static final String COUNT = URL + "/count";
    private static final String APPLY = "/creators/apply";
    private static final String MY_CREATOR = "/me/creator";
    private static final String FORM = """
            {"category":"FOOD","intro":"지역별 맛집을 정리하고 소개합니다.","plan":"테마별 컬렉션을 만들겠습니다."}
            """;
    private static final String SESSION_COOKIE = "pickong_admin_sid";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final OffsetDateTime TIE = OffsetDateTime.parse("2026-12-01T04:00:00Z");

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired TokenUseCase tokens;
    @Autowired PayoutAccountUseCase payoutAccounts;
    @Autowired JwtProperties jwtProperties;
    @Autowired ServletWebServerApplicationContext webContext;
    @MockitoSpyBean AdminCreatorApplicationQueryPort reviewQueries;

    private final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final List<Long> memberIds = new ArrayList<>();
    private final List<Long> adminIds = new ArrayList<>();
    private final List<Long> gradeIds = new ArrayList<>();

    @AfterEach
    void cleanFixtures() {
        client.close();
        for (long id : memberIds) {
            jdbc.update("DELETE FROM creator_status_histories WHERE creator_id IN (SELECT id FROM creators WHERE user_id=?)", id);
            jdbc.update("DELETE FROM creators WHERE user_id = ?", id);
            jdbc.update("DELETE FROM creator_applications WHERE user_id = ?", id);
            jdbc.update("DELETE FROM payout_accounts WHERE user_id = ?", id);
            jdbc.update("DELETE FROM refresh_tokens WHERE user_id = ?", id);
            jdbc.update("DELETE FROM user_terms_agreements WHERE user_id = ?", id);
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
        for (long id : adminIds) {
            jdbc.update("DELETE FROM admin_action_logs WHERE admin_id = ?", id);
            // 실제 로그인이 남긴 접속 기록 (#502)
            jdbc.update("DELETE FROM admin_access_logs WHERE admin_id = ?", id);
            jdbc.update("DELETE FROM admins WHERE id = ?", id);
        }
        for (long id : gradeIds) {
            jdbc.update("DELETE FROM creator_grades WHERE id = ?", id);
        }
    }

    @Test
    void actualHttpListsAndCountUseTheSameVisibilityWithoutWriting() throws Exception {
        AdminSession operator = login("OPERATOR");
        long member = member("ACTIVE");
        UUID firstRound = application(member, "REJECTED", TIE.minusDays(1), operator.id(), false);
        UUID active = application(member, "PENDING", TIE, operator.id(), false);
        UUID sanctioned = application(member("SUSPENDED"), "PENDING", TIE, operator.id(), false);
        UUID older = application(member("ACTIVE"), "PENDING", TIE.minusHours(1), operator.id(), false);
        UUID approved = application(member("ACTIVE"), "APPROVED", TIE.minusHours(2), operator.id(), false);
        application(member("WITHDRAWN_PENDING"), "PENDING", TIE.plusHours(1), operator.id(), false);
        application(member("WITHDRAWN"), "PENDING", TIE.plusHours(2), operator.id(), true);
        application(member("ACTIVE"), "PENDING", TIE.plusHours(3), operator.id(), true);
        List<Map<String, Object>> applications = jdbc.queryForList("SELECT * FROM creator_applications ORDER BY id");
        List<Long> sideEffects = writeTableCounts();

        var pendingResponse = get(URL, operator.cookie());
        JsonNode pending = okJson(pendingResponse);
        assertThat(pendingResponse.headers().firstValue("Cache-Control"))
                .hasValueSatisfying(value -> assertThat(value).contains("no-store"));
        assertThat(pending).isEqualTo(okJson(get(URL + "?status=PENDING", operator.cookie())));
        assertThat(ids(pending)).containsExactly(sanctioned, active, older);
        assertThat(pending.get(0).get("reviewable").asBoolean()).isFalse();
        assertThat(pending.get(1).get("reviewable").asBoolean()).isTrue();
        assertThat(pending.get(1).get("submittedAt").asString()).isEqualTo("2026-12-01T04:00:00Z");
        assertThat(pending.get(1).get("status").asString()).isEqualTo("PENDING");
        assertThat(pending.get(1).get("reviewedAt").isNull()).isTrue();
        assertThat(pending.get(1).get("rejectReason").isNull()).isTrue();
        assertThat(pending.get(1).get("channelUrl").isNull()).isTrue();
        assertThat(pending.get(1).get("applicant").get("profileImageUrl").isNull()).isTrue();
        assertThat(pending.get(1).get("applicant").get("nickname").asString()).isEqualTo("예시 사용자");

        JsonNode reviewed = okJson(get(URL + "?status=REVIEWED", operator.cookie()));
        assertThat(ids(reviewed)).containsExactly(approved, firstRound);
        assertThat(reviewed.get(0).get("status").asString()).isEqualTo("APPROVED");
        assertThat(reviewed.get(0).get("rejectReason").isNull()).isTrue();
        assertThat(reviewed.get(1).get("status").asString()).isEqualTo("REJECTED");
        assertThat(reviewed.get(1).get("rejectReason").asString()).isEqualTo("활동 계획을 보완해 주세요.");
        for (JsonNode round : reviewed) {
            assertThat(round.get("reviewable").asBoolean()).isFalse();
            assertThat(round.get("reviewedAt").asString()).endsWith("Z");
        }
        var count = get(COUNT, operator.cookie());
        assertThat(count.headers().firstValue("Cache-Control")).hasValueSatisfying(value -> assertThat(value).contains("no-store"));
        assertThat(okJson(count).get("pendingCreatorApplications").asLong()).isEqualTo(pending.size());
        assertThat(jdbc.queryForList("SELECT * FROM creator_applications ORDER BY id")).isEqualTo(applications);
        assertThat(writeTableCounts()).isEqualTo(sideEffects);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUPER_ADMIN", "OPERATOR"})
    void activeAdminRolesGetEmptyArrayAndNumericZero(String role) throws Exception {
        String cookie = login(role).cookie();
        assertThat(okJson(get(URL, cookie))).isEqualTo(JSON.readTree("[]"));
        assertThat(okJson(get(COUNT, cookie))).isEqualTo(JSON.readTree("{\"pendingCreatorApplications\":0}"));
    }

    /** 스태프는 크리에이터 메뉴 자체를 쓸 수 없습니다 (#502) */
    @Test
    void staffCannotListOrCountApplications() throws Exception {
        String cookie = login("STAFF").cookie();
        assertError(get(URL, cookie), 403, "FORBIDDEN");
        assertError(get(COUNT, cookie), 403, "FORBIDDEN");
    }

    @Test
    void rejectsAnonymousAndMemberTokensOnBothEndpoints() throws Exception {
        long member = member("ACTIVE");
        jdbc.update("""
                INSERT INTO user_terms_agreements(user_id,terms_id,agreed_at)
                SELECT ?,id,now() FROM terms WHERE is_required
                """, member);
        String memberCookie = AuthCookies.ACCESS_TOKEN + "=" + tokens.issue(member).accessToken();
        for (String path : List.of(URL, COUNT)) {
            assertError(get(path, null), 401, "UNAUTHORIZED");
            assertError(get(path, memberCookie), 403, "FORBIDDEN");
        }
    }

    @Test
    void disabledAdminSessionIsRejectedOnBothEndpoints() throws Exception {
        var operator = login("OPERATOR");
        jdbc.update("UPDATE admins SET status = 'DISABLED' WHERE id = ?", operator.id());
        assertError(get(URL, operator.cookie()), 401, "UNAUTHORIZED");
        assertError(get(COUNT, operator.cookie()), 401, "UNAUTHORIZED");
    }

    @Test
    void expiredAdminSessionIsRejectedOnBothEndpoints() throws Exception {
        var operator = login("OPERATOR");
        assertThat(okJson(get(URL, operator.cookie())).isArray()).isTrue();

        TomcatWebServer server = (TomcatWebServer) webContext.getWebServer();
        Context context = (Context) server.getTomcat().getHost()
                .findChild(webContext.getServletContext().getContextPath());
        var session = context.getManager().findSession(cookieValue(operator.cookie()));
        assertThat(session).isNotNull();
        session.expire();

        assertError(get(URL, operator.cookie()), 401, "UNAUTHORIZED");
        assertError(get(COUNT, operator.cookie()), 401, "UNAUTHORIZED");
    }

    @Test
    void queryAndHeaderAdminIdsCannotReplaceTheAuthenticatedPrincipal() throws Exception {
        var operator = login("OPERATOR");
        var disabled = login("STAFF");
        jdbc.update("UPDATE admins SET status = 'DISABLED' WHERE id = ?", disabled.id());
        assertError(getWithClaimedAdmin(URL, null, operator.id()), 401, "UNAUTHORIZED");
        assertError(getWithClaimedAdmin(COUNT, disabled.cookie(), operator.id()), 401, "UNAUTHORIZED");
        assertThat(okJson(getWithClaimedAdmin(URL, operator.cookie(), disabled.id())).isArray()).isTrue();
        assertThat(okJson(getWithClaimedAdmin(COUNT, operator.cookie(), disabled.id()))
                .get("pendingCreatorApplications").asLong()).isZero();
    }

    @Test
    void actualServerDistinguishesMissingEmptyAndRepeatedStatus() throws Exception {
        String cookie = login("OPERATOR").cookie();
        assertThat(okJson(get(URL, cookie)).isArray()).isTrue();
        for (String query : List.of("?status", "?status=", "?status=%20%20", "?status=PENDING&status=PENDING")) {
            assertError(get(URL + query, cookie), 400, "INVALID_INPUT");
        }
    }

    private List<Long> writeTableCounts() {
        return jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM creators) AS creators,
                       (SELECT count(*) FROM creator_status_histories) AS histories,
                       (SELECT count(*) FROM admin_action_logs) AS audit
                """, (result, row) -> List.of(result.getLong("creators"), result.getLong("histories"),
                        result.getLong("audit")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"OPERATOR", "SUPER_ADMIN"})
    void memberApplyAndAdminApprovalThroughHttp(String role) throws Exception {
        var admin = login(role);
        long user = member("ACTIVE");
        String login = memberCookie(user, true);
        String other = memberCookie(member("ACTIVE"), true);
        var beforeApply = okJson(get(MY_CREATOR, login));
        assertThat(beforeApply.get("status").asString()).isEqualTo("NONE");
        assertThat(beforeApply.get("application").isNull()).isTrue();
        assertThat(beforeApply.get("history").isEmpty()).isTrue();
        assertThat(beforeApply.get("feeRate").isNull()).isTrue();
        assertThat(beforeApply.get("account").get("accountNumberMasked").asString()).isEqualTo("********6789");
        assertThat(beforeApply.get("account").get("updatedAt").isNull()).isFalse();
        var submitted = write("POST", APPLY, FORM, login + "; " + admin.csrf(), cookieValue(admin.csrf()));
        assertThat(submitted.statusCode()).isEqualTo(201);
        assertThat(submitted.headers().firstValue("Location")).isEmpty();
        var pending = JSON.readTree(submitted.body());
        UUID id = UUID.fromString(pending.get("id").asString());
        assertThat(pending.get("status").asString()).isEqualTo("PENDING");
        assertThat(pending.get("channelUrl").isNull()).isTrue();
        assertThat(okJson(get(MY_CREATOR, login)).get("application")).isEqualTo(pending);
        assertThat(okJson(get(MY_CREATOR + "?userId=" + user, other)).get("status").asString()).isEqualTo("NONE");
        assertError(write("POST", APPLY, FORM, login + "; " + admin.csrf(), cookieValue(admin.csrf())), 409, "ALREADY_PENDING");
        assertThat(ids(okJson(get(URL, admin.cookie())))).containsExactly(id);
        assertThat(okJson(get(COUNT, admin.cookie())).get("pendingCreatorApplications").asLong()).isEqualTo(1);

        List<Long> before = writeTableCounts();
        var approved = okJson(review(admin, id.toString(), "{\"approve\":true,\"rejectReason\":null}"));
        assertThat(approved.get("status").asString()).isEqualTo("APPROVED");
        assertThat(approved.get("reviewable").asBoolean()).isFalse();
        assertThat(approved.get("reviewedAt").isString()).isTrue();
        assertThat(approved.get("rejectReason").isNull()).isTrue();
        assertThat(okJson(get(URL + "?status=REVIEWED", admin.cookie())).get(0)).isEqualTo(approved);
        assertThat(okJson(get(COUNT, admin.cookie())).get("pendingCreatorApplications").asLong()).isZero();
        assertThat(writeTableCounts()).containsExactly(before.get(0) + 1, before.get(1) + 1, before.get(2) + 1);
        var memberResult = get(MY_CREATOR, login);
        assertThat(memberResult.headers().firstValue("Cache-Control")).hasValueSatisfying(value -> assertThat(value).contains("no-store"));
        var approvedOverview = okJson(memberResult);
        assertThat(approvedOverview.get("status").asString()).isEqualTo("APPROVED");
        assertThat(approvedOverview.get("feeRate").decimalValue()).isEqualByComparingTo("0.30");
        assertThat(memberResult.body()).doesNotContain("110123456789", "userId", "reviewerAdminId", "gradeId",
                "creatorId", "email", "sessionKey");
        assertError(review(admin, id.toString(), "{\"approve\":true}"), 409, "ALREADY_REVIEWED");
        assertError(write("POST", APPLY, FORM, login + "; " + admin.csrf(), cookieValue(admin.csrf())), 409, "ALREADY_CREATOR");
        long grade = jdbc.queryForObject(
                "INSERT INTO creator_grades (name, fee_rate) VALUES (?, 0.10) RETURNING id", Long.class, "http-fee-" + user);
        gradeIds.add(grade);
        jdbc.update("UPDATE creators SET status='SUSPENDED', suspended_at=now(), grade_id=? WHERE user_id=?", grade, user);
        var suspended = okJson(get(MY_CREATOR, login));
        assertThat(suspended.get("status").asString()).isEqualTo("SUSPENDED");
        assertThat(suspended.get("application").get("status").asString()).isEqualTo("APPROVED");
        assertThat(suspended.get("account").get("accountNumberMasked").asString()).isEqualTo("********6789");
        assertThat(new BigDecimal(suspended.get("feeRate").asString())).isEqualByComparingTo("0.10");
        assertThat(suspended.has("gradeId")).isFalse();
        assertError(write("POST", APPLY, FORM, login + "; " + admin.csrf(), cookieValue(admin.csrf())), 409, "ALREADY_CREATOR");
    }

    @ParameterizedTest
    @ValueSource(strings = {"OPERATOR", "SUPER_ADMIN"})
    void rejectionKeepsPreviousRoundAndNewestFirstHistory(String role) throws Exception {
        var admin = login(role);
        long user = member("ACTIVE");
        long other = member("ACTIVE");
        String login = memberCookie(user, true);
        String form = FORM.replace("\"category\"", "\"userId\":" + other + ",\"category\"");
        var first = write("POST", APPLY, form, login + "; " + admin.csrf(), cookieValue(admin.csrf()));
        assertThat(first.statusCode()).isEqualTo(201);
        UUID oldId = UUID.fromString(JSON.readTree(first.body()).get("id").asString());
        assertThat(jdbc.queryForObject("SELECT user_id FROM creator_applications WHERE public_id=?", Long.class, oldId)).isEqualTo(user);
        String reason = "맛😀".repeat(100);
        assertError(review(admin, oldId.toString(), JSON.writeValueAsString(Map.of("approve", false, "rejectReason", reason + "맛"))),
                400, "INVALID_INPUT");
        List<Long> before = writeTableCounts();
        var rejected = okJson(review(admin, oldId.toString(), JSON.writeValueAsString(
                Map.of("approve", false, "rejectReason", "\u00A0" + reason + "\u0085"))));
        assertThat(rejected.get("status").asString()).isEqualTo("REJECTED");
        assertThat(rejected.get("rejectReason").asString()).isEqualTo(reason);
        assertThat(rejected.get("reviewable").asBoolean()).isFalse();
        assertThat(writeTableCounts()).containsExactly(before.get(0), before.get(1), before.get(2) + 1);
        assertThat(okJson(get(MY_CREATOR, login)).get("status").asString()).isEqualTo("REJECTED");

        var second = write("POST", APPLY, FORM, login + "; " + admin.csrf(), cookieValue(admin.csrf()));
        assertThat(second.statusCode()).isEqualTo(201);
        UUID newId = UUID.fromString(JSON.readTree(second.body()).get("id").asString());
        assertThat(newId).isNotEqualTo(oldId);
        assertError(review(admin, oldId.toString(), "{\"approve\":true}"), 409, "ALREADY_REVIEWED");
        var overview = okJson(get(MY_CREATOR, login));
        assertThat(ids(overview.get("history"))).containsExactly(newId, oldId);
        assertThat(overview.get("history").get(1).get("rejectReason").asString()).isEqualTo(reason);
        assertThat(overview.get("application").get("reviewedAt").isNull()).isTrue();
        assertThat(ids(okJson(get(URL, admin.cookie())))).containsExactly(newId);
        assertThat(ids(okJson(get(URL + "?status=REVIEWED", admin.cookie())))).containsExactly(oldId);
        assertThat(okJson(get(COUNT, admin.cookie())).get("pendingCreatorApplications").asLong()).isEqualTo(1);
    }

    private String memberCookie(long member, boolean agree) {
        if (agree) {
            jdbc.update("""
                    INSERT INTO user_terms_agreements(user_id,terms_id,agreed_at)
                    SELECT ?,id,now() FROM terms WHERE is_required
                    """, member);
        }
        return AuthCookies.ACCESS_TOKEN + "=" + tokens.issue(member).accessToken();
    }

    @Test
    void rejectsInvalidReviewPathAndStrictJsonWithoutChangingTheRound() throws Exception {
        var admin = login("OPERATOR");
        UUID id = application(member("ACTIVE"), "PENDING", TIE, admin.id(), false);
        for (String invalid : List.of("not-a-uuid", "42", "1-1-1-1-1")) {
            assertError(review(admin, invalid, "{\"approve\":true}"), 400, "INVALID_INPUT");
        }
        assertError(review(admin, UUID.randomUUID().toString(), "{\"approve\":true}"), 404, "CREATOR_APPLICATION_NOT_FOUND");
        assertThat(write("POST", URL + "/" + id, "{\"approve\":true}", admin.cookie() + "; " + admin.csrf(),
                cookieValue(admin.csrf())).statusCode()).isEqualTo(405);
        for (String invalid : List.of("", "{", "[]", "{}", "{\"approve\":null}", "{\"approve\":1}",
                "{\"approve\":0}", "{\"approve\":\"true\"}", "{\"approve\":\"false\"}", "{\"approve\":\"\"}",
                "{\"approve\":[]}", "{\"approve\":{}}", "{\"approve\":true,\"approve\":false}",
                "{\"approve\":true,\"rejectReason\":\"\"}", "{\"approve\":true,\"rejectReason\":\" \"}",
                "{\"approve\":true,\"rejectReason\":\"사유\"}", "{\"approve\":false}",
                "{\"approve\":false,\"rejectReason\":null}", "{\"approve\":false,\"rejectReason\":\"\"}",
                "{\"approve\":false,\"rejectReason\":\"  \"}", "{\"approve\":false,\"rejectReason\":1}",
                "{\"approve\":false,\"rejectReason\":true}", "{\"approve\":false,\"rejectReason\":[]}",
                "{\"approve\":false,\"rejectReason\":{}}", "{\"approve\":true,\"rejectReason\":null,\"rejectReason\":null}")) {
            assertError(review(admin, id.toString(), invalid), 400, "INVALID_INPUT");
        }
        assertThat(ids(okJson(get(URL, admin.cookie())))).containsExactly(id);
    }

    @Test
    void csrfAndLoginChecksRunBeforeReviewing() throws Exception {
        var operator = login("OPERATOR");
        var cs = login("STAFF");
        var disabled = login("SUPER_ADMIN");
        var expired = login("OPERATOR");
        jdbc.update("UPDATE admins SET status='DISABLED' WHERE id=?", disabled.id());
        TomcatWebServer server = (TomcatWebServer) webContext.getWebServer();
        Context context = (Context) server.getTomcat().getHost().findChild(webContext.getServletContext().getContextPath());
        context.getManager().findSession(cookieValue(expired.cookie())).expire();
        UUID id = application(member("ACTIVE"), "PENDING", TIE, operator.id(), false);
        String body = "{\"approve\":true,\"adminId\":" + operator.id() + "}";
        String path = URL + "/" + id;
        var before = writeTableCounts();
        assertError(review(cs, id.toString(), body), 403, "FORBIDDEN");
        assertError(review(cs, id.toString(), "{\"approve\":false,\"rejectReason\":\"사유\"}"), 403, "FORBIDDEN");
        assertError(review(disabled, id.toString(), body), 401, "UNAUTHORIZED");
        assertError(review(expired, id.toString(), body), 401, "UNAUTHORIZED");
        assertError(write("PATCH", path, body, operator.csrf(), cookieValue(operator.csrf())), 401, "UNAUTHORIZED");
        String member = memberCookie(member("ACTIVE"), true);
        assertError(write("PATCH", path, body, member + "; " + operator.csrf(), cookieValue(operator.csrf())), 403, "FORBIDDEN");
        assertError(write("PATCH", path, body, operator.cookie(), null), 403, "INVALID_CSRF_TOKEN");
        assertError(write("PATCH", path, body, operator.cookie() + "; " + operator.csrf(), "wrong"), 403, "INVALID_CSRF_TOKEN");
        assertError(write("PATCH", path, body, operator.cookie() + "; " + operator.csrf(), cookieValue(cs.csrf())),
                403, "INVALID_CSRF_TOKEN");
        var spoofed = withCookie(request(path + "?adminId=" + operator.id()), cs.cookie() + "; " + cs.csrf())
                .header("Content-Type", "application/json").header("X-Admin-Id", Long.toString(operator.id()))
                .header("X-XSRF-TOKEN", cookieValue(cs.csrf())).method("PATCH", HttpRequest.BodyPublishers.ofString(body));
        assertError(send(spoofed), 403, "FORBIDDEN");
        assertThat(writeTableCounts()).isEqualTo(before);
        assertThat(ids(okJson(get(URL, operator.cookie())))).containsExactly(id);
    }

    @Test
    void memberAuthTermsAndCsrfApplyToTheNewRoutes() throws Exception {
        var admin = login("OPERATOR");
        String csrf = admin.csrf();
        String value = cookieValue(csrf);
        long activeUser = member("ACTIVE");
        String member = memberCookie(activeUser, true);
        String withoutTerms = memberCookie(member("ACTIVE"), false);
        assertError(write("POST", APPLY, FORM, csrf, value), 401, "UNAUTHORIZED");
        assertError(write("POST", APPLY, FORM, admin.cookie() + "; " + csrf, value), 401, "UNAUTHORIZED");
        var pastCodec = new JwtCodec(jwtProperties, Clock.offset(Clock.systemUTC(), Duration.ofHours(-1)));
        String expired = pastCodec.encode(JwtCodec.TokenType.ACCESS, Long.toString(activeUser), Map.of(), Duration.ofMinutes(5));
        assertError(write("POST", APPLY, FORM, AuthCookies.ACCESS_TOKEN + "=" + expired + "; " + csrf, value), 401, "UNAUTHORIZED");
        long pendingTerms = jdbc.queryForObject("""
                INSERT INTO terms(type,version,title,content_url,is_required,effective_at,requires_reconsent)
                VALUES ('PRIVACY','step8-test','개인정보 새 버전','/terms/privacy',TRUE,now() - interval '1 minute',TRUE)
                RETURNING id
                """, Long.class);
        try {
            assertError(write("POST", APPLY, FORM, withoutTerms + "; " + csrf, value), 403, "TERMS_RECONSENT_REQUIRED");
            assertError(get(MY_CREATOR, withoutTerms), 403, "TERMS_RECONSENT_REQUIRED");
            assertThat(write("POST", "/me/agreements", "{\"agreedTerms\":[\"SERVICE\",\"PRIVACY\"]}",
                    withoutTerms + "; " + csrf, value).statusCode()).isEqualTo(200);
            assertThat(okJson(get(MY_CREATOR, withoutTerms)).get("status").asString()).isEqualTo("NONE");
            assertThat(apply(admin, withoutTerms, FORM).statusCode()).isEqualTo(201);
        } finally {
            jdbc.update("DELETE FROM user_terms_agreements WHERE terms_id=?", pendingTerms);
            jdbc.update("DELETE FROM terms WHERE id=?", pendingTerms);
        }
        assertError(write("POST", APPLY, FORM, member + "; " + csrf, "wrong"), 403, "INVALID_CSRF_TOKEN");
        assertError(get(MY_CREATOR, null), 401, "UNAUTHORIZED");
        for (String status : List.of("SUSPENDED", "BANNED", "WITHDRAWN_PENDING", "WITHDRAWN")) {
            long id = member("ACTIVE");
            String blocked = memberCookie(id, true);
            jdbc.update("UPDATE users SET status=? WHERE id=?", status, id);
            assertError(write("POST", APPLY, FORM, blocked + "; " + csrf, value), 401, "UNAUTHORIZED");
        }
    }

    @Test
    void rejectsImpossibleReviewsAndRollsBackWhenAuditInsertFails() throws Exception {
        var admin = login("OPERATOR");
        var sanctioned = application(member("SUSPENDED"), "PENDING", TIE, admin.id(), false);
        var redacted = application(member("ACTIVE"), "PENDING", TIE, admin.id(), true);
        assertError(review(admin, sanctioned.toString(), "{\"approve\":true}"), 409, "CREATOR_APPLICATION_NOT_REVIEWABLE");
        assertError(review(admin, redacted.toString(), "{\"approve\":false,\"rejectReason\":\"사유\"}"),
                409, "CREATOR_APPLICATION_NOT_REVIEWABLE");
        var valid = application(member("ACTIVE"), "PENDING", TIE, admin.id(), false);
        long internalId = jdbc.queryForObject("SELECT id FROM creator_applications WHERE public_id=?", Long.class, valid);
        List<Long> before = writeTableCounts();
        jdbc.execute("ALTER TABLE admin_action_logs ADD CONSTRAINT ck_step8_test_audit CHECK (target_id <> "
                + internalId + " OR target_type <> 'CREATOR_APPLICATION') NOT VALID");
        try {
            assertError(review(admin, valid.toString(), "{\"approve\":true}"), 500, "INTERNAL_SERVER_ERROR");
        } finally {
            jdbc.execute("ALTER TABLE admin_action_logs DROP CONSTRAINT ck_step8_test_audit");
        }
        assertThat(writeTableCounts()).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT status FROM creator_applications WHERE public_id=?", String.class, valid))
                .isEqualTo("PENDING");
    }

    private HttpResponse<String> review(AdminSession admin, String id, String body) throws Exception {
        return write("PATCH", URL + "/" + id, body, admin.cookie() + "; " + admin.csrf(), cookieValue(admin.csrf()));
    }

    @Test
    void validatesMemberJsonAndDomainInputOverHttp() throws Exception {
        var admin = login("OPERATOR");
        long id = member("ACTIVE");
        String login = memberCookie(id, true);
        for (Map<String, Object> invalid : List.<Map<String, Object>>of(
                Map.of("category", "UNKNOWN"), Map.of("category", 7), Map.of("category", ""),
                Map.of("intro", ""), Map.of("intro", "         "), Map.of("intro", "123456789"),
                Map.of("intro", true), Map.of("plan", " "), Map.of("plan", List.of()),
                Map.of("channelUrl", Map.of()), Map.of("channelUrl", "ftp://example.invalid"),
                Map.of("channelUrl", "/path"), Map.of("channelUrl", "https:///path"))) {
            var fields = new java.util.HashMap<String, Object>(Map.of(
                    "category", "CAFE", "intro", "1234567890", "plan", "활동 계획"));
            fields.putAll(invalid);
            assertError(apply(admin, login, JSON.writeValueAsString(fields)), 400, "INVALID_INPUT");
        }
        for (String missing : List.of(
                "{\"intro\":\"1234567890\",\"plan\":\"계획\"}",
                "{\"category\":\"CAFE\",\"plan\":\"계획\"}",
                "{\"category\":\"CAFE\",\"intro\":\"1234567890\"}")) {
            assertError(apply(admin, login, missing), 400, "INVALID_INPUT");
        }
        for (String category : List.of("CAFE", "FOOD", "TRAVEL", "CULTURE", "ETC")) {
            String url = switch (category) {
                case "CAFE" -> "null";
                case "FOOD" -> "\"\"";
                case "TRAVEL" -> "\"http://example.invalid/a\"";
                default -> "\"https://example.invalid/a\"";
            };
            String body = "{\"category\":\"" + category
                    + "\",\"intro\":\"1234567890\",\"plan\":\"활동 계획\",\"channelUrl\":" + url + "}";
            var response = apply(admin, memberCookie(member("ACTIVE"), true), body);
            assertThat(response.statusCode()).isEqualTo(201);
            var application = JSON.readTree(response.body());
            assertThat(application.get("category").asString()).isEqualTo(category);
            assertThat(application.get("channelUrl")).isEqualTo(JSON.readTree(category.equals("FOOD") ? "null" : url));
            assertThat(response.body()).doesNotContain("userId", "reviewerAdminId", "email", "feeRate");
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void concurrentHttpReviewHasOneWinnerAndOneAudit(boolean bothApprove) throws Exception {
        var first = login("OPERATOR");
        var second = login("SUPER_ADMIN");
        UUID id = application(member("ACTIVE"), "PENDING", TIE, first.id(), false);
        List<Long> before = writeTableCounts();
        var start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var a = executor.submit(() -> { start.await(); return review(first, id.toString(), "{\"approve\":true}"); });
            String secondBody = bothApprove ? "{\"approve\":true}" : "{\"approve\":false,\"rejectReason\":\"보완 필요\"}";
            var b = executor.submit(() -> { start.await(); return review(second, id.toString(), secondBody); });
            start.countDown();
            var one = a.get(20, TimeUnit.SECONDS);
            var two = b.get(20, TimeUnit.SECONDS);
            assertThat(List.of(one.statusCode(), two.statusCode())).containsExactlyInAnyOrder(200, 409);
            assertError(one.statusCode() == 409 ? one : two, 409, "ALREADY_REVIEWED");
        }
        String decision = jdbc.queryForObject("SELECT status FROM creator_applications WHERE public_id=?", String.class, id);
        long qualification = "APPROVED".equals(decision) ? 1 : 0;
        assertThat(writeTableCounts()).containsExactly(before.get(0) + qualification,
                before.get(1) + qualification, before.get(2) + 1);
    }

    @Test
    void failedReviewResponseQueryRollsBackAllWrites() throws Exception {
        var admin = login("OPERATOR");
        UUID id = application(member("ACTIVE"), "PENDING", TIE, admin.id(), false);
        List<Long> before = writeTableCounts();
        doAnswer(call -> {
            assertThat(writeTableCounts()).containsExactly(before.get(0) + 1, before.get(1) + 1, before.get(2) + 1);
            assertThat(jdbc.queryForObject("SELECT status FROM creator_applications WHERE public_id=?", String.class, id))
                    .isEqualTo("APPROVED");
            throw new DataAccessResourceFailureException("fixture-sensitive-query-details");
        }).when(reviewQueries).findReviewed(id);

        var failure = review(admin, id.toString(), "{\"approve\":true}");
        assertError(failure, 500, "INTERNAL_SERVER_ERROR");
        assertThat(failure.body()).doesNotContain("fixture-sensitive-query-details");
        assertThat(writeTableCounts()).isEqualTo(before);
        assertThat(ids(okJson(get(URL, admin.cookie())))).containsExactly(id);
    }

    private HttpResponse<String> apply(AdminSession admin, String memberLogin, String body) throws Exception {
        return write("POST", APPLY, body, memberLogin + "; " + admin.csrf(), cookieValue(admin.csrf()));
    }

    private HttpResponse<String> write(String method, String path, String body, String cookies, String csrf)
            throws Exception {
        var request = withCookie(request(path), cookies).header("Content-Type", "application/json");
        if (csrf != null) {
            request.header("X-XSRF-TOKEN", csrf);
        }
        return send(request.method(method, HttpRequest.BodyPublishers.ofString(body)));
    }

    private long member(String status) {
        String username = "creator" + UUID.randomUUID().toString().substring(0, 10);
        OffsetDateTime deletedAt = status.equals("WITHDRAWN") ? TIE.minusDays(1) : null;
        long id = jdbc.queryForObject("""
                INSERT INTO users(username, display_name, email, status, deleted_at)
                VALUES (?, '예시 사용자', ?, ?, ?) RETURNING id
                """, Long.class, username, username + "@example.invalid", status, deletedAt);
        memberIds.add(id);
        payoutAccounts.save(id, new SaveCommand("국민은행", "110123456789", "테스트"));
        return id;
    }

    private UUID application(long memberId, String status, OffsetDateTime submittedAt, long adminId, boolean redacted) {
        boolean decided = !status.equals("PENDING");
        return jdbc.queryForObject("""
                INSERT INTO creator_applications(user_id, category, intro, plan, status, submitted_at,
                                                 reviewer_admin_id, reviewed_at, rejection_reason, redacted_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING public_id
                """, UUID.class, memberId, redacted ? null : "FOOD", redacted ? null : "지역 맛집을 소개합니다.",
                redacted ? null : "가게를 찾아 컬렉션을 만들 계획입니다.", status, submittedAt,
                decided ? adminId : null, decided ? submittedAt.plusHours(1) : null,
                status.equals("REJECTED") && !redacted ? "활동 계획을 보완해 주세요." : null,
                redacted ? submittedAt.plusDays(1) : null);
    }

    private AdminSession login(String role) throws Exception {
        String username = "admin" + UUID.randomUUID();
        String password = UUID.randomUUID().toString();
        long id = jdbc.queryForObject("""
                INSERT INTO admins(username,password_hash,role,status) VALUES (?,?,?,'ACTIVE') RETURNING id
                """, Long.class, username, new BCryptPasswordEncoder().encode(password), role);
        adminIds.add(id);

        var csrf = get("/admin/auth/csrf", null);
        assertThat(csrf.statusCode()).isEqualTo(204);
        String csrfCookie = cookie(csrf, "XSRF-TOKEN");
        var request = request("/admin/auth/login").header("Cookie", csrfCookie)
                .header("X-XSRF-TOKEN", cookieValue(csrfCookie)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of(
                        "username", username, "password", password))));
        var response = send(request);
        assertThat(okJson(response).get("role").asString()).isEqualTo(role);
        return new AdminSession(id, cookie(response, SESSION_COOKIE), csrfCookie);
    }

    private HttpResponse<String> get(String path, String sessionCookie) throws Exception {
        return send(withCookie(request(path), sessionCookie).GET());
    }

    private HttpResponse<String> getWithClaimedAdmin(String path, String sessionCookie, long claimed) throws Exception {
        return send(withCookie(request(path + "?adminId=" + claimed), sessionCookie)
                .header("X-Admin-Id", Long.toString(claimed)).GET());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path))
                .header("Accept", "application/json").timeout(Duration.ofSeconds(15));
    }

    private static HttpRequest.Builder withCookie(HttpRequest.Builder request, String cookie) {
        return cookie == null ? request : request.header("Cookie", cookie);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static JsonNode okJson(HttpResponse<String> response) {
        assertThat(response.statusCode()).as("HTTP status for %s", response.uri().getPath()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).isEqualTo(status);
        JsonNode body = JSON.readTree(response.body());
        assertThat(body.get("status").asInt()).isEqualTo(status);
        assertThat(body.get("code").asString()).isEqualTo(code);
        assertThat(body.get("message").asString()).isNotBlank();
    }

    private static String cookie(HttpResponse<String> response, String name) {
        return response.headers().allValues("Set-Cookie").stream().filter(value -> value.startsWith(name + "="))
                .findFirst().orElseThrow().split(";", 2)[0];
    }

    private static String cookieValue(String cookie) {
        return cookie.split("=", 2)[1];
    }

    private static List<UUID> ids(JsonNode array) {
        assertThat(array.isArray()).isTrue();
        List<UUID> ids = new ArrayList<>();
        for (JsonNode row : array) {
            ids.add(UUID.fromString(row.get("id").asString()));
        }
        return ids;
    }

    private record AdminSession(long id, String cookie, String csrf) { }
}
