package com.pickong.plan.application.dto;

import java.util.List;

/**
 * 방문 기록 (처음 기록 · 다녀온 일정 고치기).
 *
 * @param visitedItemIds 일정에 있던 곳 중 다녀온 곳 (항목 id)
 * @param removedItemIds 일정에서 뺄 곳 (항목 id)
 * @param extraPlaceIds  일정에 없었지만 들른 곳 (장소 공개 id)
 */
public record RecordVisitsCommand(long userId, String planId, List<String> visitedItemIds,
        List<String> removedItemIds, List<String> extraPlaceIds) {
}
