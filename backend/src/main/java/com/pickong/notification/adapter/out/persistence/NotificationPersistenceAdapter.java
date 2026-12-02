package com.pickong.notification.adapter.out.persistence;

import com.pickong.notification.adapter.out.persistence.repository.NotificationJpaRepository;
import com.pickong.notification.application.dto.NewNotification;
import com.pickong.notification.application.port.out.NotificationPersistencePort;
import org.springframework.stereotype.Component;

@Component
public class NotificationPersistenceAdapter implements NotificationPersistencePort {

    private final NotificationJpaRepository repository;

    public NotificationPersistenceAdapter(NotificationJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean insert(NewNotification n) {
        return repository.insertOnce(n.recipientId(), n.type().name(), n.actorId(),
                n.targetType() == null ? null : n.targetType().name(), n.targetId()) > 0;
    }

    @Override
    public boolean markRead(long userId, long notificationId) {
        return repository.markRead(userId, notificationId) > 0;
    }

    @Override
    public void markAllRead(long userId) {
        repository.markAllRead(userId);
    }

    @Override
    public void deleteAllOf(long userId) {
        repository.deleteAllOf(userId);
    }
}
