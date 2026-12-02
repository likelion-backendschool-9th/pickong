package com.pickong.savedplace.adapter.in.web.response;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.pickong.savedplace.application.dto.SavedPlaceResult;

/**
 * POST /places 응답 (#312): 프론트 PlaceDto와 같은 필드 + 내 지도에 저장된 저장 장소 id.
 * 장소 필드는 저장 장소 응답의 {@link SavedPlaceResponse.PlaceResponse}를 그대로 펼쳐 써서, PlaceDto가 바뀌어도 한 곳만 고칩니다.
 *
 * @param place        PlaceDto 필드 (JSON에서는 한 단계 위로 펼침)
 * @param savedPlaceId 저장 장소 id. 만든 뒤 사진을 붙일 때(POST /saved-places/{id}/photos) 씁니다
 */
public record MyPlaceResponse(@JsonUnwrapped SavedPlaceResponse.PlaceResponse place, String savedPlaceId) {

    public static MyPlaceResponse from(SavedPlaceResult saved) {
        return new MyPlaceResponse(SavedPlaceResponse.from(saved).place(), String.valueOf(saved.id()));
    }
}
