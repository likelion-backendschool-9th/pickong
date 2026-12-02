package com.pickong.notification.application.port.out;

import com.pickong.notification.application.dto.NotificationResult;
import java.util.List;

/** 보이는 알림 읽기 (기준은 NotificationUseCase 참고) */
public interface NotificationQueryPort {

    /** 최근 순으로 limit개. cursor가 있으면 그 id보다 오래된 것만 */
    List<NotificationResult> findVisible(long userId, Long cursor, int limit);

    long countUnread(long userId);
}
