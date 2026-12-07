package com.pickong.monitoring.application.service;

import com.pickong.monitoring.application.port.in.ApiUsageAlertUseCase;
import com.pickong.monitoring.application.port.out.AlertPort;
import com.pickong.monitoring.application.port.out.ApiUsageStore;
import com.pickong.monitoring.application.port.out.ApiUsageStore.PendingAlert;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ApiUsageAlertDispatcher implements ApiUsageAlertUseCase {
    private static final Logger log = LoggerFactory.getLogger(ApiUsageAlertDispatcher.class);

    private final ApiUsageStore store;
    private final AlertPort alerts;
    private final Clock clock;
    private final TransactionTemplate transactions;

    public ApiUsageAlertDispatcher(ApiUsageStore store, AlertPort alerts, Clock clock, PlatformTransactionManager manager) {
        this.store = store;
        this.alerts = alerts;
        this.clock = clock;
        transactions = new TransactionTemplate(manager);
    }

    @Override
    public void dispatchPending() {
        if (!alerts.isConfigured()) {
            return;
        }
        for (int remaining = 16; remaining > 0; remaining--) {
            PendingAlert alert = transactions.execute(status -> claimNext());
            if (alert == null) {
                return;
            }
            if (send(alert)) {
                transactions.executeWithoutResult(status -> store.markSent(alert, OffsetDateTime.now(clock)));
            }
        }
    }

    /** 잠근 대기 행을 1분 뒤로 미뤄 커밋함. Discord는 이 트랜잭션 밖에서 보냄 */
    private PendingAlert claimNext() {
        var now = OffsetDateTime.now(clock);
        var pending = store.lockNextAlert(now);
        if (pending.isEmpty()) {
            return null;
        }
        PendingAlert alert = pending.get();
        store.defer(alert, now.plusMinutes(1));
        return alert;
    }

    private boolean send(PendingAlert alert) {
        try {
            return alerts.send("""
                    [API 사용량 %d%%] %s
                    집계 월: %s
                    호출 시도: %d / %d
                    """.formatted(alert.threshold(), alert.name(), alert.month(), alert.calls(), alert.limit()));
        } catch (RuntimeException exception) {
            log.warn("API 사용량 알림 전송 오류 ({})", exception.getClass().getSimpleName());
            return false;
        }
    }
}
