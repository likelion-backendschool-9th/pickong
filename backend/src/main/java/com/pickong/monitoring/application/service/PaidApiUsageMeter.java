package com.pickong.monitoring.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.monitoring.application.port.in.PaidApiMeter;
import com.pickong.monitoring.application.port.out.ApiUsageStore;
import com.pickong.monitoring.domain.MonitoringErrorCode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PaidApiUsageMeter implements PaidApiMeter {
    private static final Logger log = LoggerFactory.getLogger(PaidApiUsageMeter.class);

    private final ApiUsageStore store;
    private final Clock clock;
    private final TransactionTemplate transactions;

    public PaidApiUsageMeter(ApiUsageStore store, Clock clock, PlatformTransactionManager manager) {
        this.store = store;
        this.clock = clock;
        transactions = new TransactionTemplate(manager);
        transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public Optional<Attempt> acquire(String apiId) {
        return transactions.execute(status -> {
            var policy = store.lockPolicy(apiId).orElseThrow(() -> new BusinessException(MonitoringErrorCode.API_USAGE_NOT_FOUND));
            var now = OffsetDateTime.now(clock.withZone(ApiUsageService.KOREA));
            String month = YearMonth.from(now).toString();
            if (policy.blockOnLimit() && store.monthlyCounts(apiId, month).calls() >= policy.monthlyLimit()) {
                return Optional.empty();
            }
            int calls = store.addAttempt(apiId, month, now.toLocalDate(), now);
            store.enqueueAlerts(policy, month, calls, now);
            return Optional.of(new Attempt(apiId, month));
        });
    }

    @Override
    public void recordFailure(Attempt attempt) {
        try {
            transactions.executeWithoutResult(status ->
                    store.addFailure(attempt.apiId(), attempt.month(), OffsetDateTime.now(clock)));
        } catch (RuntimeException exception) {
            log.warn("API 호출 실패 기록 오류 ({})", exception.getClass().getSimpleName());
        }
    }
}
