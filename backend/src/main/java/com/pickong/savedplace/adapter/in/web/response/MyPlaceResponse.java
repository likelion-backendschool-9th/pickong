package com.pickong.savedplace.adapter.in.web.response;

import com.pickong.savedplace.application.dto.SavedPlaceResult;

/**
 * POST /places 응답 (#312): 프론트 PlaceDto와 같은 필드 + 내 지도에 저장된 저장 장소 id.
 *
 * @param savedPlaceId 저장 장소 id. 만든 뒤 사진을 붙일 때(POST /saved-places/{id}/photos) 씁니다
 */
public record MyPlaceResponse(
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
        Object businessHours,
        String savedPlaceId) {

    public static MyPlaceResponse from(SavedPlaceResult saved) {
        SavedPlaceResponse.PlaceResponse place = SavedPlaceResponse.from(saved).place();
        return new MyPlaceResponse(place.id(), place.name(), place.address(), place.region(), place.lat(), place.lng(),
                place.category(), place.isCustom(), place.visibility(), place.description(), place.imageUrl(),
                place.businessHours(), String.valueOf(saved.id()));
    }
}
