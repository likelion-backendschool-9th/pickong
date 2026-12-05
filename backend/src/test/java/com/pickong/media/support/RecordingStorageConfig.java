package com.pickong.media.support;

import com.pickong.media.application.port.out.ObjectStoragePort;
import com.pickong.media.domain.vo.MediaPurpose;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 사진 정리 통합 테스트 공용 가짜 저장소 (#307, #171). 지운 파일 이름만 기록하고, failDelete면 삭제가 실패합니다.
 * 저장 장소 사진 정리와 게시물 사진 정리 테스트가 같이 써서 스프링 컨텍스트도 하나로 재사용됩니다.
 */
@TestConfiguration
public class RecordingStorageConfig {

    @Bean
    @Primary
    RecordingStorage recordingStorage() {
        return new RecordingStorage();
    }

    /** 저장소 대신 지운 파일 이름만 기록. failDelete면 삭제가 실패함 */
    public static class RecordingStorage implements ObjectStoragePort {
        public final List<String> deletedKeys = new CopyOnWriteArrayList<>();
        public volatile boolean failDelete;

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
