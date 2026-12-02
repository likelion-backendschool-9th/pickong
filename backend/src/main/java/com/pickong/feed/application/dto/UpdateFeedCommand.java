package com.pickong.feed.application.dto;

import com.pickong.common.domain.Visibility;
import java.util.List;
import java.util.UUID;
import lombok.Getter;

@Getter
public class UpdateFeedCommand {
    private final String content;
    private final Visibility visibility;
    // 본문 나누기 (#308)
    private final boolean splitContent;
    // 사진 · 포스트잇 (보여 줄 순서). 수정은 항목을 통째로 다시 보냄 (#308)
    private final List<FeedItemInput> items;

    public UpdateFeedCommand(String content, Visibility visibility, boolean splitContent, List<FeedItemInput> items) {
        this.content = content;
        this.visibility = visibility;
        this.splitContent = splitContent;
        this.items = items == null ? List.of() : List.copyOf(items);
    }

    /** 사진만 있는 게시물 (본문 나누기 끔, 사진 본문 없음) */
    public UpdateFeedCommand(String content, Visibility visibility, List<Long> mediaFileIds, List<UUID> photoPlaceIds) {
        this(content, visibility, false, FeedItemInput.photos(mediaFileIds, photoPlaceIds));
    }

    public List<Long> getMediaFileIds() {
        return FeedItemInput.mediaFileIds(items);
    }
}
