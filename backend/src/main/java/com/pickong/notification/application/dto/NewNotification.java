package com.pickong.notification.application.dto;

/**
 * 만들 알림 한 건.
 *
 * @param recipientId 받는 회원 id
 * @param actorId     그 일을 한 회원 id. 일정 알림처럼 한 사람이 없으면 null
 * @param targetType  대상 종류. 팔로우처럼 대상이 없으면 null
 * @param targetId    대상 id. 대상이 없으면 null
 */
public record NewNotification(long recipientId, NotificationType type, Long actorId,
                              NotificationTargetType targetType, Long targetId) {

    public static NewNotification follow(long recipientId, long actorId) {
        return new NewNotification(recipientId, NotificationType.FOLLOW, actorId, null, null);
    }

    public static NewNotification onFeed(long recipientId, NotificationType type, long actorId, long feedId) {
        return new NewNotification(recipientId, type, actorId, NotificationTargetType.FEED, feedId);
    }

    public static NewNotification onComment(long recipientId, NotificationType type, long actorId, long commentId) {
        return new NewNotification(recipientId, type, actorId, NotificationTargetType.COMMENT, commentId);
    }

    /** 일정 주인에게 그 일정을 알림 (#479) */
    public static NewNotification planReminder(long recipientId, long planId) {
        return new NewNotification(recipientId, NotificationType.PLAN_REMINDER, null, NotificationTargetType.PLAN, planId);
    }

    /** 내가 나에게 한 일은 알리지 않음 */
    public boolean isSelf() {
        return actorId != null && recipientId == actorId;
    }
}
