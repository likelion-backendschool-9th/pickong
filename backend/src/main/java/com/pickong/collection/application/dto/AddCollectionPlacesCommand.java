package com.pickong.collection.application.dto;

import java.util.List;

/**
 * 컬렉션에 장소 담기 (POST /collections/{collectionId}/items).
 *
 * @param collectionId 컬렉션 공개 id (문자열 그대로. 형식이 틀리면 404)
 * @param placeIds     담을 장소 공개 id. 소유자가 내 지도에 저장한 장소여야 하고, 보낸 순서대로 맨 뒤에 붙습니다
 */
public record AddCollectionPlacesCommand(long userId, String collectionId, List<String> placeIds) {
}
