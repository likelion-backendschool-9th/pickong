package com.pickong.notification.application.port.in;

/** 일정 알림 (#479, common 5.16). 매시 정각 스케줄러가 부릅니다 */
public interface PlanReminderUseCase {

    /**
     * 지금 알릴 일정마다 일정 알림을 저장하고 푸시합니다(앱 안 알림과 같은 길). 일정 하나에 한 번만 남기므로 여러 번 불려도 결과가 같습니다.
     *
     * @return 새로 저장한 알림 수
     */
    int sendDue();
}
