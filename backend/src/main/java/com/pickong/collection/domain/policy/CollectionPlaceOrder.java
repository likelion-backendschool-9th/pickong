package com.pickong.collection.domain.policy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 컬렉션 장소 순서 일괄 변경의 새 순서 (blueprint 3장 PUT /collections/{collectionId}/items/reorder).
 * <ol>
 *   <li>요청에 있는 장소를 요청 순서대로 앞에 둡니다.</li>
 *   <li>요청에 없는 장소는 그 뒤에 기존 순서 그대로 붙입니다. 상세 화면에 보이지 않는 장소(삭제된 장소 ·
 *       남이 직접 추가한 비공개 장소)는 요청에 들어올 수 없어서입니다.</li>
 *   <li>컬렉션에 없는 장소와 중복은 건너뜁니다.</li>
 * </ol>
 */
public final class CollectionPlaceOrder {

    /**
     * 컬렉션 구성 한 행.
     *
     * @param itemId  collection_places.id
     * @param placeId 장소 공개 id
     */
    public record Entry(long itemId, UUID placeId) {
    }

    private CollectionPlaceOrder() {
    }

    /**
     * @param current   지금 순서대로의 구성 행
     * @param requested 앞에 둘 장소 공개 id (요청 순서)
     * @return 새 순서대로의 구성 행 id. 개수는 current와 같습니다
     */
    public static List<Long> reorder(List<Entry> current, List<UUID> requested) {
        Map<UUID, Long> itemByPlace = new LinkedHashMap<>();
        for (Entry entry : current) {
            itemByPlace.put(entry.placeId(), entry.itemId());
        }
        Set<Long> ordered = new LinkedHashSet<>();
        for (UUID placeId : requested) {
            Long itemId = itemByPlace.get(placeId);
            if (itemId != null) {
                ordered.add(itemId);
            }
        }
        for (Entry entry : current) {
            ordered.add(entry.itemId());
        }
        return new ArrayList<>(ordered);
    }

    /** 지금 순서의 구성 행 id */
    public static List<Long> itemIds(List<Entry> current) {
        return current.stream().map(Entry::itemId).toList();
    }
}
