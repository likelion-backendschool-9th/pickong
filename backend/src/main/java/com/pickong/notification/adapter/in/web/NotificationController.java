package com.pickong.notification.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.notification.adapter.in.web.response.NotificationPageResponse;
import com.pickong.notification.adapter.in.web.response.UnreadCountResponse;
import com.pickong.notification.application.port.in.NotificationUseCase;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 앱 안 알림 HTTP API (#319). 모두 로그인이 필요하고 내 알림만 다룹니다.
 * 알림은 다른 모듈의 이벤트로만 만들어지므로 만들기 API는 없습니다.
 */
@RestController
@Validated
public class NotificationController {

    private final NotificationUseCase notifications;

    public NotificationController(NotificationUseCase notifications) {
        this.notifications = notifications;
    }

    /** GET /api/v1/notifications — 내 알림 최근 순 커서 목록. cursor는 이전 응답의 nextCursor */
    @GetMapping("/notifications")
    public NotificationPageResponse list(
            @CurrentUser LoginUser me,
            @RequestParam(required = false) @Positive(message = "cursor를 확인해 주세요.") Long cursor,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "size는 1 이상이어야 합니다")
            @Max(value = 50, message = "size는 50 이하이어야 합니다") int size) {
        return NotificationPageResponse.from(notifications.list(me.userId(), cursor, size));
    }

    /** GET /api/v1/notifications/unread-count — 안 읽은 알림 수 (목록에 보이는 알림만) */
    @GetMapping("/notifications/unread-count")
    public UnreadCountResponse unreadCount(@CurrentUser LoginUser me) {
        return new UnreadCountResponse(notifications.unreadCount(me.userId()));
    }

    /** PATCH /api/v1/notifications/{notificationId}/read — 하나 읽음 (204). 이미 읽었어도 204, 내 알림이 아니면 404 */
    @PatchMapping("/notifications/{notificationId}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@CurrentUser LoginUser me, @PathVariable long notificationId) {
        notifications.markRead(me.userId(), notificationId);
    }

    /** POST /api/v1/notifications/read-all — 내 알림 모두 읽음 (204) */
    @PostMapping("/notifications/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(@CurrentUser LoginUser me) {
        notifications.markAllRead(me.userId());
    }
}
