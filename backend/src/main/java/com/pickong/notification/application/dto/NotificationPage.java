package com.pickong.notification.application.dto;

import java.util.List;

/**
 * 알림 목록 한 페이지 (최근 순).
 *
 * @param nextCursor 더 있으면 다음 요청의 cursor(이 페이지 마지막 알림 id), 없으면 null
 */
public record NotificationPage(List<NotificationResult> items, Long nextCursor) {
}
