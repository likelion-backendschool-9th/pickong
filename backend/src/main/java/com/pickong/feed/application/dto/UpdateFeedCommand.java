package com.pickong.feed.application.dto;

import java.util.List;
import java.util.UUID;
import lombok.Getter;
import com.pickong.common.domain.Visibility;

@Getter
public class UpdateFeedCommand {
    private final String content;
    private final Visibility visibility;
    // 사진마다 붙인 장소 공개 id. mediaFileIds와 같은 순서, 장소 없는 사진은 null (#214)
    private final List<UUID> photoPlaceIds;
    private final List<Long> mediaFileIds;

    public UpdateFeedCommand(String content, Visibility visibility, List<Long> mediaFileIds, List<UUID> photoPlaceIds) {
        this.content = content;
        this.visibility = visibility;
        this.mediaFileIds = mediaFileIds;
        this.photoPlaceIds = photoPlaceIds;
    }

}