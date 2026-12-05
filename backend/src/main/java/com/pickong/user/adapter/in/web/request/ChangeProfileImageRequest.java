package com.pickong.user.adapter.in.web.request;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import jakarta.validation.constraints.NotBlank;

/**
 * PUT /me/profile-image 요청 본문: {@code {"mediaId":"123"}} (#459).
 *
 * @param mediaId 새 프로필 사진: 내가 올리고 업로드 확인까지 끝난 프로필 사진(PROFILE_IMAGE) id (문자열, 프론트는 id를 문자열로 보냄)
 */
public record ChangeProfileImageRequest(@NotBlank(message = "사진을 골라 주세요.") String mediaId) {

    /** @throws BusinessException 400 INVALID_INPUT — 양의 정수가 아님 */
    public long mediaIdValue() {
        try {
            long id = Long.parseLong(mediaId.trim());
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // 아래에서 INVALID_INPUT
        }
        throw new BusinessException(CommonErrorCode.INVALID_INPUT);
    }
}
