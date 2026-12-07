package com.pickong.notification.application.service;

import com.pickong.notification.application.dto.NewNotification;
import com.pickong.notification.application.dto.PlanReminderTarget;
import com.pickong.notification.application.port.in.NotificationUseCase;
import com.pickong.notification.application.port.in.PlanReminderUseCase;
import com.pickong.notification.application.port.out.PlanReminderQueryPort;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

/**
 * 일정 알림 (#479). 트랜잭션을 두지 않고 일정마다 {@link NotificationUseCase#notify}(자기 트랜잭션)로 저장해, 한 건이 실패해도
 * 다른 회원의 알림은 남고 각 알림은 커밋 뒤 푸시됩니다(다른 알림과 같은 길).
 * <p>
 * 일정 하나에 한 번만 남는 것은 저장 쿼리(ux_notifications_once)가 지키므로, 같은 일정을 두 번 찾아도 알림은 하나입니다.
 */
@Service
@EnableConfigurationProperties(PlanReminderProperties.class)
public class PlanReminderService implements PlanReminderUseCase {

    private static final Logger log = LoggerFactory.getLogger(PlanReminderService.class);
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final PlanReminderQueryPort query;
    private final NotificationUseCase notifications;
    private final PlanReminderProperties properties;
    private final Clock clock;

    public PlanReminderService(PlanReminderQueryPort query, NotificationUseCase notifications,
                               PlanReminderProperties properties, Clock clock) {
        this.query = query;
        this.notifications = notifications;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public int sendDue() {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), KST);
        List<PlanReminderTarget> due = query.findDue(now.minus(properties.catchUp()), now);
        int sent = 0;
        for (PlanReminderTarget t : due) {
            try {
                if (notifications.notify(NewNotification.planReminder(t.userId(), t.planId()))) {
                    sent++;
                }
            } catch (RuntimeException e) {
                log.warn("일정 {} 알림 저장 실패", t.planId(), e);
            }
        }
        return sent;
    }
}
