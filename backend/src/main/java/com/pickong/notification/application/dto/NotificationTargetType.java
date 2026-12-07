package com.pickong.notification.application.dto;

/** 알림 대상 종류 (notifications.target_type). target_id는 이 종류의 테이블 id입니다 (FK 없음) */
public enum NotificationTargetType {
    /** feeds.id */
    FEED,
    /** comments.id */
    COMMENT,
    /** plans.id (#479) */
    PLAN
}
