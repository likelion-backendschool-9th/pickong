package com.pickong.social.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.feed.FeedTestIds;
import com.jayway.jsonpath.JsonPath;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 차단 (#179) 을 실제 DB(user_blocks · follows · users · feeds)로 확인함
 * 차단 · 해제 API, 팔로우 끊기와 카운터, 차단 사이의 팔로우 막기, 게시물 단건 접근 404(양방향), 차단 목록 페이지
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class BlockIntegrationTest {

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
        me = insertUser("나");
        other = insertUser("상대");
        meName = usernameOf(me);
        otherName = usernameOf(other);
    }

    @Test
    @DisplayName("차단: 201, 서로의 팔로우를 끊고 양쪽 팔로워 · 팔로잉 수도 줄어듦")
    void blockRemovesFollowsBothWays() throws Exception {
        follow(me, otherName).andExpect(status().isCreated());
        follow(other, meName).andExpect(status().isCreated());
        assertThat(counts(me)).containsEntry("follower_count", 1L).containsEntry("following_count", 1L);

        block(me, otherName).andExpect(status().isCreated());
        flush();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_blocks WHERE blocker_id = ? AND blocked_id = ?",
                Long.class, me, other)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM follows WHERE follower_id IN (?, ?) AND followee_id IN (?, ?)",
                Long.class, me, other, me, other)).isZero();
        assertThat(counts(me)).containsEntry("follower_count", 0L).containsEntry("following_count", 0L);
        assertThat(counts(other)).containsEntry("follower_count", 0L).containsEntry("following_count", 0L);
    }

    @Test
    @DisplayName("차단: 팔로우가 없던 사이면 수를 건드리지 않음 (0 아래로 내려가지 않음)")
    void blockWithoutFollows() throws Exception {
        block(me, otherName).andExpect(status().isCreated());

        assertThat(counts(me)).containsEntry("follower_count", 0L).containsEntry("following_count", 0L);
    }

    @Test
    @DisplayName("차단 실패: 자기 자신 400, 없는 회원 404, 이미 차단 409 \"이미 차단된 회원입니다\"")
    void blockErrors() throws Exception {
        block(me, meName).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CANNOT_BLOCK_SELF"));
        block(me, "no_such_user_179").andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));

        block(me, otherName).andExpect(status().isCreated());
        block(me, otherName).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_BLOCKED"))
                .andExpect(jsonPath("$.message").value("이미 차단된 회원입니다"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_blocks WHERE blocker_id = ?", Long.class, me)).isEqualTo(1);
    }

    @Test
    @DisplayName("상대가 나를 차단했어도 나는 상대를 차단할 수 있음 (차단 기록은 각자 한 방향씩)")
    void blockEachOther() throws Exception {
        block(other, meName).andExpect(status().isCreated());

        block(me, otherName).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("해제: 204, 끊었던 팔로우는 되살리지 않음. 차단하지 않은 회원이면 404 BLOCK_NOT_FOUND")
    void unblock() throws Exception {
        follow(me, otherName).andExpect(status().isCreated());
        block(me, otherName).andExpect(status().isCreated());

        unblock(me, otherName).andExpect(status().isNoContent());
        flush();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_blocks", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM follows WHERE follower_id = ?", Long.class, me)).isZero();
        unblock(me, otherName).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("BLOCK_NOT_FOUND"));
        unblock(me, "no_such_user_179").andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
    }

    @Test
    @DisplayName("탈퇴(익명화)한 회원도 차단 목록에 남고, 바뀐 아이디로 해제할 수 있음")
    void unblockWithdrawnUser() throws Exception {
        block(me, otherName).andExpect(status().isCreated());
        String anonymized = "withdrawn_" + other;
        jdbc.update("UPDATE users SET username = ?, display_name = NULL, status = 'WITHDRAWN', deleted_at = now() WHERE id = ?",
                anonymized, other);

        String list = body(as(me, get("/api/v1/me/blocks").param("limit", "10")));
        assertThat(JsonPath.<List<String>>read(list, "$.users[*].username")).containsExactly(anonymized);

        unblock(me, anonymized).andExpect(status().isNoContent());
        flush();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_blocks WHERE blocker_id = ?", Long.class, me)).isZero();
    }

    @Test
    @DisplayName("상대가 나를 차단한 걸 내가 해제할 수는 없음 (내 차단만 풂)")
    void cannotUnblockOthersBlock() throws Exception {
        block(other, meName).andExpect(status().isCreated());

        unblock(me, otherName).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("BLOCK_NOT_FOUND"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_blocks", Long.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("차단한 사이 팔로우: 내가 차단했으면 409 CANNOT_FOLLOW_BLOCKED, 상대가 나를 차단했으면 없는 회원처럼 404")
    void followBlocked() throws Exception {
        block(me, otherName).andExpect(status().isCreated());

        follow(me, otherName).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CANNOT_FOLLOW_BLOCKED"));
        follow(other, meName).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM follows", Long.class)).isZero();
    }

    @Test
    @DisplayName("게시물: 차단한 사이는 전체 공개 글도 상세 · 좋아요 · 댓글 달기가 404 (양방향), 해제하면 다시 보임")
    void feedAccessBlockedBothWays() throws Exception {
        long myFeed = insertFeed(me);
        long otherFeed = insertFeed(other);
        block(me, otherName).andExpect(status().isCreated());

        mvc.perform(as(me, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, otherFeed)))).andExpect(status().isNotFound());
        mvc.perform(as(other, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, myFeed)))).andExpect(status().isNotFound());
        mvc.perform(as(other, post("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, myFeed) + "/likes"))).andExpect(status().isNotFound());
        mvc.perform(as(other, post("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, myFeed) + "/comments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"차단된 댓글\",\"parentId\":null}"))).andExpect(status().isNotFound());
        // 내 글은 나에게 그대로 보임 (OWNER는 차단 판정보다 먼저)
        mvc.perform(as(me, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, myFeed)))).andExpect(status().isOk());

        unblock(me, otherName).andExpect(status().isNoContent());
        mvc.perform(as(other, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, myFeed)))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("차단 목록: 최근 차단순, limit · cursor 페이지, 공개 id · 표시 이름(없으면 아이디)만 내보냄")
    void myBlocks() throws Exception {
        long nameless = insertUser(null);
        long third = insertUser("셋째");
        block(me, otherName).andExpect(status().isCreated());
        block(me, usernameOf(nameless)).andExpect(status().isCreated());
        block(me, usernameOf(third)).andExpect(status().isCreated());
        // 다른 사람이 한 차단은 내 목록에 안 나옴
        block(third, meName).andExpect(status().isCreated());

        String first = body(as(me, get("/api/v1/me/blocks").param("limit", "2")));
        List<String> firstNames = JsonPath.read(first, "$.users[*].username");
        assertThat(firstNames).containsExactly(usernameOf(third), usernameOf(nameless));
        assertThat((Boolean) JsonPath.read(first, "$.hasNext")).isTrue();
        assertThat((String) JsonPath.read(first, "$.users[0].id")).isEqualTo(publicIdOf(third));
        assertThat((String) JsonPath.read(first, "$.users[1].nickname")).isEqualTo(usernameOf(nameless));
        assertThat(first).doesNotContain("\"userId\"").doesNotContain("\"blockId\"");

        Number cursor = JsonPath.read(first, "$.nextCursor");
        String second = body(as(me, get("/api/v1/me/blocks").param("limit", "2").param("cursor", cursor.toString())));
        List<String> secondNames = JsonPath.read(second, "$.users[*].username");
        assertThat(secondNames).containsExactly(otherName);
        assertThat((Boolean) JsonPath.read(second, "$.hasNext")).isFalse();
        assertThat((Object) JsonPath.read(second, "$.nextCursor")).isNull();
    }

    @Test
    @DisplayName("차단 목록 입력 검증: limit 없음 · 0 · 51은 400, cursor 0은 400, 비로그인 401")
    void myBlocksValidation() throws Exception {
        mvc.perform(as(me, get("/api/v1/me/blocks"))).andExpect(status().isBadRequest());
        mvc.perform(as(me, get("/api/v1/me/blocks").param("limit", "0"))).andExpect(status().isBadRequest());
        mvc.perform(as(me, get("/api/v1/me/blocks").param("limit", "51"))).andExpect(status().isBadRequest());
        mvc.perform(as(me, get("/api/v1/me/blocks").param("limit", "10").param("cursor", "0"))).andExpect(status().isBadRequest());
        mvc.perform(api(get("/api/v1/me/blocks").param("limit", "10"))).andExpect(status().isUnauthorized());
        mvc.perform(api(post("/api/v1/users/" + otherName + "/block"))).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("DB 제약: 같은 차단 두 번은 UNIQUE로 저장되지 않음")
    void uniqueConstraint() {
        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", me, other);

        assertThatThrownBy(() -> jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", me, other))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("DB 제약: 자기 자신 차단은 CHECK로 저장되지 않음")
    void notSelfConstraint() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", me, me))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // 테스트 트랜잭션 안이라 JPA가 아직 보내지 않은 DELETE를 JDBC로 읽기 전에 내보냄 (실제 요청은 요청마다 커밋됨)
    private void flush() {
        entityManager.flush();
        entityManager.clear();
    }

    private ResultActions block(long userId, String username) throws Exception {
        return mvc.perform(as(userId, post("/api/v1/users/" + username + "/block")));
    }

    private ResultActions unblock(long userId, String username) throws Exception {
        return mvc.perform(as(userId, delete("/api/v1/users/" + username + "/block")));
    }

    private ResultActions follow(long userId, String username) throws Exception {
        return mvc.perform(as(userId, post("/api/v1/users/" + username + "/follow")));
    }

    private String body(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private Map<String, Object> counts(long userId) {
        return jdbc.queryForMap("SELECT follower_count, following_count FROM users WHERE id = ?", userId);
    }

    private long insertFeed(long userId) {
        return jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '본문', 'PUBLIC') RETURNING id",
                Long.class, userId);
    }

    private long insertUser(String displayName) {
        String username = "b" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email, display_name) VALUES (?, ?, ?) RETURNING id",
                Long.class, username, username + "@example.com", displayName);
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

    private String publicIdOf(long userId) {
        return jdbc.queryForObject("SELECT public_id::text FROM users WHERE id = ?", String.class, userId);
    }

    private static MockHttpServletRequestBuilder api(MockHttpServletRequestBuilder request) {
        return request.servletPath("/api/v1").with(csrf());
    }

    private static MockHttpServletRequestBuilder as(long userId, MockHttpServletRequestBuilder request) {
        return api(request).with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")))));
    }
}
