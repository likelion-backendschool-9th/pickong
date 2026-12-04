package com.pickong.plan.application.dto;

import java.util.List;

/**
 * 이 순서로 다닐 때의 구간들 (#405).
 *
 * @param totalMinutes 구간 이동 시간 합(분)
 * @param estimated    직선거리 어림 구간이 하나라도 있으면 true
 */
public record RouteLegsResult(List<RouteLegResult> legs, int totalMinutes, boolean estimated) {

    public RouteLegsResult {
        legs = List.copyOf(legs);
    }
}
