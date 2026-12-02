package com.pickong.collection.application.dto;

/**
 * 컬렉션 만들기 (POST /collections).
 *
 * @param visibility PUBLIC · FOLLOWERS · PRIVATE. null이면 PRIVATE
 * @param pinColor   LIME · GREEN · BROWN. null이면 GREEN
 * @param price      유료 가격. 지금은 null만 받습니다 (그 밖은 400 PAID_COLLECTION_NOT_SUPPORTED)
 */
public record CreateCollectionCommand(
        long userId,
        String title,
        String description,
        String visibility,
        String pinColor,
        Integer price) {
}
