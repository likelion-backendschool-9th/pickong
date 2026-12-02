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
    /** 이 사진에 붙인 장소의 내부 id (places.id). 장소를 안 붙였으면 null (#214) */
    private Long placeId;
    /** 사진 본문 (#308). 본문 나누기를 켰을 때만 있고, 비었으면 null */
    private String caption;

    /** sortOrder는 사진 · 포스트잇을 합친 항목 순서 (#308) */
    static FeedPhoto create(Long mediaFileId, int sortOrder, Long placeId, String caption) {
        return FeedPhoto.builder()
                .mediaFileId(mediaFileId)
                .sortOrder(sortOrder)
                .placeId(placeId)
                .caption(caption)
                .build();
    }
}
