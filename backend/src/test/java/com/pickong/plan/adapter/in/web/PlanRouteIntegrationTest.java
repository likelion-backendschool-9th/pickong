package com.pickong.plan.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.domain.GeoPoint;
import com.pickong.common.security.LoginUser;
import com.pickong.plan.application.port.in.PlanCommandUseCase;
import com.pickong.route.application.port.out.WalkingRoutePort;
import com.pickong.route.application.port.out.WalkingRouteResult;
import com.pickong.route.domain.vo.TravelLeg;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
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

    @Autowired
    PlanCommandUseCase planCommandUseCase;

    /** 실제 카카오를 부르지 않게 바꿉니다. 기본(enabled=false)은 키가 없는 것과 같아 모두 직선거리 어림값입니다 */
    @MockitoBean
    WalkingRoutePort walking;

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

    @Test
    @DisplayName("구간 (#405): 보낸 순서대로 구간별 시간 · 거리 · 경로. 키가 없으면 직선거리 어림값(두 점)")
    void legs() throws Exception {
        String planId = createPlan(item(a, null), item(b, null), item(c, null), item(d, null));
        List<String> ids = itemIds(planId);

        legs(me, planId, ids.get(0), ids.get(2), ids.get(3), ids.get(1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.legs", hasSize(3)))
                .andExpect(jsonPath("$.legs[0].fromItemId").value(ids.get(0)))
                .andExpect(jsonPath("$.legs[0].toItemId").value(ids.get(2)))
                .andExpect(jsonPath("$.legs[0].minutes").value(15))
                .andExpect(jsonPath("$.legs[0].estimated").value(true))
                .andExpect(jsonPath("$.legs[0].path", hasSize(2)))
                .andExpect(jsonPath("$.legs[0].path[0].lat").value(37.5))
                .andExpect(jsonPath("$.legs[0].path[0].lng").value(127.0))
                .andExpect(jsonPath("$.totalMinutes").value(45))
                .andExpect(jsonPath("$.estimated").value(true));
    }

    @Test
    @DisplayName("구간: 항목이 빠졌거나 · 겹치거나 · 이 일정의 항목이 아니면 400 PLAN_ITEM_NOT_FOUND, 남의 일정은 404")
    void legsRejectsWrongItems() throws Exception {
        String planId = createPlan(item(a, null), item(b, null), item(c, null));
        List<String> ids = itemIds(planId);

        legs(me, planId, ids.get(0), ids.get(1)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PLAN_ITEM_NOT_FOUND"));
        legs(me, planId, ids.get(0), ids.get(1), ids.get(1)).andExpect(jsonPath("$.code").value("PLAN_ITEM_NOT_FOUND"));
        legs(me, planId, ids.get(0), ids.get(1), "999999999").andExpect(jsonPath("$.code").value("PLAN_ITEM_NOT_FOUND"));
        legs(me, planId, ids.get(0), ids.get(1), "nope").andExpect(jsonPath("$.code").value("PLAN_ITEM_NOT_FOUND"));
        legs(other, planId, ids.toArray(String[]::new)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLAN_NOT_FOUND"));
    }

    @Test
    @DisplayName("도보 길찾기가 되면 실제 도보 시간으로 순서를 정하고, 구간에 실제 경로를 준다")
    void walksWhenAvailable() throws Exception {
        // 다른 테스트의 캐시와 겹치지 않게 다른 줄(위도 37.6)에 둠. 직선으로는 W → X → Y가 가깝지만
        // X를 지나는 길이 막혀 W → X가 아주 오래 걸린다고 답하면, W → Y → X가 더 짧아짐
        long w = insertPlace("W", 127.000, 37.6);
        long x = insertPlace("X", 127.005, 37.6);
        long y = insertPlace("Y", 127.010, 37.6);
        GeoPoint pw = new GeoPoint(37.6, 127.000);
        GeoPoint px = new GeoPoint(37.6, 127.005);
        GeoPoint py = new GeoPoint(37.6, 127.010);
        GeoPoint bend = new GeoPoint(37.601, 127.005);
        when(walking.enabled()).thenReturn(true);
        when(walking.walk(any(), any())).thenAnswer(call -> {
            GeoPoint from = call.getArgument(0);
            GeoPoint to = call.getArgument(1);
            boolean wx = (from.equals(pw) && to.equals(px)) || (from.equals(px) && to.equals(pw));
            return WalkingRouteResult.found(new TravelLeg(wx ? 60 : 8, 600, false, List.of(from, bend, to)));
        });
        String planId = createPlan(item(w, null), item(x, null), item(y, null));
        List<String> ids = itemIds(planId);

        suggestion(me, planId)
                .andExpect(jsonPath("$.itemIds", contains(ids.get(0), ids.get(2), ids.get(1))))
                .andExpect(jsonPath("$.currentMinutes").value(68))
                .andExpect(jsonPath("$.suggestedMinutes").value(16))
                .andExpect(jsonPath("$.estimated").value(false))
                .andExpect(jsonPath("$.walkingLimited").value(false));
        legs(me, planId, ids.get(0), ids.get(2), ids.get(1))
                .andExpect(jsonPath("$.totalMinutes").value(16))
                .andExpect(jsonPath("$.estimated").value(false))
                .andExpect(jsonPath("$.legs[0].path", hasSize(3)))
                .andExpect(jsonPath("$.legs[0].path[1].lat").value(37.601));
    }

    @Test
    @DisplayName("하루 제한 (#416): 카카오를 새로 불러야 한 추천만 세고, 5번을 다 쓰면 부르지 않고 어림값 + walkingLimited")
    void dailyWalkingLimit() throws Exception {
        AtomicInteger calls = walkingAnswersEightMinutes();
        // 일정마다 서로 다른 줄(위도)에 두어 캐시가 겹치지 않게 합니다
        List<String> plans = new ArrayList<>();
        for (int k = 0; k < 6; k++) {
            plans.add(lineOfThree(37.70 + k * 0.01));
        }

        for (int k = 0; k < 5; k++) {
            suggestion(me, plans.get(k)).andExpect(jsonPath("$.walkingLimited").value(false))
                    .andExpect(jsonPath("$.estimated").value(false));
        }
        int afterFive = calls.get();
        suggestion(me, plans.get(5))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.walkingLimited").value(true))
                .andExpect(jsonPath("$.estimated").value(true));
        assertThat(calls.get()).as("다 쓰면 부르지 않음").isEqualTo(afterFive);
        assertThat(usesOf(me)).isEqualTo(5);

        // 캐시만으로 끝나는 추천은 세지 않고, 제한을 다 써도 실제 도보로 나옴
        suggestion(me, plans.get(0)).andExpect(jsonPath("$.walkingLimited").value(false))
                .andExpect(jsonPath("$.estimated").value(false));
        // 구간은 카카오를 부르지 않음 (제한을 우회하지 못함)
        List<String> ids = itemIds(plans.get(5));
        legs(me, plans.get(5), ids.toArray(String[]::new)).andExpect(jsonPath("$.estimated").value(true));
        assertThat(calls.get()).isEqualTo(afterFive);
        assertThat(usesOf(me)).isEqualTo(5);

        // 다른 회원은 따로 셈
        String otherPlan = lineOfThree(37.80, other);
        suggestion(other, otherPlan).andExpect(jsonPath("$.walkingLimited").value(false));
    }

    @Test
    @DisplayName("하루 제한: 카카오 호출이 모두 실패하면(장애 · 시간 초과) 그 추천은 세지 않는다")
    void failedCallsDoNotCount() throws Exception {
        when(walking.enabled()).thenReturn(true);
        when(walking.walk(any(), any())).thenReturn(WalkingRouteResult.failed());

        suggestion(me, lineOfThree(37.95))
                .andExpect(jsonPath("$.walkingLimited").value(false))
                .andExpect(jsonPath("$.estimated").value(true));
        assertThat(usesOf(me)).isZero();
    }

    @Test
    @DisplayName("하루 제한: 어제 이력은 세지 않고, 셀 때 지운다")
    void dailyLimitResetsByKoreanDay() throws Exception {
        walkingAnswersEightMinutes();
        for (int k = 0; k < 5; k++) {
            jdbc.update("INSERT INTO plan_route_walking_uses (user_id, used_at) VALUES (?, now() - interval '1 day' - interval '1 hour')", me);
        }

        suggestion(me, lineOfThree(37.90)).andExpect(jsonPath("$.walkingLimited").value(false));
        assertThat(usesOf(me)).as("지난날 이력은 지우고 오늘 1번만 남음").isEqualTo(1);
    }

    @Test
    @DisplayName("저장 (#418): 추천 후 순서를 저장하면 이어지는 실제 도보 구간이 일정에 남고 응답 routeLegs에 나옴")
    void savesWalkedLegsWithOrder() throws Exception {
        walkingAnswersEightMinutes();
        String planId = lineOfThree(38.00);
        List<String> ids = itemIds(planId);
        suggestion(me, planId).andExpect(jsonPath("$.estimated").value(false));

        // 순서 저장: 1 → 3 → 2
        save(planId, ids.get(0), ids.get(2), ids.get(1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.routeLegs", hasSize(2)))
                .andExpect(jsonPath("$.routeLegs[0].fromItemId").value(ids.get(0)))
                .andExpect(jsonPath("$.routeLegs[0].toItemId").value(ids.get(2)))
                .andExpect(jsonPath("$.routeLegs[0].minutes").value(8))
                .andExpect(jsonPath("$.routeLegs[0].path", hasSize(2)))
                .andExpect(jsonPath("$.routeLegs[1].fromItemId").value(ids.get(2)))
                .andExpect(jsonPath("$.routeLegs[1].toItemId").value(ids.get(1)));
        assertThat(savedLegs(planId)).isEqualTo(2);

        // 다시 저장: 1 → 2 → 3. 더는 이어지지 않는 1-3 구간은 지우고 1-2 · 2-3만 남김
        save(planId, ids.get(0), ids.get(1), ids.get(2))
                .andExpect(jsonPath("$.routeLegs[*].toItemId", contains(ids.get(1), ids.get(2))));
        assertThat(savedLegs(planId)).isEqualTo(2);
        detail(me, planId).andExpect(jsonPath("$.routeLegs", hasSize(2)));
    }

    @Test
    @DisplayName("저장: 만료된 구간은 보이지 않고, 항목을 빼면 그 구간도 지워짐")
    void savedLegsExpireAndFollowItems() throws Exception {
        walkingAnswersEightMinutes();
        String planId = lineOfThree(38.10);
        List<String> ids = itemIds(planId);
        suggestion(me, planId);
        save(planId, ids.get(0), ids.get(1), ids.get(2)).andExpect(jsonPath("$.routeLegs", hasSize(2)));

        jdbc.update("""
                UPDATE plan_route_legs SET expires_at = now() - interval '1 second'
                 WHERE plan_id = (SELECT id FROM plans WHERE public_id = ?::uuid) AND (from_item_id = ? OR to_item_id = ?)
                """, planId, Long.parseLong(ids.get(0)), Long.parseLong(ids.get(0)));
        detail(me, planId)
                .andExpect(jsonPath("$.routeLegs", hasSize(1)))
                .andExpect(jsonPath("$.routeLegs[0].fromItemId").value(ids.get(1)));

        save(planId, ids.get(1), ids.get(2)).andExpect(jsonPath("$.routeLegs", hasSize(1)));
        assertThat(savedLegs(planId)).as("뺀 항목의 구간 · 만료된 구간은 지워짐").isEqualTo(1);
    }

    @Test
    @DisplayName("저장: 매일 정리 작업이 만료된 구간만 지우고(다시 저장하지 않는 일정도), 목록 응답에는 구간을 싣지 않음")
    void cleansExpiredAndListOmitsLegs() throws Exception {
        walkingAnswersEightMinutes();
        String planId = lineOfThree(38.30);
        List<String> ids = itemIds(planId);
        suggestion(me, planId);
        save(planId, ids.get(0), ids.get(1), ids.get(2)).andExpect(jsonPath("$.routeLegs", hasSize(2)));
        jdbc.update("""
                UPDATE plan_route_legs SET expires_at = now() - interval '1 second'
                 WHERE plan_id = (SELECT id FROM plans WHERE public_id = ?::uuid) AND (from_item_id = ? OR to_item_id = ?)
                """, planId, Long.parseLong(ids.get(0)), Long.parseLong(ids.get(0)));

        assertThat(planCommandUseCase.deleteExpiredRouteLegs()).isGreaterThanOrEqualTo(1);

        assertThat(savedLegs(planId)).as("만료되지 않은 2-3 구간만 남음").isEqualTo(1);
        mvc.perform(get("/api/v1/plans").servletPath("/api/v1").with(authentication(member(me))))
                .andExpect(jsonPath("$[0].routeLegs").isEmpty());
        detail(me, planId).andExpect(jsonPath("$.routeLegs", hasSize(1)));
    }

    @Test
    @DisplayName("저장: 서버 캐시가 비어도(재시작 등) 구간 API가 저장된 구간을 씀")
    void legsUseSavedWhenCacheMisses() throws Exception {
        // 카카오는 꺼 둔 상태(기본). 캐시에 없는 새 줄에 저장 구간만 직접 넣음
        String planId = lineOfThree(38.20);
        List<String> ids = itemIds(planId);
        long plan = jdbc.queryForObject("SELECT id FROM plans WHERE public_id = ?::uuid", Long.class, planId);
        long a = Long.parseLong(ids.get(0));
        long b = Long.parseLong(ids.get(1));
        jdbc.update("""
                INSERT INTO plan_route_legs (plan_id, from_item_id, to_item_id, minutes, meters, path, expires_at)
                VALUES (?, ?, ?, 9, 650, '[[38.2, 127.0], [38.201, 127.002], [38.2, 127.005]]'::jsonb, now() + interval '7 days')
                """, plan, Math.min(a, b), Math.max(a, b));

        legs(me, planId, ids.get(1), ids.get(0), ids.get(2))
                .andExpect(jsonPath("$.legs[0].estimated").value(false))
                .andExpect(jsonPath("$.legs[0].minutes").value(9))
                .andExpect(jsonPath("$.legs[0].path[0].lat").value(38.2))
                .andExpect(jsonPath("$.legs[0].path[0].lng").value(127.005))
                .andExpect(jsonPath("$.legs[1].estimated").value(true));
    }

    // ── helpers ──────────────────────────────

    private ResultActions save(String planId, String... itemIds) throws Exception {
        String items = String.join(",", java.util.Arrays.stream(itemIds).map(id -> {
            String placeId = jdbc.queryForObject("""
                    SELECT CAST(pl.public_id AS TEXT) FROM plan_items i JOIN places pl ON pl.id = i.place_id WHERE i.id = ?
                    """, String.class, Long.parseLong(id));
            return "{\"id\":\"%s\",\"placeId\":\"%s\",\"fixedTime\":null}".formatted(id, placeId);
        }).toList());
        return mvc.perform(put("/api/v1/plans/" + planId).servletPath("/api/v1").with(csrf()).with(authentication(member(me)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"items\":[" + items + "]}"));
    }

    private int savedLegs(String planId) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM plan_route_legs WHERE plan_id = (SELECT id FROM plans WHERE public_id = ?::uuid)
                """, Integer.class, planId);
    }

    /** 실제 도보 길찾기가 늘 8분이라고 답하게 하고, 부른 횟수를 셉니다 */
    private AtomicInteger walkingAnswersEightMinutes() {
        AtomicInteger calls = new AtomicInteger();
        when(walking.enabled()).thenReturn(true);
        when(walking.walk(any(), any())).thenAnswer(call -> {
            calls.incrementAndGet();
            GeoPoint from = call.getArgument(0);
            GeoPoint to = call.getArgument(1);
            return WalkingRouteResult.found(new TravelLeg(8, 600, false, List.of(from, to)));
        });
        return calls;
    }

    /** 위도 latitude 한 줄에 가까운 장소 3곳을 둔 내 일정 */
    private String lineOfThree(double latitude) throws Exception {
        return lineOfThree(latitude, me);
    }

    private String lineOfThree(double latitude, long owner) throws Exception {
        long p = insertPlace("L1", 127.000, latitude);
        long q = insertPlace("L2", 127.005, latitude);
        long t = insertPlace("L3", 127.010, latitude);
        return createPlan(owner, item(p, null), item(q, null), item(t, null));
    }

    private int usesOf(long userId) {
        return jdbc.queryForObject("SELECT count(*) FROM plan_route_walking_uses WHERE user_id = ?", Integer.class, userId);
    }

    private ResultActions legs(long userId, String planId, String... itemIds) throws Exception {
        return mvc.perform(get("/api/v1/plans/" + planId + "/route-legs").servletPath("/api/v1")
                .param("itemIds", String.join(",", itemIds))
                .with(authentication(member(userId))));
    }

    private ResultActions suggestion(long userId, String planId) throws Exception {
        return mvc.perform(get("/api/v1/plans/" + planId + "/route-suggestion").servletPath("/api/v1")
                .with(authentication(member(userId))));
    }

    private ResultActions detail(long userId, String planId) throws Exception {
        return mvc.perform(get("/api/v1/plans/" + planId).servletPath("/api/v1").with(authentication(member(userId))));
    }

    private String createPlan(String... items) throws Exception {
        return createPlan(me, items);
    }

    private String createPlan(long owner, String... items) throws Exception {
        String body = "{\"title\":\"일정\",\"date\":\"2026-12-12\",\"items\":[" + String.join(",", items) + "]}";
        String response = mvc.perform(post("/api/v1/plans").servletPath("/api/v1").with(csrf()).with(authentication(member(owner)))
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
        return insertPlace(name, longitude, 37.5);
    }

    private long insertPlace(String name, double longitude, double latitude) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility)
                VALUES ('SYSTEM', ?, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, 'CAFE', 'PUBLIC')
                RETURNING id
                """, Long.class, name, longitude, latitude);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
