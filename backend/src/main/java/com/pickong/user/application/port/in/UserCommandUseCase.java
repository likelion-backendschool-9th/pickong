package com.pickong.user.application.port.in;

import com.pickong.user.application.dto.MyProfile;
import com.pickong.user.application.dto.UpdateProfileCommand;

/** 회원 정보 변경 유스케이스. (blueprint 3장: PATCH /me → UserCommandUseCase.updateProfile) */
public interface UserCommandUseCase {

    /**
     * 내 프로필에서 보낸 항목만 바꾸고 바뀐 내 정보를 돌려줍니다.
     *
     * @throws com.pickong.common.error.BusinessException
     *         400 INVALID_USERNAME · INVALID_NAME · INVALID_BIO · INVALID_REGION,
     *         409 USERNAME_TAKEN(사용 중 · 예약어) · USERNAME_CHANGE_TOO_SOON(14일 이내 재변경)
     */
    MyProfile updateProfile(Long userId, UpdateProfileCommand command);

    /**
     * 프로필 사진을 바꾸거나(mediaId) 기본 이미지로 되돌리고(null) 바뀐 내 정보를 돌려줍니다 (#459).
     * 사진은 내가 올리고 업로드 확인까지 끝난 프로필 사진(PROFILE_IMAGE)이어야 합니다.
     *
     * @throws com.pickong.common.error.BusinessException media 확인 오류 — 404 MEDIA_NOT_FOUND(없거나 남의 사진),
     *         400 MEDIA_NOT_UPLOADED(확인 전) · MEDIA_PURPOSE_MISMATCH(다른 용도), 409 MEDIA_UPLOAD_FAILED
     */
    MyProfile changeProfileImage(Long userId, Long mediaId);
}
