package com.pickong.plan.application.dto;

import com.pickong.common.domain.GeoPoint;
import java.util.List;

/**
 * 일정의 두 장소 사이 한 구간.
 *
 * @param fromItemId 출발 일정 항목 id
 * @param toItemId   도착 일정 항목 id
 * @param estimated  실제 도보 길찾기가 아니라 직선거리 어림값이면 true
 * @param path       지도에 그릴 좌표. 어림값이면 출발 · 도착 두 점
 */
public record RouteLegResult(long fromItemId, long toItemId, int minutes, int meters, boolean estimated, List<GeoPoint> path) {

    public RouteLegResult {
        path = List.copyOf(path);
    }
}
