package com.pickong.conversation.adapter.in.web.request;

import jakarta.validation.constraints.NotBlank;

/**
 * PUT /conversations/{id}/image 요청 본문: {@code {"mediaId":"123"}}.
 *
 * @param mediaId 새 대표 사진: 내가 올리고 업로드 확인까지 끝난 그룹 사진(GROUP_IMAGE) id (문자열)
 */
public record ChangeGroupImageRequest(@NotBlank(message = "사진을 골라 주세요.") String mediaId) {

    /** @throws com.pickong.common.error.BusinessException 400 INVALID_INPUT — 양의 정수가 아님 */
    public long mediaIdValue() {
        return RequestIds.positiveLong(mediaId);
    }
}
