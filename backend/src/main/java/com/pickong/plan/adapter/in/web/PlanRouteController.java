package com.pickong.plan.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.plan.adapter.in.web.response.RouteSuggestionResponse;
import com.pickong.plan.application.port.in.PlanRouteUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
}
