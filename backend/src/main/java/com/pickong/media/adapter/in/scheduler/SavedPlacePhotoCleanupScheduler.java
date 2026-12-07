package com.pickong.media.adapter.in.scheduler;

import com.pickong.common.scheduling.JobName;
import com.pickong.media.application.dto.CleanupResult;
import com.pickong.media.application.port.in.SavedPlacePhotoCleanupUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 연결 없이 남은 저장 장소 사진을 매일 정리합니다 (#307). 시각은 {@code pickong.media.cleanup.saved-place.cron}(한국 시간),
 * 유예 시간 · 한 번에 다루는 양은 {@code SavedPlacePhotoCleanupProperties}입니다. 실패한 사진은 다음 날 다시 시도하므로 여기서 재시도하지 않습니다.
 */
@Component
public class SavedPlacePhotoCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(SavedPlacePhotoCleanupScheduler.class);

    private final SavedPlacePhotoCleanupUseCase cleanup;

    public SavedPlacePhotoCleanupScheduler(SavedPlacePhotoCleanupUseCase cleanup) {
        this.cleanup = cleanup;
    }

    /** 기본 매일 04:00(한국 시간). 같은 시각의 만료 토큰 정리와는 예약 작업 스레드에서 차례로 돕니다 */
    @JobName("저장 장소 사진 정리")
    @Scheduled(cron = "${pickong.media.cleanup.saved-place.cron}", zone = "Asia/Seoul")
    public void run() {
        CleanupResult result = cleanup.cleanUp();
        log.info("저장 장소 사진 정리: {}장 삭제, {}장 건너뜀, {}장 실패", result.deleted(), result.skipped(), result.failed());
    }
}
