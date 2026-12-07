package com.pickong.user.application.dto;

/**
 * 푸시 알림 설정 (설정 > 푸시 알림 설정). 마케팅 수신은 들어 있지 않습니다. 약관 동의 기록(terms의 MARKETING)이 기준이라
 * 화면이 약관 API(PATCH /me/agreements)로 따로 바꿉니다.
 *
 * @param pushEnabled      끄면 항목과 상관없이 푸시를 보내지 않음
 * @param planReminderTime 일정 알림을 만드는 시각 (#479). 바꿀 때 null이면 저장된 값을 그대로 둡니다
 */
public record NotificationSettings(
        boolean pushEnabled,
        boolean like,
        boolean comment,
        boolean follow,
        boolean message,
        boolean planReminder,
        PlanReminderTime planReminderTime) {

    /** 한 번도 저장하지 않은 회원의 설정: 모두 켬, 일정 알림은 전날 20시. 컬럼 기본값과 같습니다 */
    public static final NotificationSettings DEFAULT =
            new NotificationSettings(true, true, true, true, true, true, PlanReminderTime.DEFAULT);

    public NotificationSettings withPlanReminderTime(PlanReminderTime time) {
        return new NotificationSettings(pushEnabled, like, comment, follow, message, planReminder, time);
    }
}
