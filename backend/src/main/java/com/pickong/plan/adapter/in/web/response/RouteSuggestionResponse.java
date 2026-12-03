package com.pickong.plan.adapter.in.web.response;

import com.pickong.plan.application.dto.RouteSuggestionResult;
import java.util.List;

/**
 * 동선 추천 (#395). 프론트 RouteSuggestionDto와 같은 필드입니다.
 *
 * @param itemIds 추천 순서의 일정 항목 id(PlanDto.items[].id와 같은 문자열)
 */
public record RouteSuggestionResponse(List<String> itemIds, int currentMinutes, int suggestedMinutes, boolean improved,
        boolean estimated) {

    public static RouteSuggestionResponse from(RouteSuggestionResult result) {
        return new RouteSuggestionResponse(result.itemIds().stream().map(String::valueOf).toList(), result.currentMinutes(),
                result.suggestedMinutes(), result.improved(), result.estimated());
    }
}
