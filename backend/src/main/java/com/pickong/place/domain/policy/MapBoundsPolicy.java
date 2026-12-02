package com.pickong.place.domain.policy;

import com.pickong.common.domain.BoundingBox;

/**
 * 지도 장소 조회 한 번에 허용하는 범위 크기.
 * 프론트(entities/place/boundsQuery.ts)는 한 변이 15km를 넘으면 요청하지 않고,
 * 보낼 때는 범위를 바깥쪽으로 약 100m씩 넓히므로 서버는 여유를 두고 16km까지 받습니다.
 */
public final class MapBoundsPolicy {

    /** 가로 · 세로 한 변의 최대 길이(m). 공용 {@link BoundingBox}와 같은 값입니다 */
    static final double MAX_SPAN_METERS = BoundingBox.MAX_SPAN_METERS;

    private MapBoundsPolicy() {
    }

    /** 가로(중앙 위도 기준) 또는 세로 길이가 최대 길이를 넘으면 true. 계산은 공용 {@link BoundingBox}(#300, feed와 같은 규칙) */
    public static boolean isTooLarge(double west, double south, double east, double north) {
        double midLatitude = (south + north) / 2;
        return distanceMeters(midLatitude, west, midLatitude, east) > MAX_SPAN_METERS
                || distanceMeters(south, west, north, west) > MAX_SPAN_METERS;
    }

    /** 두 좌표 사이 거리(m) ({@link BoundingBox#distanceMeters}) */
    static double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        return BoundingBox.distanceMeters(lat1, lng1, lat2, lng2);
    }
}
