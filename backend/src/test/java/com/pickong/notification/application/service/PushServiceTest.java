package com.pickong.notification.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.pickong.notification.application.dto.NewMessagePush;
import com.pickong.notification.application.dto.NotificationResult;
import com.pickong.notification.application.dto.NotificationType;
import com.pickong.notification.application.dto.PushTarget;
import com.pickong.notification.application.port.out.DevicePersistencePort;
import com.pickong.notification.application.port.out.NotificationQueryPort;
import com.pickong.notification.application.port.out.PushSenderPort;
import com.pickong.notification.application.port.out.PushTargetQueryPort;
import com.pickong.user.application.dto.NotificationSettings;
import com.pickong.user.application.dto.PlanReminderTime;
import com.pickong.user.application.port.in.UserSettingsUseCase;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** 보내는 조건 (common 5.21) */
@ExtendWith(MockitoExtension.class)
class PushServiceTest {

    private static final PushTarget PHONE = new PushTarget(100L, 2L, "token-a");
    private static final PushTarget LAPTOP = new PushTarget(101L, 2L, "token-b");

    @Mock
    private PushTargetQueryPort targets;

    @Mock
    private NotificationQueryPort notifications;

    @Mock
    private UserSettingsUseCase settings;

    @Mock
    private PushSenderPort sender;

    @Mock
    private DevicePersistencePort devices;

    @InjectMocks
    private PushService service;

    @Test
    @DisplayName("알림: 기기가 없으면 설정 · 알림을 읽지 않고 끝냄")
    void noDevices() {
        given(targets.findTargets(List.of(2L))).willReturn(List.of());

        service.pushNotification(2L, 55L);

        verifyNoInteractions(notifications, settings, sender);
    }

    @Test
    @DisplayName("알림: 보이는 알림이고 설정이 켜져 있으면 기기 모두에 보내고, 무효 기기는 지움")
    void sendsAndDropsInvalid() {
        given(targets.findTargets(List.of(2L))).willReturn(List.of(PHONE, LAPTOP));
        given(notifications.findVisibleOne(2L, 55L)).willReturn(Optional.of(result(NotificationType.FOLLOW)));
        given(settings.getNotificationSettings(2L)).willReturn(NotificationSettings.DEFAULT);
        given(sender.send(any(), any())).willReturn(List.of(101L));

        service.pushNotification(2L, 55L);

        verify(sender).send(eq(List.of(PHONE, LAPTOP)), any());
        verify(devices).deleteByIds(List.of(101L));
    }

    @Test
    @DisplayName("알림: 목록에 보이지 않는 알림(차단 사이 · 정상이 아닌 회원 등)은 보내지 않음")
    void invisible() {
        given(targets.findTargets(List.of(2L))).willReturn(List.of(PHONE));
        given(notifications.findVisibleOne(2L, 55L)).willReturn(Optional.empty());

        service.pushNotification(2L, 55L);

        verifyNoInteractions(sender);
    }

    @Test
    @DisplayName("알림: 푸시 전체를 껐거나 그 종류를 껐으면 보내지 않음 (좋아요 = 게시물 · 댓글 좋아요)")
    void settingsOff() {
        given(targets.findTargets(List.of(2L))).willReturn(List.of(PHONE));
        given(notifications.findVisibleOne(2L, 55L)).willReturn(Optional.of(result(NotificationType.COMMENT_LIKE)));
        given(settings.getNotificationSettings(2L))
                .willReturn(settings(true, false, true, true, true, true))
                .willReturn(settings(false, true, true, true, true, true));

        service.pushNotification(2L, 55L);
        service.pushNotification(2L, 55L);

        verifyNoInteractions(sender);
    }

    @Test
    @DisplayName("종류별 설정: 팔로우 = 새 팔로워, 댓글 · 답글 = 댓글")
    void allowsByType() {
        NotificationSettings onlyComment = settings(true, false, true, false, false, false);
        assertThat(PushService.allows(onlyComment, NotificationType.COMMENT)).isTrue();
        assertThat(PushService.allows(onlyComment, NotificationType.COMMENT_REPLY)).isTrue();
        assertThat(PushService.allows(onlyComment, NotificationType.FOLLOW)).isFalse();
        assertThat(PushService.allows(onlyComment, NotificationType.FEED_LIKE)).isFalse();
        assertThat(PushService.allows(onlyComment, NotificationType.PLAN_REMINDER)).isFalse();
    }

    @Test
    @DisplayName("일정 알림은 '일정 알림' 항목을 따름 (#479)")
    void allowsPlanReminder() {
        assertThat(PushService.allows(settings(true, false, false, false, false, true), NotificationType.PLAN_REMINDER)).isTrue();
        assertThat(PushService.allows(settings(false, true, true, true, true, true), NotificationType.PLAN_REMINDER)).isFalse();
    }

    @Test
    @DisplayName("메시지: 메시지 알림을 끈 회원의 기기는 빼고, 한 회원의 설정은 한 번만 읽음")
    void messageSettings() {
        PushTarget other = new PushTarget(200L, 3L, "token-c");
        given(targets.findTargets(List.of(2L, 3L))).willReturn(List.of(PHONE, LAPTOP, other));
        given(settings.getNotificationSettings(2L)).willReturn(NotificationSettings.DEFAULT);
        given(settings.getNotificationSettings(3L)).willReturn(settings(true, true, true, true, false, true));
        given(sender.send(any(), any())).willReturn(List.of());

        service.pushMessage(new NewMessagePush(5L, null, "minsu", "안녕", null, List.of(2L, 3L)));

        verify(sender).send(eq(List.of(PHONE, LAPTOP)), any());
        verify(settings, times(1)).getNotificationSettings(2L);
        verify(devices, never()).deleteByIds(anyList());
    }

    @Test
    @DisplayName("보내다 오류가 나도 예외를 밖으로 던지지 않음 (푸시는 유실 허용)")
    void swallowsErrors() {
        given(targets.findTargets(List.of(2L))).willThrow(new IllegalStateException("DB"));

        service.pushNotification(2L, 55L);
        service.pushMessage(new NewMessagePush(5L, null, "minsu", "안녕", null, List.of(2L)));
    }

    private static NotificationSettings settings(boolean push, boolean like, boolean comment, boolean follow,
                                                 boolean message, boolean planReminder) {
        return new NotificationSettings(push, like, comment, follow, message, planReminder, PlanReminderTime.DEFAULT);
    }

    private static NotificationResult result(NotificationType type) {
        return new NotificationResult(55L, type, new NotificationResult.Actor(UUID.randomUUID(), "jimin", null, null),
                null, null, null, false, null, false, OffsetDateTime.now());
    }
}
