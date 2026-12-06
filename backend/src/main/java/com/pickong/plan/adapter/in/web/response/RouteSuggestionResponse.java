package com.pickong.plan.adapter.in.web.response;

import com.pickong.plan.application.dto.RouteSuggestionResult;
import java.util.List;

/**
 * 동선 추천 (#395). 프론트 RouteSuggestionDto와 같은 필드입니다.
 *
 * @param itemIds        추천 순서의 일정 항목 id(PlanDto.items[].id와 같은 문자열)
 * @param walkingLimited 오늘 도보 경로 조회 횟수를 다 써서 새 구간을 직선 어림으로 채웠는지 (#416)
 */
public record RouteSuggestionResponse(List<String> itemIds, int currentMinutes, int suggestedMinutes, boolean improved,
        boolean estimated, boolean walkingLimited) {

    public static RouteSuggestionResponse from(RouteSuggestionResult result) {
        return new RouteSuggestionResponse(result.itemIds().stream().map(String::valueOf).toList(), result.currentMinutes(),
                result.suggestedMinutes(), result.improved(), result.estimated(), result.walkingLimited());
    }
}
