package com.pickong.feed.adapter.in.web.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 게시물의 장소 카드 하나 (#308)
 *
 * @param placeId      장소 공개 id(UUID). 장소를 안 붙이면 null
 * @param content      카드 본문. 본문 나누기를 켰을 때만 (끄면 보내지 않음)
 * @param mediaFileIds 업로드 확인을 마친 사진 id (올린 순서). 사진 없는 카드면 빈 목록 또는 생략
 */
public record FeedSectionRequest(
        @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
                message = "장소 id 형식이 올바르지 않아요.")
        String placeId,
        String content,
        @Size(max = 10, message = "사진은 10장까지 올릴 수 있어요.")
        List<@NotNull(message = "사진 id가 비어 있어요.") @Positive(message = "사진 id가 올바르지 않아요.") Long> mediaFileIds) {
}
