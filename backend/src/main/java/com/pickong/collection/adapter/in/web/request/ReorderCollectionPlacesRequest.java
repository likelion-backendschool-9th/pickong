package com.pickong.collection.adapter.in.web.request;

import com.pickong.collection.application.dto.ReorderCollectionPlacesCommand;
import java.util.List;

/**
 * PUT /collections/{collectionId}/items/reorder 요청 본문. {@code {"placeIds":["<장소 공개 id>", "..."]}}
 * <p>보낸 순서대로 앞에 두고, 보내지 않은 장소는 기존 순서대로 뒤에 붙습니다.
 */
public record ReorderCollectionPlacesRequest(List<String> placeIds) {

    public ReorderCollectionPlacesCommand toCommand(long userId, String collectionId) {
        return new ReorderCollectionPlacesCommand(userId, collectionId, placeIds);
    }
}
