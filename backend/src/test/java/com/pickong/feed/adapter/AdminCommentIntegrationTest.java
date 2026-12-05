package com.pickong.feed.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.error.BusinessException;
import com.pickong.feed.application.dto.AdminCommentPage;
import com.pickong.feed.application.port.in.AdminCommentQueryUseCase;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminCommentIntegrationTest {

    @Autowired
    private AdminCommentQueryUseCase comments;
    @Autowired
    private JdbcTemplate jdbc;

    private final String tag = UUID.randomUUID().toString().substring(0, 8);
    private long user;
    private long feed;
    private long normal;
    private long hidden;
    private long reported;

    @BeforeEach
    void setUp() {
        user = jdbc.queryForObject("INSERT INTO users (username, display_name) VALUES (?, '댓글러') RETURNING id",
                Long.class, "c_" + tag);
        feed = jdbc.queryForObject("INSERT INTO feeds (user_id, content) VALUES (?, '글') RETURNING id", Long.class, user);
        normal = comment(tag + " 100% 좋아요", false, false);
        hidden = comment(tag + " 1000원 광고", true, false);
        reported = comment(tag + " 신고된 댓글", false, false);
        comment(tag + " 삭제한 댓글", false, true);
        jdbc.update("INSERT INTO reports (reporter_id, target_type, target_id, reason) VALUES (?, 'COMMENT', ?, 'SPAM')",
                user, reported);
    }

    @Test
    @DisplayName("삭제한 댓글은 빼고 최신순으로 보여 주며, 신고와 숨김으로 거른다")
    void filters() {
        assertThat(ids(tag, "ALL")).containsExactly(reported, hidden, normal);
        assertThat(ids(tag, "HIDDEN")).containsExactly(hidden);
        assertThat(ids(tag, "REPORTED")).containsExactly(reported);
        assertThat(comments.list(tag, "REPORTED", 0).items().getFirst().reportCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("검색어의 %는 글자 그대로 찾고, 잘못된 필터와 쪽 번호는 거절한다")
    void searchAndInput() {
        assertThat(ids("100%", "ALL")).contains(normal).doesNotContain(hidden);
        assertThatThrownBy(() -> comments.list("", "WRONG", 0)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> comments.list("", "ALL", -1)).isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("삭제한 게시물의 댓글은 나오지 않는다")
    void excludesDeletedFeed() {
        jdbc.update("UPDATE feeds SET deleted_at = now() WHERE id = ?", feed);

        assertThat(ids(tag, "ALL")).isEmpty();
    }

    private java.util.List<Long> ids(String query, String filter) {
        return comments.list(query, filter, 0).items().stream().map(AdminCommentPage.Item::id).toList();
    }

    private long comment(String content, boolean isHidden, boolean isDeleted) {
        return jdbc.queryForObject("""
                INSERT INTO comments (feed_id, user_id, content, hidden_at, deleted_at)
                VALUES (?, ?, ?, CASE WHEN ? THEN now() END, CASE WHEN ? THEN now() END) RETURNING id
                """, Long.class, feed, user, content, isHidden, isDeleted);
    }
}
