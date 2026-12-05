package com.pickong.notification.adapter.in.event;

import com.pickong.notification.application.port.in.DeviceUseCase;
import com.pickong.notification.application.port.in.NotificationUseCase;
import com.pickong.user.domain.event.UserWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 탈퇴 회원 익명화(UserWithdrawnEvent)를 받아 그 회원이 받은 알림과 그 회원이 한 일의 알림, 그 회원의 푸시 기기(#383)를 지웁니다.
 * <p>
 * <b>동기 · 같은 트랜잭션</b>(@EventListener)입니다. 실패하면 익명화까지 되돌아가 다음 날 다시 처리하고,
 * 이미 지웠으면 아무것도 하지 않아 여러 번 불려도 결과가 같습니다. 빈 이름이 다른 모듈의 탈퇴 리스너와 겹치지 않게 이름을 달리합니다.
 */
@Component
public class NotificationWithdrawalListener {

    private final NotificationUseCase notifications;
    private final DeviceUseCase devices;

    public NotificationWithdrawalListener(NotificationUseCase notifications, DeviceUseCase devices) {
        this.notifications = notifications;
        this.devices = devices;
    }

    @EventListener
    public void on(UserWithdrawnEvent event) {
        notifications.deleteAllOf(event.userId());
        devices.deleteAllOf(event.userId());
    }
}
