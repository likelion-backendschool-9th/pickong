package com.pickong.feed.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.feed.FeedTestIds;
import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import com.pickong.feed.application.port.in.FeedModerationUseCase;
import jakarta.persistence.EntityManager;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 화면 숫자 두 개를 실제 API와 DB로 확인함 (#184)
 * - 프로필 "게시물 N"(users.feed_count): 작성 +1, 본인 삭제 -1, 관리자 숨김 -1, 해제 +1
 * - 피드 카드 "댓글 N개"(commentCount): 삭제를 뺀 댓글과 답글(숨김 포함)을 보여 줄 때 셈
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class FeedCounterIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    // 같은 테스트 트랜잭션 안에서 API로 다시 읽기 전에 쓰기를 내보내고(flush) 읽어 둔 엔티티를 비움(clear)
    @Autowired
    EntityManager entityManager;

    @Autowired
    FeedModerationUseCase moderation;

    private long me;
    private String myUsername;

    @BeforeEach
    void setUp() {
        me = insertUser();
        myUsername = jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, me);
    }

    @Test
    @DisplayName("게시물을 쓰면 프로필 게시물 수가 오르고(전체 · 팔로워 공개만, 나만 보기는 안 셈), 본인이 지우면 내려감 (#233)")
    void postCountFollowsCreateAndDelete() throws Exception {
        long first = createFeed("PUBLIC");
        createFeed("FOLLOWERS");
        long privateFeed = createFeed("PRIVATE");
        assertThat(profilePostCount()).isEqualTo(2);

        mvc.perform(as(delete("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, first)))).andExpect(status().isNoContent());
        assertThat(profilePostCount()).isEqualTo(1);
        // 나만 보기 글은 처음부터 세지 않아서 지워도 그대로
        mvc.perform(as(delete("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, privateFeed)))).andExpect(status().isNoContent());
        assertThat(profilePostCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("공개 범위를 나만 보기로 바꾸면 -1, 다시 공개로 바꾸면 +1, 전체 ↔ 팔로워 공개는 그대로 (#233)")
    void postCountFollowsVisibilityChange() throws Exception {
        long feed = createFeed("PUBLIC");
        assertThat(profilePostCount()).isEqualTo(1);

        updateVisibility(feed, "PRIVATE");
        assertThat(profilePostCount()).isZero();
        updateVisibility(feed, "PRIVATE");
        assertThat(profilePostCount()).isZero();
        updateVisibility(feed, "FOLLOWERS");
        assertThat(profilePostCount()).isEqualTo(1);
        updateVisibility(feed, "PUBLIC");
        assertThat(profilePostCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("관리자가 숨기면 -1, 해제하면 +1, 같은 요청을 반복하면 그대로 (#233)")
    void postCountFollowsModeration() throws Exception {
        long admin = insertAdmin();
        long feed = createFeed("PUBLIC");
        createFeed("PUBLIC");

        setHidden(feed, true, admin);
        assertThat(profilePostCount()).isEqualTo(1);
        setHidden(feed, true, admin);
        assertThat(profilePostCount()).isEqualTo(1);
        setHidden(feed, false, admin);
        assertThat(profilePostCount()).isEqualTo(2);
        setHidden(feed, false, admin);
        assertThat(profilePostCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("숨긴 게시물은 공개 범위를 바꾸거나 본인이 지워도 게시물 수가 그대로 (#233)")
    void hiddenPostIsNotCountedTwice() throws Exception {
        long admin = insertAdmin();
        long feed = createFeed("PUBLIC");
        createFeed("PUBLIC");
        setHidden(feed, true, admin);

        updateVisibility(feed, "PRIVATE");
        assertThat(profilePostCount()).isEqualTo(1);
        updateVisibility(feed, "PUBLIC");
        assertThat(profilePostCount()).isEqualTo(1);
        mvc.perform(as(delete("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed)))).andExpect(status().isNoContent());
        assertThat(profilePostCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("나만 보기 게시물은 숨기고 해제해도 게시물 수가 그대로 (#233)")
    void privatePostModerationKeepsCount() throws Exception {
        long admin = insertAdmin();
        createFeed("PUBLIC");
        long privateFeed = createFeed("PRIVATE");

        setHidden(privateFeed, true, admin);
        assertThat(profilePostCount()).isEqualTo(1);
        setHidden(privateFeed, false, admin);
        assertThat(profilePostCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("본문이 없어 작성이 실패하면 게시물 수는 그대로")
    void failedCreateKeepsCount() throws Exception {
        mvc.perform(as(post("/api/v1/feeds")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"  \",\"visibility\":\"PUBLIC\"}"))
                .andExpect(status().isBadRequest());

        assertThat(profilePostCount()).isZero();
    }

    @Test
    @DisplayName("피드 응답의 댓글 수는 답글과 숨김 댓글을 포함하고 삭제 댓글은 빼서, 보여 줄 때 실제 개수로 셈")
    void commentCountIsLive() throws Exception {
        long feed = createFeed("PUBLIC");
        long root = insertComment(feed, null);
        insertComment(feed, root);
        long deleted = insertComment(feed, null);
        jdbc.update("UPDATE comments SET deleted_at = now() WHERE id = ?", deleted);
        long hidden = insertComment(feed, null);
        jdbc.update("UPDATE comments SET hidden_at = now() WHERE id = ?", hidden);
        // 다른 게시물의 댓글은 섞이지 않아야 됨
        insertComment(createFeed("PUBLIC"), null);

        String detail = body(as(get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed))));
        assertThat(((Number) JsonPath.read(detail, "$.commentCount")).longValue()).isEqualTo(3);

        String page = body(as(get("/api/v1/users/" + myUsername + "/feeds").param("limit", "10")));
        List<Number> counts = JsonPath.read(page, "$.feeds[?(@.id == '" + FeedTestIds.publicId(jdbc, feed) + "')].commentCount");
        assertThat(counts).extracting(Number::longValue).containsExactly(3L);
    }

    private long profilePostCount() throws Exception {
        // 게시물 수는 DB를 바로 고치는 UPDATE라, 같은 테스트 트랜잭션에 먼저 읽어 둔 회원 엔티티가 남아 있으면 옛 값이 보임
        // 실제 요청은 매번 새로 읽어서 상관없음. 테스트에서만 비우고 다시 읽음
        entityManager.flush();
        entityManager.clear();
        String body = body(as(get("/api/v1/users/" + myUsername)));
        return ((Number) JsonPath.read(body, "$.postCount")).longValue();
    }

    private void setHidden(long feedId, boolean hidden, long adminId) {
        entityManager.flush();
        entityManager.clear();
        moderation.setHidden(feedId, hidden, hidden ? "운영 정책 위반" : null, adminId, null);
    }

    private void updateVisibility(long feedId, String visibility) throws Exception {
        mvc.perform(as(put("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feedId))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"본문\",\"visibility\":\"" + visibility + "\"}"))
                .andExpect(status().isOk());
    }

    private long createFeed(String visibility) throws Exception {
        String body = mvc.perform(as(post("/api/v1/feeds")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"본문\",\"visibility\":\"" + visibility + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return FeedTestIds.internalId(jdbc, JsonPath.read(body, "$.id"));
    }

    private long insertComment(long feedId, Long parentId) {
        return jdbc.queryForObject("INSERT INTO comments (feed_id, user_id, content, parent_id) VALUES (?, ?, '댓글', ?) RETURNING id",
                Long.class, feedId, me, parentId);
    }

    private String body(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request) {
        return request.servletPath("/api/v1").with(csrf()).with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(me), null, List.of(new SimpleGrantedAuthority("ROLE_USER")))));
    }

    // 처리 기록(admin_action_logs)이 admins를 외래키로 가리킴
    private long insertAdmin() {
        String username = "a" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject(
                "INSERT INTO admins (username, password_hash, role, status) VALUES (?, 'test-only', 'OPERATOR', 'ACTIVE') RETURNING id",
                Long.class, username);
    }

    private long insertUser() {
        String username = "k" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둠
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }
}
