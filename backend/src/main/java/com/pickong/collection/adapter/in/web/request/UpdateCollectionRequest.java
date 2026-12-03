package com.pickong.collection.adapter.in.web.request;

import com.pickong.collection.application.dto.UpdateCollectionCommand;
import java.util.List;

/**
 * PUT /collections/{collectionId} 요청 본문. 여러 항목을 함께 바꾸므로 PUT이며, 보내지 않은(null) 항목은 그대로 둡니다.
 * {@code {"title":"성수 카페","description":"","visibility":"PUBLIC","pinColor":"GREEN","pinIcon":null,
 * "isListed":true,"price":null,"removePlaceIds":[]}}
 * <p>
 * description · pinIcon은 빈 문자열이면 지웁니다. removePlaceIds(장소 공개 id)는 컬렉션에서 빼고 저장 장소는 남깁니다.
 * price는 프론트 편집 화면이 함께 보내는 값이라 받되, 지원 전까지 null만 허용합니다.
 */
public record UpdateCollectionRequest(
        Boolean isListed,
        String title,
        String description,
        String visibility,
        String pinColor,
        String pinIcon,
        Integer price,
        List<String> removePlaceIds) {

    public UpdateCollectionCommand toCommand(long userId, String collectionId) {
        return new UpdateCollectionCommand(userId, collectionId, isListed, title, description, visibility, pinColor,
                pinIcon, price, removePlaceIds);
    }
}
