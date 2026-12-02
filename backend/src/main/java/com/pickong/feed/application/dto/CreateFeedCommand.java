package com.pickong.feed.application.dto;

import com.pickong.common.domain.Visibility;
import java.util.List;
import java.util.UUID;
import lombok.Getter;

// 피드 생성 요청을 application 계층으로 전달하는 Command 객체
@Getter
public class CreateFeedCommand {
    private final Long userId;
    private final String content;
    private final Visibility visibility;
    // 본문 나누기 (#308): 켜면 사진 본문을 쓸 수 있고 게시물 본문은 선택
    private final boolean splitContent;
    // 사진 · 포스트잇 (보여 줄 순서, #308)
    private final List<FeedItemInput> items;

    public CreateFeedCommand(Long userId, String content, Visibility visibility, boolean splitContent,
                             List<FeedItemInput> items) {
        this.userId = userId;
        this.content = content;
        this.visibility = visibility;
        this.splitContent = splitContent;
        this.items = items == null ? List.of() : List.copyOf(items);
    }

    /** 사진만 있는 게시물 (본문 나누기 끔, 사진 본문 없음) */
    public CreateFeedCommand(Long userId, String content, Visibility visibility,
                             List<Long> mediaFileIds, List<UUID> photoPlaceIds) {
        this(userId, content, visibility, false, FeedItemInput.photos(mediaFileIds, photoPlaceIds));
    }

    public List<Long> getMediaFileIds() {
        return FeedItemInput.mediaFileIds(items);
    }
}
