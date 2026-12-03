package com.pickong.plan.application.dto;

import java.util.List;

/**
 * 동선 추천 결과. DB는 바꾸지 않으며, 받아들이면 화면이 이 순서로 장소 목록을 저장합니다(PUT /plans/{planId}).
 *
 * @param itemIds          추천 순서의 일정 항목 id. 더 짧은 순서가 없으면 지금 순서 그대로
 * @param currentMinutes   지금 순서의 이동 시간 합(분)
 * @param suggestedMinutes 추천 순서의 이동 시간 합(분). 더 짧은 순서가 없으면 currentMinutes와 같음
 * @param improved         지금보다 짧은 순서를 찾았으면 true
 * @param estimated        이동 시간이 직선거리 어림값이면 true
 */
public record RouteSuggestionResult(List<Long> itemIds, int currentMinutes, int suggestedMinutes, boolean improved,
        boolean estimated) {

    public RouteSuggestionResult {
        itemIds = List.copyOf(itemIds);
    }
}
