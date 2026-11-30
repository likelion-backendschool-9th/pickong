package com.pickong.feed.adapter.in.web.request;

import com.pickong.feed.application.dto.UpdateFeedCommand;
import java.util.List;
import com.pickong.common.domain.Visibility;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;

@Getter
public class UpdateFeedRequest {
    @NotBlank(message = "내용은 필수입니다.")
    private String content;
    @NotNull(message = "공개 범위는 필수입니다.")
    private Visibility visibility;
    // 예전 형식(장소 없이 사진만). 프론트가 photos로 바꾸면 지움 (#214). 최대 10장, null 항목은 받지 않음
    @Size(max = 10, message = "사진은 10장까지 올릴 수 있어요.")
    private List<@NotNull(message = "사진 id가 비어 있어요.") Long> mediaFileIds;
    // 사진 + 사진별 장소 (#214). 이 필드를 보내면 mediaFileIds는 보내지 않음
    @Size(max = 10, message = "사진은 10장까지 올릴 수 있어요.")
    private List<@NotNull(message = "사진 정보가 비어 있어요.") @Valid FeedPhotoRequest> photos;

    // 사진과 예전 사진 목록을 함께 보내면 어느 쪽을 써야 할지 몰라 거절함
    @AssertTrue(message = "photos와 mediaFileIds는 함께 보낼 수 없어요.")
    private boolean isSinglePhotoInput() {
        return photos == null || mediaFileIds == null;
    }

    public UpdateFeedCommand toCommand() {
        FeedPhotoInputs inputs = FeedPhotoInputs.from(photos, mediaFileIds);
        return new UpdateFeedCommand(content, visibility, inputs.mediaFileIds(), inputs.placeIds());
    }
}