package com.pickong.collection.application.dto;

import java.util.UUID;

/**
 * 컬렉션에 담을 저장 장소 한 곳. collection_places 한 행의 재료입니다.
 *
 * @param placePublicId 장소 공개 id (요청 값과 맞춰 보는 용도)
 * @param savedPlaceId  소유자의 저장 장소 id (saved_places.id)
 * @param placeId       장소 내부 id (collection_places.place_id, 표지 · 장소 표시 조회용)
 */
public record CollectionPlaceSource(UUID placePublicId, long savedPlaceId, long placeId) {
}
