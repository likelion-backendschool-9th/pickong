package com.pickong.collection.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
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
 * POST /collections/{id}/items (#287) · PUT /collections/{id}/items/reorder (#289): 프론트 연동(#146) 뒤 미뤄 둔 통합 테스트.
 * 실제 보안 필터, 저장 장소 조회 SQL(saved_places · places JOIN, 삭제된 장소 제외), savedplace in-port 잠금(#348),
 * 구성 행 · sort_order · place_count 반영, 오류 우선순위를 확인합니다. 테스트마다 롤백합니다. PostGIS 컨테이너가 필요합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class CollectionPlaceItemsIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long owner;
    private long viewer;

    @BeforeEach
    void setUp() {
        owner = insertUser(randomUsername());
        viewer = insertUser(randomUsername());
    }

    @Nested
    @DisplayName("장소 담기")
    class AddPlaces {

        @Test
        @DisplayName("200 CollectionDto: 보낸 순서대로 맨 뒤에 담고, 이미 담긴 장소 · 중복은 건너뛰며 장소 수 · 표지 · 상세가 맞음")
        void addsInRequestOrder() throws Exception {
            Ref c = insertCollection(owner, "성수 카페", "PRIVATE");
            long first = insertPlace("첫 번째", null);
            long second = insertPlace("두 번째", "https://img/2.jpg");
            long third = insertPlace("세 번째", "https://img/3.jpg");
            save(owner, first);
            save(owner, second);
            save(owner, third);
            addToCollection(c.id(), owner, first, 0);

            add(owner, c.publicId(), ids(third, first, second, third))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(c.publicId()))
                    .andExpect(jsonPath("$.isMine").value(true))
                    .andExpect(jsonPath("$.placeCount").value(3))
                    .andExpect(jsonPath("$.coverImageUrl").value("https://img/3.jpg"));

            assertThat(jdbc.queryForList(
                    "SELECT place_id FROM collection_places WHERE collection_id = ? ORDER BY sort_order", Long.class, c.id()))
                    .containsExactly(first, third, second);
            assertThat(placeCount(c)).isEqualTo(3);
            detail(owner, c.publicId())
                    .andExpect(jsonPath("$.places[*].name", contains("첫 번째", "세 번째", "두 번째")));

            // 다시 보내도 결과가 같음
            add(owner, c.publicId(), ids(third))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.placeCount").value(3));
            assertThat(itemCount(c)).isEqualTo(3);
        }

        @Test
        @DisplayName("저장하지 않은 장소 · 남이 저장한 장소 · 삭제된 장소 · 형식이 틀린 id가 섞이면 400 PLACE_NOT_SAVED, 아무것도 담지 않음")
        void rejectsUnsavedPlaces() throws Exception {
            Ref c = insertCollection(owner, "성수 카페", "PRIVATE");
            long mine = insertPlace("내 장소", null);
            save(owner, mine);
            long notSaved = insertPlace("저장 안 함", null);
            long othersSaved = insertPlace("남이 저장함", null);
            save(viewer, othersSaved);
            long deleted = insertPlace("삭제된 장소", null);
            save(owner, deleted);
            jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", deleted);

            for (String body : List.of(ids(mine, notSaved), ids(mine, othersSaved), ids(mine, deleted),
                    "{\"placeIds\":[\"%s\",\"bad\"]}".formatted(placePublicId(mine)))) {
                add(owner, c.publicId(), body)
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.code").value("PLACE_NOT_SAVED"));
            }
            assertThat(itemCount(c)).isZero();
            assertThat(placeCount(c)).isZero();
        }

        @Test
        @DisplayName("빈 목록 400 NO_PLACE_SELECTED, 중복을 뺀 100곳 초과 400 TOO_MANY_PLACES")
        void rejectsBadSize() throws Exception {
            Ref c = insertCollection(owner, "성수 카페", "PRIVATE");
            String tooMany = IntStream.rangeClosed(0, 100)
                    .mapToObj(i -> "\"" + UUID.randomUUID() + "\"")
                    .collect(Collectors.joining(",", "{\"placeIds\":[", "]}"));

            add(owner, c.publicId(), "{\"placeIds\":[]}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("NO_PLACE_SELECTED"));
            add(owner, c.publicId(), "{}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("NO_PLACE_SELECTED"));
            add(owner, c.publicId(), tooMany)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("TOO_MANY_PLACES"));
        }

        @Test
        @DisplayName("남의 것: 볼 수 있으면 403, 볼 수 없으면 404, 숨김은 소유자도 400 — 저장 장소 확인보다 먼저, 모두 담지 않음")
        void collectionErrorsFirst() throws Exception {
            Ref open = insertCollection(owner, "공개", "PUBLIC");
            Ref closed = insertCollection(owner, "비공개", "PRIVATE");
            // 숨김은 요청 전에 정함 (테스트 전체가 한 트랜잭션이라, 읽은 뒤 SQL로 바꾸면 JPA 캐시가 옛 값을 돌려줌)
            Ref hidden = insertCollection(owner, "숨김", "PUBLIC");
            jdbc.update("UPDATE collections SET hidden_at = now() WHERE id = ?", hidden.id());
            long viewerSaved = insertPlace("보는 사람이 저장", null);
            save(viewer, viewerSaved);
            long notSaved = insertPlace("저장 안 함", null);

            add(viewer, open.publicId(), ids(viewerSaved))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("COLLECTION_NOT_OWNER"));
            add(viewer, closed.publicId(), ids(viewerSaved))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));
            add(owner, hidden.publicId(), ids(notSaved))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COLLECTION_HIDDEN"));
            add(owner, UUID.randomUUID().toString(), ids(notSaved))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));

            for (Ref ref : List.of(open, closed, hidden)) {
                assertThat(itemCount(ref)).isZero();
            }
        }

        @Test
        @DisplayName("로그인하지 않으면 401, CSRF 헤더가 없으면 403")
        void requiresLoginAndCsrf() throws Exception {
            Ref c = insertCollection(owner, "공개", "PUBLIC");
            String path = "/api/v1/collections/" + c.publicId() + "/items";

            mvc.perform(post(path).servletPath("/api/v1").with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"placeIds\":[]}"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post(path).servletPath("/api/v1").with(authentication(member(owner)))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"placeIds\":[]}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("장소 순서 바꾸기")
    class Reorder {

        @Test
        @DisplayName("보낸 장소를 앞에, 보내지 않은 장소는 기존 순서대로 뒤에. 없는 장소 · 중복 · 형식 오류는 건너뛰고, 표지가 바뀜")
        void reorders() throws Exception {
            Ref c = insertCollection(owner, "성수 카페", "PRIVATE");
            long a = insertPlace("A", "https://img/a.jpg");
            long b = insertPlace("B", "https://img/b.jpg");
            long d = insertPlace("D", null);
            long outside = insertPlace("밖", null);
            for (long place : List.of(a, b, d)) {
                save(owner, place);
            }
            addToCollection(c.id(), owner, a, 0);
            addToCollection(c.id(), owner, b, 1);
            addToCollection(c.id(), owner, d, 2);

            reorder(owner, c.publicId(), "{\"placeIds\":[\"%s\",\"%s\",\"bad\",\"%s\"]}"
                    .formatted(placePublicId(d), placePublicId(outside), placePublicId(b)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.placeCount").value(3))
                    .andExpect(jsonPath("$.coverImageUrl").value("https://img/b.jpg"));

            assertThat(jdbc.queryForList(
                    "SELECT place_id FROM collection_places WHERE collection_id = ? ORDER BY sort_order", Long.class, c.id()))
                    .containsExactly(d, b, a);
            assertThat(jdbc.queryForList(
                    "SELECT sort_order FROM collection_places WHERE collection_id = ? ORDER BY sort_order", Integer.class, c.id()))
                    .containsExactly(0, 1, 2);
            assertThat(placeCount(c)).isEqualTo(3);
            detail(owner, c.publicId())
                    .andExpect(jsonPath("$.places[*].name", contains("D", "B", "A")));
        }

        @Test
        @DisplayName("빈 목록 400 NO_PLACE_SELECTED, 남의 것 403 · 404, 숨김 400 — 순서는 그대로")
        void rejects() throws Exception {
            Ref open = insertCollection(owner, "공개", "PUBLIC");
            Ref closed = insertCollection(owner, "비공개", "PRIVATE");
            Ref hidden = insertCollection(owner, "숨김", "PUBLIC");
            jdbc.update("UPDATE collections SET hidden_at = now() WHERE id = ?", hidden.id());
            long a = insertPlace("A", null);
            long b = insertPlace("B", null);
            save(owner, a);
            save(owner, b);
            addToCollection(open.id(), owner, a, 0);
            addToCollection(open.id(), owner, b, 1);
            String reversed = ids(b, a);

            reorder(owner, open.publicId(), "{\"placeIds\":[]}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("NO_PLACE_SELECTED"));
            reorder(viewer, open.publicId(), reversed)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("COLLECTION_NOT_OWNER"));
            reorder(viewer, closed.publicId(), reversed)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));
            reorder(owner, hidden.publicId(), reversed)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COLLECTION_HIDDEN"));

            assertThat(jdbc.queryForList(
                    "SELECT place_id FROM collection_places WHERE collection_id = ? ORDER BY sort_order", Long.class, open.id()))
                    .containsExactly(a, b);
        }

        @Test
        @DisplayName("로그인하지 않으면 401")
        void requiresLogin() throws Exception {
            Ref c = insertCollection(owner, "공개", "PUBLIC");

            mvc.perform(put("/api/v1/collections/" + c.publicId() + "/items/reorder").servletPath("/api/v1").with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"placeIds\":[]}"))
                    .andExpect(status().isUnauthorized());
        }
    }

    // ── helpers ─────────────────────────────────────────

    private record Ref(long id, String publicId) {
    }

    private ResultActions add(long userId, String publicId, String body) throws Exception {
        return mvc.perform(post("/api/v1/collections/" + publicId + "/items").servletPath("/api/v1")
                .with(csrf()).with(authentication(member(userId)))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions reorder(long userId, String publicId, String body) throws Exception {
        return mvc.perform(put("/api/v1/collections/" + publicId + "/items/reorder").servletPath("/api/v1")
                .with(csrf()).with(authentication(member(userId)))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions detail(long userId, String publicId) throws Exception {
        return mvc.perform(get("/api/v1/collections/" + publicId).servletPath("/api/v1")
                .with(authentication(member(userId))));
    }

    /** {"placeIds":[장소 공개 id …]} */
    private String ids(long... placeIds) {
        return java.util.Arrays.stream(placeIds)
                .mapToObj(id -> "\"" + placePublicId(id) + "\"")
                .collect(Collectors.joining(",", "{\"placeIds\":[", "]}"));
    }

    private int itemCount(Ref collection) {
        return jdbc.queryForObject("SELECT count(*) FROM collection_places WHERE collection_id = ?", Integer.class, collection.id());
    }

    private int placeCount(Ref collection) {
        return jdbc.queryForObject("SELECT place_count FROM collections WHERE id = ?", Integer.class, collection.id());
    }

    private static String randomUsername() {
        return "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private long insertUser(String username) {
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private Ref insertCollection(long ownerId, String title, String visibility) {
        return jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, created_at, updated_at)
                VALUES (?, ?, ?, now() - interval '1 day', now() - interval '1 day')
                RETURNING id, CAST(public_id AS TEXT) AS public_id
                """, (rs, n) -> new Ref(rs.getLong("id"), rs.getString("public_id")), ownerId, title, visibility);
    }

    private long insertPlace(String name, String imageUrl) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility, image_url)
                VALUES ('SYSTEM', ?, ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PUBLIC', ?)
                RETURNING id
                """, Long.class, name, imageUrl);
    }

    private String placePublicId(long placeId) {
        return jdbc.queryForObject("SELECT CAST(public_id AS TEXT) FROM places WHERE id = ?", String.class, placeId);
    }

    private void save(long userId, long placeId) {
        jdbc.update("INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH')", userId, placeId);
    }

    /** 이미 저장한 장소를 컬렉션에 담아 둡니다 (API를 거치지 않는 준비 데이터). */
    private void addToCollection(long collectionId, long ownerId, long placeId, int sortOrder) {
        long savedPlaceId = jdbc.queryForObject("SELECT id FROM saved_places WHERE user_id = ? AND place_id = ?",
                Long.class, ownerId, placeId);
        jdbc.update("INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order) VALUES (?, ?, ?, ?)",
                collectionId, savedPlaceId, placeId, sortOrder);
        jdbc.update("UPDATE collections SET place_count = place_count + 1 WHERE id = ?", collectionId);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
