package com.pickong.feed.adapter.in.web.request;

import com.pickong.common.domain.Visibility;
import java.util.List;
import com.pickong.feed.application.dto.CreateFeedCommand;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;

@Getter
public class CreateFeedRequest {
    // 게시물 본문. 본문 나누기를 끄면 필수, 켜면 보내지 않음(카드 본문을 이어 붙여 저장, #308)
    private String content;
    @NotNull(message = "공개 범위는 필수입니다.")
    private Visibility visibility;
    // 예전 형식(장소 없이 사진만). 프론트가 photos로 바꾸면 지움 (#214). 최대 10장, null 항목은 받지 않음
    @Size(max = 10, message = "사진은 10장까지 올릴 수 있어요.")
    private List<@NotNull(message = "사진 id가 비어 있어요.") Long> mediaFileIds;
    // 사진 + 사진별 장소 (#214). 이 필드를 보내면 mediaFileIds는 보내지 않음
    @Size(max = 10, message = "사진은 10장까지 올릴 수 있어요.")
    private List<@NotNull(message = "사진 정보가 비어 있어요.") @Valid FeedPhotoRequest> photos;

    // 본문 나누기 (#308). 보내지 않으면 끔
    private Boolean splitContent;
    // 장소 카드 1~10개 (#308). 카드마다 장소 · 사진 · (본문 나누기를 켰으면) 본문. 보내면 photos · mediaFileIds는 보내지 않음
    @Size(min = 1, max = 10, message = "장소 카드는 1개 이상 10개까지 만들 수 있어요.")
    private List<@NotNull(message = "카드가 비어 있어요.") @Valid FeedSectionRequest> sections;

    // 사진 입력은 한 가지만: 카드(sections) · 사진+장소(photos) · 예전 사진 목록(mediaFileIds) 중 둘 이상이면 어느 쪽을 써야 할지 몰라 거절함
    @AssertTrue(message = "sections · photos · mediaFileIds는 함께 보낼 수 없어요.")
    private boolean isSinglePhotoInput() {
        return java.util.stream.Stream.of(sections, photos, mediaFileIds).filter(java.util.Objects::nonNull).count() <= 1;
    }

    // 본문 나누기를 끄면 게시물 본문이 필요함 (켜면 카드 본문이 필수인지는 도메인 Feed가 확인)
    @AssertTrue(message = "내용은 필수입니다.")
    private boolean isContentPresent() {
        return isSplit() || (content != null && !content.isBlank());
    }

    // 본문 나누기를 켜면 게시물 본문은 카드 본문을 이어 붙여 만들어서 따로 받지 않음. 보내면 말없이 버리지 않고 거절함 (#314 리뷰)
    @AssertTrue(message = "본문 나누기를 켜면 content는 보내지 않아요. 카드마다 본문을 써 주세요.")
    private boolean isContentAbsentWhenSplit() {
        return !isSplit() || content == null;
    }

    private boolean isSplit() {
        return Boolean.TRUE.equals(splitContent);
    }

    // userId는 요청 본문에서 받지 않고 SecurityContext의 인증된 사용자로 채움
    // 카드(sections)를 보내면 그대로, 예전 사진 입력이면 앞 사진과 장소가 다를 때 새 카드로 나눔 (#308)
    public CreateFeedCommand toCommand(Long userId) {
        if (sections != null) {
            return new CreateFeedCommand(userId, content, visibility, isSplit(), FeedSectionInputs.from(sections));
        }
        FeedPhotoInputs inputs = FeedPhotoInputs.from(photos, mediaFileIds);
        return new CreateFeedCommand(userId, content, visibility, inputs.mediaFileIds(), inputs.placeIds());
    }
}
