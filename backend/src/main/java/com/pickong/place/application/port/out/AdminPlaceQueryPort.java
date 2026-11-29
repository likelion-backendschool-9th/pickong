package com.pickong.place.application.port.out;

import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.place.application.dto.AdminPlaceSummary;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AdminPlaceQueryPort {
    List<AdminPlaceSummary> findActivePublicPlaces();

    /** 장소와 두 영업시간 목록을 같은 스냅샷에서 읽습니다. 시간은 각각 요일순과 날짜순입니다. */
    Optional<AdminPlaceDetail> findActivePublicPlace(UUID placeId);

    /** Includes soft-deleted places, which still own their photo reference. */
    boolean isImageInUse(long mediaId);

    boolean isImageInUseByAnotherPlace(long mediaId, long placeId);
}
