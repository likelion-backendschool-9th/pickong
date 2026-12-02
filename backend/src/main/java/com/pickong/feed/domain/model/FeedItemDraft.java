package com.pickong.feed.domain.model;

/**
 * 게시물에 넣을 항목 하나 (#308). 게시물은 사진 · 포스트잇을 이 순서대로 나열함
 * 장소는 항목마다 붙이는 속성이고, 장소가 같아도 항목을 묶지 않음
 *
 * @param type        사진 또는 포스트잇
 * @param mediaFileId 사진 id. 포스트잇은 null
 * @param placeId     붙인 장소의 내부 id (places.id). 없으면 null
 * @param text        사진이면 사진 본문(본문 나누기를 켰을 때만, 비어도 됨), 포스트잇이면 포스트잇 내용(필수)
 */
public record FeedItemDraft(FeedItemType type, Long mediaFileId, Long placeId, String text) {

    public static FeedItemDraft photo(Long mediaFileId, Long placeId, String caption) {
        return new FeedItemDraft(FeedItemType.PHOTO, mediaFileId, placeId, caption);
    }

    public static FeedItemDraft note(Long placeId, String content) {
        return new FeedItemDraft(FeedItemType.NOTE, null, placeId, content);
    }
}
