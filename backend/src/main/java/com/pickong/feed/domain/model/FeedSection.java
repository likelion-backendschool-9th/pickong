package com.pickong.feed.domain.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 게시물의 장소 카드 하나 (#308). Feed 애그리거트 안에서만 만들고 바꿈
 * 카드 = 장소(없을 수 있음) + 사진 0~N장(FeedPhoto.sectionOrder로 연결) + 카드 본문(본문 나누기를 켰을 때만)
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class FeedSection {

    private Long id;
    /** 카드 순서 (0부터) */
    private int sortOrder;
    /** 카드의 장소 내부 id (places.id). 장소를 안 붙였으면 null */
    private Long placeId;
    /** 카드 본문. 본문 나누기를 껐으면 null (게시물 본문은 Feed.content) */
    private String content;

    static FeedSection create(int sortOrder, Long placeId, String content) {
        return FeedSection.builder().sortOrder(sortOrder).placeId(placeId).content(content).build();
    }
}
