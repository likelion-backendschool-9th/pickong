package com.pickong.savedplace.adapter.in.web;

import com.pickong.common.security.LoginUser;
import com.pickong.media.application.port.out.ObjectStoragePort;
import com.pickong.media.domain.vo.MediaPurpose;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * 저장 장소 사진 통합 테스트(#292 · #293 · #301)가 함께 쓰는 데이터 준비와 가짜 저장소.
 * media 테스트의 FakeStorage는 그 패키지 안에서만 보여서 여기에 따로 둡니다.
 */
final class SavedPlacePhotoFixtures {

    private final JdbcTemplate jdbc;

    SavedPlacePhotoFixtures(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    long user() {
        String username = "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject(
                "INSERT INTO users (username, email) VALUES (?, ?) RETURNING id", Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    /** SYSTEM 장소 (기본 사진 있음). 내 사진은 기본 사진과 별개로 둘 수 있어야 합니다 */
    long systemPlace(String name) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility, image_url)
                VALUES ('SYSTEM', ?, ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PUBLIC', 'https://default/photo.jpg')
                RETURNING id
                """, Long.class, name);
    }

    UUID placePublicId(long placeId) {
        return jdbc.queryForObject("SELECT public_id FROM places WHERE id = ?", UUID.class, placeId);
    }

    long savedPlace(long userId, long placeId) {
        return jdbc.queryForObject(
                "INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH') RETURNING id",
                Long.class, userId, placeId);
    }

    /** 업로드 확인까지 마친 사진 */
    long media(long owner, MediaPurpose purpose) {
        return media(owner, purpose, "UPLOADED");
    }

    long media(long owner, MediaPurpose purpose, String status) {
        return jdbc.queryForObject("""
                INSERT INTO media_files (user_id, status, storage_key, url, mime_type, size_bytes, purpose)
                VALUES (?, ?, ?, NULL, 'image/webp', 10, ?) RETURNING id
                """, Long.class, owner, status, purpose.keyPrefix() + UUID.randomUUID() + ".webp", purpose.name());
    }

    String storageKey(long mediaId) {
        return jdbc.queryForObject("SELECT storage_key FROM media_files WHERE id = ?", String.class, mediaId);
    }

    long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    /**
     * 이 회원들이 만든 행을 FK 순서대로 지웁니다 (트랜잭션 없이 커밋하는 테스트용).
     * 저장 장소 → 장소(회원이 만든 내 장소는 users를 가리킴) → 사진 · 약관 동의 → 회원 순서입니다.
     */
    void cleanUp(List<Long> userIds, List<Long> placeIds) {
        for (long userId : userIds) {
            jdbc.update("DELETE FROM saved_place_photos WHERE saved_place_id IN (SELECT id FROM saved_places WHERE user_id = ?)", userId);
            jdbc.update("DELETE FROM saved_places WHERE user_id = ?", userId);
        }
        for (long placeId : placeIds) {
            jdbc.update("DELETE FROM places WHERE id = ?", placeId);
        }
        for (long userId : userIds) {
            jdbc.update("DELETE FROM media_files WHERE user_id = ?", userId);
            jdbc.update("DELETE FROM user_terms_agreements WHERE user_id = ?", userId);
            jdbc.update("DELETE FROM users WHERE id = ?", userId);
        }
    }

    static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    @TestConfiguration
    static class FakeStorageConfig {
        // 진짜 S3StorageAdapter 대신 이 가짜를 씀
        @Bean
        @Primary
        RecordingStorage recordingStorage() {
            return new RecordingStorage();
        }
    }

    /** 저장소 대신 메모리. 지운 파일 이름을 기록하고, 서명 주소는 key와 서명 시각으로 만듭니다 */
    static class RecordingStorage implements ObjectStoragePort {
        final List<String> deletedKeys = new CopyOnWriteArrayList<>();
        volatile boolean failDelete;

        @Override
        public boolean isConfigured(MediaPurpose purpose) {
            return true;
        }

        @Override
        public UploadUrl createUploadUrl(MediaPurpose purpose, String key, String contentType, long contentLength) {
            return new UploadUrl("signed:" + key, Map.of("Content-Type", contentType, "If-None-Match", "*"));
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
            return new DownloadUrl("https://signed.example/" + key + "?at=" + signedAt.getEpochSecond(), Duration.ofHours(1));
        }
    }
}
