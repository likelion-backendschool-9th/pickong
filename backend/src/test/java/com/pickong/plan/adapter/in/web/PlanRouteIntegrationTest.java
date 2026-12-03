package com.pickong.plan.adapter.in.web;

import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * GET /plans/{planId}/route-suggestion (#395): 실제 보안 필터, 일정 조회 SQL, 직선거리 이동 시간 표, 순서 최적화를 함께 확인합니다.
 * 장소는 위도 37.5 한 줄 위에 두어 이동 시간을 손으로 셀 수 있게 했습니다(경도 0.01° ≈ 15분, 0.02° ≈ 19분, 0.03° ≈ 22분).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class PlanRouteIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long other;
    private long a;
    private long b;
    private long c;
    private long d;

    @BeforeEach
    void setUp() {
        me = insertUser();
        other = insertUser();
        a = insertPlace("A", 127.00);
        b = insertPlace("B", 127.03);
        c = insertPlace("C", 127.01);
        d = insertPlace("D", 127.02);
    }

    @Test
    @DisplayName("1번에서 출발해 가장 짧은 순서를 추천: A → C → D → B, 이동 56분 → 45분. DB는 바꾸지 않음")
    void suggests() throws Exception {
        String planId = createPlan(item(a, null), item(b, null), item(c, null), item(d, null));
        List<String> ids = itemIds(planId);

        suggestion(me, planId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemIds", contains(ids.get(0), ids.get(2), ids.get(3), ids.get(1))))
                .andExpect(jsonPath("$.currentMinutes").value(56))
                .andExpect(jsonPath("$.suggestedMinutes").value(45))
                .andExpect(jsonPath("$.improved").value(true))
                .andExpect(jsonPath("$.estimated").value(true));

        detail(me, planId).andExpect(jsonPath("$.items[*].id", contains(ids.toArray())));
    }

    @Test
    @DisplayName("고정 시간이 있는 장소끼리는 시간 순서를 지킨다")
    void keepsFixedTimeOrder() throws Exception {
        // B(11:00)가 D(12:00)보다 먼저여야 함 → A → C → B → D (15 + 19 + 15 = 49분)
        String planId = createPlan(item(a, null), item(d, "12:00"), item(c, null), item(b, "11:00"));
        List<String> ids = itemIds(planId);

        suggestion(me, planId)
                .andExpect(jsonPath("$.itemIds", contains(ids.get(0), ids.get(2), ids.get(3), ids.get(1))))
                .andExpect(jsonPath("$.suggestedMinutes").value(49));
    }

    @Test
    @DisplayName("지금 순서가 고정 시간 순서를 어겼으면 이동이 더 길어져도 시간 순서를 지킨 순서를 추천한다")
    void fixesBrokenFixedTimeOrder() throws Exception {
        // 지금 A → C(12:00) → D(11:00) = 30분이 더 짧지만 시간 순서가 어긋남 → A → D → C = 34분
        String planId = createPlan(item(a, null), item(c, "12:00"), item(d, "11:00"));
        List<String> ids = itemIds(planId);

        suggestion(me, planId)
                .andExpect(jsonPath("$.itemIds", contains(ids.get(0), ids.get(2), ids.get(1))))
                .andExpect(jsonPath("$.currentMinutes").value(30))
                .andExpect(jsonPath("$.suggestedMinutes").value(34))
                .andExpect(jsonPath("$.improved").value(true));
    }

    @Test
    @DisplayName("이미 가장 짧은 순서면 지금 순서 그대로, improved=false")
    void alreadyShortest() throws Exception {
        String planId = createPlan(item(a, null), item(c, null), item(d, null), item(b, null));
        List<String> ids = itemIds(planId);

        suggestion(me, planId)
                .andExpect(jsonPath("$.itemIds", contains(ids.toArray())))
                .andExpect(jsonPath("$.currentMinutes").value(45))
                .andExpect(jsonPath("$.suggestedMinutes").value(45))
                .andExpect(jsonPath("$.improved").value(false));
    }

    @Test
    @DisplayName("장소가 없는 일정도 200 (빈 목록, 0분)")
    void empty() throws Exception {
        String planId = createPlan();

        suggestion(me, planId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemIds").isEmpty())
                .andExpect(jsonPath("$.currentMinutes").value(0))
                .andExpect(jsonPath("$.improved").value(false));
    }

    @Test
    @DisplayName("남의 일정 · 없는 일정 · 형식이 틀린 id는 404 PLAN_NOT_FOUND, 비로그인은 401")
    void notFound() throws Exception {
        String planId = createPlan(item(a, null), item(b, null), item(c, null));

        suggestion(other, planId).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PLAN_NOT_FOUND"));
        suggestion(me, UUID.randomUUID().toString()).andExpect(status().isNotFound());
        suggestion(me, "nope").andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PLAN_NOT_FOUND"));
        mvc.perform(get("/api/v1/plans/" + planId + "/route-suggestion").servletPath("/api/v1"))
                .andExpect(status().isUnauthorized());
    }

    // ── helpers ──────────────────────────────

    private ResultActions suggestion(long userId, String planId) throws Exception {
        return mvc.perform(get("/api/v1/plans/" + planId + "/route-suggestion").servletPath("/api/v1")
                .with(authentication(member(userId))));
    }

    private ResultActions detail(long userId, String planId) throws Exception {
        return mvc.perform(get("/api/v1/plans/" + planId).servletPath("/api/v1").with(authentication(member(userId))));
    }

    private String createPlan(String... items) throws Exception {
        String body = "{\"title\":\"일정\",\"date\":\"2026-12-12\",\"items\":[" + String.join(",", items) + "]}";
        String response = mvc.perform(post("/api/v1/plans").servletPath("/api/v1").with(csrf()).with(authentication(member(me)))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    private List<String> itemIds(String planId) throws Exception {
        return JsonPath.read(detail(me, planId).andReturn().getResponse().getContentAsString(), "$.items[*].id");
    }

    private String item(long placeId, String fixedTime) {
        return "{\"placeId\":\"%s\",\"fixedTime\":%s}".formatted(pid(placeId), fixedTime == null ? "null" : "\"" + fixedTime + "\"");
    }

    private String pid(long placeId) {
        return jdbc.queryForObject("SELECT CAST(public_id AS TEXT) FROM places WHERE id = ?", String.class, placeId);
    }

    private long insertUser() {
        String username = "r" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private long insertPlace(String name, double longitude) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility)
                VALUES ('SYSTEM', ?, ST_SetSRID(ST_MakePoint(?, 37.5), 4326)::geography, 'CAFE', 'PUBLIC')
                RETURNING id
                """, Long.class, name, longitude);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
