package com.pickong.notification.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.notification.application.dto.NewNotification;
import com.pickong.notification.application.dto.NotificationPage;
import com.pickong.notification.application.dto.NotificationResult;
import com.pickong.notification.application.port.in.NotificationUseCase;
import com.pickong.notification.application.port.out.NotificationPersistencePort;
import com.pickong.notification.application.port.out.NotificationPushPort;
import com.pickong.notification.application.port.out.NotificationQueryPort;
import com.pickong.notification.domain.NotificationErrorCode;
import com.pickong.notification.domain.event.NotificationCreatedEvent;
import java.util.List;
import java.util.OptionalLong;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService implements NotificationUseCase {

    private final NotificationPersistencePort persistence;
    private final NotificationQueryPort query;
    private final NotificationPushPort push;
    private final ApplicationEventPublisher events;

    public NotificationService(NotificationPersistencePort persistence, NotificationQueryPort query,
                               NotificationPushPort push, ApplicationEventPublisher events) {
        this.persistence = persistence;
        this.query = query;
        this.push = push;
        this.events = events;
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationPage list(long userId, Long cursor, int size) {
        // size+1개를 읽어 더 있는지 판단
        List<NotificationResult> rows = query.findVisible(userId, cursor, size + 1);
        boolean hasNext = rows.size() > size;
        List<NotificationResult> items = hasNext ? rows.subList(0, size) : rows;
        return new NotificationPage(items, hasNext ? items.get(items.size() - 1).id() : null);
    }

    @Override
    @Transactional(readOnly = true)
    public long unreadCount(long userId) {
        return query.countUnread(userId);
    }

    @Override
    @Transactional
    public void markRead(long userId, long notificationId) {
        if (!persistence.markRead(userId, notificationId)) {
            throw new BusinessException(NotificationErrorCode.NOTIFICATION_NOT_FOUND);
        }
    }

    @Override
    @Transactional
    public void markAllRead(long userId) {
        persistence.markAllRead(userId);
    }

    @Override
    @Transactional
    public boolean notify(NewNotification notification) {
        if (notification.isSelf()) {
            return false;
        }
        OptionalLong id = persistence.insert(notification);
        if (id.isEmpty()) {
            return false;
        }
        push.pushCreated(notification.recipientId());
        // 기기 푸시는 커밋 뒤 별도 스레드에서 (PushListener, #383)
        events.publishEvent(new NotificationCreatedEvent(notification.recipientId(), id.getAsLong()));
        return true;
    }

    @Override
    @Transactional
    public void forgetPlanReminder(long userId, long planId) {
        persistence.deletePlanReminder(userId, planId);
    }

    @Override
    @Transactional
    public void deleteAllOf(long userId) {
        persistence.deleteAllOf(userId);
    }
}
