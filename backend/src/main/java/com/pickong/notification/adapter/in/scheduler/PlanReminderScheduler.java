package com.pickong.notification.adapter.in.scheduler;

import com.pickong.common.scheduling.JobName;
import com.pickong.notification.application.port.in.PlanReminderUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 일정 알림 (#479). 회원이 고른 시각(전날 · 당일, 정각)이 된 일정을 알립니다. 시각은 {@code pickong.notification.plan-reminder.cron}
 * (기본 매시 정각, 한국 시간)입니다. 실행을 놓쳐도 다음 실행이 따라잡는 범위(catch-up) 안이면 보내므로 여기서 재시도하지 않습니다.
 */
@Component
public class PlanReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(PlanReminderScheduler.class);

    private final PlanReminderUseCase planReminders;

    public PlanReminderScheduler(PlanReminderUseCase planReminders) {
        this.planReminders = planReminders;
    }

    @JobName("일정 알림")
    @Scheduled(cron = "${pickong.notification.plan-reminder.cron}", zone = "Asia/Seoul")
    public void run() {
        int sent = planReminders.sendDue();
        if (sent > 0) {
            log.info("일정 알림: {}건 저장", sent);
        }
    }
}
