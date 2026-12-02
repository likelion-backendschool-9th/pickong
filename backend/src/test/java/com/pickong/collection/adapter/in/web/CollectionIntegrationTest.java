package com.pickong.collection.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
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
import java.util.Map;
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
 * GET · POST /collections: 실제 보안 필터, JPA 저장(V51 컬럼 · CHECK 포함), 목록 SQL(CollectionQueryAdapter)을 함께 확인합니다.
 * 테스트마다 롤백합니다. PostGIS 컨테이너가 필요합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class CollectionIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private String myName;
    private long other;

    @BeforeEach
    void setUp() {
        myName = randomUsername();
        me = insertUser(myName, "서연");
        other = insertUser(randomUsername(), null);
    }

    // ── POST /collections ──────────────────────────────

    @Test
    @DisplayName("만들기: 201, 프론트 CollectionDto 모양, 공백 정리 · DB 저장")
    void create() throws Exception {
        String myPublicId = jdbc.queryForObject("SELECT CAST(public_id AS TEXT) FROM users WHERE id = ?", String.class, me);

        String body = create(me, """
                {"title":"  성수 카페  ","description":"조용한 곳","visibility":"PUBLIC","pinColor":"GREEN","price":null}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.owner.id").value(myPublicId))
                .andExpect(jsonPath("$.owner.username").value(myName))
                .andExpect(jsonPath("$.owner.nickname").value("서연"))
                .andExpect(jsonPath("$.title").value("성수 카페"))
                .andExpect(jsonPath("$.description").value("조용한 곳"))
                .andExpect(jsonPath("$.coverImageUrl").value(nullValue()))
                .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.pinColor").value("GREEN"))
                .andExpect(jsonPath("$.placeCount").value(0))
                .andExpect(jsonPath("$.isMine").value(true))
                .andExpect(jsonPath("$.price").value(nullValue()))
                .andExpect(jsonPath("$.isPurchased").value(false))
                .andExpect(jsonPath("$.isLocked").value(false))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT owner_id, title, description, visibility, pin_color, is_listed, price, place_count FROM collections WHERE public_id = ?::uuid",
                id);
        assertThat(row).containsEntry("owner_id", me)
                .containsEntry("title", "성수 카페")
                .containsEntry("description", "조용한 곳")
                .containsEntry("visibility", "PUBLIC")
                .containsEntry("pin_color", "GREEN")
                .containsEntry("is_listed", true)
                .containsEntry("place_count", 0);
        assertThat(row.get("price")).isNull();
    }

    @Test
    @DisplayName("만들기: 이름만 보내면 비공개 · GREEN(ERD 기본값), 빈 설명은 null")
    void createWithTitleOnly() throws Exception {
        create(me, "{\"title\":\"제주 노을\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.pinColor").value("GREEN"))
                .andExpect(jsonPath("$.description").value(nullValue()));
        // 바텀시트(CollectionPicker)가 보내는 모양
        create(me, "{\"title\":\"새 컬렉션\",\"description\":\"\",\"visibility\":\"PRIVATE\",\"pinColor\":\"LIME\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value(nullValue()));
    }

    @ParameterizedTest(name = "{1}")
    @CsvSource(delimiter = '|', value = {
            "{}                                               | NO_TITLE",
            "{\"title\":\"   \"}                              | NO_TITLE",
            "{\"title\":\"0123456789012345678901234567890\"}  | TITLE_TOO_LONG",
            "{\"title\":\"a\",\"visibility\":\"FRIENDS\"}     | INVALID_VISIBILITY",
            "{\"title\":\"a\",\"pinColor\":\"RED\"}           | INVALID_PIN_COLOR",
            "{\"title\":\"a\",\"price\":3000}                 | PAID_COLLECTION_NOT_SUPPORTED",
    })
    @DisplayName("만들기: 잘못된 입력은 400과 코드, 저장하지 않음")
    void createRejects(String body, String code) throws Exception {
        create(me, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(code));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collections WHERE owner_id = ?", Integer.class, me)).isZero();
    }

    @Test
    @DisplayName("만들기: 설명 200자 초과는 400 DESCRIPTION_TOO_LONG")
    void createRejectsLongDescription() throws Exception {
        create(me, "{\"title\":\"a\",\"description\":\"" + "가".repeat(201) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DESCRIPTION_TOO_LONG"));
    }

    @Test
    @DisplayName("만들기: 로그인하지 않으면 401, CSRF 헤더가 없으면 403")
    void createRequiresLoginAndCsrf() throws Exception {
        mvc.perform(post("/api/v1/collections").servletPath("/api/v1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"a\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/collections").servletPath("/api/v1").with(authentication(member(me)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"a\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("DB 기본값은 ERD와 같다 (V51): 비공개 · 탐색 노출 · GREEN, 표지 · 핀 아이콘 없음")
    void databaseDefaultsFollowErd() {
        long id = jdbc.queryForObject("INSERT INTO collections (owner_id, title) VALUES (?, 'raw') RETURNING id", Long.class, me);

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT visibility, is_listed, pin_color, pin_icon, cover_media_id, place_count FROM collections WHERE id = ?", id);
        assertThat(row).containsEntry("visibility", "PRIVATE")
                .containsEntry("is_listed", true)
                .containsEntry("pin_color", "GREEN")
                .containsEntry("place_count", 0);
        assertThat(row.get("pin_icon")).isNull();
        assertThat(row.get("cover_media_id")).isNull();
    }

    // ── GET /collections ───────────────────────────────

    @Test
    @DisplayName("내 목록: 공개 범위와 관계없이 내 것만 최신순, 삭제 · 관리자 숨김은 뺌")
    void myCollections() throws Exception {
        insertCollection(me, "공개", "PUBLIC", "2026-11-01T00:00:00Z");
        insertCollection(me, "팔로워", "FOLLOWERS", "2026-11-02T00:00:00Z");
        insertCollection(me, "비공개", "PRIVATE", "2026-11-03T00:00:00Z");
        long deleted = insertCollection(me, "삭제", "PUBLIC", "2026-11-04T00:00:00Z");
        long hidden = insertCollection(me, "숨김", "PUBLIC", "2026-11-05T00:00:00Z");
        jdbc.update("UPDATE collections SET deleted_at = now() WHERE id = ?", deleted);
        jdbc.update("UPDATE collections SET hidden_at = now() WHERE id = ?", hidden);
        insertCollection(other, "남의 공개", "PUBLIC", "2026-11-06T00:00:00Z");

        list(me)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", contains("비공개", "팔로워", "공개")))
                .andExpect(jsonPath("$[*].isMine", contains(true, true, true)))
                .andExpect(jsonPath("$[0].owner.username").value(myName));
    }

    @Test
    @DisplayName("내 목록: 방금 만든 컬렉션이 맨 앞에 보임")
    void createdCollectionAppearsFirst() throws Exception {
        insertCollection(me, "예전 것", "PUBLIC", "2026-11-01T00:00:00Z");
        create(me, "{\"title\":\"새 것\"}").andExpect(status().isCreated());

        list(me).andExpect(jsonPath("$[*].title", contains("새 것", "예전 것")));
    }

    @Test
    @DisplayName("내 목록: 없으면 빈 배열, 로그인하지 않으면 401")
    void emptyAndRequiresLogin() throws Exception {
        list(me).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/v1/collections").servletPath("/api/v1"))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions create(long userId, String body) throws Exception {
        return mvc.perform(post("/api/v1/collections").servletPath("/api/v1")
                .with(csrf()).with(authentication(member(userId)))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions list(long userId) throws Exception {
        return mvc.perform(get("/api/v1/collections").servletPath("/api/v1").with(authentication(member(userId))));
    }

    private static String randomUsername() {
        return "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private long insertUser(String username, String displayName) {
        long id = jdbc.queryForObject("INSERT INTO users (username, email, display_name) VALUES (?, ?, ?) RETURNING id",
                Long.class, username, username + "@example.com", displayName);
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private long insertCollection(long ownerId, String title, String visibility, String createdAt) {
        return jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, created_at, updated_at)
                VALUES (?, ?, ?, ?::timestamptz, ?::timestamptz) RETURNING id
                """, Long.class, ownerId, title, visibility, createdAt, createdAt);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
