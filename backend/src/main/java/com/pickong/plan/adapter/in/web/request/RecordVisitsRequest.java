package com.pickong.plan.adapter.in.web.request;

import com.pickong.plan.application.dto.RecordVisitsCommand;
import java.util.List;

/**
 * POST /plans/{planId}/visits 요청 본문:
 * {@code {"visitedItemIds":["12"],"removedItemIds":["13"],"extraPlaceIds":["<장소 공개 id>"]}}
 * <p>visitedItemIds에 없는 항목은 '안 간 곳'으로 남습니다. 빼려면 removedItemIds에 넣습니다.
 */
public record RecordVisitsRequest(List<String> visitedItemIds, List<String> removedItemIds, List<String> extraPlaceIds) {

    public RecordVisitsCommand toCommand(long userId, String planId) {
        return new RecordVisitsCommand(userId, planId, visitedItemIds, removedItemIds, extraPlaceIds);
    }
}
