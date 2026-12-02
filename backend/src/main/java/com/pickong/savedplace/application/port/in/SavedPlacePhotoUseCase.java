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
     * 사진을 바꾸려면 {@link #replacePhoto}를 씁니다 (지운 뒤 등록하면 등록이 실패할 때 기존 사진이 사라짐).
     *
     * @throws com.pickong.common.error.BusinessException 404 SAVED_PLACE_NOT_FOUND (없거나 남의 저장 장소),
     *         404 SAVED_PLACE_PHOTO_NOT_FOUND (없거나 이 저장 장소의 사진이 아님)
     */
    void removePhoto(long userId, long savedPlaceId, long photoId);

    /**
     * 내 저장 장소의 사진을 새 사진으로 바꿉니다. 한 트랜잭션에서 연결을 새 사진으로 바꾸고 기존 사진 기록을 지우므로,
     * 중간에 실패하면 모두 되돌아가 기존 사진이 그대로 남습니다. 기존 저장소 파일은 커밋 뒤에 지웁니다.
     * 사진 id(연결 id)와 순서는 그대로이고 주소 · 등록 시각만 바뀝니다.
     *
     * @return 바꾼 사진 (서명된 주소 포함)
     * @throws com.pickong.common.error.BusinessException 404 SAVED_PLACE_NOT_FOUND (없거나 남의 저장 장소),
     *         404 SAVED_PLACE_PHOTO_NOT_FOUND (없거나 이 저장 장소의 사진이 아님),
     *         404 MEDIA_NOT_FOUND · 400 MEDIA_NOT_UPLOADED · 400 MEDIA_PURPOSE_MISMATCH · 409 MEDIA_UPLOAD_FAILED (media 확인),
     *         409 PHOTO_ALREADY_ATTACHED (이미 어딘가에 붙은 사진, 지금 사진과 같은 사진 포함)
     */
    SavedPlacePhotoResult replacePhoto(long userId, long savedPlaceId, long photoId, long mediaId);
}
