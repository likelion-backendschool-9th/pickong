package com.pickong.plan.application.dto;

import java.util.List;

/**
 * 방문 기록 (처음 기록 · 다녀온 일정 고치기).
 *
 * @param items 기록한 뒤의 일정 장소 목록, 순서대로. 목록에 없는 기존 항목은 일정에서 빠집니다
 */
public record RecordVisitsCommand(long userId, String planId, List<VisitInput> items) {
}
