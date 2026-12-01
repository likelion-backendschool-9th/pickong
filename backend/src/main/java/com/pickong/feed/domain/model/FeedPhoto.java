package com.pickong.feed.domain.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 게시물에 첨부된 사진. Feed 애그리거트 안에서만 만들고 바꿉니다.
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class FeedPhoto {
    private Long id;
    private Long mediaFileId;
    private int sortOrder;
    /** 이 사진에 붙인 장소의 내부 id (places.id). 사진이 속한 카드의 장소를 그대로 씀, 없으면 null (#214, #308) */
    private Long placeId;
    /** 사진이 속한 장소 카드의 순서 (FeedSection.sortOrder, #308) */
    private int sectionOrder;

    static FeedPhoto create(Long mediaFileId, int sortOrder, Long placeId, int sectionOrder) {
        return FeedPhoto.builder()
                .mediaFileId(mediaFileId)
                .sortOrder(sortOrder)
                .placeId(placeId)
                .sectionOrder(sectionOrder)
                .build();
    }
}
