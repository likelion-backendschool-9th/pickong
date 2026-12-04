package com.pickong.notification.domain.event;

/**
 * 앱 안 알림을 새로 저장했습니다(다시 좋아요 · 다시 팔로우로 합쳐진 경우는 아님). 커밋 후에 푸시 리스너가 받아 보냅니다 (#383).
 * notification 안에서만 씁니다.
 */
public record NotificationCreatedEvent(long recipientId, long notificationId) {
}
