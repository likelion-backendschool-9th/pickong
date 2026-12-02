package com.pickong.savedplace.adapter.in.web.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * PUT /saved-places/{savedPlaceId}/photos/{photoId} 요청 본문: {@code {"mediaId": 456}}
 *
 * @param mediaId 새 사진. POST /media/presigned(purpose: SAVED_PLACE) → 업로드 → POST /media/{id}/confirm을 마친 사진 id
 */
public record ReplaceSavedPlacePhotoRequest(
        @NotNull(message = "사진을 선택해 주세요.")
        @Positive(message = "사진을 선택해 주세요.")
        Long mediaId) {
}
