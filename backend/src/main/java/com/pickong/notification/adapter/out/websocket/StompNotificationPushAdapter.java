package com.pickong.notification.adapter.out.websocket;

import com.pickong.common.websocket.UserPushRelay;
import com.pickong.notification.application.port.out.NotificationPushPort;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 새 알림 소식을 커밋 후에 받는 사람의 /user/queue/notifications로 보냅니다 (#319).
 * 내용은 {@code {"type":"NOTIFICATION_CREATED"}} 뿐이고, 프론트는 받으면 안 읽은 수 · 목록을 HTTP로 다시 불러옵니다.
 * 목록에 보일지(차단 · 공개 범위)는 조회할 때 정해지므로 여기서 알림 내용을 싣지 않습니다.
 */
@Component
public class StompNotificationPushAdapter implements NotificationPushPort {

    static final String DESTINATION = "/queue/notifications";

    /** 실시간 소식 내용 */
    public record NotificationEventPayload(String type) {
        static final NotificationEventPayload CREATED = new NotificationEventPayload("NOTIFICATION_CREATED");
    }

    private static final Logger log = LoggerFactory.getLogger(StompNotificationPushAdapter.class);

    private final UserPushRelay relay;

    public StompNotificationPushAdapter(UserPushRelay relay) {
        this.relay = relay;
    }

    @Override
    public void pushCreated(long userId) {
        Runnable send = () -> {
            try {
                relay.publish(List.of(userId), DESTINATION, NotificationEventPayload.CREATED);
            } catch (RuntimeException e) {
                log.warn("알림 소식 전달 실패", e);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }
}
