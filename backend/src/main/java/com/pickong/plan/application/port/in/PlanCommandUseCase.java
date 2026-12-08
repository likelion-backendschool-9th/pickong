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

    /** 탈퇴 익명화: 그 회원의 일정과 장소, 동선 추천 호출 이력(#416)을 모두 지웁니다. 지울 것이 없으면 아무것도 하지 않습니다. */
    void deleteAllOf(long userId);

    /** 만료된 저장 도보 구간(#418)을 모두 지우고 지운 수를 돌려줍니다. 매일 정리 작업이 부릅니다 */
    int deleteExpiredRouteLegs();

    /**
     * 장소가 지워질 때(#508, CustomPlaceDeletingEvent) 그 장소를 들어 있는 모든 일정에서 뺍니다.
     * 일정을 하나씩 잠그고 빼며, 남은 장소의 순서는 0부터 다시 매깁니다. 방문 기록 · 고정 시간도 함께 사라지고, 다녀온 일정도 같습니다.
     */
    void removePlace(long placeId);
}
