package com.pickong.notification.adapter.in.event;

import com.pickong.conversation.domain.event.MessageSentEvent;
import com.pickong.notification.application.dto.NewMessagePush;
import com.pickong.notification.application.port.in.PushUseCase;
import com.pickong.notification.domain.event.NotificationCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 커밋된 알림 · 메시지를 기기 푸시로 (#383, common 5.21). FCM 호출이 요청 · 메시지 전달을 늦추지 않게 별도 스레드에서 보냅니다
 * (blueprint 6.3: 커밋 후 이벤트 + 비동기, ImportJobRequestedListener와 같은 방식).
 * <p>
 * 푸시는 유실을 허용합니다. 대기열이 가득 차거나 서버가 내려가면 그 푸시는 보내지 않고, 앱 안 알림 · 메시지는 그대로 남습니다.
 * 실행 스레드는 이 리스너만 씁니다. Executor 빈으로 등록하면 Spring Boot 기본 실행기 자동 설정이 꺼지므로 빈으로 두지 않습니다.
 */
@Component
class PushListener implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(PushListener.class);

    private final PushUseCase push;
    private final ThreadPoolTaskExecutor executor;

    PushListener(PushUseCase push) {
        this.push = push;
        this.executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("push-");
        // FCM 호출은 짧고(한 번에 500대까지 묶음) 실패해도 다시 보내지 않으므로 스레드는 적게, 대기열은 넉넉히 둡니다
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(1000);
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(NotificationCreatedEvent event) {
        run("알림 " + event.notificationId(), () -> push.pushNotification(event.recipientId(), event.notificationId()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(MessageSentEvent event) {
        NewMessagePush message = new NewMessagePush(event.conversationId(), event.groupTitle(), event.senderUsername(),
                event.text(), event.attachment() == null ? null : event.attachment().name(), event.pushRecipientIds());
        run("대화방 " + event.conversationId(), () -> push.pushMessage(message));
    }

    private void run(String what, Runnable task) {
        try {
            executor.execute(task);
        } catch (TaskRejectedException e) {
            log.warn("{} 푸시: 대기열이 가득 차 보내지 않음", what);
        }
    }

    @Override
    public void destroy() {
        executor.shutdown();
    }
}
