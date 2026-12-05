package com.pickong.feed.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * GET /users/{username}/places — 프로필 방문 지도 (#360). 프로필 게시물 탭과 같은 공개 범위로, 이 사람이 게시물에 올린 장소를
 * 장소별로 묶어 돌려주는지 실제 SQL로 확인합니다. 테스트마다 롤백합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class UserFeedPlacesIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long owner;

    @BeforeEach
    void setUp() {
        me = user();
        owner = user();
    }

    @Test
    @DisplayName("공개 범위: 남은 PUBLIC만, 팔로워는 FOLLOWERS까지, 본인은 PRIVATE까지")
    void visibilityByRelation() throws Exception {
        postWithPlace(owner, "PUBLIC", place("공개", 127.05));
        postWithPlace(owner, "FOLLOWERS", place("팔로워 공개", 127.06));
        postWithPlace(owner, "PRIVATE", place("나만 보기", 127.07));

        assertThat(placeNames(places(me, owner))).containsExactlyInAnyOrder("공개");

        jdbc.update("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", me, owner);
        assertThat(placeNames(places(me, owner))).containsExactlyInAnyOrder("공개", "팔로워 공개");

        assertThat(placeNames(places(owner, owner))).containsExactlyInAnyOrder("공개", "팔로워 공개", "나만 보기");
    }

    @Test
    @DisplayName("다른 사람 글의 장소는 빠지고, 같은 장소는 한 번만 (최근 게시물 순, postIds는 최신부터)")
    void ownPostsGroupedByPlace() throws Exception {
        long shared = place("같은 장소", 127.05);
        long other = place("예전 장소", 127.06);
        String oldest = postWithPlace(owner, "PUBLIC", other);
        String older = postWithPlace(owner, "PUBLIC", shared);
        String newer = postWithPlace(owner, "PUBLIC", shared);
        jdbc.update("UPDATE feeds SET created_at = now() - interval '2 day' WHERE public_id = ?::uuid", oldest);
        jdbc.update("UPDATE feeds SET created_at = now() - interval '1 day' WHERE public_id = ?::uuid", older);
        postWithPlace(me, "PUBLIC", place("남의 글 장소", 127.07));

        String body = places(me, owner).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<List<String>>read(body, "$[*].place.name")).containsExactly("같은 장소", "예전 장소");
        assertThat(JsonPath.<List<String>>read(body, "$[0].postIds")).containsExactly(newer, older);
        assertThat(JsonPath.<Integer>read(body, "$[0].postCount")).isEqualTo(2);
        assertThat(JsonPath.<String>read(body, "$[0].place.id")).isEqualTo(publicId(shared));
        assertThat(JsonPath.<Double>read(body, "$[0].place.lat")).isEqualTo(37.5446);
        assertThat(JsonPath.<Double>read(body, "$[0].place.lng")).isEqualTo(127.05);
    }

    @Test
    @DisplayName("숨김 · 삭제된 게시물, 삭제된 장소는 빠지고, 게시물에 올린 비공개 장소(내 장소)는 게시물 공개 범위를 따름 (#312)")
    void excludedAndPrivatePlace() throws Exception {
        String hidden = postWithPlace(owner, "PUBLIC", place("숨긴 글", 127.05));
        jdbc.update("UPDATE feeds SET hidden_at = now() WHERE public_id = ?::uuid", hidden);
        String deleted = postWithPlace(owner, "PUBLIC", place("지운 글", 127.06));
        jdbc.update("UPDATE feeds SET deleted_at = now() WHERE public_id = ?::uuid", deleted);
        long deletedPlace = place("지운 장소", 127.07);
        postWithPlace(owner, "PUBLIC", deletedPlace);
        jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", deletedPlace);
        long privatePlace = place("내 장소", 127.08);
        jdbc.update("UPDATE places SET visibility = 'PRIVATE' WHERE id = ?", privatePlace);
        postWithPlace(owner, "PUBLIC", privatePlace);

        assertThat(placeNames(places(me, owner))).containsExactly("내 장소");
    }

    @Test
    @DisplayName("차단 사이(어느 쪽이든)면 빈 목록, 없는 아이디는 404, 로그인하지 않으면 401")
    void blockedMissingAnonymous() throws Exception {
        postWithPlace(owner, "PUBLIC", place("공개", 127.05));

        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", owner, me);
        assertThat(placeNames(places(me, owner))).isEmpty();
        jdbc.update("DELETE FROM user_blocks");
        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", me, owner);
        assertThat(placeNames(places(me, owner))).isEmpty();

        mvc.perform(as(me, get("/api/v1/users/nobody_here_x/places")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        mvc.perform(get("/api/v1/users/" + username(owner) + "/places").servletPath("/api/v1"))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions places(long viewer, long target) throws Exception {
        return mvc.perform(as(viewer, get("/api/v1/users/" + username(target) + "/places")));
    }

    private static List<String> placeNames(ResultActions result) throws Exception {
        String body = result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$[*].place.name");
    }

    private long user() {
        String username = "v" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private String username(long id) {
        return jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, id);
    }

    private long place(String name, double lng) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility)
                VALUES ('SYSTEM', ?, ST_SetSRID(ST_MakePoint(?, 37.5446), 4326)::geography, 'CAFE', 'PUBLIC')
                RETURNING id
                """, Long.class, name, lng);
    }

    private String publicId(long placeId) {
        return jdbc.queryForObject("SELECT public_id::text FROM places WHERE id = ?", String.class, placeId);
    }

    /** @return 게시물 공개 id */
    private String postWithPlace(long author, String visibility, long placeId) {
        long feed = jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '본문', ?) RETURNING id",
                Long.class, author, visibility);
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", feed, placeId);
        return jdbc.queryForObject("SELECT public_id::text FROM feeds WHERE id = ?", String.class, feed);
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder as(
            long userId, org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder) {
        return builder.servletPath("/api/v1").with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")))));
    }
}
