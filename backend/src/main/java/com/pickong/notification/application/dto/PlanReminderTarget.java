package com.pickong.notification.application.dto;

/** 일정 알림을 보낼 일정 하나 (#479). userId는 일정 주인 */
public record PlanReminderTarget(long userId, long planId) {
}
