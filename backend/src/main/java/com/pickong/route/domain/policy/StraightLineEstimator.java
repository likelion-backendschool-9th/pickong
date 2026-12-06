package com.pickong.route.domain.policy;

import com.pickong.common.domain.GeoPoint;

/**
 * 직선거리로 어림한 이동 시간(분). 외부 길찾기를 붙이기 전까지 이 값만 씁니다(#395).
 * <p>
 * 프론트 일정 화면의 "이동 약 N분"({@code frontend/src/shared/lib/geo.ts}의 {@code estimateTravelMinutes})과 같은 식이라,
 * 동선 추천의 이동 시간 합이 화면에 보이는 구간 값의 합과 맞습니다. 식을 바꾸면 두 곳을 함께 고칩니다.
 * <ul>
 *   <li>길이 돌아가는 만큼 직선거리에 1.3을 곱합니다.</li>
 *   <li>2km까지는 걷는다고 보고 분당 75m(최소 3분), 그보다 멀면 대중교통으로 보고 12분(기다림 · 갈아탐) + 분당 333m입니다.</li>
 * </ul>
 */
public final class StraightLineEstimator {

    private static final double EARTH_RADIUS_METERS = 6_371_000;
    private static final double DETOUR = 1.3;
    private static final double WALK_LIMIT_METERS = 2_000;
    private static final double WALK_METERS_PER_MINUTE = 75;
    private static final int MIN_WALK_MINUTES = 3;
    private static final double TRANSIT_BASE_MINUTES = 12;
    private static final double TRANSIT_METERS_PER_MINUTE = 333;

    private StraightLineEstimator() {
    }

    /** 두 좌표 사이 이동 시간 어림값(분) */
    public static int minutes(GeoPoint from, GeoPoint to) {
        double meters = distanceMeters(from, to) * DETOUR;
        if (meters <= WALK_LIMIT_METERS) {
            return (int) Math.max(MIN_WALK_MINUTES, Math.round(meters / WALK_METERS_PER_MINUTE));
        }
        return (int) Math.round(TRANSIT_BASE_MINUTES + meters / TRANSIT_METERS_PER_MINUTE);
    }

    /** 길이 돌아가는 만큼 곱한 거리(m). 걷기 · 대중교통을 가르는 기준이자 어림 구간의 거리입니다 */
    public static int routeMeters(GeoPoint from, GeoPoint to) {
        return (int) Math.round(distanceMeters(from, to) * DETOUR);
    }

    /** 걸어갈 만한 거리(2km 이하)인지. 넘으면 대중교통으로 보고 어림값을 씁니다 */
    public static boolean walkable(GeoPoint from, GeoPoint to) {
        return distanceMeters(from, to) * DETOUR <= WALK_LIMIT_METERS;
    }

    /** 두 좌표 사이 직선거리(m, 하버사인) */
    static double distanceMeters(GeoPoint a, GeoPoint b) {
        double dLat = Math.toRadians(b.latitude() - a.latitude());
        double dLng = Math.toRadians(b.longitude() - a.longitude());
        double h = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(a.latitude())) * Math.cos(Math.toRadians(b.latitude())) * Math.pow(Math.sin(dLng / 2), 2);
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.sqrt(h));
    }
}
