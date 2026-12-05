package com.pickong.collection.application.dto;

import com.pickong.common.domain.Visibility;
import java.util.UUID;

/**
 * 컬렉션 상세의 장소 한 곳 (프론트 PlaceDto + savedByMe 모양의 재료).
 *
 * @param publicId  장소 공개 id
 * @param category  장소 카테고리 (places.category)
 * @param custom    회원이 직접 추가한 장소인지 (places.source_type = CUSTOM)
 * @param savedByMe 보는 사람이 이 장소를 내 지도에 저장했는지. 비로그인이면 false
 */
public record CollectionPlaceItem(
        UUID publicId,
        String name,
        String address,
        String region,
        double lat,
        double lng,
        String category,
        boolean custom,
        Visibility visibility,
        String description,
        String imageUrl,
        boolean savedByMe) {
}
