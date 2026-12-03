package com.pickong.media.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.media.application.dto.CleanupResult;
import com.pickong.media.application.port.in.FeedPhotoCleanupUseCase;
import com.pickong.media.domain.vo.MediaPurpose;
import com.pickong.media.support.RecordingStorageConfig;
import com.pickong.media.support.RecordingStorageConfig.RecordingStorage;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 게시물 사진 정리 (#171)를 실제 DB(feed_photos, media_files 제약)와 가짜 저장소로 확인합니다.
 * 정리 대상은 "FEED, 어느 게시물에도 안 붙음, 만든 지 24시간 지남"이고, 다른 용도의 사진은 건드리지 않습니다.
 * 가짜 저장소는 media 테스트 공용 RecordingStorageConfig를 씁니다(저장 장소 사진 정리 테스트와 같은 스프링 컨텍스트를 재사용).
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, RecordingStorageConfig.class})
@Transactional
class FeedPhotoCleanupIntegrationTest {

    @Autowired
    FeedPhotoCleanupUseCase cleanup;

    @Autowired
    OrphanFeedPhotoDeleter deleter;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    RecordingStorage storage;

    @Autowired
    EntityManager entityManager;

    private long me;

    @BeforeEach
    void setUp() {
        // 다른 테스트가 커밋해 남긴 대상이 섞이지 않게, 이 테스트 트랜잭션 안에서 기존 대상을 먼저 비웁니다(롤백됨)
        jdbc.update("""
                DELETE FROM media_files mf WHERE mf.purpose = 'FEED'
                   AND NOT EXISTS (SELECT 1 FROM feed_photos fp WHERE fp.media_file_id = mf.id)
                """);
        storage.deletedKeys.clear();
        storage.failDelete = false;
        String username = "f" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        me = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }

    @Test
    @DisplayName("24시간 지난 연결 없는 게시물 사진은 업로드 상태와 관계없이 기록과 저장소 파일을 지움")
    void deletesOldOrphans() {
        long uploaded = media(MediaPurpose.FEED, "UPLOADED", hoursAgo(25));
        long pending = media(MediaPurpose.FEED, "PENDING", hoursAgo(48));
        long failed = media(MediaPurpose.FEED, "FAILED", hoursAgo(30));
        List<String> keys = List.of(key(uploaded), key(pending), key(failed));

        CleanupResult result = cleanup.cleanUp();

        assertThat(result).isEqualTo(new CleanupResult(3, 0, 0));
        assertThat(exists(uploaded) || exists(pending) || exists(failed)).isFalse();
        assertThat(storage.deletedKeys).containsExactlyInAnyOrderElementsOf(keys);
    }

    @Test
    @DisplayName("게시물에 붙어 있는 사진, 만든 지 24시간이 안 된 사진, 저장 장소 사진과 채팅 사진은 남김")
    void keepsOthers() {
        long attached = media(MediaPurpose.FEED, "UPLOADED", hoursAgo(72));
        attach(feed(), attached);
        long recent = media(MediaPurpose.FEED, "UPLOADED", hoursAgo(1));
        long savedPlace = media(MediaPurpose.SAVED_PLACE, "UPLOADED", hoursAgo(72));
        long message = media(MediaPurpose.MESSAGE, "UPLOADED", hoursAgo(72));

        CleanupResult result = cleanup.cleanUp();

        assertThat(result.deleted()).isZero();
        assertThat(List.of(attached, recent, savedPlace, message)).allMatch(this::exists);
        assertThat(storage.deletedKeys).isEmpty();
    }

