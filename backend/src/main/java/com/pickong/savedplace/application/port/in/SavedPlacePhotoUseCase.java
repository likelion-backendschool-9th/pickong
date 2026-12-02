package com.pickong.savedplace.application.port.in;

import com.pickong.savedplace.application.dto.SavedPlacePhotoResult;

/** 저장 장소 개인 사진 (#292). SYSTEM 장소를 포함해 내가 저장한 장소라면 기본 사진이 있어도 내 사진을 둘 수 있습니다. */
public interface SavedPlacePhotoUseCase {

    /**
     * 업로드 확인이 끝난 저장 장소용(SAVED_PLACE) 사진을 내 저장 장소에 붙입니다.
     * 사진 업로드는 media 모듈 흐름(POST /media/presigned → 저장소 PUT → POST /media/{id}/confirm)을 먼저 거칩니다.
     *
     * @return 붙인 사진 (서명된 주소 포함)
     * @throws com.pickong.common.error.BusinessException 404 SAVED_PLACE_NOT_FOUND (없거나 남의 저장 장소),
     *         404 MEDIA_NOT_FOUND · 400 MEDIA_NOT_UPLOADED · 400 MEDIA_PURPOSE_MISMATCH · 409 MEDIA_UPLOAD_FAILED (media 확인),
     *         409 SAVED_PLACE_PHOTO_LIMIT (이미 최대 장수), 409 PHOTO_ALREADY_ATTACHED (이미 다른 곳에 붙은 사진)
     */
    SavedPlacePhotoResult addPhoto(long userId, long savedPlaceId, long mediaId);

    /**
     * 내 저장 장소의 사진을 지웁니다 (#293). 연결과 함께 사진 기록 · 저장소 파일까지 지웁니다(파일은 커밋 뒤).
     * 사진을 바꾸려면 지운 뒤 다시 {@link #addPhoto}합니다 (지금은 장소당 1장).
     *
     * @throws com.pickong.common.error.BusinessException 404 SAVED_PLACE_NOT_FOUND (없거나 남의 저장 장소),
     *         404 SAVED_PLACE_PHOTO_NOT_FOUND (없거나 이 저장 장소의 사진이 아님)
     */
    void removePhoto(long userId, long savedPlaceId, long photoId);
}
