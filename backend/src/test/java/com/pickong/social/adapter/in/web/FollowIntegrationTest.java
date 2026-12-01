package com.pickong.social.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 팔로우 · 언팔로우 API와 프로필의 팔로우 여부를 실제 DB로 확인함 (#234, 옛 #162)
 * 응답은 본문 없이 201 · 204. 팔로우 여부(isFollowing)는 프로필을 다시 불러올 때 follows를 새로 읽어 나감
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class FollowIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entityManager;

    private long me;
    private long other;
    private String otherName;
    private String meName;

    @BeforeEach
    void setUp() {
        me = insertUser();
        other = insertUser();
        meName = usernameOf(me);
        otherName = usernameOf(other);
    }

    @Test
    @DisplayName("팔로우 201 · 언팔로우 204, 응답 본문 없음. 프로필 isFollowing이 실제 팔로우 여부를 따라감 (본인 프로필은 false)")
    void profileFollowsActualState() throws Exception {
        assertThat(isFollowing(me, otherName)).isFalse();

        follow(me, otherName).andExpect(status().isCreated()).andExpect(content().string(""));
        flush();
        assertThat(isFollowing(me, otherName)).isTrue();
        // 팔로우 당한 쪽에서 나를 보면 false (한 방향)
        assertThat(isFollowing(other, meName)).isFalse();
        assertThat(isFollowing(me, meName)).isFalse();

        unfollow(me, otherName).andExpect(status().isNoContent()).andExpect(content().string(""));
        flush();
        assertThat(isFollowing(me, otherName)).isFalse();
    }

    @Test
    @DisplayName("언팔로우: 요청에 다른 회원 userId를 넣어도 로그인 사용자 기준, 행 삭제, 양쪽 팔로워 · 팔로잉 수 감소")
    void unfollowUsesLoginUser() throws Exception {
        long third = insertUser();
        follow(me, otherName).andExpect(status().isCreated());
        follow(third, otherName).andExpect(status().isCreated());
        flush();

        mvc.perform(as(me, delete("/api/v1/users/" + otherName + "/follow").param("userId", String.valueOf(third))))
                .andExpect(status().isNoContent());
        flush();

        assertThat(follows(me, other)).isZero();
        assertThat(follows(third, other)).isEqualTo(1);
        assertThat(counts(me)).containsEntry("following_count", 0L);
        assertThat(counts(other)).containsEntry("follower_count", 1L);
    }

    @Test
    @DisplayName("오류: 이미 팔로우 409, 팔로우 안 한 회원 언팔로우 404, 자기 자신 400, 없는 회원 404, 비로그인 401")
    void errors() throws Exception {
        follow(me, otherName).andExpect(status().isCreated());
        follow(me, otherName).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_FOLLOWING"));
        unfollow(other, meName).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("FOLLOW_NOT_FOUND"));
        follow(me, meName).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CANNOT_FOLLOW_SELF"));
        follow(me, "no_such_user_234").andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        mvc.perform(post("/api/v1/users/" + otherName + "/follow").servletPath("/api/v1").with(csrf()))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/users/" + otherName + "/follow").servletPath("/api/v1").with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    private boolean isFollowing(long viewer, String username) throws Exception {
        String body = mvc.perform(as(viewer, get("/api/v1/users/" + username))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.read(body, "$.isFollowing");
    }

    private ResultActions follow(long userId, String username) throws Exception {
        return mvc.perform(as(userId, post("/api/v1/users/" + username + "/follow")));
    }

    private ResultActions unfollow(long userId, String username) throws Exception {
        return mvc.perform(as(userId, delete("/api/v1/users/" + username + "/follow")));
    }

    // 테스트 트랜잭션 안이라 JPA가 아직 보내지 않은 INSERT · DELETE를 JDBC로 읽기 전에 내보냄 (실제 요청은 요청마다 커밋됨)
    private void flush() {
        entityManager.flush();
        entityManager.clear();
    }

    private long follows(long follower, long followee) {
        return jdbc.queryForObject("SELECT count(*) FROM follows WHERE follower_id = ? AND followee_id = ?",
                Long.class, follower, followee);
    }

    private Map<String, Object> counts(long userId) {
        return jdbc.queryForMap("SELECT follower_count, following_count FROM users WHERE id = ?", userId);
    }

    private long insertUser() {
        String username = "f" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둠
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private String usernameOf(long userId) {
        return jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, userId);
    }

    private static MockHttpServletRequestBuilder as(long userId, MockHttpServletRequestBuilder request) {
        return request.servletPath("/api/v1").with(csrf()).with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")))));
    }
}
