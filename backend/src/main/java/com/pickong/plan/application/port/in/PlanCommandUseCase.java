package com.pickong.plan.application.port.in;

import com.pickong.plan.application.dto.CreatePlanCommand;
import com.pickong.plan.application.dto.PlanResult;
import com.pickong.plan.application.dto.RecordVisitsCommand;
import com.pickong.plan.application.dto.UpdatePlanCommand;

/** 일정 만들기 · 고치기 · 삭제 · 방문 기록. 남의 일정은 모두 404 PLAN_NOT_FOUND입니다. */
public interface PlanCommandUseCase {

    PlanResult create(CreatePlanCommand command);

    PlanResult update(UpdatePlanCommand command);

    void delete(long userId, String planId);

    PlanResult recordVisits(RecordVisitsCommand command);
}
