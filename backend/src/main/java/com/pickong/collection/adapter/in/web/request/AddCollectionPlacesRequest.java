package com.pickong.collection.adapter.in.web.request;

import com.pickong.collection.application.dto.AddCollectionPlacesCommand;
import java.util.List;

/**
 * POST /collections/{collectionId}/items 요청 본문. {@code {"placeIds":["<장소 공개 id>", "..."]}}
 * <p>내 지도에 저장한 장소만 담을 수 있고, 보낸 순서대로 컬렉션 맨 뒤에 붙습니다.
 */
public record AddCollectionPlacesRequest(List<String> placeIds) {

    public AddCollectionPlacesCommand toCommand(long userId, String collectionId) {
        return new AddCollectionPlacesCommand(userId, collectionId, placeIds);
    }
}
