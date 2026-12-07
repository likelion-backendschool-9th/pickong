package com.pickong.plan.adapter.in.scheduler;

import com.pickong.common.scheduling.JobName;
import com.pickong.plan.application.port.in.PlanCommandUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 만료된 저장 도보 구간을 매일 지웁니다 (#418). 만료된 구간은 읽지 않지만, 다시 저장하지 않는 일정의 행이 DB에 남지 않게 합니다
 * (카카오 운영정책: 최신으로 유지). 시각은 {@code pickong.plan.route.saved-leg-cleanup-cron}(한국 시간)입니다.
 */
@Component
public class PlanRouteLegCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(PlanRouteLegCleanupScheduler.class);

    private final PlanCommandUseCase plans;

    public PlanRouteLegCleanupScheduler(PlanCommandUseCase plans) {
        this.plans = plans;
    }

    /** 기본 매일 04:25(한국 시간, 04:20 기기 정리와 04:30 탈퇴 익명화 사이). 실패해도 다음 날 다시 돌아 재시도하지 않습니다. */
    @JobName("만료된 도보 구간 정리")
    @Scheduled(cron = "${pickong.plan.route.saved-leg-cleanup-cron}", zone = "Asia/Seoul")
    public void run() {
        int deleted = plans.deleteExpiredRouteLegs();
        log.info("만료된 저장 도보 구간 정리: {}건 삭제", deleted);
    }
}
