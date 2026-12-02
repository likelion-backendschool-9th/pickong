package com.pickong.place.application.port.out;

import com.pickong.place.application.dto.AdminPlaceDetail;
import java.util.Optional;
import java.util.UUID;

public interface PublicPlaceDetailQueryPort {
    Optional<AdminPlaceDetail> findActivePublicPlace(UUID placeId);

    /** 삭제되지 않았고, 공개이거나 viewerId가 만든 장소(내 장소, #312) */
    Optional<AdminPlaceDetail> findActivePlaceVisibleTo(UUID placeId, long viewerId);

    /** 삭제되지 않은 장소. 공개 범위는 보지 않습니다(부르는 쪽이 볼 권한을 확인함) */
    Optional<AdminPlaceDetail> findActivePlace(UUID placeId);
}
