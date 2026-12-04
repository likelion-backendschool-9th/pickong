package com.pickong.plan.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.plan.adapter.in.web.response.RouteLegsResponse;
import com.pickong.plan.adapter.in.web.response.RouteSuggestionResponse;
import com.pickong.plan.application.port.in.PlanRouteUseCase;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 일정 동선 추천 (#395). 로그인이 필요하고, 남의 일정은 404 PLAN_NOT_FOUND입니다. */
@RestController
public class PlanRouteController {

    private final PlanRouteUseCase planRouteUseCase;

    public PlanRouteController(PlanRouteUseCase planRouteUseCase) {
        this.planRouteUseCase = planRouteUseCase;
    }

    /**
     * GET /api/v1/plans/{planId}/route-suggestion — 지금 1번 장소에서 출발해 이동 시간 합이 가장 짧은 순서를 추천합니다, 200.
     * 고정 시간이 있는 장소끼리는 시간 순서를 지킵니다. DB를 바꾸지 않으며, 받아들이면 화면이 PUT /plans/{planId}로 저장합니다.
     * 404 PLAN_NOT_FOUND
     */
    @GetMapping("/plans/{planId}/route-suggestion")
    public RouteSuggestionResponse suggest(@CurrentUser LoginUser user, @PathVariable String planId) {
        return RouteSuggestionResponse.from(planRouteUseCase.suggest(user.userId(), planId));
    }

    /**
     * GET /api/v1/plans/{planId}/route-legs?itemIds=1,2,3 — 이 순서로 다닐 때 이어지는 구간들, 200 (#405).
     * 걸어갈 만한 구간(2km 이하)은 카카오맵 도보 경로, 더 멀거나 길을 못 찾으면 직선거리 어림값입니다. DB를 바꾸지 않습니다.
     * 400 PLAN_ITEM_NOT_FOUND (항목이 빠졌거나 · 겹치거나 · 이 일정의 항목이 아님), 404 PLAN_NOT_FOUND
     */
    @GetMapping("/plans/{planId}/route-legs")
    public RouteLegsResponse legs(@CurrentUser LoginUser user, @PathVariable String planId,
            @RequestParam(defaultValue = "") List<String> itemIds) {
        return RouteLegsResponse.from(planRouteUseCase.legs(user.userId(), planId, itemIds));
    }
}
