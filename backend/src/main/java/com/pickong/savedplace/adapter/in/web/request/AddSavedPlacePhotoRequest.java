package com.pickong.savedplace.adapter.in.web.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * POST /saved-places/{savedPlaceId}/photos 요청 본문: {@code {"mediaId": 123}}
 * <p>
 * 지금은 한 번에 한 장입니다. 여러 장을 한 번에 올리는 기능은 보류(#301)라, 필요해지면 mediaIds 배열을 받는 형태로 늘립니다.
 *
 * @param mediaId POST /media/presigned(purpose: SAVED_PLACE) → 업로드 → POST /media/{id}/confirm을 마친 사진 id
 */
public record AddSavedPlacePhotoRequest(
        @NotNull(message = "사진을 선택해 주세요.")
        @Positive(message = "사진을 선택해 주세요.")
        Long mediaId) {
}
