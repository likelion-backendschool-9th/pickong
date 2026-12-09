package com.pickong.collection.domain.policy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 내 컬렉션 순서 일괄 변경의 새 순서 (PUT /collections/reorder, #584). 장소 순서({@link CollectionPlaceOrder})와 같은 규칙입니다.
 * <ol>
 *   <li>요청에 있는 컬렉션을 요청 순서대로 앞에 둡니다.</li>
 *   <li>요청에 없는 컬렉션은 그 뒤에 기존 순서 그대로 붙입니다. 관리자 숨김 컬렉션은 목록에 보이지 않아 보통 요청에 없으므로 뒤로 갑니다.
 *       id를 직접 보내면 다른 내 컬렉션처럼 그 자리로 옮깁니다(본인 목록 순서만 바뀌고 숨김 동안은 어디에도 보이지 않음).</li>
 *   <li>내 컬렉션이 아닌 것과 중복은 건너뜁니다.</li>
 * </ol>
 */
public final class CollectionOrder {

    /**
     * 내 컬렉션 한 행.
     *
     * @param id       collections.id
     * @param publicId 컬렉션 공개 id
     */
    public record Entry(long id, UUID publicId) {
    }

    private CollectionOrder() {
    }

    /**
     * @param current   지금 순서대로의 내 컬렉션
     * @param requested 앞에 둘 컬렉션 공개 id (요청 순서)
     * @return 새 순서대로의 컬렉션 id. 개수는 current와 같습니다
     */
    public static List<Long> reorder(List<Entry> current, List<UUID> requested) {
        Map<UUID, Long> idByPublicId = new LinkedHashMap<>();
        for (Entry entry : current) {
            idByPublicId.put(entry.publicId(), entry.id());
        }
        Set<Long> ordered = new LinkedHashSet<>();
        for (UUID publicId : requested) {
            Long id = idByPublicId.get(publicId);
            if (id != null) {
                ordered.add(id);
            }
        }
        for (Entry entry : current) {
            ordered.add(entry.id());
        }
        return new ArrayList<>(ordered);
    }

    /** 지금 순서의 컬렉션 id */
    public static List<Long> ids(List<Entry> current) {
        return current.stream().map(Entry::id).toList();
    }
}
