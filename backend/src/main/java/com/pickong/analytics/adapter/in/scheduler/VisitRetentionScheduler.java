package com.pickong.analytics.adapter.in.scheduler;

import com.pickong.analytics.application.port.in.VisitUseCase;
import com.pickong.common.scheduling.JobName;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class VisitRetentionScheduler {

    private static final Logger log = LoggerFactory.getLogger(VisitRetentionScheduler.class);

    private final VisitUseCase visits;

    public VisitRetentionScheduler(VisitUseCase visits) {
        this.visits = visits;
    }

    /** 매일 04:50(한국 시간). 실패해도 다음 날 다시 돎 */
    @JobName("방문 기록 정리")
    @Scheduled(cron = "${pickong.analytics.visit-cleanup-cron:0 50 4 * * *}", zone = "Asia/Seoul")
    public void run() {
        log.info("보관 기간이 지난 방문 기록 {}건 삭제", visits.purgeExpired());
    }
}
