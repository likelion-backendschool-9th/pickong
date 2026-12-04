package com.pickong.route.domain.vo;

import com.pickong.common.domain.GeoPoint;
import com.pickong.route.domain.policy.StraightLineEstimator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 두 장소 사이 한 구간: 이동 시간(분) · 거리(m) · 지도에 그릴 경로 좌표.
 *
 * @param estimated 실제 길찾기가 아니라 직선거리 어림값이면 true
 * @param path      출발에서 도착까지 좌표. 어림값이면 두 점(직선)
 */
public record TravelLeg(int minutes, int meters, boolean estimated, List<GeoPoint> path) {

    public TravelLeg {
        if (minutes < 0 || meters < 0) {
            throw new IllegalArgumentException("이동 시간 · 거리는 음수일 수 없습니다");
        }
        path = List.copyOf(path);
    }

    /** 직선거리 어림 구간 (2km를 넘거나, 길찾기를 못 했을 때) */
    public static TravelLeg estimate(GeoPoint from, GeoPoint to) {
        return new TravelLeg(StraightLineEstimator.minutes(from, to), StraightLineEstimator.routeMeters(from, to), true,
                List.of(from, to));
    }

    /** 걷는 시간 · 거리는 오가는 방향이 같다고 보고, 경로만 뒤집습니다 */
    public TravelLeg reversed() {
        List<GeoPoint> back = new ArrayList<>(path);
        Collections.reverse(back);
        return new TravelLeg(minutes, meters, estimated, back);
    }
}
