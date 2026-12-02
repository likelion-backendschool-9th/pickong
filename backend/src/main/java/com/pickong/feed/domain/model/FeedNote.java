package com.pickong.feed.domain.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 포스트잇 (#308): 사진 자리에 글 자체가 보이는 게시물 항목. Feed 애그리거트 안에서만 만들고 바꿈
 * 사진 본문(FeedPhoto.caption)과 다른 개념이고, 본문 나누기와 상관없이 쓸 수 있음
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class FeedNote {
    private Long id;
    /** 사진과 같은 항목 순서 번호 (0부터) */
    private int sortOrder;
    /** 붙인 장소 (places.id). 없으면 null */
    private Long placeId;
    private String content;

    static FeedNote create(int sortOrder, Long placeId, String content) {
        return FeedNote.builder().sortOrder(sortOrder).placeId(placeId).content(content).build();
    }
}
