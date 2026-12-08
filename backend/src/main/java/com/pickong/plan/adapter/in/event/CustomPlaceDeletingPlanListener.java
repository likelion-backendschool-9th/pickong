package com.pickong.plan.adapter.in.event;

import com.pickong.place.domain.event.CustomPlaceDeletingEvent;
import com.pickong.plan.application.port.in.PlanCommandUseCase;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 직접 등록한 장소 삭제 직전(CustomPlaceDeletingEvent, #508)에 그 장소를 일정에서 뺍니다.
 * plan_items.place_id는 NOT NULL이라 행을 지우고, 남은 장소의 순서를 다시 매깁니다.
 * <p>
 * <b>동기 · 같은 트랜잭션</b>(@EventListener)이라 여기서 실패하면 장소 삭제도 함께 되돌아갑니다 (backend_blueprint.md 6.3).
 */
@Component
public class CustomPlaceDeletingPlanListener {

    private final PlanCommandUseCase plans;

    public CustomPlaceDeletingPlanListener(PlanCommandUseCase plans) {
        this.plans = plans;
    }

    @EventListener
    public void on(CustomPlaceDeletingEvent event) {
        plans.removePlace(event.placeId());
    }
}
