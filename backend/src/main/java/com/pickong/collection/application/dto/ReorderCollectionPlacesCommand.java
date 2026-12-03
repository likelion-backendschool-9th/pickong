package com.pickong.collection.application.dto;

import java.util.List;

/**
 * 컬렉션 장소 순서 일괄 변경 (PUT /collections/{collectionId}/items/reorder).
 *
 * @param collectionId 컬렉션 공개 id (문자열 그대로. 형식이 틀리면 404)
 * @param placeIds     앞에서부터 둘 장소 공개 id. 없는 장소는 기존 순서대로 뒤에 붙고, 컬렉션에 없는 장소 · 형식이 틀린 값은 건너뜀
 */
public record ReorderCollectionPlacesCommand(long userId, String collectionId, List<String> placeIds) {
}