    @Test
    @DisplayName("컬렉션 표지(cover_media_id)로 쓰이는 사진은 게시물에 없어도 남김 (지우면 표지가 깨지고 FK로 매일 실패함, #347 리뷰)")
    void keepsCollectionCover() {
        long cover = media(MediaPurpose.FEED, "UPLOADED", hoursAgo(72));
        jdbc.update("INSERT INTO collections (owner_id, title, cover_media_id) VALUES (?, '표지 컬렉션', ?)", me, cover);

        CleanupResult result = cleanup.cleanUp();

        assertThat(result.deleted()).isZero();
        assertThat(deleter.deleteIfOrphan(cover)).isFalse();
        assertThat(exists(cover)).isTrue();
        assertThat(storage.deletedKeys).isEmpty();
    }

    @Test
    @DisplayName("처리 대기 신고의 증거 사진은 게시물이 지워져도 남기고, 신고가 처리되면 다음 정리에서 지움 (#362)")
    void keepsPendingReportEvidenceUntilResolved() {
        long photo = media(MediaPurpose.FEED, "UPLOADED", hoursAgo(72));
        long feed = feed();
        attach(feed, photo);
        long report = jdbc.queryForObject("""
                INSERT INTO reports (reporter_id, target_type, target_id, reason, snapshot) VALUES (?, 'FEED', ?, 'ABUSE', '증거')
                RETURNING id
                """, Long.class, me, feed);
        jdbc.update("INSERT INTO report_media (report_id, media_file_id, sort_order) VALUES (?, ?, 1)", report, photo);
        jdbc.update("DELETE FROM feeds WHERE id = ?", feed);

        CleanupResult pending = cleanup.cleanUp();

        assertThat(pending.deleted()).isZero();
        assertThat(deleter.deleteIfOrphan(photo)).isFalse();
        assertThat(exists(photo)).isTrue();

        jdbc.update("""
                UPDATE reports SET status = 'RESOLVED', resolution_action = 'DISMISS', handled_by = 1, handled_at = now()
                 WHERE id = ?
                """, report);
        CleanupResult resolved = cleanup.cleanUp();

        assertThat(resolved.deleted()).isOne();
        assertThat(exists(photo)).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM report_media WHERE report_id = ?", Long.class, report)).isZero();
    }

    @Test
    @DisplayName("처리되지 않은 신고라도 접수 후 90일이 지나면 증거 사진을 더 보존하지 않음 (#362 보관 기간)")
    void evidenceRetentionEndsAfter90Days() {
        long kept = media(MediaPurpose.FEED, "UPLOADED", hoursAgo(24 * 100));
        long expired = media(MediaPurpose.FEED, "UPLOADED", hoursAgo(24 * 100));
        long recentReport = jdbc.queryForObject("""
                INSERT INTO reports (reporter_id, target_type, target_id, reason, snapshot, created_at)
                VALUES (?, 'FEED', 1, 'ABUSE', '증거', now() - interval '89 days') RETURNING id
                """, Long.class, me);
        long oldReport = jdbc.queryForObject("""
                INSERT INTO reports (reporter_id, target_type, target_id, reason, snapshot, created_at)
                VALUES (?, 'FEED', 2, 'ABUSE', '증거', now() - interval '91 days') RETURNING id
                """, Long.class, me);
        jdbc.update("INSERT INTO report_media (report_id, media_file_id, sort_order) VALUES (?, ?, 1), (?, ?, 1)",
                recentReport, kept, oldReport, expired);

        CleanupResult result = cleanup.cleanUp();

        assertThat(result.deleted()).isOne();
        assertThat(exists(kept)).isTrue();
        assertThat(exists(expired)).isFalse();
    }

