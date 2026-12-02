package com.pickong.collection.application.dto;

import java.util.List;

/**
 * 컬렉션 수정 (PUT /collections/{collectionId}). 여러 항목을 함께 바꾸므로 PUT이고, null인 항목은 그대로 둡니다.
 *
 * @param collectionId   컬렉션 공개 id (문자열 그대로. 형식이 틀리면 404)
 * @param listed         탐색 노출 여부
 * @param description    빈 문자열이면 설명을 지움
 * @param visibility     PUBLIC · FOLLOWERS · PRIVATE
 * @param pinColor       LIME · GREEN · BROWN
 * @param pinIcon        빈 문자열이면 아이콘을 지움
 * @param price          유료 가격. 지금은 null만 받습니다 (그 밖은 400 PAID_COLLECTION_NOT_SUPPORTED)
 * @param removePlaceIds 컬렉션에서 뺄 장소. #288 전까지 빈 목록만 받습니다 (그 밖은 400 PLACE_REMOVAL_NOT_SUPPORTED)
 */
public record UpdateCollectionCommand(
        long userId,
        String collectionId,
        Boolean listed,
        String title,
        String description,
        String visibility,
        String pinColor,
        String pinIcon,
        Integer price,
        List<String> removePlaceIds) {
}
