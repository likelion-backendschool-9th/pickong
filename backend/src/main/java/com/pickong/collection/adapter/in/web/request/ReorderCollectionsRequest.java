package com.pickong.collection.adapter.in.web.request;

import com.pickong.collection.application.dto.ReorderCollectionsCommand;
import java.util.List;

/**
 * PUT /collections/reorder 요청 본문 (#584). {@code {"collectionIds":["<컬렉션 공개 id>", "..."]}}
 * <p>보낸 순서대로 앞에 두고, 보내지 않은 컬렉션은 기존 순서대로 뒤에 붙습니다.
 */
public record ReorderCollectionsRequest(List<String> collectionIds) {

    public ReorderCollectionsCommand toCommand(long userId) {
        return new ReorderCollectionsCommand(userId, collectionIds);
    }
}
