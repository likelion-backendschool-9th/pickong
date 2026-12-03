package com.pickong.place.application.dto;

import java.util.UUID;

/**
 * 지도 장소 검색으로 찾은 장소 한 곳 ({@code MapPlaceSearchUseCase}).
 * 링크 가져오기 매칭({@code PlaceSearchItem})과는 규칙이 달라 따로 둡니다.
 *
 * @param sourceType 장소 출처 (SYSTEM · CUSTOM 등)
 * @param imageUrl   장소 기본 사진 주소. 없으면 null
 */
public record MapPlaceSearchItem(
        UUID publicId,
        String name,
        String address,
        String region,
        double latitude,
        double longitude,
        String category,
        String sourceType,
        String visibility,
        String description,
        String imageUrl) {
}
