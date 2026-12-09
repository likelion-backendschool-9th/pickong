package com.pickong.plan.application.dto;

import java.util.List;

/**
 * 일정 고치기. 보내지 않은(null) 항목은 그대로 둡니다.
 *
 * @param date   방문할 날 YYYY-MM-DD (#495)
 * @param items  장소 목록 전체 (순서 · 고정 시간)
 * @param status PLANNING · UPCOMING
 */
public record UpdatePlanCommand(long userId, String planId, String title, String date, List<PlanItemInput> items,
                                String status) {
}
