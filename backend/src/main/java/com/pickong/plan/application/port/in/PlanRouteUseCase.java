package com.pickong.plan.application.port.in;

import com.pickong.plan.application.dto.RouteLegsResult;
import com.pickong.plan.application.dto.RouteSuggestionResult;
import java.util.List;

/**
 * 동선 추천 (#395). 이동 시간을 route 모듈에서 받아 오므로 조회 UseCase와 나눴습니다(backend_blueprint 5.1.2).
 */
public interface PlanRouteUseCase {

    /**
     * 지금 1번 장소에서 출발해 이동 시간 합이 가장 짧은 순서를 추천합니다. 고정 시간이 있는 장소끼리는 시간 순서를 지킵니다.
     *
     * @throws com.pickong.common.error.BusinessException 404 PLAN_NOT_FOUND (없음 · 남의 일정 · 형식이 틀린 id)
     */
    RouteSuggestionResult suggest(long userId, String planId);

    /**
     * 이 순서로 다닐 때 이어지는 구간들(이동 시간 · 거리 · 지도에 그릴 경로). 동선 추천 시트가 지금 순서 · 추천 순서 · 고친 순서를 그릴 때 씁니다.
     *
     * @param itemIds 일정 항목 id를 다닐 순서대로. 일정의(보이는) 항목을 빠짐없이 한 번씩
     * @throws com.pickong.common.error.BusinessException 404 PLAN_NOT_FOUND, 400 PLAN_ITEM_NOT_FOUND (항목이 빠졌거나 · 겹치거나 · 이 일정의 항목이 아님)
     */
    RouteLegsResult legs(long userId, String planId, List<String> itemIds);
}
