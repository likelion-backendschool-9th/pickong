package com.pickong.user.application.dto;

/**
 * 일정 알림 시각 (#479): 방문할 날의 전날 · 당일과 정각(한국 시간). 기본은 전날 20시입니다.
 *
 * @param hour {@link #MIN_HOUR} ~ {@link #MAX_HOUR}
 */
public record PlanReminderTime(Day day, int hour) {

    public static final int MIN_HOUR = 6;
    public static final int MAX_HOUR = 23;

    /** 한 번도 저장하지 않은 회원의 시각. 컬럼 기본값과 같습니다 */
    public static final PlanReminderTime DEFAULT = new PlanReminderTime(Day.DAY_BEFORE, 20);

    public enum Day {
        /** 방문할 날의 전날 */
        DAY_BEFORE,
        /** 방문할 날 */
        SAME_DAY
    }

    public PlanReminderTime {
        if (day == null || hour < MIN_HOUR || hour > MAX_HOUR) {
            throw new IllegalArgumentException("일정 알림 시각: " + day + " " + hour);
        }
    }
}
