package com.pickong.notification.adapter.in.event;

import com.pickong.notification.application.port.in.NotificationUseCase;
import com.pickong.plan.domain.event.PlanDateChangedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 일정 날짜를 바꾸면(#495) 그 일정의 일정 알림을 지워, 새 날짜의 알릴 시각에 다시 알리게 합니다.
 * <p>
 * <b>동기 · 같은 트랜잭션</b>(@EventListener)입니다. 지우지 못하면 날짜 변경도 되돌아가, 날짜는 바뀌었는데 새 날짜에 알림이 오지 않는
 * 일이 없게 합니다. 일정 행을 잠근 채 지우지만 매시 일정 알림 스케줄러는 일정을 잠그지 않으므로, 스케줄러가 옛 날짜로 찾은 알림을
 * 날짜 변경과 거의 같은 순간(정각)에 넣으면 그 알림이 남을 수 있습니다. 정각의 짧은 틈이라 감수합니다.
 */
@Component
public class PlanDateChangedListener {

    private final NotificationUseCase notifications;

    public PlanDateChangedListener(NotificationUseCase notifications) {
        this.notifications = notifications;
    }

    @EventListener
    public void on(PlanDateChangedEvent event) {
        notifications.forgetPlanReminder(event.userId(), event.planId());
    }
}
