package com.pickong.media.application.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 저장 장소 사진 정리 설정 (pickong.media.cleanup.saved-place.*, #307). 실행 시각(cron)은 스케줄러가 읽습니다.
 *
 * @param grace     만든 지 이만큼 지난 사진만 정리합니다(기본 24시간). 올린 직후 아직 등록하지 않은 사진을 지우지 않으려고 둡니다
 * @param batchSize 한 번에 고르는 사진 수(기본 100)
 * @param maxPerRun 한 번 실행에 다루는 최대 사진 수(기본 1000). 남은 사진은 다음 실행에서 이어서 정리합니다
 */
@ConfigurationProperties("pickong.media.cleanup.saved-place")
public record SavedPlacePhotoCleanupProperties(Duration grace, Integer batchSize, Integer maxPerRun) {

    public SavedPlacePhotoCleanupProperties {
        if (grace == null) {
            grace = Duration.ofHours(24);
        }
        if (batchSize == null || batchSize <= 0) {
            batchSize = 100;
        }
        if (maxPerRun == null || maxPerRun <= 0) {
            maxPerRun = 1000;
        }
    }
}
