package com.pickong.notification.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.pickong.common.error.BusinessException;
import com.pickong.notification.application.dto.NewNotification;
import com.pickong.notification.application.dto.NotificationPage;
import com.pickong.notification.application.dto.NotificationResult;
import com.pickong.notification.application.dto.NotificationType;
import com.pickong.notification.application.port.out.NotificationPersistencePort;
import com.pickong.notification.application.port.out.NotificationPushPort;
import com.pickong.notification.application.port.out.NotificationQueryPort;
import com.pickong.notification.domain.NotificationErrorCode;
import com.pickong.notification.domain.event.NotificationCreatedEvent;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationPersistencePort persistence;

    @Mock
    private NotificationQueryPort query;

    @Mock
    private NotificationPushPort push;

    @Mock
    private ApplicationEventPublisher events;

    @InjectMocks
    private NotificationService service;

    @Test
    @DisplayName("알림 만들기: 저장되면 받는 사람에게 실시간 소식을 보내고, 기기 푸시용 이벤트를 발행함")
    void notifySavesAndPushes() {
        NewNotification n = NewNotification.follow(2L, 1L);
        given(persistence.insert(n)).willReturn(OptionalLong.of(55L));

        assertThat(service.notify(n)).isTrue();

        verify(push).pushCreated(2L);
        verify(events).publishEvent(new NotificationCreatedEvent(2L, 55L));
    }

    @Test
    @DisplayName("알림 만들기: 이미 있는 팔로우 · 좋아요라 넣지 않았으면 소식도 보내지 않음")
    void notifyDuplicateDoesNotPush() {
        NewNotification n = NewNotification.onFeed(2L, NotificationType.FEED_LIKE, 1L, 10L);
        given(persistence.insert(n)).willReturn(OptionalLong.empty());

        assertThat(service.notify(n)).isFalse();

        verify(push, never()).pushCreated(2L);
        verifyNoInteractions(events);
    }

    @Test
    @DisplayName("알림 만들기: 나에게 한 일은 저장하지 않음")
    void notifySelfIsSkipped() {
        service.notify(NewNotification.onFeed(1L, NotificationType.FEED_LIKE, 1L, 10L));

        verify(persistence, never()).insert(any());
        verifyNoInteractions(push, events);
    }

    @Test
    @DisplayName("알림 만들기: 한 사람이 없는 일정 알림은 나에게 한 일로 보지 않고 저장함 (#479)")
    void notifyPlanReminder() {
        NewNotification n = NewNotification.planReminder(2L, 7L);
        given(persistence.insert(n)).willReturn(OptionalLong.of(56L));

        assertThat(service.notify(n)).isTrue();

        verify(events).publishEvent(new NotificationCreatedEvent(2L, 56L));
    }

    @Test
    @DisplayName("목록: size+1개를 읽어 더 있으면 마지막 알림 id를 nextCursor로")
    void listPages() {
        given(query.findVisible(1L, null, 3)).willReturn(List.of(result(30), result(20), result(10)));

        NotificationPage page = service.list(1L, null, 2);

        assertThat(page.items()).extracting(NotificationResult::id).containsExactly(30L, 20L);
        assertThat(page.nextCursor()).isEqualTo(20L);
    }

    @Test
    @DisplayName("목록: 마지막 페이지면 nextCursor는 null")
    void listLastPage() {
        given(query.findVisible(1L, 20L, 3)).willReturn(List.of(result(10)));

        NotificationPage page = service.list(1L, 20L, 2);

        assertThat(page.items()).hasSize(1);
        assertThat(page.nextCursor()).isNull();
    }

    @Test
    @DisplayName("읽음: 내 알림이 아니면 404 NOTIFICATION_NOT_FOUND")
    void markReadNotMine() {
        given(persistence.markRead(1L, 99L)).willReturn(false);

        assertThatThrownBy(() -> service.markRead(1L, 99L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(NotificationErrorCode.NOTIFICATION_NOT_FOUND.getMessage());
    }

    private static NotificationResult result(long id) {
        return new NotificationResult(id, NotificationType.FOLLOW,
                new NotificationResult.Actor(UUID.randomUUID(), "user" + id, null, null),
                null, null, null, false, null, false, OffsetDateTime.now());
    }
}
