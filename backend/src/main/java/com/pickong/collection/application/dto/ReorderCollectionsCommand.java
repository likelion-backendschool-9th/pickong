package com.pickong.collection.application.dto;

import java.util.List;

/**
 * 내 컬렉션 순서 일괄 변경 (PUT /collections/reorder, #584).
 *
 * @param collectionIds 앞에서부터 둘 컬렉션 공개 id. 보내지 않은 컬렉션은 기존 순서대로 뒤에 붙고,
 *                      내 것이 아닌 컬렉션 · 형식이 틀린 값 · 중복은 건너뜀
 */
public record ReorderCollectionsCommand(long userId, List<String> collectionIds) {
}
