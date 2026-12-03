package com.pickong.social.adapter.in.web;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * GET /users/{username}/followers · following (#358): 실제 보안 필터와 목록 SQL(FollowListQueryAdapter)을 함께 확인합니다.
 * 테스트마다 롤백합니다. PostGIS 컨테이너가 필요합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class FollowListIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long target;
    private String targetName;

    @BeforeEach
    void setUp() {
        me = insertUser("서연");
        target = insertUser(null);
        targetName = username(target);
    }

    @Test
    @DisplayName("팔로워: 최근 팔로우순, 프론트 UserDto 모양, isFollowing은 보는 사람 기준, 나는 isMe")
    void followers() throws Exception {
        long older = insertUser("먼저");
        long newer = insertUser(null);
        follow(older, target);
        follow(me, target);
        follow(newer, target);
        follow(me, newer);
        jdbc.update("UPDATE users SET bio = '안녕', region = '성수', feed_count = 3, follower_count = 7 WHERE id = ?", older);

        list("followers", me, targetName)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].username", contains(username(newer), username(me), username(older))))
                .andExpect(jsonPath("$[*].isFollowing", contains(true, false, false)))
                .andExpect(jsonPath("$[*].isMe", contains(false, true, false)))
                .andExpect(jsonPath("$[2].id").value(publicId(older)))
                .andExpect(jsonPath("$[2].nickname").value("먼저"))
                .andExpect(jsonPath("$[2].name").value("먼저"))
                .andExpect(jsonPath("$[2].bio").value("안녕"))
                .andExpect(jsonPath("$[2].region").value("성수"))
                .andExpect(jsonPath("$[2].postCount").value(3))
                .andExpect(jsonPath("$[2].followerCount").value(7))
                .andExpect(jsonPath("$[2].isCreator").value(false))
                .andExpect(jsonPath("$[2].isBlocked").value(false))
                .andExpect(jsonPath("$[0].name").value(nullValue()))
                .andExpect(jsonPath("$[0].nickname").value(username(newer)));
    }

    @Test
    @DisplayName("팔로잉: 대상이 팔로우하는 사람들, 최근순")
    void following() throws Exception {
        long a = insertUser(null);
        long b = insertUser(null);
        follow(target, a);
        follow(target, b);
        follow(b, target);

        list("following", me, targetName)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].username", contains(username(b), username(a))));
        list("followers", me, targetName)
                .andExpect(jsonPath("$[*].username", contains(username(b))));
    }

    @Test
    @DisplayName("정상이 아닌 회원과 나와 차단 사이인 회원(어느 쪽이든)은 목록에서 빠짐")
    void hidesInactiveAndBlocked() throws Exception {
        long active = insertUser(null);
        long pending = insertUser(null);
        long suspended = insertUser(null);
        long iBlocked = insertUser(null);
        long blockedMe = insertUser(null);
        for (long u : new long[] {active, pending, suspended, iBlocked, blockedMe}) {
            follow(u, target);
        }
        jdbc.update("UPDATE users SET status = 'WITHDRAWN_PENDING', withdrawal_requested_at = now() WHERE id = ?", pending);
        jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", suspended);
        block(me, iBlocked);
        block(blockedMe, me);

        list("followers", me, targetName)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].username", contains(username(active))));
    }

    @Test
    @DisplayName("대상이 없거나 나를 차단했으면 404, 내가 차단했으면 빈 목록")
    void targetRules() throws Exception {
        follow(insertUser(null), target);

        list("followers", me, "nobody_here").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));

        block(target, me);
        list("followers", me, targetName).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        list("following", me, targetName).andExpect(status().isNotFound());

        // 서로 차단하면 내 쪽 차단이 우선: 빈 목록 (프로필처럼 [차단 해제]를 보여 줄 수 있게)
        block(me, target);
        list("followers", me, targetName).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("대상이 정상(ACTIVE) 회원이 아니면 404 (탈퇴 중 · 정지)")
    void inactiveTarget() throws Exception {
        jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", target);
        list("followers", me, targetName).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        list("following", me, targetName).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("내 목록도 볼 수 있음, 로그인하지 않으면 401")
    void mineAndAnonymous() throws Exception {
        long fan = insertUser(null);
        follow(fan, me);

        list("followers", me, username(me)).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].username", contains(username(fan))));
        mvc.perform(get("/api/v1/users/" + targetName + "/followers").servletPath("/api/v1"))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions list(String kind, long viewer, String username) throws Exception {
        return mvc.perform(get("/api/v1/users/" + username + "/" + kind).servletPath("/api/v1")
                .with(authentication(member(viewer))));
    }

    private long insertUser(String displayName) {
        String name = "f" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email, display_name) VALUES (?, ?, ?) RETURNING id",
                Long.class, name, name + "@example.com", displayName);
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private void follow(long follower, long followee) {
        jdbc.update("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", follower, followee);
    }

    private void block(long blocker, long blocked) {
        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", blocker, blocked);
    }

    private String username(long id) {
        return jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, id);
    }

    private String publicId(long id) {
        return jdbc.queryForObject("SELECT CAST(public_id AS TEXT) FROM users WHERE id = ?", String.class, id);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
