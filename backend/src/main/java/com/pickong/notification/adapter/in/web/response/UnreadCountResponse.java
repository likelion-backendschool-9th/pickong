package com.pickong.notification.adapter.in.web.response;

/** GET /notifications/unread-count — {@code {"count": 3}} (종 아이콘 점) */
public record UnreadCountResponse(long count) {
}
