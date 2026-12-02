package com.pickong.notification.application.port.out;

import com.pickong.notification.application.dto.NewNotification;

/** notifications 쓰기 */
public interface NotificationPersistencePort {

    /** 저장합니다. 팔로우 · 좋아요가 이미 있어 넣지 않았으면 false */
    boolean insert(NewNotification notification);

    /** 내 알림이면 읽음으로 바꾸고 true(이미 읽었어도 true), 없거나 남의 알림이면 false */
    boolean markRead(long userId, long notificationId);

    void markAllRead(long userId);

    void deleteAllOf(long userId);
}
