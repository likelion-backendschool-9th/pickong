package com.pickong.notification.adapter.in.web.response;

import com.pickong.notification.application.dto.NotificationPage;
import java.util.List;

/**
 * 알림 목록 커서 페이지 (common 5.6). {@code items}는 최근 순입니다.
 *
 * @param nextCursor 더 있으면 다음 요청의 {@code cursor} 값, 없으면 null
 */
public record NotificationPageResponse(List<NotificationResponse> items, String nextCursor) {

    public static NotificationPageResponse from(NotificationPage page) {
        return new NotificationPageResponse(page.items().stream().map(NotificationResponse::from).toList(),
                page.nextCursor() == null ? null : String.valueOf(page.nextCursor()));
    }
}
