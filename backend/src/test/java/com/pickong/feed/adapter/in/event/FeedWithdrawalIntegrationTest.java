package com.pickong.feed.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.feed.application.dto.FeedAuthor;
import com.pickong.feed.application.port.out.FeedAuthorStatusQueryPort;
import com.pickong.feed.application.port.out.FeedViewQueryPort;
import com.pickong.media.application.port.out.OrphanMediaQueryPort;
import com.pickong.user.application.port.in.UserWithdrawalUseCase;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 탈퇴 익명화 → UserWithdrawnEvent → FeedWithdrawalListener 흐름을 실제로 확인합니다 (#103).
 * anonymize가 자기 트랜잭션에서 커밋하므로 롤백 방식이 아닙니다. 끝나면 넣은 행만 지웁니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class FeedWithdrawalIntegrationTest {

    @Autowired
    UserWithdrawalUseCase withdrawals;

    @Autowired
    FeedViewQueryPort views;

    @Autowired
    FeedAuthorStatusQueryPort authorStatus;

    @Autowired
    OrphanMediaQueryPort orphans;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long other;
    private long othersFeed;
    private long myPhoto;
    private long othersPhoto;

    @BeforeEach
    void setUp() {
        me = user();
        other = user();
        // 탈퇴 신청 후 30일이 지나 익명화할 때가 된 회원
        jdbc.update("UPDATE users SET status = 'WITHDRAWN_PENDING', withdrawal_requested_at = now() - interval '31 days' WHERE id = ?", me);
        myPhoto = photo(me, feed(me, "PUBLIC"));
        feed(me, "FOLLOWERS");
        feed(me, "PRIVATE");
        long hidden = feed(me, "PUBLIC");
        jdbc.update("UPDATE feeds SET hidden_at = now() WHERE id = ?", hidden);
        othersFeed = feed(other, "PUBLIC");
        othersPhoto = photo(other, othersFeed);
        // 게시물 수는 나만 보기와 숨김을 뺀 2개
        jdbc.update("UPDATE users SET feed_count = 2 WHERE id = ?", me);
        jdbc.update("UPDATE users SET feed_count = 1 WHERE id = ?", other);
        jdbc.update("INSERT INTO comments (feed_id, user_id, content) VALUES (?, ?, '남긴 댓글')", othersFeed, me);
        jdbc.update("INSERT INTO feed_likes (feed_id, user_id) VALUES (?, ?)", othersFeed, me);
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM comments WHERE feed_id = ?", othersFeed);
        jdbc.update("DELETE FROM feed_likes WHERE feed_id = ?", othersFeed);
        for (long id : new long[] {me, other}) {
            jdbc.update("DELETE FROM feeds WHERE user_id = ?", id);
            jdbc.update("DELETE FROM media_files WHERE user_id = ?", id);
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
    }

    @Test
    @DisplayName("익명화하면 그 회원의 게시물만 소프트 삭제되고 게시물 수는 0, 댓글과 좋아요는 남는다")
    void softDeletesOnlyWithdrawnUsersFeeds() {
        assertThat(withdrawals.anonymize(me)).isTrue();

        assertThat(liveFeeds(me)).isZero();
        assertThat(count("SELECT count(*) FROM feeds WHERE user_id = ?", me)).isEqualTo(4);
        assertThat(count("SELECT feed_count FROM users WHERE id = ?", me)).isZero();
        assertThat(liveFeeds(other)).isOne();
        assertThat(count("SELECT feed_count FROM users WHERE id = ?", other)).isOne();
        assertThat(count("SELECT count(*) FROM comments WHERE user_id = ? AND deleted_at IS NULL", me)).isOne();
        assertThat(count("SELECT count(*) FROM feed_likes WHERE user_id = ?", me)).isOne();
        assertThat(authorStatus.hiddenAuthorIds()).doesNotContain(me);
    }

    @Test
    @DisplayName("익명화하면 그 회원의 사진 연결만 끊겨 정리 대상이 되고, 사진 기록은 정리 작업 전까지 남는다")
    void unlinksPhotosForCleanup() {
        withdrawals.anonymize(me);

        assertThat(count("SELECT count(*) FROM feed_photos WHERE media_file_id = ?", myPhoto)).isZero();
        assertThat(count("SELECT count(*) FROM media_files WHERE id = ?", myPhoto)).isOne();
        assertThat(count("SELECT count(*) FROM feed_photos WHERE media_file_id = ?", othersPhoto)).isOne();
        assertThat(orphans.findOrphanFeedMediaIds(OffsetDateTime.now().plusMinutes(1), myPhoto - 1, 100))
                .contains(myPhoto)
                .doesNotContain(othersPhoto);
    }

    @Test
    @DisplayName("탈퇴 유예와 탈퇴 회원은 작성자 정보 대신 '탈퇴한 사용자'로 보인다")
    void masksWithdrawnAuthor() {
        assertThat(views.findAuthors(List.of(me)).get(me)).isEqualTo(FeedAuthor.withdrawn());
        assertThat(authorStatus.hiddenAuthorIds()).contains(me);

        withdrawals.anonymize(me);

        assertThat(views.findAuthors(List.of(me)).get(me)).isEqualTo(FeedAuthor.withdrawn());
        assertThat(views.findAuthors(List.of(other)).get(other).publicId()).isNotNull();
    }

    private long photo(long userId, long feedId) {
        long media = jdbc.queryForObject("INSERT INTO media_files (user_id, status) VALUES (?, 'UPLOADED') RETURNING id",
                Long.class, userId);
        jdbc.update("INSERT INTO feed_photos (feed_id, media_file_id, sort_order) VALUES (?, ?, 0)", feedId, media);
        return media;
    }

    private int liveFeeds(long userId) {
        return count("SELECT count(*) FROM feeds WHERE user_id = ? AND deleted_at IS NULL", userId);
    }

    private int count(String sql, long id) {
        return jdbc.queryForObject(sql, Integer.class, id);
    }

    private long feed(long userId, String visibility) {
        return jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '글', ?) RETURNING id",
                Long.class, userId, visibility);
    }

    private long user() {
        String username = "w" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }
}
