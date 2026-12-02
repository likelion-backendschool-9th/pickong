package com.pickong.savedplace.adapter.in.web.response;

import com.pickong.savedplace.application.dto.SavedPlacePhotoResult;
import java.time.OffsetDateTime;

/**
 * 저장 장소에 내가 올린 사진: {@code {"id":"45","url":"https://…","createdAt":"…"}}
 *
 * @param id  사진 id (저장 장소 id처럼 본인만 쓰는 값이라 내부 id를 문자열로 보냄). 사진 삭제(#293)에 씀
 * @param url 몇십 분 동안 열리는 서명된 주소 (게시물 사진과 같은 방식). 저장해 두지 말고 응답마다 새로 씀
 */
public record SavedPlacePhotoResponse(String id, String url, OffsetDateTime createdAt) {

    public static SavedPlacePhotoResponse from(SavedPlacePhotoResult photo) {
        return new SavedPlacePhotoResponse(String.valueOf(photo.id()), photo.url(), photo.createdAt());
    }
}
