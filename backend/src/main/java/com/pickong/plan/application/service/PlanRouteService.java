package com.pickong.plan.application.service;

import com.pickong.common.domain.GeoPoint;
import com.pickong.common.error.BusinessException;
import com.pickong.plan.application.dto.PlanItemResult;
import com.pickong.plan.application.dto.PlanResult;
import com.pickong.plan.application.dto.RouteSuggestionResult;
import com.pickong.plan.application.port.in.PlanRouteUseCase;
import com.pickong.plan.application.port.out.PlanQueryPort;
import com.pickong.plan.domain.PlanErrorCode;
import com.pickong.plan.domain.policy.VisitOrderOptimizer;
import com.pickong.plan.domain.vo.TravelTimeTable;
import com.pickong.route.application.dto.TravelMatrixResult;
import com.pickong.route.application.port.in.TravelTimeQueryUseCase;
import java.util.List;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 동선 추천: ① 일정 조회(화면과 같은 기준, 보이지 않는 장소 제외) → ② 장소 좌표 → ③ route의 이동 시간 표
 * → ④ plan의 TravelTimeTable로 변환 → ⑤ VisitOrderOptimizer (backend_blueprint 5.1.1).
 * DB에 쓰지 않습니다. 지금은 이동 시간이 직선거리 어림값이라 외부 호출이 없어 한 읽기 트랜잭션으로 둡니다.
 * 외부 길찾기를 붙이면 그 호출은 트랜잭션 밖으로 뺍니다.
 */
@Service
public class PlanRouteService implements PlanRouteUseCase {

    private final PlanQueryPort planQueryPort;
    private final TravelTimeQueryUseCase travelTimes;

    public PlanRouteService(PlanQueryPort planQueryPort, TravelTimeQueryUseCase travelTimes) {
        this.planQueryPort = planQueryPort;
        this.travelTimes = travelTimes;
    }

    @Override
    @Transactional(readOnly = true)
    public RouteSuggestionResult suggest(long userId, String planId) {
        PlanResult plan = planQueryPort.findByUserIdAndPublicId(userId, PlanInputs.planId(planId))
                .orElseThrow(() -> new BusinessException(PlanErrorCode.PLAN_NOT_FOUND));
        List<PlanItemResult> items = plan.items();
        List<Long> currentIds = items.stream().map(PlanItemResult::id).toList();

        List<GeoPoint> points = items.stream()
                .map(item -> new GeoPoint(item.place().latitude(), item.place().longitude()))
                .toList();
        TravelMatrixResult matrix = travelTimes.matrix(points);
        TravelTimeTable table = TravelTimeTable.of(matrix.minutes(), matrix.estimated());

        List<Integer> current = IntStream.range(0, items.size()).boxed().toList();
        int currentMinutes = table.total(current);
        List<Integer> best = VisitOrderOptimizer.optimize(items.stream().map(PlanItemResult::fixedTime).toList(), table);
        int bestMinutes = table.total(best);
        if (bestMinutes >= currentMinutes) {
            return new RouteSuggestionResult(currentIds, currentMinutes, currentMinutes, false, table.estimated());
        }
        List<Long> bestIds = best.stream().map(index -> items.get(index).id()).toList();
        return new RouteSuggestionResult(bestIds, currentMinutes, bestMinutes, true, table.estimated());
    }
}
