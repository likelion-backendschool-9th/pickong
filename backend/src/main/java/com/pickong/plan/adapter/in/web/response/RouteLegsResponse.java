package com.pickong.plan.adapter.in.web.response;

import com.pickong.plan.application.dto.RouteLegsResult;
import java.util.List;

/**
 * 이 순서로 다닐 때의 구간들 (#405). 프론트 RouteLegsDto와 같은 필드입니다.
 *
 * @param totalMinutes 구간 이동 시간 합(분)
 * @param estimated    직선거리 어림 구간이 하나라도 있으면 true
 */
public record RouteLegsResponse(List<Leg> legs, int totalMinutes, boolean estimated) {

    public static RouteLegsResponse from(RouteLegsResult result) {
        return new RouteLegsResponse(result.legs().stream()
                .map(leg -> new Leg(String.valueOf(leg.fromItemId()), String.valueOf(leg.toItemId()), leg.minutes(), leg.meters(),
                        leg.estimated(), leg.path().stream().map(p -> new Point(p.latitude(), p.longitude())).toList()))
                .toList(), result.totalMinutes(), result.estimated());
    }

    /**
     * @param fromItemId 출발 일정 항목 id (PlanDto.items[].id)
     * @param estimated  실제 도보 길찾기가 아니라 직선거리 어림값이면 true (2km 초과 · 길찾기 실패 등)
     * @param path       지도에 그릴 좌표. 어림값이면 출발 · 도착 두 점
     */
    public record Leg(String fromItemId, String toItemId, int minutes, int meters, boolean estimated, List<Point> path) {
    }

    /** 프론트 LatLng과 같은 모양 */
    public record Point(double lat, double lng) {
    }
}
