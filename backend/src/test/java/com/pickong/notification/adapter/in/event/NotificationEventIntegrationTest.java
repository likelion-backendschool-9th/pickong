package com.pickong.notification.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.feed.application.dto.CreateCommentCommand;
import com.pickong.feed.application.port.in.CommentReactionUseCase;
import com.pickong.feed.application.port.in.CommentUseCase;
import com.pickong.feed.application.port.in.FeedReactionUseCase;
import com.pickong.notification.application.port.in.NotificationUseCase;
import com.pickong.social.application.port.in.RelationCommandUseCase;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 팔로우 · 좋아요 · 댓글이 커밋된 뒤 알림이 만들어지는지 (#319). 커밋 후 리스너는 실제로 커밋돼야 불려서 테스트 전체를
 * 트랜잭션으로 감싸지 않고, 만든 게시물 · 회원은 끝나고 지웁니다 (댓글 · 좋아요 · 팔로우 · 알림은 CASCADE).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class NotificationEventIntegrationTest {

    @Autowired
    RelationCommandUseCase relations;

    @Autowired
    FeedReactionUseCase feedReactions;

    @Autowired
    CommentUseCase comments;

    @Autowired
    CommentReactionUseCase commentReactions;

    @Autowired
    NotificationUseCase notifications;

    @Autowired
    JdbcTemplate jdbc;

    private final List<Long> createdUsers = new ArrayList<>();
    private long owner;
    private long jimin;
    private long minsu;
    private long feed;

    @BeforeEach
    void setUp() {
        owner = insertUser();
        jimin = insertUser();
        minsu = insertUser();
        feed = jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '게시물', 'PUBLIC') RETURNING id",
                Long.class, owner);
    }

    @AfterEach
    void cleanUp() {
        for (Long id : createdUsers) {
            jdbc.update("DELETE FROM feeds WHERE user_id = ?", id);
        }
        for (Long id : createdUsers) {
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
    }

    @Test
    @DisplayName("팔로우 → 팔로우된 회원에게 FOLLOW. 끊었다가 다시 팔로우해도 하나만")
    void follow() {
        relations.follow(jimin, usernameOf(owner));
        relations.unfollow(jimin, usernameOf(owner));
        relations.follow(jimin, usernameOf(owner));

        assertThat(rows(owner)).containsExactly("FOLLOW:" + jimin + ":null:null");
    }

    @Test
    @DisplayName("게시물 좋아요 → 작성자에게 FEED_LIKE. 취소 후 다시 좋아요해도 하나만, 내 글 좋아요는 알림 없음")
    void feedLike() {
        feedReactions.likeFeed(feed, jimin);
        feedReactions.unlikeFeed(feed, jimin);
        feedReactions.likeFeed(feed, jimin);
        feedReactions.likeFeed(feed, owner);

        assertThat(rows(owner)).containsExactly("FEED_LIKE:" + jimin + ":FEED:" + feed);
    }

    @Test
    @DisplayName("댓글 → 작성자에게 COMMENT, 답글 → 원래 댓글 작성자에게 COMMENT_REPLY + 게시물 작성자에게 COMMENT")
    void commentAndReply() {
        long comment = comments.createComment(feed, new CreateCommentCommand(jimin, null, "댓글")).getId();
        long reply = comments.createComment(feed, new CreateCommentCommand(minsu, comment, "답글")).getId();

        assertThat(rows(owner)).containsExactlyInAnyOrder(
                "COMMENT:" + jimin + ":COMMENT:" + comment,
                "COMMENT:" + minsu + ":COMMENT:" + reply);
        assertThat(rows(jimin)).containsExactly("COMMENT_REPLY:" + minsu + ":COMMENT:" + reply);
        assertThat(rows(minsu)).isEmpty();
    }

    @Test
    @DisplayName("게시물 작성자 댓글에 남이 답글 → 작성자에게는 COMMENT_REPLY 하나만. 내 글에 내 댓글 · 내 답글은 알림 없음")
    void replyToOwner() {
        long ownerComment = comments.createComment(feed, new CreateCommentCommand(owner, null, "작성자 댓글")).getId();
        long reply = comments.createComment(feed, new CreateCommentCommand(jimin, ownerComment, "답글")).getId();
        comments.createComment(feed, new CreateCommentCommand(owner, ownerComment, "내 답글"));

        assertThat(rows(owner)).containsExactly("COMMENT_REPLY:" + jimin + ":COMMENT:" + reply);
    }

    @Test
    @DisplayName("댓글 좋아요 → 댓글 작성자에게 COMMENT_LIKE")
    void commentLike() {
        long comment = comments.createComment(feed, new CreateCommentCommand(jimin, null, "댓글")).getId();

        commentReactions.likeComment(feed, comment, minsu);

        assertThat(rows(jimin)).containsExactly("COMMENT_LIKE:" + minsu + ":COMMENT:" + comment);
    }

    @Test
    @DisplayName("탈퇴 정리: 그 회원이 받은 알림과 그 회원이 한 일의 알림을 지움")
    void deleteAllOf() {
        relations.follow(jimin, usernameOf(owner));
        relations.follow(owner, usernameOf(jimin));
        relations.follow(minsu, usernameOf(owner));

        notifications.deleteAllOf(jimin);

        assertThat(rows(owner)).containsExactly("FOLLOW:" + minsu + ":null:null");
        assertThat(rows(jimin)).isEmpty();
    }

    /** 받은 알림을 "종류:한 사람:대상 종류:대상 id"로 */
    private List<String> rows(long userId) {
        return jdbc.query("SELECT type, actor_id, target_type, target_id FROM notifications WHERE user_id = ? ORDER BY id",
                (rs, n) -> rs.getString(1) + ":" + rs.getLong(2) + ":" + rs.getString(3) + ":" + rs.getObject(4),
                userId);
    }

    private long insertUser() {
        String username = "e" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        createdUsers.add(id);
        return id;
    }

    private String usernameOf(long userId) {
        return jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, userId);
    }
}
