package com.pickong.feed.domain.model;

import java.util.List;

/**
 * 게시물을 만들거나 고칠 때 받는 장소 카드 하나 (#308)
 *
 * @param placeId      카드의 장소 내부 id. 없으면 null
 * @param content      카드 본문. 본문 나누기를 껐으면 null
 * @param mediaFileIds 카드의 사진 (올린 순서). 없으면 빈 목록
 */
public record FeedSectionDraft(Long placeId, String content, List<Long> mediaFileIds) {

    public FeedSectionDraft {
        mediaFileIds = mediaFileIds == null ? List.of() : List.copyOf(mediaFileIds);
    }

}
