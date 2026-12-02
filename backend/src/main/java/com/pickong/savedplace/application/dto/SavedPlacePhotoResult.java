package com.pickong.savedplace.application.dto;

import java.time.OffsetDateTime;

/**
 * 저장 장소에 회원이 올린 사진 한 장.
 *
 * @param id         saved_place_photos.id (사진 삭제 #293에서 씀)
 * @param storageKey 사진 파일 이름 (media_files.storage_key). 응답 전에 서비스가 서명된 주소(url)로 바꿉니다
 * @param url        볼 수 있는 서명된 주소. 서명 전에는 null
 */
public record SavedPlacePhotoResult(long id, String storageKey, String url, OffsetDateTime createdAt) {

    public SavedPlacePhotoResult withUrl(String signedUrl) {
        return new SavedPlacePhotoResult(id, storageKey, signedUrl, createdAt);
    }
}
