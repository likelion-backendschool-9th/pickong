package com.pickong.route.application.dto;

import com.pickong.common.domain.GeoPoint;
import java.util.List;

/**
 * 두 장소 사이 한 구간.
 *
 * @param minutes   이동 시간(분)
 * @param meters    거리(m)
 * @param estimated 실제 도보 길찾기가 아니라 직선거리 어림값이면 true (2km 초과 · 길찾기 실패 · 호출 상한 초과)
 * @param path      지도에 그릴 좌표. 어림값이면 출발 · 도착 두 점
 */
public record TravelLegResult(int minutes, int meters, boolean estimated, List<GeoPoint> path) {

    public TravelLegResult {
        path = List.copyOf(path);
    }
}
