package com.pickong.monitoring.application.service;

import com.pickong.monitoring.application.port.out.AlertPort;
import com.pickong.monitoring.application.port.out.ApiUsageStore;
import com.pickong.monitoring.application.port.out.ApiUsageStore.PendingAlert;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class ApiUsageAlertDispatcher {
    private static final Logger log = LoggerFactory.getLogger(ApiUsageAlertDispatcher.class);

    private final ApiUsageStore store;
    private final AlertPort alerts;
    private final Clock clock;
    private final TransactionTemplate transactions;

    public ApiUsageAlertDispatcher(ApiUsageStore store, AlertPort alerts, Clock clock, PlatformTransactionManager manager) {
        this.store = store;
        this.alerts = alerts;
        this.clock = clock.withZone(ApiUsageService.KOREA);
        transactions = new TransactionTemplate(manager);
    }

    @Scheduled(initialDelayString = "${pickong.monitoring.api-usage-alert-delay-ms:60000}",
            fixedDelayString = "${pickong.monitoring.api-usage-alert-delay-ms:60000}")
    public void dispatchPending() {
        if (!alerts.isConfigured()) {
            return;
        }
        // Use one short, independent transaction per delivery and skip entries locked by another worker.
        for (int remaining = 16; remaining > 0; remaining--) {
            if (!Boolean.TRUE.equals(transactions.execute(status -> deliverNext()))) {
                return;
            }
        }
    }

    private boolean deliverNext() {
        var pending = store.lockNextAlert(OffsetDateTime.now(clock));
        if (pending.isEmpty()) {
            return false;
        }
        PendingAlert alert = pending.get();
        boolean sent;
        try {
            sent = alerts.send("""
                    [API 사용량 %d%%] %s
                    집계 월: %s
                    호출 시도: %d / %d
                    """.formatted(alert.threshold(), alert.name(), alert.month(), alert.calls(), alert.limit()));
        } catch (RuntimeException exception) {
            log.warn("API 사용량 알림 전송 오류 ({})", exception.getClass().getSimpleName());
            sent = false;
        }
        var now = OffsetDateTime.now(clock);
        if (sent) {
            store.markSent(alert, now);
        } else {
            store.defer(alert, now.plusMinutes(1));
        }
        return true;
    }
}
