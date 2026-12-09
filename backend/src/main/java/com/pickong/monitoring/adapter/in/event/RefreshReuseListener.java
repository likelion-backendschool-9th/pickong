package com.pickong.monitoring.adapter.in.event;

import com.pickong.auth.domain.event.RefreshTokenReuseObservedEvent;
import com.pickong.monitoring.application.port.in.RefreshReuseStatsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * auth의 Refresh Token 재사용 이벤트 → 일별 집계(#540). "알리기만 함"이라(blueprint 6.3) 재발급이 커밋된 뒤 새 트랜잭션에서 세고,
 * 실패해도 로그만 남깁니다. 재발급 결과(204 · 401)에는 영향이 없습니다.
 */
@Component
class RefreshReuseListener {

    private static final Logger log = LoggerFactory.getLogger(RefreshReuseListener.class);

    private final RefreshReuseStatsUseCase stats;
    private final TransactionTemplate newTransaction;

    RefreshReuseListener(RefreshReuseStatsUseCase stats, PlatformTransactionManager transactionManager) {
        this.stats = stats;
        this.newTransaction = new TransactionTemplate(transactionManager);
        // AFTER_COMMIT에 남아 있는 원래 트랜잭션 리소스를 재사용하면 쓰기가 커밋되지 않을 수 있습니다 (AfterCommitNotifier와 같음)
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(RefreshTokenReuseObservedEvent event) {
        try {
            newTransaction.executeWithoutResult(status -> stats.record(event.outcome().name(), event.reason().name(),
                    event.sinceRevokedSeconds(), event.occurredAt()));
        } catch (RuntimeException e) {
            log.warn("Refresh Token 재사용 집계 실패: {}", event, e);
        }
    }
}
