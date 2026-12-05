package com.pickong.place.adapter.in.web.response;

import com.pickong.place.application.dto.MapPlaceSearchItem;

/**
 * 지도 장소 검색 결과 한 곳 ({@code GET /places/search}, common 5.20). 프론트 {@code PlaceDto}와 같은 모양입니다.
 *
 * @param id            장소 공개 id
 * @param isCustom      회원이 직접 만든 장소({@code source_type = CUSTOM})인지
 * @param businessHours 검색 결과에는 영업시간을 싣지 않아 늘 null입니다. 필요하면 장소 상세에서 봅니다
 */
public record MapPlaceSearchResponse(
        String id,
        String name,
        String address,
        String region,
        double lat,
        double lng,
        String category,
        boolean isCustom,
        String visibility,
        String description,
        String imageUrl,
        Object businessHours) {

    public static MapPlaceSearchResponse from(MapPlaceSearchItem item) {
        return new MapPlaceSearchResponse(
                item.publicId().toString(),
                item.name(),
                item.address(),
                item.region(),
                item.latitude(),
                item.longitude(),
                item.category(),
                "CUSTOM".equals(item.sourceType()),
                item.visibility(),
                item.description(),
                item.imageUrl(),
                null);
    }
}
