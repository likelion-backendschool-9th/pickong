package com.pickong.placeimport.application.dto;

import com.pickong.common.domain.GeoPoint;
import java.util.Objects;

/**
 * 주소 → 좌표 결과.
 *
 * @param point       WGS84 위도 · 경도. FOUND일 때만
 * @param roadAddress 찾은 건물의 도로명주소. FOUND일 때만
 */
public record GeocodeResult(Status status, GeoPoint point, String roadAddress) {

    public enum Status {
        /** 한 건물로 정해짐 */
        FOUND,
        /** 주소에 맞는 건물이 여러 곳이라 고르지 않음 */
        AMBIGUOUS,
        /** 주소를 찾지 못함 (검색할 번호가 없는 주소 포함) */
        NOT_FOUND,
        /** 키가 없거나 호출 · 변환에 실패함 */
        UNAVAILABLE
    }

    public GeocodeResult {
        Objects.requireNonNull(status);
        if ((status == Status.FOUND) != (point != null)) {
            throw new IllegalArgumentException("좌표는 FOUND일 때만 있습니다.");
        }
    }

    public static GeocodeResult found(GeoPoint point, String roadAddress) {
        return new GeocodeResult(Status.FOUND, point, roadAddress);
    }

    public static GeocodeResult of(Status status) {
        return new GeocodeResult(status, null, null);
    }
}
