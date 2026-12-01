package com.pickong.place.application.port.in;

import com.pickong.place.application.dto.AdminPlaceDetail;
import java.util.UUID;

public interface PublicPlaceDetailUseCase {
    AdminPlaceDetail get(UUID placeId);

    /**
     * 회원 장소 상세 (#312): 공개 장소와 내가 만든 비공개 장소(내 장소). 남의 비공개 · 삭제된 장소는 404입니다.
     *
     * @throws com.pickong.common.error.BusinessException 404 PLACE_NOT_FOUND
     */
    AdminPlaceDetail getVisibleTo(long viewerId, UUID placeId);
}
