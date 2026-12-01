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

    /**
     * 삭제되지 않은 장소 상세. <b>공개 범위를 보지 않으므로 부르는 쪽이 볼 권한을 먼저 확인합니다</b>
     * (savedplace가 '내가 볼 수 있는 게시물에 올라간 장소'인지 확인한 뒤 부름, #312).
     *
     * @throws com.pickong.common.error.BusinessException 404 PLACE_NOT_FOUND — 없거나 삭제됨
     */
    AdminPlaceDetail getActive(UUID placeId);
}
