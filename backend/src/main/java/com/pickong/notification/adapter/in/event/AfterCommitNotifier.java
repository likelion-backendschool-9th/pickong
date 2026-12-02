package com.pickong.notification.adapter.in.event;

import com.pickong.notification.application.dto.NewNotification;
import com.pickong.notification.application.port.in.NotificationUseCase;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 커밋 후 리스너들이 알림을 새 트랜잭션에서 저장하는 곳. 알림은 "알리기만 함, 실패해도 원래 작업은 유효"라 (blueprint 6.3)
 * 실패하면 로그만 남기고 원래 요청에 오류를 돌려주지 않습니다. 한 건이 실패해도 다른 받는 사람의 알림은 저장합니다.
 */
@Component
class AfterCommitNotifier {

    private static final Logger log = LoggerFactory.getLogger(AfterCommitNotifier.class);

    private final NotificationUseCase notifications;
    private final TransactionTemplate newTransaction;

    AfterCommitNotifier(NotificationUseCase notifications, PlatformTransactionManager transactionManager) {
        this.notifications = notifications;
        this.newTransaction = new TransactionTemplate(transactionManager);
        // AFTER_COMMIT에 남아 있는 원래 트랜잭션 리소스를 재사용하면 쓰기가 커밋되지 않을 수 있습니다 (UserStatusChangedListener와 같음)
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    void notifyAll(List<NewNotification> list) {
        for (NewNotification n : list) {
            try {
                newTransaction.executeWithoutResult(status -> notifications.notify(n));
            } catch (RuntimeException e) {
                log.warn("알림 저장 실패: {}", n, e);
            }
        }
    }
}