    @Test
    @DisplayName("게시물을 지워 연결이 CASCADE로 끊긴 사진과 수정에서 뺀 사진은 다음 정리에서 지움")
    void deletesAfterFeedDeletedOrPhotoRemoved() {
        long deletedFeedPhoto = media(MediaPurpose.FEED, "UPLOADED", hoursAgo(72));
        long feed = feed();
        attach(feed, deletedFeedPhoto);
        long removedPhoto = media(MediaPurpose.FEED, "UPLOADED", hoursAgo(72));
        long keptPhoto = media(MediaPurpose.FEED, "UPLOADED", hoursAgo(72));
        long editedFeed = feed();
        attach(editedFeed, removedPhoto);
        attach(editedFeed, keptPhoto);

        jdbc.update("DELETE FROM feeds WHERE id = ?", feed);
        jdbc.update("DELETE FROM feed_photos WHERE media_file_id = ?", removedPhoto);
        CleanupResult result = cleanup.cleanUp();

        assertThat(result.deleted()).isEqualTo(2);
        assertThat(exists(deletedFeedPhoto) || exists(removedPhoto)).isFalse();
        assertThat(exists(keptPhoto)).isTrue();
    }

    @Test
    @DisplayName("저장소 파일 삭제가 실패하면 기록을 남겨 두고, 다음 실행에서 다시 시도해 지움")
    void retriesAfterStorageFailure() {
        long photo = media(MediaPurpose.FEED, "UPLOADED", hoursAgo(72));
        storage.failDelete = true;

        CleanupResult first = cleanup.cleanUp();

        assertThat(first).isEqualTo(new CleanupResult(0, 0, 1));
        assertThat(exists(photo)).isTrue();

        storage.failDelete = false;
        CleanupResult second = cleanup.cleanUp();

        assertThat(second.deleted()).isOne();
        assertThat(exists(photo)).isFalse();
    }

    @Test
    @DisplayName("고른 뒤 그 사이 게시물에 붙었거나, 이미 지워졌거나, 게시물 사진이 아니면 건너뜀 (행을 잠근 채 다시 확인)")
    void skipsWhenNoLongerOrphan() {
        long photo = media(MediaPurpose.FEED, "UPLOADED", hoursAgo(72));
        attach(feed(), photo);
        long savedPlace = media(MediaPurpose.SAVED_PLACE, "UPLOADED", hoursAgo(72));

        assertThat(deleter.deleteIfOrphan(photo)).isFalse();
        assertThat(deleter.deleteIfOrphan(savedPlace)).isFalse();
        assertThat(deleter.deleteIfOrphan(9_999_999L)).isFalse();
        assertThat(exists(photo) && exists(savedPlace)).isTrue();
        assertThat(storage.deletedKeys).isEmpty();
    }

    private long media(MediaPurpose purpose, String status, Instant createdAt) {
        return jdbc.queryForObject("""
                INSERT INTO media_files (user_id, status, storage_key, url, purpose, created_at, updated_at)
                VALUES (?, ?, ?, NULL, ?, ?, ?) RETURNING id
                """, Long.class, me, status, purpose.keyPrefix() + UUID.randomUUID() + ".webp", purpose.name(),
                java.sql.Timestamp.from(createdAt), java.sql.Timestamp.from(createdAt));
    }

    private long feed() {
        return jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '게시물', 'PUBLIC') RETURNING id",
                Long.class, me);
    }

    private void attach(long feedId, long mediaId) {
        Integer order = jdbc.queryForObject("SELECT count(*) FROM feed_photos WHERE feed_id = ?", Integer.class, feedId);
        jdbc.update("INSERT INTO feed_photos (feed_id, media_file_id, sort_order) VALUES (?, ?, ?)", feedId, mediaId, order);
    }

    private String key(long mediaId) {
        return jdbc.queryForObject("SELECT storage_key FROM media_files WHERE id = ?", String.class, mediaId);
    }

    /** 정리는 JPA로 지우고 여기서는 SQL로 확인하므로, 테스트 트랜잭션 안의 삭제를 먼저 내보냄 (운영은 사진마다 커밋) */
    private boolean exists(long mediaId) {
        entityManager.flush();
        return jdbc.queryForObject("SELECT count(*) FROM media_files WHERE id = ?", Long.class, mediaId) > 0;
    }

    private static Instant hoursAgo(long hours) {
        return Instant.now().minus(Duration.ofHours(hours));
    }
}
