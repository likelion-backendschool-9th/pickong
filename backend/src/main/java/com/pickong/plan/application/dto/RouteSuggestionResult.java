package com.pickong.plan.application.dto;

import java.util.List;

/**
 * 동선 추천 결과. DB는 바꾸지 않으며, 받아들이면 화면이 이 순서로 장소 목록을 저장합니다(PUT /plans/{planId}).
 *
 * @param itemIds          추천 순서의 일정 항목 id. 추천이 없으면(improved=false) 지금 순서 그대로
 * @param currentMinutes   지금 순서의 이동 시간 합(분)
 * @param suggestedMinutes 추천 순서의 이동 시간 합(분). 추천이 없으면 currentMinutes와 같고,
 *                         지금 순서가 고정 시간 순서를 어겼으면 currentMinutes보다 클 수 있음
 * @param improved         추천 순서가 지금 순서보다 나으면 true: 이동이 짧아지거나, 어긋난 고정 시간 순서를 바로잡음
 * @param estimated        이동 시간이 직선거리 어림값이면 true
 */
public record RouteSuggestionResult(List<Long> itemIds, int currentMinutes, int suggestedMinutes, boolean improved,
        boolean estimated) {

    public RouteSuggestionResult {
        itemIds = List.copyOf(itemIds);
    }
}
