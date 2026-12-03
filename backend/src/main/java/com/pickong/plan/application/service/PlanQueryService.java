package com.pickong.plan.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.plan.application.dto.PlanResult;
import com.pickong.plan.application.port.in.PlanQueryUseCase;
import com.pickong.plan.application.port.out.PlanQueryPort;
import com.pickong.plan.domain.PlanErrorCode;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 내 일정 목록 · 상세. 남의 일정은 있다는 사실도 드러내지 않고 404입니다. */
@Service
@Transactional(readOnly = true)
public class PlanQueryService implements PlanQueryUseCase {

    private final PlanQueryPort planQueryPort;

    public PlanQueryService(PlanQueryPort planQueryPort) {
        this.planQueryPort = planQueryPort;
    }

    @Override
    public List<PlanResult> myPlans(long userId) {
        return planQueryPort.findByUserId(userId);
    }

    @Override
    public PlanResult getDetail(long userId, String planId) {
        return planQueryPort.findByUserIdAndPublicId(userId, PlanInputs.planId(planId))
                .orElseThrow(() -> new BusinessException(PlanErrorCode.PLAN_NOT_FOUND));
    }
}
