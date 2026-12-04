package com.pickong.collection.adapter.in.web.response;

import com.pickong.collection.application.dto.CollectionSearchItem;
import java.util.List;

/**
 * GET /search?type=collection 응답 (common 5.20). {@code items}는 프로필 컬렉션 탭과 같은 CollectionDto 모양입니다.
 *
 * @param type  늘 {@code "collection"}
 * @param items 찾은 컬렉션 (최대 50개)
 */
public record CollectionSearchResponse(String type, List<CollectionResponse> items) {

    public static CollectionSearchResponse from(List<CollectionSearchItem> found) {
        return new CollectionSearchResponse("collection", found.stream()
                .map(item -> CollectionResponse.of(item.collection(), item.owner(), item.mine()))
                .toList());
    }
}
