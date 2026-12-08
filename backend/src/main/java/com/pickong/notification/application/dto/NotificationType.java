package com.pickong.notification.application.dto;

/**
 * 알림 종류 (notifications.type, #319). 값을 늘리면 ck_notifications_type과 프론트 문구 · 이동 경로도 함께 고칩니다.
 */
public enum NotificationType {
    /** 나를 팔로우함. 대상 없음 */
    FOLLOW,
    /** 내 게시물을 좋아함. 대상: 게시물 */
    FEED_LIKE,
    /** 내 게시물에 댓글을 담. 대상: 새 댓글 */
    COMMENT,
    /** 내 댓글에 답글을 담. 대상: 새 답글 */
    COMMENT_REPLY,
    /** 내 댓글을 좋아함. 대상: 내 댓글 */
    COMMENT_LIKE,
    /** 방문할 날의 일정 (#479). 한 사람 없음. 대상: 일정. 일정 하나에 한 번 */
    PLAN_REMINDER
}
