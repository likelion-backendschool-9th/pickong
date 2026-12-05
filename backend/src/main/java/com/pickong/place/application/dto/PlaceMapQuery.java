package com.pickong.place.application.dto;

/**
 * 지도 범위 조회 조건. 경도 west~east, 위도 south~north.
 *
 * @param category 장소 카테고리. null이면 전체
 * @param system   출처가 SYSTEM인 장소만(true) · SYSTEM이 아닌 장소만(false). null이면 전체
 */
public record PlaceMapQuery(double west, double south, double east, double north, String category, Boolean system) {

    public PlaceMapQuery {
        category = category == null || category.isBlank() ? null : category.trim();
    }

    /** 출처를 거르지 않는 조건 */
    public PlaceMapQuery(double west, double south, double east, double north, String category) {
        this(west, south, east, north, category, null);
    }
}
