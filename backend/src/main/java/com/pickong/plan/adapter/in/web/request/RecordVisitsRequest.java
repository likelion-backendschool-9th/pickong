package com.pickong.plan.adapter.in.web.request;

import com.pickong.plan.application.dto.RecordVisitsCommand;
import com.pickong.plan.application.dto.VisitInput;
import java.util.List;

/**
 * POST /plans/{planId}/visits 요청 본문. 기록한 뒤의 일정 장소 목록을 순서대로 보냅니다:
 * {@code {"items":[{"id":"12","placeId":"…","visited":true},{"id":"13","placeId":"…","visited":false},{"id":null,"placeId":"…","visited":true}]}}
 * <ul>
 *   <li>id가 있는 줄: 그 항목을 남기고 다녀왔는지를 바꿈. visited가 false면 '안 간 곳'으로 남음</li>
 *   <li>목록에 없는 기존 항목: 일정에서 빠짐</li>
 *   <li>id가 없는 줄: 일정에 없었지만 들른 곳. 다녀온 곳으로 넣음</li>
 * </ul>
 */
public record RecordVisitsRequest(List<Item> items) {

    public record Item(String id, String placeId, Boolean visited) {
    }

    public RecordVisitsCommand toCommand(long userId, String planId) {
        List<VisitInput> inputs = items == null ? List.of() : items.stream()
                .map(item -> item == null ? new VisitInput(null, null, false)
                        : new VisitInput(item.id(), item.placeId(), Boolean.TRUE.equals(item.visited())))
                .toList();
        return new RecordVisitsCommand(userId, planId, inputs);
    }
}
