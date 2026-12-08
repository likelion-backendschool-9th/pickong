package com.pickong.savedplace.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 직접 등록한 장소 삭제 {@code DELETE /places/{placeId}} (#508).
 * 실제 PostgreSQL · 보안 필터와 feed · plan · collection 리스너를 거쳐, 한 트랜잭션에서 장소 · 내 지도 · 게시물 · 일정이
 * 함께 정리되는지 확인합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class MyPlaceDeleteIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    @DisplayName("204: 장소는 소프트 삭제되고, 내 저장 장소 · 컬렉션 구성 장소 · 저장 장소 사진 연결이 함께 지워진다")
    void deletesPlaceAndMySavedPlace() throws Exception {
        long me = user();
        long place = custom(me, "노을 벤치");
        long saved = save(me, place);
        long collection = collection(me);
        jdbc.update("INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order) VALUES (?, ?, ?, 0)",
                collection, saved, place);
        jdbc.update("INSERT INTO saved_place_photos (saved_place_id, media_id, position) VALUES (?, ?, 0)", saved, media(me));

        mvc.perform(remove(publicIdOf(place)).with(authentication(member(me)))).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM places WHERE id = ?", Boolean.class, place)).isTrue();
        assertThat(count("SELECT count(*) FROM saved_places WHERE id = ?", saved)).isZero();
        assertThat(count("SELECT count(*) FROM collection_places WHERE collection_id = ?", collection)).isZero();
        assertThat(count("SELECT count(*) FROM saved_place_photos WHERE saved_place_id = ?", saved)).isZero();
    }

    @Test
    @DisplayName("이 장소를 올린 내 게시물은 남고, 게시물 장소 연결은 지워지며 사진 · 텍스트 항목의 장소는 비워진다")
    void unlinksPlaceFromMyFeeds() throws Exception {
        long me = user();
        long place = custom(me, "노을 벤치");
        long other = publicPlace("성수 카페");
        long feed = jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '산책', 'PUBLIC') RETURNING id",
                Long.class, me);
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", feed, place);
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", feed, other);
        long photo = jdbc.queryForObject(
                "INSERT INTO feed_photos (feed_id, media_file_id, sort_order, place_id) VALUES (?, ?, 0, ?) RETURNING id",
                Long.class, feed, media(me), place);
        long note = jdbc.queryForObject(
                "INSERT INTO feed_notes (feed_id, sort_order, place_id, content) VALUES (?, 1, ?, '노을이 예뻐요') RETURNING id",
                Long.class, feed, place);

        mvc.perform(remove(publicIdOf(place)).with(authentication(member(me)))).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT deleted_at IS NULL FROM feeds WHERE id = ?", Boolean.class, feed)).isTrue();
        assertThat(jdbc.queryForList("SELECT place_id FROM feed_places WHERE feed_id = ?", Long.class, feed))
                .containsExactly(other);
        assertThat(jdbc.queryForObject("SELECT place_id FROM feed_photos WHERE id = ?", Long.class, photo)).isNull();
        assertThat(jdbc.queryForObject("SELECT place_id FROM feed_notes WHERE id = ?", Long.class, note)).isNull();
        assertThat(jdbc.queryForObject("SELECT content FROM feed_notes WHERE id = ?", String.class, note)).isEqualTo("노을이 예뻐요");
    }

    @Test
    @DisplayName("일정에서는 이 장소가 빠지고 남은 장소의 순서가 0부터 다시 매겨진다. 다녀온 일정도 같다")
    void removesPlaceFromMyPlans() throws Exception {
        long me = user();
        long place = custom(me, "노을 벤치");
        long first = publicPlace("성수 카페");
        long last = publicPlace("서울숲");
        long planning = plan(me, "PLANNING", first, place, last);
        long done = plan(me, "DONE", place);

        mvc.perform(remove(publicIdOf(place)).with(authentication(member(me)))).andExpect(status().isNoContent());

        assertThat(jdbc.queryForList("SELECT place_id FROM plan_items WHERE plan_id = ? ORDER BY sort_order", Long.class, planning))
                .containsExactly(first, last);
        assertThat(jdbc.queryForList("SELECT sort_order FROM plan_items WHERE plan_id = ? ORDER BY sort_order", Integer.class, planning))
                .containsExactly(0, 1);
        assertThat(count("SELECT count(*) FROM plan_items WHERE plan_id = ?", done)).isZero();
        assertThat(count("SELECT count(*) FROM plans WHERE id = ?", done)).isOne();
    }

    @Test
    @DisplayName("남이 가져가 만든 복제본(#509)과 그 회원의 저장 장소는 그대로 남는다")
    void keepsOthersCopies() throws Exception {
        long me = user();
        long friend = user();
        long place = custom(me, "노을 벤치");
        long copy = jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility, owner_id, copied_from_place_id)
                VALUES ('CUSTOM', '노을 벤치', ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PRIVATE', ?, ?)
                RETURNING id
                """, Long.class, friend, place);
        long friendSaved = save(friend, copy);

        mvc.perform(remove(publicIdOf(place)).with(authentication(member(me)))).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT deleted_at IS NULL FROM places WHERE id = ?", Boolean.class, copy)).isTrue();
        assertThat(count("SELECT count(*) FROM saved_places WHERE id = ?", friendSaved)).isOne();
    }

    @Test
    @DisplayName("남의 장소 · SYSTEM 장소 · 이미 지운 장소 · 없는 id · 형식이 틀린 id는 404 PLACE_NOT_FOUND, 아무것도 지워지지 않는다")
    void notMyPlaceIsNotFound() throws Exception {
        long me = user();
        long other = user();
        long othersPlace = custom(other, "남의 장소");
        long othersSaved = save(other, othersPlace);
        long system = publicPlace("공개 장소");

        for (String id : List.of(publicIdOf(othersPlace).toString(), publicIdOf(system).toString(),
                UUID.randomUUID().toString(), "not-a-uuid")) {
            mvc.perform(remove(id).with(authentication(member(me))))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("PLACE_NOT_FOUND"));
        }
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NULL FROM places WHERE id = ?", Boolean.class, othersPlace)).isTrue();
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NULL FROM places WHERE id = ?", Boolean.class, system)).isTrue();
        assertThat(count("SELECT count(*) FROM saved_places WHERE id = ?", othersSaved)).isOne();

        long mine = custom(me, "내 장소");
        mvc.perform(remove(publicIdOf(mine)).with(authentication(member(me)))).andExpect(status().isNoContent());
        mvc.perform(remove(publicIdOf(mine)).with(authentication(member(me))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLACE_NOT_FOUND"));
    }

    @Test
    @DisplayName("로그인하지 않으면 401")
    void requiresLogin() throws Exception {
        long place = custom(user(), "노을 벤치");

        mvc.perform(remove(publicIdOf(place))).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NULL FROM places WHERE id = ?", Boolean.class, place)).isTrue();
    }

    private MockHttpServletRequestBuilder remove(Object placeId) {
        return delete("/api/v1/places/" + placeId).servletPath("/api/v1").with(csrf());
    }

    private long user() {
        String username = "m" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private long custom(long ownerId, String name) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility, owner_id)
                VALUES ('CUSTOM', ?, ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PRIVATE', ?)
                RETURNING id
                """, Long.class, name, ownerId);
    }

    private long publicPlace(String name) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility)
                VALUES ('SYSTEM', ?, ST_SetSRID(ST_MakePoint(127.04, 37.54), 4326)::geography, 'CAFE', 'PUBLIC')
                RETURNING id
                """, Long.class, name);
    }

    private long save(long userId, long placeId) {
        return jdbc.queryForObject("INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'CUSTOM') RETURNING id",
                Long.class, userId, placeId);
    }

    private long collection(long ownerId) {
        return jdbc.queryForObject("INSERT INTO collections (owner_id, title, visibility) VALUES (?, '내 컬렉션', 'PRIVATE') RETURNING id",
                Long.class, ownerId);
    }

    private long media(long ownerId) {
        return jdbc.queryForObject(
                "INSERT INTO media_files (user_id, status, storage_key, url) VALUES (?, 'UPLOADED', ?, 'u') RETURNING id",
                Long.class, ownerId, "test/" + UUID.randomUUID() + ".jpg");
    }

    private long plan(long userId, String status, long... placeIds) {
        long plan = jdbc.queryForObject(
                "INSERT INTO plans (user_id, title, plan_date, status) VALUES (?, '성수 나들이', DATE '2026-12-08', ?) RETURNING id",
                Long.class, userId, status);
        for (int i = 0; i < placeIds.length; i++) {
            jdbc.update("INSERT INTO plan_items (plan_id, place_id, sort_order) VALUES (?, ?, ?)", plan, placeIds[i], i);
        }
        return plan;
    }

    private UUID publicIdOf(long placeId) {
        return jdbc.queryForObject("SELECT public_id FROM places WHERE id = ?", UUID.class, placeId);
    }

    private long count(String sql, long id) {
        return jdbc.queryForObject(sql, Long.class, id);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
