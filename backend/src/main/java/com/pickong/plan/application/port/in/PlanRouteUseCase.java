package com.pickong.plan.application.port.in;

import com.pickong.plan.application.dto.RouteSuggestionResult;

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
}
