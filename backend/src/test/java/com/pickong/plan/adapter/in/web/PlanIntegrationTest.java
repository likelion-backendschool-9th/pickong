package com.pickong.plan.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
 * /plans (#342): 실제 보안 필터, JPA 저장(V55 제약 포함), 조회 SQL(PlanQueryAdapter), 내 지도 방문 완료(savedplace)를 함께 확인합니다.
 * 테스트마다 롤백합니다. PostGIS 컨테이너가 필요합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class PlanIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long other;
    private long cafe;
    private long museum;
    private long bar;

    @BeforeEach
    void setUp() {
        me = insertUser();
        other = insertUser();
        cafe = insertPlace("카페", "PUBLIC", null);
        museum = insertPlace("미술관", "PUBLIC", null);
        bar = insertPlace("바", "PUBLIC", null);
    }

    @Test
    @DisplayName("만들기: 201 계획 중, 프론트 PlanDto 모양, 장소는 보낸 순서대로")
    void create() throws Exception {
        String body = create(me, """
                {"title":"  성수 나들이 ","date":"2026-12-12","region":"성수동","memo":"",
                 "items":[{"id":"tmp-1","placeId":"%s","fixedTime":"12:30","visited":false},{"placeId":"%s","fixedTime":null}]}
                """.formatted(pid(cafe), pid(museum)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.title").value("성수 나들이"))
                .andExpect(jsonPath("$.date").value("2026-12-12"))
                .andExpect(jsonPath("$.region").value("성수동"))
                .andExpect(jsonPath("$.memo").value(nullValue()))
                .andExpect(jsonPath("$.status").value("PLANNING"))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].id").isString())
                .andExpect(jsonPath("$.items[0].fixedTime").value("12:30"))
                .andExpect(jsonPath("$.items[0].visited").value(false))
                .andExpect(jsonPath("$.items[0].place.id").value(pid(cafe)))
                .andExpect(jsonPath("$.items[0].place.name").value("카페"))
                .andExpect(jsonPath("$.items[0].place.lat").value(37.5))
                .andExpect(jsonPath("$.items[0].place.lng").value(127.0))
                .andExpect(jsonPath("$.items[0].place.category").value("CAFE"))
                .andExpect(jsonPath("$.items[0].place.isCustom").value(false))
                .andExpect(jsonPath("$.items[1].place.id").value(pid(museum)))
                .andExpect(jsonPath("$.items[1].fixedTime").value(nullValue()))
                .andReturn().getResponse().getContentAsString();

        String id = JsonPath.read(body, "$.id");
        assertThat(jdbc.queryForObject("SELECT user_id FROM plans WHERE public_id = ?::uuid", Long.class, id)).isEqualTo(me);
        detail(me, id).andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(2)));
    }

    @Test
    @DisplayName("목록: 내 일정만, 날짜순")
    void list() throws Exception {
        create(me, "{\"title\":\"둘째\",\"date\":\"2026-12-20\"}").andExpect(status().isCreated());
        create(me, "{\"title\":\"첫째\",\"date\":\"2026-12-10\"}").andExpect(status().isCreated());
        create(other, "{\"title\":\"남의 일정\",\"date\":\"2026-12-01\"}").andExpect(status().isCreated());

        mvc.perform(get("/api/v1/plans").servletPath("/api/v1").with(authentication(member(me))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", contains("첫째", "둘째")))
                .andExpect(jsonPath("$[0].region").value(""))
                .andExpect(jsonPath("$[0].items", hasSize(0)));
    }

    @ParameterizedTest(name = "{1}")
    @CsvSource(delimiter = '|', value = {
            "{\"date\":\"2026-12-12\"}                                                       | PLAN_TITLE_REQUIRED",
            "{\"title\":\"a\"}                                                               | INVALID_PLAN_DATE",
            "{\"title\":\"a\",\"date\":\"12/12\"}                                            | INVALID_PLAN_DATE",
            "{\"title\":\"a\",\"date\":\"2026-12-12\",\"items\":[{\"placeId\":null}]}        | PLAN_PLACE_REQUIRED",
            "{\"title\":\"a\",\"date\":\"2026-12-12\",\"items\":[{\"placeId\":\"nope\"}]}    | PLACE_NOT_FOUND",
    })
    @DisplayName("만들기: 잘못된 입력은 거절하고 저장하지 않음")
    void createRejects(String body, String code) throws Exception {
        create(me, body).andExpect(jsonPath("$.code").value(code));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM plans WHERE user_id = ?", Integer.class, me)).isZero();
    }

    @Test
    @DisplayName("만들기: 고정 시간 형식 · 같은 장소 두 번 · 남의 비공개 장소는 거절")
    void createRejectsItems() throws Exception {
        create(me, planWith(item(null, cafe, "25:00"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_FIXED_TIME"));
        create(me, planWith(item(null, cafe, null), item(null, cafe, null))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DUPLICATE_PLAN_PLACE"));
        long secret = insertPlace("남의 비공개", "PRIVATE", other);
        create(me, planWith(item(null, secret, null))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLACE_NOT_FOUND"));
        long mine = insertPlace("내 비공개", "PRIVATE", me);
        create(me, planWith(item(null, mine, null))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].place.isCustom").value(true));
    }

    @Test
    @DisplayName("남의 일정은 상세 · 수정 · 삭제 · 방문 기록 모두 404, 형식이 틀린 id도 404")
    void othersPlan() throws Exception {
        String id = createdId(other, planWith(item(null, cafe, null)));

        detail(me, id).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PLAN_NOT_FOUND"));
        update(me, id, "{\"status\":\"UPCOMING\"}").andExpect(status().isNotFound());
        visits(me, id, visitsOf(visit(null, cafe, true))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/plans/" + id).servletPath("/api/v1").with(csrf()).with(authentication(member(me))))
                .andExpect(status().isNotFound());
        detail(me, "not-a-uuid").andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PLAN_NOT_FOUND"));
        detail(other, id).andExpect(status().isOk());
    }

    @Test
    @DisplayName("로그인하지 않으면 401")
    void anonymous() throws Exception {
        mvc.perform(get("/api/v1/plans").servletPath("/api/v1")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("장소 목록 저장: 순서 바꾸기 · 빼기 · 넣기, 같은 요청에서 뺐다가 다시 넣은 장소도 저장됨")
    void updateItems() throws Exception {
        String body = create(me, planWith(item(null, cafe, null), item(null, museum, "15:00")))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");
        String cafeItem = JsonPath.read(body, "$.items[0].id");
        String museumItem = JsonPath.read(body, "$.items[1].id");

        update(me, id, "{\"items\":[%s,%s,%s]}".formatted(
                item(museumItem, museum, null), item(null, bar, "20:00"), item("tmp-9", cafe, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].place.name", contains("미술관", "바", "카페")))
                .andExpect(jsonPath("$.items[0].id").value(museumItem))
                .andExpect(jsonPath("$.items[0].fixedTime").value(nullValue()))
                .andExpect(jsonPath("$.items[1].fixedTime").value("20:00"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM plan_items WHERE id = ?", Integer.class, Long.valueOf(cafeItem))).isZero();
        assertThat(jdbc.queryForList("SELECT sort_order FROM plan_items i JOIN plans p ON p.id = i.plan_id "
                + "WHERE p.public_id = ?::uuid ORDER BY sort_order", Integer.class, id)).containsExactly(0, 1, 2);

        update(me, id, "{\"items\":[]}").andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(0)));
    }

    @Test
    @DisplayName("계획 완료 · 다시 수정, 장소 없이 완료는 EMPTY_PLAN, DONE은 INVALID_PLAN_STATUS")
    void changeStatus() throws Exception {
        String empty = createdId(me, "{\"title\":\"빈 일정\",\"date\":\"2026-12-12\"}");
        update(me, empty, "{\"status\":\"UPCOMING\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMPTY_PLAN"));

        String id = createdId(me, planWith(item(null, cafe, null)));
        update(me, id, "{\"status\":\"DONE\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PLAN_STATUS"));
        update(me, id, "{\"status\":\"UPCOMING\"}").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UPCOMING"));
        update(me, id, "{\"status\":\"PLANNING\",\"title\":\"새 제목\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PLANNING"))
                .andExpect(jsonPath("$.title").value("새 제목"));
    }

    @Test
    @DisplayName("날짜 바꾸기(#495): 바꾸면 이 일정의 일정 알림만 지워 새 날짜에 다시 알림. 같은 날짜면 그대로, 형식이 틀리면 INVALID_PLAN_DATE")
    void changeDate() throws Exception {
        String id = createdId(me, planWith(item(null, cafe, null)));
        String another = createdId(me, planWith(item(null, museum, null)));
        long planId = internalId(id);
        long anotherId = internalId(another);
        remind(me, planId);
        remind(me, anotherId);

        update(me, id, "{\"date\":\"2026-12-12\"}").andExpect(status().isOk());
        assertThat(reminders(planId)).isOne();
        assertThat(jdbc.queryForObject("SELECT date_changed_at FROM plans WHERE id = ?", Object.class, planId)).isNull();

        update(me, id, "{\"date\":\"2026-12-19\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-12-19"));
        assertThat(reminders(planId)).isZero();
        assertThat(reminders(anotherId)).isOne();
        assertThat(jdbc.queryForObject("SELECT date_changed_at IS NOT NULL FROM plans WHERE id = ?", Boolean.class, planId)).isTrue();

        update(me, id, "{\"date\":\"12월 20일\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PLAN_DATE"));
        detail(me, id).andExpect(jsonPath("$.date").value("2026-12-19"));
    }

    @Test
    @DisplayName("방문 기록: 체크한 곳만 다녀옴, 새로 추가한 곳은 다녀온 곳. 내 지도에 저장된 곳만 '방문 완료'가 되고 저장하지 않은 곳은 저장하지 않음")
    void recordVisits() throws Exception {
        long savedCafe = save(me, cafe);
        String body = create(me, planWith(item(null, cafe, null), item(null, museum, null)))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");
        String cafeItem = JsonPath.read(body, "$.items[0].id");
        String museumItem = JsonPath.read(body, "$.items[1].id");

        visits(me, id, visitsOf(visit(cafeItem, cafe, true), visit(museumItem, museum, false), visit(null, bar, true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.items[*].place.name", contains("카페", "미술관", "바")))
                .andExpect(jsonPath("$.items[*].visited", contains(true, false, true)));

        assertThat(jdbc.queryForObject("SELECT visit_status FROM saved_places WHERE id = ?", String.class, savedCafe))
                .isEqualTo("VISITED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM saved_places WHERE user_id = ?", Integer.class, me)).isOne();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM plan_items i JOIN plans p ON p.id = i.plan_id "
                + "WHERE p.public_id = ?::uuid AND i.is_extra AND i.is_visited AND i.visited_at IS NOT NULL", Integer.class, id)).isOne();
    }

    @Test
    @DisplayName("다녀온 일정 고치기: 실제로 다닌 순서로 옮기기 · 안 간 곳 빼기 · 들른 곳 추가는 방문 기록으로, PUT은 409 PLAN_DONE")
    void fixDonePlan() throws Exception {
        String body = create(me, planWith(item(null, cafe, null), item(null, museum, null)))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");
        String cafeItem = JsonPath.read(body, "$.items[0].id");
        String museumItem = JsonPath.read(body, "$.items[1].id");
        visits(me, id, visitsOf(visit(cafeItem, cafe, true), visit(museumItem, museum, false))).andExpect(status().isOk());

        update(me, id, "{\"items\":[]}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PLAN_DONE"));
        update(me, id, "{\"status\":\"PLANNING\"}").andExpect(status().isConflict());
        update(me, id, "{\"date\":\"2026-12-13\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLAN_DONE"));

        long savedBar = save(me, bar);
        visits(me, id, visitsOf(visit(null, bar, true), visit(cafeItem, cafe, true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.items[*].place.name", contains("바", "카페")))
                .andExpect(jsonPath("$.items[*].visited", contains(true, true)))
                .andExpect(jsonPath("$.items[1].id").value(cafeItem));
        assertThat(jdbc.queryForObject("SELECT visit_status FROM saved_places WHERE id = ?", String.class, savedBar))
                .isEqualTo("VISITED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM plan_items WHERE id = ?", Integer.class, Long.valueOf(museumItem))).isZero();

        visits(me, id, visitsOf(visit(museumItem, museum, true))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PLAN_ITEM_NOT_FOUND"));
        visits(me, id, visitsOf(visit("tmp-1", museum, true))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PLAN_ITEM_NOT_FOUND"));
        visits(me, id, visitsOf()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMPTY_PLAN"));
    }

    @Test
    @DisplayName("기록에서 빼도 내 지도의 방문 완료는 되돌리지 않음")
    void removingKeepsSavedPlaceVisited() throws Exception {
        long savedCafe = save(me, cafe);
        String body = create(me, planWith(item(null, cafe, null), item(null, museum, null)))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");
        String cafeItem = JsonPath.read(body, "$.items[0].id");
        String museumItem = JsonPath.read(body, "$.items[1].id");
        visits(me, id, visitsOf(visit(cafeItem, cafe, true), visit(museumItem, museum, false))).andExpect(status().isOk());

        visits(me, id, visitsOf(visit(museumItem, museum, false))).andExpect(status().isOk());

        assertThat(jdbc.queryForObject("SELECT visit_status FROM saved_places WHERE id = ?", String.class, savedCafe))
                .isEqualTo("VISITED");
    }

    @Test
    @DisplayName("삭제: 204, 장소도 함께 지워지고 저장 장소는 그대로")
    void deletePlan() throws Exception {
        long savedCafe = save(me, cafe);
        String id = createdId(me, planWith(item(null, cafe, null)));

        mvc.perform(delete("/api/v1/plans/" + id).servletPath("/api/v1").with(csrf()).with(authentication(member(me))))
                .andExpect(status().isNoContent());

        detail(me, id).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM plan_items WHERE place_id = ?", Integer.class, cafe)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM saved_places WHERE id = ?", Integer.class, savedCafe)).isOne();
    }

    @Test
    @DisplayName("넣은 뒤 삭제된 장소는 일정 화면에서 빠짐")
    void deletedPlaceHidden() throws Exception {
        String id = createdId(me, planWith(item(null, cafe, null), item(null, museum, null)));
        jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", cafe);

        detail(me, id).andExpect(jsonPath("$.items[*].place.name", contains("미술관")));
    }

    @Test
    @DisplayName("보이지 않게 된 항목은 고칠 때 빠짐: 그것만 남은 일정의 계획 완료는 EMPTY_PLAN, 방문 기록 뒤에는 행도 지워짐")
    void hiddenItemsDroppedOnWrite() throws Exception {
        long gone = insertPlace("없어진 가게", "PUBLIC", null);
        String onlyHidden = createdId(me, planWith(item(null, gone, null)));
        jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", gone);
        update(me, onlyHidden, "{\"status\":\"UPCOMING\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMPTY_PLAN"));

        long turnedPrivate = insertPlace("비공개가 된 가게", "PUBLIC", null);
        String id = createdId(me, planWith(item(null, turnedPrivate, null), item(null, museum, null)));
        jdbc.update("UPDATE places SET visibility = 'PRIVATE' WHERE id = ?", turnedPrivate);
        String museumItem = JsonPath.read(detail(me, id).andReturn().getResponse().getContentAsString(), "$.items[0].id");

        update(me, id, "{\"status\":\"UPCOMING\"}").andExpect(status().isOk());
        visits(me, id, visitsOf(visit(museumItem, museum, true))).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].place.name", contains("미술관")));
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM plan_items i JOIN plans p ON p.id = i.plan_id WHERE CAST(p.public_id AS TEXT) = ?
                """, Integer.class, id)).isEqualTo(1);
    }

    // ── helpers ──────────────────────────────

    private ResultActions create(long userId, String body) throws Exception {
        return mvc.perform(post("/api/v1/plans").servletPath("/api/v1").with(csrf()).with(authentication(member(userId)))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String createdId(long userId, String body) throws Exception {
        return JsonPath.read(create(userId, body).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions detail(long userId, String id) throws Exception {
        return mvc.perform(get("/api/v1/plans/" + id).servletPath("/api/v1").with(authentication(member(userId))));
    }

    private ResultActions update(long userId, String id, String body) throws Exception {
        return mvc.perform(put("/api/v1/plans/" + id).servletPath("/api/v1").with(csrf()).with(authentication(member(userId)))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions visits(long userId, String id, String body) throws Exception {
        return mvc.perform(post("/api/v1/plans/" + id + "/visits").servletPath("/api/v1").with(csrf())
                .with(authentication(member(userId))).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String planWith(String... items) {
        return "{\"title\":\"일정\",\"date\":\"2026-12-12\",\"items\":[" + String.join(",", items) + "]}";
    }

    private String item(String id, long placeId, String fixedTime) {
        return "{\"id\":%s,\"placeId\":\"%s\",\"fixedTime\":%s,\"visited\":false}".formatted(
                id == null ? "null" : "\"" + id + "\"", pid(placeId), fixedTime == null ? "null" : "\"" + fixedTime + "\"");
    }

    private String visitsOf(String... rows) {
        return "{\"items\":[" + String.join(",", rows) + "]}";
    }

    private String visit(String itemId, long placeId, boolean visited) {
        return "{\"id\":%s,\"placeId\":\"%s\",\"visited\":%s}".formatted(
                itemId == null ? "null" : "\"" + itemId + "\"", pid(placeId), visited);
    }

    private long internalId(String publicId) {
        return jdbc.queryForObject("SELECT id FROM plans WHERE public_id = ?::uuid", Long.class, publicId);
    }

    private void remind(long userId, long planId) {
        jdbc.update("INSERT INTO notifications (user_id, type, target_type, target_id) VALUES (?, 'PLAN_REMINDER', 'PLAN', ?)",
                userId, planId);
    }

    private int reminders(long planId) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE type = 'PLAN_REMINDER' AND target_id = ?",
                Integer.class, planId);
    }

    private String pid(long placeId) {
        return jdbc.queryForObject("SELECT CAST(public_id AS TEXT) FROM places WHERE id = ?", String.class, placeId);
    }

    private long insertUser() {
        String username = "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private long insertPlace(String name, String visibility, Long ownerId) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility, owner_id)
                VALUES (?, ?, ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', ?, ?)
                RETURNING id
                """, Long.class, ownerId == null ? "SYSTEM" : "CUSTOM", name, visibility, ownerId);
    }

    private long save(long userId, long placeId) {
        return jdbc.queryForObject("INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH') RETURNING id",
                Long.class, userId, placeId);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
