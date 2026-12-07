package com.pickong.media.adapter.in.scheduler;

import com.pickong.common.scheduling.JobName;
import com.pickong.media.application.dto.CleanupResult;
import com.pickong.media.application.port.in.FeedPhotoCleanupUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 어느 게시물에도 붙지 않고 남은 게시물 사진을 매일 정리합니다 (#171). 시각은 {@code pickong.media.cleanup.feed.cron}(한국 시간),
 * 유예 시간과 한 번에 다루는 양은 {@code FeedPhotoCleanupProperties}입니다. 실패한 사진은 다음 날 다시 시도하므로 여기서 재시도하지 않습니다.
 */
@Component
public class FeedPhotoCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(FeedPhotoCleanupScheduler.class);

    private final FeedPhotoCleanupUseCase cleanup;

    public FeedPhotoCleanupScheduler(FeedPhotoCleanupUseCase cleanup) {
        this.cleanup = cleanup;
    }

    /** 기본 매일 04:15(한국 시간). 04:00 작업(만료 토큰, 저장 장소 사진)과 04:30 탈퇴 익명화 사이라 로그가 섞이지 않습니다 */
    @JobName("게시물 사진 정리")
    @Scheduled(cron = "${pickong.media.cleanup.feed.cron}", zone = "Asia/Seoul")
    public void run() {
        CleanupResult result = cleanup.cleanUp();
        log.info("게시물 사진 정리: {}장 삭제, {}장 건너뜀, {}장 실패", result.deleted(), result.skipped(), result.failed());
    }
}
