package com.pickong.notification.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.pickong.notification.application.dto.NewNotification;
import com.pickong.notification.application.dto.PlanReminderTarget;
import com.pickong.notification.application.port.in.NotificationUseCase;
import com.pickong.notification.application.port.out.PlanReminderQueryPort;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 일정 알림 보내기 (#479) */
class PlanReminderServiceTest {

    private final PlanReminderQueryPort query = mock(PlanReminderQueryPort.class);
    private final NotificationUseCase notifications = mock(NotificationUseCase.class);
    // UTC 11:00 = 한국 시간 20:00
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-07T11:00:00Z"), ZoneOffset.UTC);
    private final PlanReminderService service =
            new PlanReminderService(query, notifications, new PlanReminderProperties(Duration.ofHours(3)), clock);

    @Test
    @DisplayName("한국 시간으로 (지금 - 따라잡는 범위, 지금]의 일정을 찾아, 새로 저장한 알림 수를 돌려줌")
    void sendsDue() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 7, 20, 0);
        given(query.findDue(now.minusHours(3), now))
                .willReturn(List.of(new PlanReminderTarget(1L, 10L), new PlanReminderTarget(2L, 20L)));
        given(notifications.notify(NewNotification.planReminder(1L, 10L))).willReturn(true);
        given(notifications.notify(NewNotification.planReminder(2L, 20L))).willReturn(false);

        assertThat(service.sendDue()).isEqualTo(1);
    }

    @Test
    @DisplayName("한 건 저장이 실패해도 다음 일정은 알림")
    void continuesAfterFailure() {
        given(query.findDue(LocalDateTime.of(2026, 12, 7, 17, 0), LocalDateTime.of(2026, 12, 7, 20, 0)))
                .willReturn(List.of(new PlanReminderTarget(1L, 10L), new PlanReminderTarget(2L, 20L)));
        given(notifications.notify(NewNotification.planReminder(1L, 10L))).willThrow(new IllegalStateException("DB"));
        given(notifications.notify(NewNotification.planReminder(2L, 20L))).willReturn(true);

        assertThat(service.sendDue()).isEqualTo(1);
        verify(notifications).notify(NewNotification.planReminder(2L, 20L));
    }
}
