package com.pickong.plan.adapter.in.web.request;

import com.pickong.plan.application.dto.PlanItemInput;
import java.util.List;

/**
 * 장소 목록의 한 줄. 프론트 toPlanItemInput과 같은 모양입니다:
 * {@code {"id":"12","placeId":"<장소 공개 id>","fixedTime":"19:30","visited":false}}
 * <p>id는 이미 있는 항목이면 그 id, 새로 넣은 곳이면 화면이 만든 임시 값(tmp-…)입니다.
 * visited는 받지 않습니다. 다녀온 곳은 방문 기록(POST /plans/{planId}/visits)으로만 바뀝니다.
 */
public record PlanItemRequest(String id, String placeId, String fixedTime) {

    static List<PlanItemInput> toInputs(List<PlanItemRequest> items) {
        return items == null ? null : items.stream()
                .map(item -> item == null ? new PlanItemInput(null, null, null)
                        : new PlanItemInput(item.id(), item.placeId(), item.fixedTime()))
                .toList();
    }
}
