package com.pickong.feed.application.dto;

import com.pickong.common.domain.Visibility;
import java.util.List;
import java.util.UUID;
import lombok.Getter;

// 피드 생성 요청을 application 계층으로 전달하는 Command 객체
@Getter
public class CreateFeedCommand {

    private final Long userId;
    // 본문 나누기를 껐을 때의 게시물 본문 (켰으면 카드 본문을 이어 붙여 씀, #308)
    private final String content;
    private final Visibility visibility;
    // 본문 나누기 (#308)
    private final boolean splitContent;
    // 장소 카드 1~10개 (#308)
    private final List<FeedSectionCommand> sections;

    public CreateFeedCommand(Long userId, String content, Visibility visibility,
                             boolean splitContent, List<FeedSectionCommand> sections) {
        this.userId = userId;
        this.content = content;
        this.visibility = visibility;
        this.splitContent = splitContent;
        this.sections = sections == null ? List.of() : List.copyOf(sections);
    }

    /**
     * 예전 입력(사진 + 사진별 장소, #214). 앞 사진과 장소가 다르면 새 카드로 나눔 (FeedSectionCommand.fromPhotos)
     * photoPlaceIds: mediaFileIds와 같은 순서, 장소 없는 사진은 null
     */
    public CreateFeedCommand(Long userId, String content, Visibility visibility,
                             List<Long> mediaFileIds, List<UUID> photoPlaceIds) {
        this(userId, content, visibility, false, FeedSectionCommand.fromPhotos(mediaFileIds, photoPlaceIds));
    }

    /** 모든 카드의 사진 (올린 순서) */
    public List<Long> getMediaFileIds() {
        return FeedSectionCommand.allMediaFileIds(sections);
    }
}
