package com.pickong.monitoring.adapter.in.scheduler;

import com.pickong.monitoring.application.port.in.ApiUsageAlertUseCase;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ApiUsageAlertScheduler {
    private final ApiUsageAlertUseCase alerts;

    public ApiUsageAlertScheduler(ApiUsageAlertUseCase alerts) {
        this.alerts = alerts;
    }

    @Scheduled(initialDelayString = "${pickong.monitoring.api-usage-alert-delay-ms:60000}",
            fixedDelayString = "${pickong.monitoring.api-usage-alert-delay-ms:60000}")
    public void run() {
        alerts.dispatchPending();
    }
}
