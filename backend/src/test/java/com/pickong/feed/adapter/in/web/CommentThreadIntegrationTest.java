package com.pickong.feed.adapter.in.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import com.pickong.feed.FeedTestIds;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * 댓글 하나 조회 GET /feeds/{id}/comments/{commentId} (#319, 알림에서 댓글로 바로 갈 때)
 * 목록 · 답글 목록과 같은 기준(숨김 · 삭제 · 차단 · 공개 범위)으로 보이는지 확인함
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class CommentThreadIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entityManager;

    private long owner;
    private long me;
    private long other;
    private long feed;

    @BeforeEach
    void setUp() {
        owner = insertUser();
        me = insertUser();
        other = insertUser();
        feed = insertFeed(owner, "PUBLIC");
    }

    @Test
    @DisplayName("최상위 댓글: comment에 답글 수를 담고 reply는 null")
    void topLevel() throws Exception {
        long comment = insertComment(feed, other, null);
        insertComment(feed, me, comment);
        long hiddenReply = insertComment(feed, owner, comment);
        jdbc.update("UPDATE comments SET hidden_at = now() WHERE id = ?", hiddenReply);

        read(me, feed, comment)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comment.id").value(String.valueOf(comment)))
                .andExpect(jsonPath("$.comment.postId").value(FeedTestIds.publicId(jdbc, feed)))
                .andExpect(jsonPath("$.comment.replyCount").value(2))
                .andExpect(jsonPath("$.comment.author.username").isNotEmpty())
                .andExpect(jsonPath("$.reply").doesNotExist());
    }

    @Test
    @DisplayName("답글: 원래 댓글과 그 답글을 함께, 원래 댓글이 지워졌으면 삭제된 댓글로")
    void reply() throws Exception {
        long parent = insertComment(feed, me, null);
        long reply = insertComment(feed, other, parent);

        read(me, feed, reply)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comment.id").value(String.valueOf(parent)))
                .andExpect(jsonPath("$.comment.replyCount").value(1))
                .andExpect(jsonPath("$.reply.id").value(String.valueOf(reply)))
                .andExpect(jsonPath("$.reply.parentId").value(String.valueOf(parent)));

        jdbc.update("UPDATE comments SET deleted_at = now() WHERE id = ?", parent);
        // 첫 조회에서 읽은 댓글이 같은 트랜잭션에 남아 있어 JDBC로 바꾼 값을 다시 읽게 비움
        entityManager.clear();
        read(me, feed, reply)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comment.deleted").value(true))
                .andExpect(jsonPath("$.comment.content").doesNotExist())
                .andExpect(jsonPath("$.reply.id").value(String.valueOf(reply)));
    }

    @Test
    @DisplayName("지운 댓글: 답글이 없으면 404, 지운 답글도 404")
    void deleted() throws Exception {
        long lonely = insertComment(feed, other, null);
        jdbc.update("UPDATE comments SET deleted_at = now() WHERE id = ?", lonely);
        expectNotFound(read(me, feed, lonely));

        long parent = insertComment(feed, me, null);
        long reply = insertComment(feed, other, parent);
        jdbc.update("UPDATE comments SET deleted_at = now() WHERE id = ?", reply);
        expectNotFound(read(me, feed, reply));
    }

    @Test
    @DisplayName("숨긴 댓글: 남에게는 내용 · 작성자를 가린 자리로, 작성자 본인은 그대로. 답글은 계속 보임 (#233)")
    void hidden() throws Exception {
        long comment = insertComment(feed, other, null);
        jdbc.update("UPDATE comments SET hidden_at = now() WHERE id = ?", comment);
        read(me, feed, comment)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comment.hidden").value(true))
                .andExpect(jsonPath("$.comment.content").doesNotExist())
                .andExpect(jsonPath("$.comment.author").doesNotExist());
        read(other, feed, comment)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comment.hidden").value(true))
                .andExpect(jsonPath("$.comment.content").isNotEmpty())
                .andExpect(jsonPath("$.comment.author.username").isNotEmpty());

        long reply = insertComment(feed, me, comment);
        read(me, feed, reply)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply.content").isNotEmpty());

        // 숨긴 댓글을 지우면 삭제 표시가 우선
        jdbc.update("UPDATE comments SET deleted_at = now() WHERE id = ?", comment);
        // 같은 트랜잭션이라 앞에서 읽은 댓글이 남아 있으면 바뀐 값이 안 보임
        entityManager.clear();
        read(me, feed, comment)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comment.deleted").value(true))
                .andExpect(jsonPath("$.comment.hidden").value(false))
                .andExpect(jsonPath("$.comment.content").doesNotExist());
    }

    @Test
    @DisplayName("차단 사이인 회원의 댓글 · 그 아래 답글은 404 (누가 차단했든)")
    void blocked() throws Exception {
        long comment = insertComment(feed, other, null);
        long reply = insertComment(feed, owner, comment);
        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", other, me);

        expectNotFound(read(me, feed, comment));
        expectNotFound(read(me, feed, reply));
    }

    @Test
    @DisplayName("다른 게시물의 댓글 번호를 넣으면 404, 볼 수 없는 게시물이면 게시물 404")
    void wrongFeedOrUnreadable() throws Exception {
        long otherFeed = insertFeed(owner, "PUBLIC");
        long comment = insertComment(otherFeed, other, null);
        expectNotFound(read(me, feed, comment));

        long privateFeed = insertFeed(owner, "PRIVATE");
        long privateComment = insertComment(privateFeed, owner, null);
        read(me, privateFeed, privateComment).andExpect(status().isNotFound());
    }

    private ResultActions read(long userId, long feedId, long commentId) throws Exception {
        return mvc.perform(get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feedId) + "/comments/" + commentId)
                .servletPath("/api/v1")
                .with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                        new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER"))))));
    }

    private static void expectNotFound(ResultActions result) throws Exception {
        result.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("COMMENT_NOT_FOUND"));
    }

    private long insertFeed(long userId, String visibility) {
        return jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '본문', ?) RETURNING id",
                Long.class, userId, visibility);
    }

    private long insertComment(long feedId, long userId, Long parentId) {
        return jdbc.queryForObject("INSERT INTO comments (feed_id, user_id, parent_id, content) VALUES (?, ?, ?, '댓글') RETURNING id",
                Long.class, feedId, userId, parentId);
    }

    private long insertUser() {
        String username = "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }
}
