package com.pickong.plan.adapter.in.web.request;

import com.pickong.plan.application.dto.CreatePlanCommand;
import java.util.List;

/**
 * POST /plans 요청 본문. 프론트 CreatePlanInput과 같은 모양입니다:
 * {@code {"title":"성수에서 보내는 하루","date":"2026-12-12","region":"성수동","memo":"","items":[{"placeId":"…","fixedTime":null}]}}
 */
public record CreatePlanRequest(String title, String date, String region, String memo, List<PlanItemRequest> items) {

    public CreatePlanCommand toCommand(long userId) {
        return new CreatePlanCommand(userId, title, date, region, memo, PlanItemRequest.toInputs(items));
    }
}
