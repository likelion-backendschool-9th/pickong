package com.pickong.placeimport.domain.policy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 한 글에서 같은 장소가 여러 번 나오면 처음 나온 후보만 남기고 나머지는 "중복"으로 표시합니다(화면 목록에서 빠짐).
 * 같은 장소로 확인된 후보끼리, 확인되지 않은 후보는 이름(공백 · 부호 무시)이 같은 것끼리 같다고 봅니다.
 */
public final class CandidateDeduplicationPolicy {

    private CandidateDeduplicationPolicy() {
    }

    /**
     * @param tempId    후보 id
     * @param matchedId 확인된 장소 id. 없으면 null
     */
    public record Item(String tempId, String matchedId, String name) {
    }

    /** items와 같은 순서로, 중복이면 처음 나온 후보의 tempId · 아니면 null */
    public static List<String> duplicateOf(List<Item> items) {
        Map<String, String> firstByKey = new HashMap<>();
        List<String> result = new ArrayList<>(items.size());
        for (Item item : items) {
            String key = item.matchedId() != null ? "place:" + item.matchedId() : "name:" + TextKeys.key(item.name());
            String first = firstByKey.putIfAbsent(key, item.tempId());
            result.add(first);
        }
        return result;
    }
}
