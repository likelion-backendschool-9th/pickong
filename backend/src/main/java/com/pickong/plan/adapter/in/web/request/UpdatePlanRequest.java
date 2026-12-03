package com.pickong.plan.adapter.in.web.request;

import com.pickong.plan.application.dto.UpdatePlanCommand;
import java.util.List;

/**
 * PUT /plans/{planId} 요청 본문. 보내지 않은(null) 항목은 그대로 둡니다.
 * <ul>
 *   <li>{@code {"items":[…]}} — 장소 목록 전체 저장 (순서 · 고정 시간 · 넣기 · 빼기)</li>
 *   <li>{@code {"status":"UPCOMING"}} — 계획 완료, {@code {"status":"PLANNING"}} — 다시 수정</li>
 *   <li>{@code {"title":"…"}} — 제목 바꾸기</li>
 * </ul>
 */
public record UpdatePlanRequest(String title, List<PlanItemRequest> items, String status) {

    public UpdatePlanCommand toCommand(long userId, String planId) {
        return new UpdatePlanCommand(userId, planId, title, PlanItemRequest.toInputs(items), status);
    }
}
