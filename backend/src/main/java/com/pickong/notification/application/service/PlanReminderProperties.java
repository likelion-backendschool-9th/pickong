package com.pickong.notification.application.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 일정 알림 설정 (pickong.notification.plan-reminder.*, #479).
 *
 * @param catchUp 알릴 시각이 이만큼 지난 일정까지 보냅니다(기본 3시간). 배포 · 재시작으로 정각 실행을 놓쳐도 다음 실행이 보내고,
 *                서버가 오래 내려가 있었다면 지난 알림을 한꺼번에 보내지 않습니다
 */
@ConfigurationProperties("pickong.notification.plan-reminder")
public record PlanReminderProperties(Duration catchUp) {

    public PlanReminderProperties {
        if (catchUp == null) {
            catchUp = Duration.ofHours(3);
        }
    }
}
