package com.pickong.place.adapter.in.web.response;

import com.pickong.place.application.dto.MyCustomPlace;

/**
 * 직접 등록한 장소 한 곳 ({@code GET /me/places}, #506). 프론트 {@code PlaceDto}와 같은 모양입니다.
 *
 * @param id            장소 공개 id
 * @param isCustom      직접 등록한 장소만 나오므로 늘 true
 * @param businessHours 내 장소에는 영업시간이 없어 늘 null
 */
public record MyCustomPlaceResponse(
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

    public static MyCustomPlaceResponse from(MyCustomPlace place) {
        return new MyCustomPlaceResponse(
                place.publicId().toString(),
                place.name(),
                place.address(),
                place.region(),
                place.latitude(),
                place.longitude(),
                place.category(),
                true,
                place.visibility(),
                place.description(),
                place.imageUrl(),
                null);
    }
}
