package com.pickong.monitoring.adapter.in.scheduler;

import com.pickong.common.scheduling.JobName;
import com.pickong.monitoring.application.port.in.RefreshReuseStatsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 보관 기간(pickong.monitoring.refresh-reuse.retention, 기본 90일)이 지난 Refresh Token 재사용 집계를 매일 지웁니다(#540).
 * 실패해도 다음 날 다시 돌기 때문에 여기서 재시도하지 않습니다.
 */
@Component
public class RefreshReuseCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(RefreshReuseCleanupScheduler.class);

    private final RefreshReuseStatsUseCase stats;

    public RefreshReuseCleanupScheduler(RefreshReuseStatsUseCase stats) {
        this.stats = stats;
    }

    /** 기본 매일 04:45(한국 시간). 04:30 탈퇴 익명화 뒤 */
    @JobName("토큰 재사용 집계 정리")
    @Scheduled(cron = "${pickong.monitoring.refresh-reuse.cleanup-cron:0 45 4 * * *}", zone = "Asia/Seoul")
    public void run() {
        log.info("Refresh Token 재사용 집계 정리: {}건 삭제", stats.deleteExpired());
    }
}
