package com.pickong.plan.application.dto;

import com.pickong.plan.domain.vo.PlanStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * 일정 하나 (화면용). 장소는 방문 순서대로입니다.
 *
 * @param routeLegs 저장한 실제 도보 구간 중 지금 순서에서 이어지고 만료되지 않은 것 (#418). 없는 쌍은 화면이 직선 어림으로 그림
 */
public record PlanResult(UUID publicId, String title, LocalDate date, String region, String memo, PlanStatus status,
        List<PlanItemResult> items, List<SavedRouteLeg> routeLegs) {

    public PlanResult {
        routeLegs = routeLegs == null ? List.of() : List.copyOf(routeLegs);
    }
}
