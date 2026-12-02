package com.pickong.media.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.media.application.dto.CleanupResult;
import com.pickong.media.application.port.in.SavedPlacePhotoCleanupUseCase;
import com.pickong.media.application.port.out.ObjectStoragePort;
import com.pickong.media.domain.vo.MediaPurpose;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 저장 장소 사진 정리 (#307)를 실제 DB(saved_place_photos · media_files 제약)와 가짜 저장소로 확인합니다.
 * 정리 대상은 "SAVED_PLACE · 어느 저장 장소에도 안 붙음 · 만든 지 24시간 지남"이고, 다른 용도의 사진은 건드리지 않습니다.
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, SavedPlacePhotoCleanupIntegrationTest.FakeStorageConfig.class})
@Transactional
class SavedPlacePhotoCleanupIntegrationTest {

    @Autowired
    SavedPlacePhotoCleanupUseCase cleanup;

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
                DELETE FROM media_files mf WHERE mf.purpose = 'SAVED_PLACE'
                   AND NOT EXISTS (SELECT 1 FROM saved_place_photos sp WHERE sp.media_id = mf.id)
                """);
        storage.deletedKeys.clear();
        storage.failDelete = false;
        String username = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        me = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }

    @Test
    @DisplayName("24시간 지난 연결 없는 저장 장소 사진은 업로드 상태와 관계없이 기록과 저장소 파일을 지움")
    void deletesOldOrphans() {
        long uploaded = media(MediaPurpose.SAVED_PLACE, "UPLOADED", hoursAgo(25));
        long pending = media(MediaPurpose.SAVED_PLACE, "PENDING", hoursAgo(48));
        long failed = media(MediaPurpose.SAVED_PLACE, "FAILED", hoursAgo(30));
        List<String> keys = List.of(key(uploaded), key(pending), key(failed));

        CleanupResult result = cleanup.cleanUp();

        assertThat(result).isEqualTo(new CleanupResult(3, 0, 0));
        assertThat(exists(uploaded) || exists(pending) || exists(failed)).isFalse();
        assertThat(storage.deletedKeys).containsExactlyInAnyOrderElementsOf(keys);
    }

    @Test
    @DisplayName("저장 장소에 붙어 있는 사진, 만든 지 24시간이 안 된 사진, 게시물 · 채팅 사진은 남김")
    void keepsOthers() {
        long attached = media(MediaPurpose.SAVED_PLACE, "UPLOADED", hoursAgo(72));
        jdbc.update("INSERT INTO saved_place_photos (saved_place_id, media_id, position) VALUES (?, ?, 0)", savedPlace(), attached);
        long recent = media(MediaPurpose.SAVED_PLACE, "UPLOADED", hoursAgo(1));
        long feed = media(MediaPurpose.FEED, "UPLOADED", hoursAgo(72));
        long message = media(MediaPurpose.MESSAGE, "UPLOADED", hoursAgo(72));

        CleanupResult result = cleanup.cleanUp();

        assertThat(result.deleted()).isZero();
        assertThat(List.of(attached, recent, feed, message)).allMatch(this::exists);
        assertThat(storage.deletedKeys).isEmpty();
    }

    @Test
    @DisplayName("저장 장소를 지워 연결이 CASCADE로 끊긴 사진은 다음 정리에서 지움")
    void deletesAfterSavedPlaceDeleted() {
        long photo = media(MediaPurpose.SAVED_PLACE, "UPLOADED", hoursAgo(72));
        long saved = savedPlace();
        jdbc.update("INSERT INTO saved_place_photos (saved_place_id, media_id, position) VALUES (?, ?, 0)", saved, photo);

        jdbc.update("DELETE FROM saved_places WHERE id = ?", saved);
        CleanupResult result = cleanup.cleanUp();

        assertThat(result.deleted()).isOne();
        assertThat(exists(photo)).isFalse();
    }

    @Test
    @DisplayName("저장소 파일 삭제가 실패하면 기록을 남겨 두고, 다음 실행에서 다시 시도해 지움")
    void retriesAfterStorageFailure() {
        long photo = media(MediaPurpose.SAVED_PLACE, "UPLOADED", hoursAgo(72));
        storage.failDelete = true;

        CleanupResult first = cleanup.cleanUp();

        assertThat(first).isEqualTo(new CleanupResult(0, 0, 1));
        assertThat(exists(photo)).isTrue();

        storage.failDelete = false;
        CleanupResult second = cleanup.cleanUp();

        assertThat(second.deleted()).isOne();
        assertThat(exists(photo)).isFalse();
    }

    @Autowired
    OrphanSavedPlacePhotoDeleter deleter;

    @Test
    @DisplayName("고른 뒤 그 사이 저장 장소에 붙었거나 이미 지워진 사진은 건너뜀 (행을 잠근 채 다시 확인)")
    void skipsWhenNoLongerOrphan() {
        long photo = media(MediaPurpose.SAVED_PLACE, "UPLOADED", hoursAgo(72));
        jdbc.update("INSERT INTO saved_place_photos (saved_place_id, media_id, position) VALUES (?, ?, 0)", savedPlace(), photo);

        assertThat(deleter.deleteIfOrphan(photo)).isFalse();
        assertThat(deleter.deleteIfOrphan(9_999_999L)).isFalse();
        assertThat(exists(photo)).isTrue();
        assertThat(storage.deletedKeys).isEmpty();
    }

    private long media(MediaPurpose purpose, String status, Instant createdAt) {
        return jdbc.queryForObject("""
                INSERT INTO media_files (user_id, status, storage_key, url, purpose, created_at, updated_at)
                VALUES (?, ?, ?, NULL, ?, ?, ?) RETURNING id
                """, Long.class, me, status, purpose.keyPrefix() + UUID.randomUUID() + ".webp", purpose.name(),
                java.sql.Timestamp.from(createdAt), java.sql.Timestamp.from(createdAt));
    }

    private long savedPlace() {
        long place = jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility)
                VALUES ('SYSTEM', '장소', ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PUBLIC')
                RETURNING id
                """, Long.class);
        return jdbc.queryForObject("INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH') RETURNING id",
                Long.class, me, place);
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

    @TestConfiguration
    static class FakeStorageConfig {
        @Bean
        @Primary
        RecordingStorage recordingStorage() {
            return new RecordingStorage();
        }
    }

    /** 저장소 대신 지운 파일 이름만 기록. failDelete면 삭제가 실패함 */
    static class RecordingStorage implements ObjectStoragePort {
        final List<String> deletedKeys = new CopyOnWriteArrayList<>();
        volatile boolean failDelete;

        @Override
        public boolean isConfigured(MediaPurpose purpose) {
            return true;
        }

        @Override
        public UploadUrl createUploadUrl(MediaPurpose purpose, String key, String contentType, long contentLength) {
            return new UploadUrl("signed:" + key, Map.of());
        }

        @Override
        public Optional<StoredObject> findObject(MediaPurpose purpose, String key) {
            return Optional.empty();
        }

        @Override
        public Optional<byte[]> readRange(MediaPurpose purpose, String key, String etag, long offset, int length) {
            return Optional.empty();
        }

        @Override
        public void deleteObject(MediaPurpose purpose, String key) {
            if (failDelete) {
                throw new IllegalStateException("저장소 연결 실패 흉내");
            }
            deletedKeys.add(key);
        }

        @Override
        public String publicUrl(MediaPurpose purpose, String key) {
            return "https://pub.example/" + key;
        }

        @Override
        public DownloadUrl createDownloadUrl(MediaPurpose purpose, String key) {
            return new DownloadUrl("https://signed.example/" + key, Duration.ofMinutes(10));
        }

        @Override
        public DownloadUrl createDownloadUrl(MediaPurpose purpose, String key, Instant signedAt) {
            return new DownloadUrl("https://signed.example/" + key, Duration.ofHours(1));
        }
    }
}
