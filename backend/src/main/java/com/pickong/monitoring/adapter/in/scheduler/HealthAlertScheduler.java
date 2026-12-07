package com.pickong.monitoring.adapter.in.scheduler;

import com.pickong.common.scheduling.JobName;
import com.pickong.monitoring.application.port.in.SystemStatusUseCase;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 1분마다 상태 확인. 서버가 통째로 멈추면 알림도 못 보내므로 외부 감시가 따로 필요함 */
@Component
public class HealthAlertScheduler {

    private final SystemStatusUseCase status;

    public HealthAlertScheduler(SystemStatusUseCase status) {
        this.status = status;
    }

    @JobName("상태 점검과 알림")
    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT1M")
    public void run() {
        status.checkAndAlert();
    }
}
