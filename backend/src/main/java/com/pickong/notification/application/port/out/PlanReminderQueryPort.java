package com.pickong.notification.application.port.out;

import com.pickong.notification.application.dto.PlanReminderTarget;
import java.time.LocalDateTime;
import java.util.List;

/** 일정 알림을 보낼 일정 찾기 (#479) */
public interface PlanReminderQueryPort {

    /**
     * 알릴 시각(회원의 일정 알림 시각, 한국 시간)이 {@code (since, now]}에 든 일정 중 아직 알리지 않은 것.
     * 주인이 정상(ACTIVE) 회원이고, 다녀오지 않았고(DONE 아님), 보이는 장소가 있고, 알릴 시각 전에 만든 일정만입니다.
     *
     * @param now   지금(한국 시간)
     * @param since 이 시각 뒤에 알릴 일정부터 (서버가 내려가 있던 동안 놓친 알림을 따라잡는 범위)
     */
    List<PlanReminderTarget> findDue(LocalDateTime since, LocalDateTime now);
}
