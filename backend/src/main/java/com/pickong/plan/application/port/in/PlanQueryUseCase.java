package com.pickong.plan.application.port.in;

import com.pickong.plan.application.dto.PlanResult;
import java.util.List;

/** 내 일정 조회. 일정은 본인만 볼 수 있습니다. */
public interface PlanQueryUseCase {

    /** 내 일정 전체, 날짜순 (같은 날이면 만든 순서) */
    List<PlanResult> myPlans(long userId);

    /**
     * @throws com.pickong.common.error.BusinessException 404 PLAN_NOT_FOUND (없음 · 남의 일정 · 형식이 틀린 id)
     */
    PlanResult getDetail(long userId, String planId);
}
