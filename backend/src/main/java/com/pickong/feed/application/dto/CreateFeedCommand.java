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
    private final List<Long> mediaFileIds;
    // 사진마다 붙인 장소 공개 id. mediaFileIds와 같은 순서, 장소 없는 사진은 null (#214)
    private final List<UUID> photoPlaceIds;

    public CreateFeedCommand(Long userId, String content, Visibility visibility,
                             List<Long> mediaFileIds, List<UUID> photoPlaceIds) {
        this.userId = userId;
        this.content = content;
        this.visibility = visibility;
        this.mediaFileIds = mediaFileIds;
        this.photoPlaceIds = photoPlaceIds;
    }
}
