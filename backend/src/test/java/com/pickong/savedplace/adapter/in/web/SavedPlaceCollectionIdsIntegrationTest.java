package com.pickong.savedplace.adapter.in.web;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
 * 저장 장소 응답의 collectionIds (#571): 이 저장 장소를 담은 내 컬렉션의 공개 id.
 * savedplace 조회 SQL이 collection 모듈 테이블(collections · collection_places)을 읽으므로 실제 DB로 확인합니다 (6.1 · 7.2).
 * 내 컬렉션 목록(GET /collections)과 같이 삭제 · 관리자 숨김 컬렉션은 빼고 내 목록과 같은 순서(#584)입니다. 테스트마다 롤백합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class SavedPlaceCollectionIdsIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long other;

    @BeforeEach
    void setUp() {
        me = insertUser();
        other = insertUser();
    }

    @Test
    @DisplayName("목록: 담은 내 컬렉션을 내 목록과 같은 순서(새 것은 맨 아래, #584)로 주고, 담긴 곳이 없으면 빈 목록")
    void listsCollectionsInMyOrder() throws Exception {
        long cafe = insertPlace("카페");
        long shop = insertPlace("소품샵");
        long cafeSaved = save(me, cafe);
        save(me, shop);
        Ref older = insertCollection(me, "2 days");
        Ref newer = insertCollection(me, "1 day");
        addToCollection(older, cafeSaved);
        addToCollection(newer, cafeSaved);

        list(me)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.place.name == '카페')].collectionIds[*]", contains(older.publicId(), newer.publicId())))
                .andExpect(jsonPath("$[?(@.place.name == '소품샵')].collectionIds[*]", empty()));
    }

    @Test
    @DisplayName("목록: 삭제 · 관리자 숨김 컬렉션과 남의 컬렉션은 넣지 않는다")
    void excludesDeletedHiddenAndOthers() throws Exception {
        long saved = save(me, insertPlace("카페"));
        Ref kept = insertCollection(me, "1 day");
        Ref deleted = insertCollection(me, "1 day");
        Ref hidden = insertCollection(me, "1 day");
        Ref others = insertCollection(other, "1 day");
        for (Ref c : List.of(kept, deleted, hidden, others)) {
            addToCollection(c, saved);
        }
        jdbc.update("UPDATE collections SET deleted_at = now() WHERE id = ?", deleted.id());
        jdbc.update("UPDATE collections SET hidden_at = now() WHERE id = ?", hidden.id());

        list(me)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].collectionIds", contains(kept.publicId())));
    }

    @Test
    @DisplayName("컬렉션에 담기(POST /collections/{id}/items) 뒤 목록에 바로 보인다")
    void reflectsAddedPlaces() throws Exception {
        long place = insertPlace("카페");
        save(me, place);
        Ref c = insertCollection(me, "1 day");

        mvc.perform(post("/api/v1/collections/" + c.publicId() + "/items").servletPath("/api/v1")
                        .with(csrf()).with(authentication(member(me)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeIds\":[\"" + placePublicId(place) + "\"]}"))
                .andExpect(status().isOk());

        list(me).andExpect(jsonPath("$[0].collectionIds", contains(c.publicId())));
    }

    @Test
    @DisplayName("수정 응답과 장소 상세의 saved에도 담긴 컬렉션을 준다")
    void updateAndDetailIncludeCollections() throws Exception {
        long place = insertPlace("카페");
        long saved = save(me, place);
        Ref c = insertCollection(me, "1 day");
        addToCollection(c, saved);

        mvc.perform(patch("/api/v1/saved-places").servletPath("/api/v1")
                        .with(csrf()).with(authentication(member(me)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + saved + "\"],\"visitStatus\":\"VISITED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].collectionIds", contains(c.publicId())));

        mvc.perform(get("/api/v1/places/" + placePublicId(place)).servletPath("/api/v1")
                        .with(authentication(member(me))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved.collectionIds", contains(c.publicId())));
    }

    private record Ref(long id, String publicId) {
    }

    private ResultActions list(long userId) throws Exception {
        return mvc.perform(get("/api/v1/saved-places").servletPath("/api/v1").with(authentication(member(userId))));
    }

    private long insertUser() {
        String username = "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    /** ago: 만든 시각을 얼마나 앞당길지 (PostgreSQL interval, 예: "1 day") */
    private Ref insertCollection(long ownerId, String ago) {
        return jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, created_at, updated_at)
                VALUES (?, '컬렉션', 'PRIVATE', now() - CAST(? AS interval), now() - CAST(? AS interval))
                RETURNING id, CAST(public_id AS TEXT) AS public_id
                """, (rs, n) -> new Ref(rs.getLong("id"), rs.getString("public_id")), ownerId, ago, ago);
    }

    private long insertPlace(String name) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility)
                VALUES ('SYSTEM', ?, ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PUBLIC')
                RETURNING id
                """, Long.class, name);
    }

    private String placePublicId(long placeId) {
        return jdbc.queryForObject("SELECT CAST(public_id AS TEXT) FROM places WHERE id = ?", String.class, placeId);
    }

    private long save(long userId, long placeId) {
        return jdbc.queryForObject("INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH') RETURNING id",
                Long.class, userId, placeId);
    }

    /** 저장 장소를 컬렉션에 담아 둡니다 (API를 거치지 않는 준비 데이터). */
    private void addToCollection(Ref collection, long savedPlaceId) {
        jdbc.update("""
                INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order)
                SELECT ?, s.id, s.place_id, 0 FROM saved_places s WHERE s.id = ?
                """, collection.id(), savedPlaceId);
        jdbc.update("UPDATE collections SET place_count = place_count + 1 WHERE id = ?", collection.id());
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
