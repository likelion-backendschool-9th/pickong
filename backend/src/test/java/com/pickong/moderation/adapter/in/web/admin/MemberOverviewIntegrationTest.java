package com.pickong.moderation.adapter.in.web.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.LoginUser;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 회원 상세 overview. 데이터는 테스트 트랜잭션에서 롤백합니다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class MemberOverviewIntegrationTest {
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-25T03:00:00Z");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean Clock clock;
    private String prefix;
    private long adminId;

    @BeforeEach
    void setUp() {
        prefix = "ov" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        given(clock.instant()).willReturn(NOW.toInstant());
        given(clock.getZone()).willReturn(ZoneOffset.UTC);
        adminId = jdbc.queryForObject("""
                INSERT INTO admins(username,password_hash,role,status)
                VALUES (?,'test-only','STAFF','ACTIVE') RETURNING id
                """, Long.class, prefix);
    }

    @Test
    void returnsMemberHistoryWithoutContactOrReporter() throws Exception {
        long author = user("author", "상세 이름", "ACTIVE", 4, 5, NOW.minusDays(10));
        long reporter = user("reporter", "신고자", "ACTIVE", 0, 0, NOW);
        long kept = feed(author, "보이는 글", NOW.minusHours(1), null, null);
        long hidden = feed(author, "숨긴 글", NOW, NOW.minusMinutes(5), null);
        feed(author, "지운 글", NOW.minusHours(2), null, NOW);
        long comment = comment(kept, author, "댓글", NOW, null, null);
        comment(kept, author, "숨긴 댓글", NOW.minusMinutes(1), NOW, null);
        comment(kept, author, "지운 댓글", NOW, null, NOW);
        comment(kept, author, "   ", NOW, null, null);
        long userReport = report(reporter, "USER", author, null, false, NOW.minusHours(3));
        long feedReport = report(reporter, "FEED", hidden, "{\"reportedUserId\":" + reporter + "}", true, NOW.minusHours(1));
        long old = sanction(author, "WARNING", "지난 경고", NOW.minusDays(2), null, NOW.minusDays(1));
        long current = sanction(author, "SUSPEND", "정지", NOW.minusHours(1), NOW.minusHours(1).plusHours(168), null);

        JsonNode body = overview(author);
        assertThat(body.get("user").get("id").asString()).isEqualTo(Long.toString(author));
        assertThat(body.get("user").get("username").asString()).isEqualTo(prefix + "author");
        assertThat(body.get("user").get("nickname").asString()).isEqualTo("상세 이름");
        assertThat(body.get("user").get("isCreator").isNull()).isTrue();
        assertThat(body.get("user").get("status").asString()).isEqualTo("ACTIVE");
        assertThat(body.get("user").get("postCount").asLong()).isEqualTo(2);
        assertThat(body.get("user").get("reportCount").asLong()).isEqualTo(2);
        assertThat(body.get("user").get("sanction").get("id").asString()).isEqualTo(Long.toString(current));
        assertThat(body.get("user").get("sanction").get("type").asString()).isEqualTo("SUSPEND_7");
        assertThat(body.get("joinedAt").asString()).startsWith("2026-11-15");
        assertThat(body.get("followerCount").asLong()).isEqualTo(4);
        assertThat(body.get("followingCount").asLong()).isEqualTo(5);
        assertThat(body.get("commentCount").asLong()).isEqualTo(2);
        assertThat(body.get("posts")).extracting(node -> node.get("title").asString()).containsExactly("숨긴 글", "보이는 글");
        assertThat(body.get("posts").get(0).get("hidden").asBoolean()).isTrue();
        assertThat(body.get("posts").get(0).get("id").asString()).hasSize(36);
        assertThat(body.get("posts").get(0).get("reportCount").asLong()).isEqualTo(1);
        assertThat(body.get("posts").get(0).get("imageUrl").isNull()).isTrue();
        assertThat(body.get("comments")).extracting(node -> node.get("content").asString()).containsExactly("댓글", "숨긴 댓글");
        assertThat(body.get("comments").get(0).get("id").asString()).isEqualTo(Long.toString(comment));
        assertThat(body.get("comments").get(0).get("postId").asString()).hasSize(36);
        assertThat(body.get("comments").get(1).get("hidden").asBoolean()).isTrue();
        assertThat(body.get("reports")).extracting(node -> node.get("id").asString())
                .containsExactly(Long.toString(feedReport), Long.toString(userReport));
        assertThat(body.get("reports").get(0).get("targetType").asString()).isEqualTo("POST");
        assertThat(body.get("reports").get(1).get("targetType").asString()).isEqualTo("USER");
        assertThat(body.get("reports").get(0).get("status").asString()).isEqualTo("RESOLVED");
        assertThat(body.get("sanctionHistory")).extracting(node -> node.get("id").asString())
                .containsExactly(Long.toString(current), Long.toString(old));
        assertThat(body.get("sanctionHistory").get(1).get("endedAt").isNull()).isFalse();
        assertThat(body.get("sanctionHistory").get(0).get("endedAt").isNull()).isTrue();
        assertThat(body.toString()).doesNotContain("reporter", "email", "password", prefix + "reporter");
        assertThat(jdbc.queryForObject("SELECT id FROM feeds WHERE id=?", Long.class, kept)).isEqualTo(kept);
    }

    @Test
    void missingMemberIsNotFoundAndEmptyHistoryIsOk() throws Exception {
        long quiet = user("quiet", "  ", "WITHDRAWN", 0, 0, NOW);
        mvc.perform(request(Long.MAX_VALUE)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        JsonNode body = overview(quiet);
        assertThat(body.get("user").get("nickname").asString()).isEqualTo(prefix + "quiet");
        assertThat(body.get("user").get("status").asString()).isEqualTo("WITHDRAWN");
        assertThat(body.get("user").get("sanction").isNull()).isTrue();
        assertThat(body.get("posts").isEmpty()).isTrue();
        assertThat(body.get("comments").isEmpty()).isTrue();
        assertThat(body.get("reports").isEmpty()).isTrue();
        assertThat(body.get("sanctionHistory").isEmpty()).isTrue();
        assertThat(body.get("commentCount").asLong()).isZero();
    }

    @Test
    void keepsNewestTwentyAndUsesSnapshotWhenTargetIsGone() throws Exception {
        long author = user("author", null, "ACTIVE", 0, 0, NOW);
        long other = user("other", null, "ACTIVE", 0, 0, NOW);
        long oldestActive = sanction(author, "WARNING", "active", NOW.minusDays(10), null, null);
        long latestReport = 0;
        long latestComment = 0;
        long latestSanction = 0;
        for (int i = 0; i < 21; i++) {
            OffsetDateTime created = NOW.minusHours(30 - i);
            long post = feed(author, "post" + i, created, null, null);
            latestComment = comment(post, author, "comment" + i, created, null, null);
            latestReport = report(other, "FEED", post, null, false, created);
            latestSanction = sanction(author, "WARNING", "ended" + i, created, null, created.plusMinutes(1));
        }
        long snapshotReport = report(other, "FEED", 9_000_000_000_000L,
                "{\"reportedUserId\":\"+" + author + "\"}", false, NOW);
        report(other, "FEED", 9_000_000_000_001L, "{malformed", false, NOW);
        JsonNode body = overview(author);
        assertThat(body.get("posts")).hasSize(20);
        assertThat(body.get("posts").get(0).get("title").asString()).isEqualTo("post20");
        assertThat(body.get("user").get("postCount").asLong()).isEqualTo(21);
        assertThat(body.get("comments")).hasSize(20);
        assertThat(body.get("comments").get(0).get("id").asString()).isEqualTo(Long.toString(latestComment));
        assertThat(body.get("reports")).hasSize(20);
        assertThat(body.get("user").get("reportCount").asLong()).isEqualTo(22);
        assertThat(body.get("reports").get(0).get("id").asString()).isEqualTo(Long.toString(snapshotReport));
        assertThat(body.get("reports").get(1).get("id").asString()).isEqualTo(Long.toString(latestReport));
        assertThat(body.get("reports").get(0).get("detail").isNull()).isTrue();
        assertThat(body.get("sanctionHistory")).hasSize(20);
        assertThat(body.get("sanctionHistory").get(0).get("id").asString()).isEqualTo(Long.toString(latestSanction));
        assertThat(body.get("user").get("sanction").get("id").asString()).isEqualTo(Long.toString(oldestActive));
    }

    @Test
    void anonymousAndMemberCannotRead() throws Exception {
        mvc.perform(get("/api/v1/admin/users/1/overview").servletPath("/api/v1"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/v1/admin/users/1/overview").servletPath("/api/v1")
                        .with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                                new LoginUser(1L), null, List.of(new SimpleGrantedAuthority("ROLE_USER"))))))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private JsonNode overview(long userId) throws Exception {
        String body = mvc.perform(request(userId)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JSON.readTree(body);
    }

    private MockHttpServletRequestBuilder request(long userId) {
        return get("/api/v1/admin/users/" + userId + "/overview").servletPath("/api/v1")
                .with(authentication(UsernamePasswordAuthenticationToken.authenticated(new AdminPrincipal(adminId), null,
                        List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))));
    }

    private long user(String suffix, String name, String state, long followers, long following, OffsetDateTime joinedAt) {
        return jdbc.queryForObject("""
                INSERT INTO users(username,display_name,status,follower_count,following_count,created_at)
                VALUES (?,?,?,?,?,?) RETURNING id
                """, Long.class, prefix + suffix, name, state, followers, following, joinedAt);
    }

    private long feed(long userId, String content, OffsetDateTime createdAt, OffsetDateTime hiddenAt, OffsetDateTime deletedAt) {
        return jdbc.queryForObject("""
                INSERT INTO feeds(user_id,content,created_at,hidden_at,deleted_at) VALUES (?,?,?,?,?) RETURNING id
                """, Long.class, userId, content, createdAt, hiddenAt, deletedAt);
    }

    private long comment(long feedId, long userId, String content, OffsetDateTime createdAt, OffsetDateTime hiddenAt, OffsetDateTime deletedAt) {
        return jdbc.queryForObject("""
                INSERT INTO comments(feed_id,user_id,content,created_at,hidden_at,deleted_at) VALUES (?,?,?,?,?,?) RETURNING id
                """, Long.class, feedId, userId, content, createdAt, hiddenAt, deletedAt);
    }

    private long sanction(long userId, String type, String reason, OffsetDateTime startedAt, OffsetDateTime until, OffsetDateTime endedAt) {
        return jdbc.queryForObject("""
                INSERT INTO user_sanctions(user_id,type,reason,admin_id,created_at,suspended_until,ended_at,end_reason,revoked_at,revoked_by_admin_id)
                VALUES (?,?,?,?,?,?,?,?,?,?) RETURNING id
                """, Long.class, userId, type, reason, adminId, startedAt, until, endedAt, endedAt == null ? null : "REVOKED",
                endedAt, endedAt == null ? null : adminId);
    }

    private long report(long reporterId, String type, long targetId, String snapshot, boolean resolved, OffsetDateTime createdAt) {
        return jdbc.queryForObject("""
                INSERT INTO reports(reporter_id,target_type,target_id,reason,detail,snapshot,status,resolution_action,handled_by,handled_at,created_at)
                VALUES (?,?,?,'SPAM',NULL,?,?,?,?,?,?) RETURNING id
                """, Long.class, reporterId, type, targetId, snapshot == null ? "{\"reportedUserId\":1,\"text\":\"내용\"}" : snapshot,
                resolved ? "RESOLVED" : "PENDING", resolved ? "DISMISS" : null, resolved ? adminId : null, resolved ? createdAt : null, createdAt);
    }
}
