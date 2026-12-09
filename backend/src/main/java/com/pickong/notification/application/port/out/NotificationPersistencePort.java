package com.pickong.notification.application.port.out;

import com.pickong.notification.application.dto.NewNotification;
import java.util.OptionalLong;

/** notifications 쓰기 */
public interface NotificationPersistencePort {

    /** 저장하고 새 id를 돌려줍니다. 팔로우 · 좋아요가 이미 있어 넣지 않았으면 빈 값 */
    OptionalLong insert(NewNotification notification);

    /** 내 알림이면 읽음으로 바꾸고 true(이미 읽었어도 true), 없거나 남의 알림이면 false */
    boolean markRead(long userId, long notificationId);

    void markAllRead(long userId);

    /** 이 일정의 일정 알림(PLAN_REMINDER)을 지웁니다 */
    void deletePlanReminder(long userId, long planId);

    void deleteAllOf(long userId);
}
